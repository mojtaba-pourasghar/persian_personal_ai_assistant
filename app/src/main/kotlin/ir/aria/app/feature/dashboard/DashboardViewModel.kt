package ir.aria.app.feature.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import ir.aria.assistant.AssistantManager
import ir.aria.core.data.entity.ConversationTurnEntity
import ir.aria.core.data.repository.ConversationRepository
import ir.aria.core.domain.assistant.AssistantState
import ir.aria.core.domain.settings.SettingsRepository
import ir.aria.core.platform.AriaPermission
import ir.aria.core.platform.GrantState
import ir.aria.core.platform.PermissionStatusProvider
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
)

@HiltViewModel
class DashboardViewModel @Inject constructor(
    private val manager: AssistantManager,
    private val settings: SettingsRepository,
    private val permissions: PermissionStatusProvider,
    conversation: ConversationRepository,
) : ViewModel() {

    val ui: StateFlow<DashboardUi> = combine(manager.state, conversation.recent(10)) { state, turns ->
        DashboardUi(
            state = state,
            lastUser = turns.firstOrNull { it.role == "USER" },
            lastAssistant = turns.firstOrNull { it.role == "ASSISTANT" },
            missingEngines = manager.engines.missing(),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DashboardUi(manager.state.value))

    fun refresh() {
        viewModelScope.launch {
            val micGranted = permissions.state(AriaPermission.MICROPHONE) == GrantState.GRANTED
            manager.refresh(settings.settings.first(), micGranted)
        }
    }
}
