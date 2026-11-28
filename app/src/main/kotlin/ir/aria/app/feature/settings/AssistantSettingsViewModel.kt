package ir.aria.app.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import ir.aria.assistant.AssistantManager
import ir.aria.core.domain.settings.AssistantSettings
import ir.aria.core.domain.settings.SettingsRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class AssistantSettingsViewModel @Inject constructor(
    private val repo: SettingsRepository,
    manager: AssistantManager,
) : ViewModel() {
    val settings: StateFlow<AssistantSettings?> = repo.settings.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val missingEngines: List<String> = manager.engines.missing()
    fun update(transform: (AssistantSettings) -> AssistantSettings) {
        viewModelScope.launch { repo.update(transform) }
    }
}
