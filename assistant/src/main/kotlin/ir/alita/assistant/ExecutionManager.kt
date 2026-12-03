package ir.alita.assistant

import ir.alita.core.common.TimeProvider
import ir.alita.core.domain.action.Confirmation
import ir.alita.core.domain.action.PlannedStep
import ir.alita.core.domain.action.RiskLevel
import ir.alita.core.domain.action.RiskPolicy
import ir.alita.core.domain.action.SkillRegistry
import ir.alita.core.domain.action.StepResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import javax.inject.Inject

data class ExecutionReport(val plan: Plan, val outcomes: List<StepOutcome>) {
    val succeeded: Boolean get() = outcomes.isNotEmpty() && outcomes.all { it.status == StepStatus.SUCCESS || it.status == StepStatus.SKIPPED }
}

/**
 * Executes a plan step by step with: risk-based confirmation, per-app permission switches,
 * retry of recoverable failures, stop-on-uncertainty, cancellation and full history logging.
 * A step is only reported as successful when its skill verified the outcome.
 */
class ExecutionManager @Inject constructor(
    private val registry: SkillRegistry,
    private val policy: RiskPolicy,
    private val gateway: ConfirmationGateway,
    private val permissions: PermissionChecker,
    private val recorder: ExecutionRecorder,
    private val time: TimeProvider,
) {
    /**
     * @param voiceVerified the request came from the verified owner (or a deliberate tap in the app).
     * @param mediumNeedsSpokenConfirm user setting for MEDIUM-risk actions.
     */
    suspend fun execute(
        plan: Plan,
        voiceVerified: Boolean,
        mediumNeedsSpokenConfirm: Boolean,
        onStep: (index: Int, step: PlannedStep) -> Unit = { _, _ -> },
    ): ExecutionReport {
        val started = time.nowMillis()
        val outcomes = mutableListOf<StepOutcome>()
        var error: String? = null
        try {
            for ((index, planStep) in plan.steps.withIndex()) {
                val step = planStep.step
                onStep(index, step)
                val outcome = runStep(step, voiceVerified, mediumNeedsSpokenConfirm)
                outcomes += outcome
                val stop = when (outcome.status) {
                    StepStatus.SUCCESS, StepStatus.SKIPPED -> false
                    StepStatus.FAILED -> !planStep.continueOnFailure
                    // Uncertain / rejected / cancelled always stop: never continue on a guess.
                    else -> true
                }
                if (stop) {
                    error = outcome.message
                    plan.steps.drop(index + 1).forEach { outcomes += StepOutcome(it.step, StepStatus.SKIPPED, "اجرا نشد") }
                    break
                }
            }
        } catch (e: CancellationException) {
            outcomes += plan.steps.drop(outcomes.size).map { StepOutcome(it.step, StepStatus.CANCELLED, "لغو شد") }
            recorder.record(plan, outcomes, started, time.nowMillis(), "لغو توسط کاربر")
            throw e
        }
        recorder.record(plan, outcomes, started, time.nowMillis(), error)
        return ExecutionReport(plan, outcomes)
    }

    private suspend fun runStep(step: PlannedStep, voiceVerified: Boolean, mediumSpoken: Boolean): StepOutcome {
        val risk = policy.riskOf(step)
        if (risk == RiskLevel.FORBIDDEN) return StepOutcome(step, StepStatus.REJECTED, "این کار به دلایل امنیتی هرگز انجام نمی‌شود.")
        if (!voiceVerified) return StepOutcome(step, StepStatus.REJECTED, "هویت گوینده تأیید نشد.")

        val skill = registry.find(step.action, step.params[PlannedStep.P_APP] ?: step.target)
            ?: return StepOutcome(step, StepStatus.FAILED, "برای «${step.action.label}» مهارتی در دسترس نیست.")
        if (!permissions.isAllowed(step.params[PlannedStep.P_APP] ?: step.target, step.action)) {
            return StepOutcome(step, StepStatus.REJECTED, "اجازه «${step.action.label}» در تنظیمات مهارت‌ها خاموش است.")
        }

        val given = mutableSetOf(Confirmation.VOICE)
        when (policy.requiredConfirmation(risk, mediumSpoken)) {
            Confirmation.VOICE -> Unit
            Confirmation.VOICE_AND_SPOKEN -> {
                val ok = gateway.askSpoken(spokenQuestion(step))
                if (ok != true) return StepOutcome(step, StepStatus.CANCELLED, if (ok == null) "جوابی نشنیدم، پس انجامش ندادم." else "باشه، انجامش نمی‌دم.")
                given += Confirmation.VOICE_AND_SPOKEN
            }
            Confirmation.DEVICE_AUTH -> {
                // Talk first: «پیام «…» رو برای الهام بفرستم؟» → «آره».
                val ok = gateway.askSpoken(spokenQuestion(step))
                if (ok != true) return StepOutcome(step, StepStatus.CANCELLED, if (ok == null) "جوابی نشنیدم، پس انجامش ندادم." else "باشه، انجامش نمی‌دم.")
                given += Confirmation.VOICE_AND_SPOKEN
                if (gateway.deviceUnlocked()) {
                    given += Confirmation.DEVICE_UNLOCKED
                } else if (gateway.deviceAuth("تأیید عملیات حساس", describe(step))) {
                    // Phone locked: a fingerprint / screen-lock check is still required.
                    given += Confirmation.DEVICE_AUTH
                } else {
                    return StepOutcome(step, StepStatus.REJECTED, "گوشی قفل بود و تأیید اثر انگشت انجام نشد.")
                }
            }
            Confirmation.DEVICE_UNLOCKED, Confirmation.NEVER -> return StepOutcome(step, StepStatus.REJECTED, "این کار مجاز نیست.")
        }
        if (!policy.isAllowed(risk, given, mediumSpoken)) return StepOutcome(step, StepStatus.REJECTED, "تأیید کافی نبود.")

        var attempt = 0
        while (true) {
            val result = try {
                skill.execute(step)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                StepResult.Failed(e.message ?: e.javaClass.simpleName)
            }
            when (result) {
                is StepResult.Success -> return StepOutcome(step, StepStatus.SUCCESS, result.message)
                is StepResult.Failed -> return StepOutcome(step, StepStatus.FAILED, result.reason)
                is StepResult.Uncertain -> return StepOutcome(step, StepStatus.UNCERTAIN, result.reason)
                is StepResult.Retryable -> {
                    if (++attempt > MAX_RETRIES) return StepOutcome(step, StepStatus.FAILED, result.reason)
                    delay(400L * attempt)
                }
            }
        }
    }

    fun describe(step: PlannedStep): String = when (step.action) {
        ir.alita.core.domain.action.ActionType.SEND_MESSAGE ->
            "ارسال پیام به ${step.targetLabel ?: "?"}" + (step.params[PlannedStep.P_APP_LABEL]?.let { " در $it" } ?: "") + ": «${step.value ?: ""}»"
        ir.alita.core.domain.action.ActionType.DELETE_FILE -> "حذف فایل" + (step.value?.let { " «$it»" } ?: "")
        else -> step.action.label + (step.targetLabel?.let { " — $it" } ?: "")
    }

    private fun spokenQuestion(step: PlannedStep): String = when (step.action) {
        ir.alita.core.domain.action.ActionType.READ_MESSAGES, ir.alita.core.domain.action.ActionType.READ_NOTIFICATIONS -> "پیام‌ها رو بخونم؟"
        ir.alita.core.domain.action.ActionType.DIAL_CONTACT -> "به ${step.targetLabel ?: ""} زنگ بزنم؟"
        ir.alita.core.domain.action.ActionType.SEND_MESSAGE ->
            "پیام «${step.value ?: ""}» رو برای ${step.targetLabel ?: ""}" + (step.params[PlannedStep.P_APP_LABEL]?.let { " توی $it" } ?: "") + " بفرستم؟"
        ir.alita.core.domain.action.ActionType.DELETE_FILE -> "فایل «${step.value ?: ""}» رو پاک کنم؟"
        else -> "${describe(step)}؛ انجام بدم؟"
    }

    private companion object {
        const val MAX_RETRIES = 2
    }
}
