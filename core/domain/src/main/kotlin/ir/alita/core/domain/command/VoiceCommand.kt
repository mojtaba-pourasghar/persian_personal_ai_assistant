package ir.alita.core.domain.command

import ir.alita.core.domain.action.PlannedStep

data class WorkflowStep(
    val step: PlannedStep,
    val continueOnFailure: Boolean = false,
)

data class VoiceCommand(
    val id: Long = 0,
    val name: String,
    val description: String = "",
    val iconKey: String = "bolt",
    val enabled: Boolean = true,
    val isBuiltIn: Boolean = false,
    val usageCount: Int = 0,
    val triggers: List<String>,
    val steps: List<WorkflowStep>,
)

sealed interface SaveCommandResult {
    data class Saved(val id: Long) : SaveCommandResult
    data class Invalid(val message: String) : SaveCommandResult
}
