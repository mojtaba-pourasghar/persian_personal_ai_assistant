package ir.alita.assistant

import ir.alita.core.domain.action.ActionType
import ir.alita.core.domain.action.PlannedStep
import ir.alita.core.domain.nlp.EntityType
import ir.alita.core.domain.nlp.Intent
import ir.alita.core.domain.nlp.KnowledgeSnapshot
import ir.alita.core.domain.nlp.TeachRequest

/*
 * Ports implemented by the Android layer (Room, PackageManager, ContactsProvider, UI).
 * Keeping them as interfaces makes the whole conversation/execution logic unit-testable.
 */

interface KnowledgeProvider {
    suspend fun snapshot(): KnowledgeSnapshot
}

interface CommandStore {
    /** Steps of a learned voice command, or null if it no longer exists / is disabled. */
    suspend fun workflow(commandId: Long): StoredWorkflow?
    suspend fun incrementUsage(commandId: Long)
}

data class StoredWorkflow(val id: Long, val name: String, val steps: List<PlanStep>)

interface LearningStore {
    suspend fun save(request: TeachRequest)
    suspend fun recordCorrection(heardKey: String, type: EntityType, wrongValue: String, correctValue: String)
    suspend fun recordExample(text: String, intent: Intent)
}

enum class StepStatus { SUCCESS, FAILED, CANCELLED, REJECTED, UNCERTAIN, SKIPPED }

data class StepOutcome(val step: PlannedStep, val status: StepStatus, val message: String?)

interface ExecutionRecorder {
    suspend fun record(plan: Plan, outcomes: List<StepOutcome>, startedAt: Long, finishedAt: Long, error: String?)
    suspend fun conversation(role: String, text: String, intent: Intent?)
}

/** How the assistant obtains explicit consent. Implemented by the runtime (voice) + UI (biometric). */
interface ConfirmationGateway {
    /** Asks a yes/no question by voice. Returns null on timeout. */
    suspend fun askSpoken(question: String): Boolean?
    /** Android BiometricPrompt / device credential. Voice is never enough for HIGH risk. */
    suspend fun deviceAuth(title: String, description: String): Boolean
    /** True while the phone is unlocked (the owner already passed the screen lock). */
    suspend fun deviceUnlocked(): Boolean = false
}

interface PermissionChecker {
    /** User's per-app switches («مهارت‌ها و دسترسی برنامه‌ها»). */
    suspend fun isAllowed(packageName: String?, action: ActionType): Boolean
}

data class PlanStep(val step: PlannedStep, val continueOnFailure: Boolean = false)

data class Plan(
    val title: String,
    val utterance: String,
    val steps: List<PlanStep>,
    val commandId: Long? = null,
)
