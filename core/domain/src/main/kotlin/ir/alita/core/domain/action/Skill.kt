package ir.alita.core.domain.action

sealed interface StepResult {
    data class Success(val message: String? = null) : StepResult
    /** Recoverable failure: the planner may retry. */
    data class Retryable(val reason: String) : StepResult
    data class Failed(val reason: String) : StepResult
    /** The skill is not sure the action succeeded; the planner must stop and ask. */
    data class Uncertain(val reason: String) : StepResult
}

data class SkillState(val foregroundPackage: String?, val description: String)

/** An app-specific capability (TelegramSkill, BrowserSkill...). Implemented in phase 6. */
interface Skill {
    val id: String
    val displayName: String
    val packageNames: Set<String>
    val supportedActions: Set<ActionType>
    suspend fun currentState(): SkillState
    /** Must verify the outcome (never report success just because a click was dispatched). */
    suspend fun execute(step: PlannedStep): StepResult
}

interface SkillRegistry {
    fun all(): List<Skill>
    fun find(action: ActionType, targetPackage: String? = null): Skill?
}
