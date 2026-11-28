package ir.aria.assistant

import ir.aria.core.domain.assistant.AssistantEvent
import ir.aria.core.domain.assistant.AssistantState
import ir.aria.core.domain.assistant.AssistantStateMachine
import ir.aria.core.domain.assistant.DisabledReason
import ir.aria.core.domain.settings.AssistantSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Orchestrator and single owner of [AssistantState]. All engine callbacks are funnelled through
 * [dispatch] so the state the UI shows is always the real one.
 */
@Singleton
class AssistantManager @Inject constructor(
    private val engineProvider: EngineProvider,
) {
    private val _state = MutableStateFlow<AssistantState>(AssistantState.Disabled(DisabledReason.ENGINES_NOT_INSTALLED))
    val state: StateFlow<AssistantState> = _state.asStateFlow()

    val engines: EngineSet get() = engineProvider.engines()

    fun dispatch(event: AssistantEvent) {
        _state.update { AssistantStateMachine.reduce(it, event) }
    }

    /** Re-evaluates whether listening can run given settings, permissions and installed engines. */
    fun refresh(settings: AssistantSettings, micGranted: Boolean) {
        val reason = when {
            !engines.canListen -> DisabledReason.ENGINES_NOT_INSTALLED
            !micGranted -> DisabledReason.MISSING_MIC_PERMISSION
            !settings.listeningEnabled -> DisabledReason.USER_DISABLED
            else -> null
        }
        if (reason != null) dispatch(AssistantEvent.Disable(reason)) else dispatch(AssistantEvent.EnginesReady)
    }
}
