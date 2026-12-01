package ir.alita.app.feature.commands

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import ir.alita.core.data.repository.CommandRepository
import ir.alita.core.domain.action.ActionType
import ir.alita.core.domain.action.PlannedStep
import ir.alita.core.domain.action.RiskLevel
import ir.alita.core.domain.action.RiskPolicy
import ir.alita.core.domain.command.SaveCommandResult
import ir.alita.core.domain.command.VoiceCommand
import ir.alita.core.domain.command.WorkflowStep
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class CommandFilter(val label: String) { ALL("همه"), PERSONAL("شخصی"), BUILT_IN("پیش‌فرض"), SENSITIVE("حساس") }

data class CommandItem(val command: VoiceCommand, val risk: RiskLevel)

@HiltViewModel
class CommandsViewModel @Inject constructor(
    private val repo: CommandRepository,
    private val policy: RiskPolicy,
) : ViewModel() {
    val query = MutableStateFlow("")
    val filter = MutableStateFlow(CommandFilter.ALL)

    val items: StateFlow<List<CommandItem>?> = combine(repo.observeAll(), query, filter) { list, q, f ->
        list.map { CommandItem(it, policy.riskOf(it.steps.map(WorkflowStep::step))) }
            .filter { item ->
                val c = item.command
                val matches = q.isBlank() || c.name.contains(q.trim()) || c.triggers.any { it.contains(q.trim()) }
                val passes = when (f) {
                    CommandFilter.ALL -> true
                    CommandFilter.PERSONAL -> !c.isBuiltIn
                    CommandFilter.BUILT_IN -> c.isBuiltIn
                    CommandFilter.SENSITIVE -> item.risk >= RiskLevel.HIGH
                }
                matches && passes
            }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun setEnabled(id: Long, enabled: Boolean) { viewModelScope.launch { repo.setEnabled(id, enabled) } }
    fun delete(id: Long) { viewModelScope.launch { repo.delete(id) } }
}

data class EditorState(
    val id: Long = 0,
    val name: String = "",
    val description: String = "",
    val triggers: List<String> = emptyList(),
    val steps: List<WorkflowStep> = emptyList(),
    val enabled: Boolean = true,
    val usageCount: Int = 0,
    val loaded: Boolean = false,
    val error: String? = null,
    val saved: Boolean = false,
)

@HiltViewModel
class CommandEditorViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val repo: CommandRepository,
    private val policy: RiskPolicy,
    private val executor: ir.alita.assistant.ExecutionManager,
    private val planner: ir.alita.assistant.TaskPlanner,
    private val settings: ir.alita.core.domain.settings.SettingsRepository,
    private val knowledge: ir.alita.controller.AndroidKnowledgeProvider,
) : ViewModel() {
    val testResult = MutableStateFlow<String?>(null)
    val testing = MutableStateFlow(false)

    /** «اجرای آزمایشی»: runs the steps for real, with the same confirmations as by voice. */
    fun testRun() {
        val s = _state.value
        if (s.steps.isEmpty()) return
        viewModelScope.launch {
            testing.value = true
            val plan = ir.alita.assistant.Plan(s.name.ifBlank { "اجرای آزمایشی" }, "اجرای آزمایشی", planner.optimize(s.steps.map { ir.alita.assistant.PlanStep(it.step, it.continueOnFailure) }))
            val report = executor.execute(plan, voiceVerified = true, mediumNeedsSpokenConfirm = false)
            testResult.value = ir.alita.assistant.ResponseComposer.compose(report, short = false)
            testing.value = false
        }
    }
    private val commandId: Long = savedState["id"] ?: 0L
    private val _state = MutableStateFlow(EditorState(id = commandId, loaded = commandId == 0L))
    val state: StateFlow<EditorState> = _state.asStateFlow()

    init {
        if (commandId != 0L) {
            viewModelScope.launch {
                val c = repo.observe(commandId).first()
                _state.value = if (c == null) {
                    EditorState(loaded = true, error = "فرمان یافت نشد.")
                } else {
                    EditorState(c.id, c.name, c.description, c.triggers, c.steps, c.enabled, c.usageCount, loaded = true)
                }
            }
        }
    }

    fun risk(): RiskLevel = policy.riskOf(_state.value.steps.map { it.step })

    fun setName(v: String) = _state.update { it.copy(name = v, error = null) }
    fun setDescription(v: String) = _state.update { it.copy(description = v) }
    fun addTrigger(v: String) = _state.update { s ->
        val t = v.trim()
        if (t.isEmpty() || t in s.triggers) s else s.copy(triggers = s.triggers + t, error = null)
    }
    fun removeTrigger(v: String) = _state.update { it.copy(triggers = it.triggers - v) }

    fun addStep(action: ActionType, target: String?, value: String?) = _state.update {
        it.copy(steps = it.steps + WorkflowStep(PlannedStep(action, target, value)), error = null)
    }
    fun removeStep(index: Int) = _state.update { it.copy(steps = it.steps.filterIndexed { i, _ -> i != index }) }
    fun moveStep(index: Int, delta: Int) = _state.update { s ->
        val to = index + delta
        if (to !in s.steps.indices) return@update s
        val list = s.steps.toMutableList()
        list.add(to, list.removeAt(index))
        s.copy(steps = list)
    }
    fun toggleContinue(index: Int) = _state.update { s ->
        s.copy(steps = s.steps.mapIndexed { i, st -> if (i == index) st.copy(continueOnFailure = !st.continueOnFailure) else st })
    }

    fun save() {
        val s = _state.value
        viewModelScope.launch {
            val result = repo.save(
                VoiceCommand(
                    id = s.id, name = s.name, description = s.description, enabled = s.enabled,
                    usageCount = s.usageCount, triggers = s.triggers, steps = s.steps,
                ),
            )
            _state.update {
                when (result) {
                    is SaveCommandResult.Saved -> it.copy(id = result.id, saved = true, error = null).also { knowledge.invalidate() }
                    is SaveCommandResult.Invalid -> it.copy(error = result.message)
                }
            }
        }
    }

    fun delete(onDone: () -> Unit) {
        val id = _state.value.id
        viewModelScope.launch { if (id != 0L) repo.delete(id); onDone() }
    }
}
