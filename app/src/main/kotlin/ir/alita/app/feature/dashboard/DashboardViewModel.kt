package ir.alita.app.feature.dashboard

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import ir.alita.app.service.AssistantService
import ir.alita.app.service.BootReceiver
import ir.alita.assistant.AssistantManager
import ir.alita.assistant.AssistantRuntime
import ir.alita.core.data.entity.ConversationTurnEntity
import ir.alita.core.data.repository.ConversationRepository
import ir.alita.core.domain.assistant.AssistantState
import ir.alita.core.domain.settings.SettingsRepository
import ir.alita.core.platform.AlitaPermission
import ir.alita.core.platform.GrantState
import ir.alita.core.platform.PermissionStatusProvider
import ir.alita.engines.EngineRegistry
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class DashboardUi(
    val state: AssistantState,
    val lastUser: ConversationTurnEntity? = null,
    val lastAssistant: ConversationTurnEntity? = null,
    val missingEngines: List<String> = emptyList(),
    val serviceRunning: Boolean = false,
    val canTalk: Boolean = false,
)

@HiltViewModel
class DashboardViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val manager: AssistantManager,
    private val runtime: AssistantRuntime,
    private val engines: EngineRegistry,
    private val settings: SettingsRepository,
    private val permissions: PermissionStatusProvider,
    conversation: ConversationRepository,
) : ViewModel() {

    val audioLevel: StateFlow<Float> = manager.audioLevel

    val ui: StateFlow<DashboardUi> = combine(manager.state, conversation.recent(10), AssistantService.isRunning, engines.live) { state, turns, running, e ->
        DashboardUi(
            state = state,
            lastUser = turns.firstOrNull { it.role == "USER" },
            lastAssistant = turns.firstOrNull { it.role == "ASSISTANT" },
            missingEngines = e.missing(),
            serviceRunning = running,
            canTalk = e.stt != null && e.capture != null,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DashboardUi(manager.state.value))

    fun refresh() {
        viewModelScope.launch {
            val micGranted = permissions.state(AlitaPermission.MICROPHONE) == GrantState.GRANTED
            val s = settings.settings.first()
            manager.refresh(s, micGranted, AssistantService.isRunning.value)
            // Resume hands-free listening when the user enabled it and the app is visible.
            if (s.listeningEnabled && micGranted && !AssistantService.isRunning.value && engines.engines().canListen) {
                AssistantService.start(context)
            }
        }
    }

    /** Mic button: a deliberate tap counts as the owner's presence (push-to-talk). */
    fun talk(): Boolean {
        if (!ui.value.canTalk) return false
        if (permissions.state(AlitaPermission.MICROPHONE) != GrantState.GRANTED) return false
        if (AssistantService.isRunning.value && runtime.isRunning) runtime.pushToTalk() else AssistantService.start(context, talk = true)
        return true
    }

    fun setListening(enabled: Boolean) = viewModelScope.launch {
        settings.update { it.copy(listeningEnabled = enabled) }
        BootReceiver.remember(context, enabled)
        if (enabled) AssistantService.start(context) else AssistantService.stop(context)
    }
}
