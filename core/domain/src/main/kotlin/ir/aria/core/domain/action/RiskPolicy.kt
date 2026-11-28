package ir.aria.core.domain.action

import javax.inject.Inject

data class PlannedStep(
    val action: ActionType,
    val target: String? = null,
    val value: String? = null,
)

/**
 * Single source of truth for "what confirmation does this need?". Rules (non-negotiable):
 *  1. Voice verification alone never authorizes a HIGH action.
 *  2. A workflow is as risky as its riskiest step; learning cannot lower risk.
 *  3. FORBIDDEN actions are never executed, regardless of confirmation.
 */
class RiskPolicy @Inject constructor() {

    fun riskOf(step: PlannedStep): RiskLevel = step.action.defaultRisk

    fun riskOf(steps: List<PlannedStep>): RiskLevel =
        steps.maxOfOrNull { riskOf(it) } ?: RiskLevel.LOW

    fun requiredConfirmation(risk: RiskLevel, mediumNeedsSpokenConfirm: Boolean = true): Confirmation =
        when (risk) {
            RiskLevel.LOW -> Confirmation.VOICE
            RiskLevel.MEDIUM -> if (mediumNeedsSpokenConfirm) Confirmation.VOICE_AND_SPOKEN else Confirmation.VOICE
            RiskLevel.HIGH -> Confirmation.DEVICE_AUTH
            RiskLevel.FORBIDDEN -> Confirmation.NEVER
        }

    fun isAllowed(risk: RiskLevel, given: Set<Confirmation>): Boolean = when (requiredConfirmation(risk)) {
        Confirmation.VOICE -> Confirmation.VOICE in given
        Confirmation.VOICE_AND_SPOKEN ->
            Confirmation.VOICE in given && Confirmation.VOICE_AND_SPOKEN in given
        Confirmation.DEVICE_AUTH -> Confirmation.DEVICE_AUTH in given
        Confirmation.NEVER -> false
    }

    /** Example actions per level, shown in the security screen. */
    fun examples(risk: RiskLevel): List<ActionType> =
        ActionType.entries.filter { it.defaultRisk == risk }
}
