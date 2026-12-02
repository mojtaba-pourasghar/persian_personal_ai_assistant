package ir.alita.assistant

import ir.alita.core.domain.assistant.AssistantEvent
import ir.alita.core.domain.assistant.AssistantState
import ir.alita.core.domain.assistant.AssistantStateMachine
import ir.alita.core.domain.assistant.DisabledReason
import ir.alita.core.domain.settings.AssistantSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Single owner of [AssistantState]. All engine callbacks are funnelled through [dispatch] so
 * the state the UI shows is always the real one.
 */
data class Transcript(val text: String, val note: String, val atMillis: Long)

@Singleton
class AssistantManager @Inject constructor(
    private val engineProvider: EngineProvider,
) {
    private val _state = MutableStateFlow<AssistantState>(AssistantState.Disabled(DisabledReason.ENGINES_NOT_INSTALLED))
    val state: StateFlow<AssistantState> = _state.asStateFlow()

    /** The last thing the recognizer understood, with what the assistant did about it. */
    val transcript = MutableStateFlow<Transcript?>(null)

    /** Live microphone level 0..1 (drives the orb while listening). */
    val audioLevel = MutableStateFlow(0f)

    val engines: EngineSet get() = engineProvider.engines()

    fun dispatch(event: AssistantEvent) {
        _state.update { AssistantStateMachine.reduce(it, event) }
    }

    fun refresh(settings: AssistantSettings, micGranted: Boolean, serviceRunning: Boolean) {
        val reason = when {
            !engines.canListen -> DisabledReason.ENGINES_NOT_INSTALLED
            !micGranted -> DisabledReason.MISSING_MIC_PERMISSION
            !settings.listeningEnabled || !serviceRunning -> DisabledReason.USER_DISABLED
            else -> null
        }
        if (reason != null) {
            if (_state.value is AssistantState.Disabled || _state.value == AssistantState.Idle) dispatch(AssistantEvent.Disable(reason))
        } else if (_state.value is AssistantState.Disabled) {
            dispatch(AssistantEvent.EnginesReady)
        }
    }
}
