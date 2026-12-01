package ir.alita.app.feature.settings

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import ir.alita.app.service.AssistantService
import ir.alita.app.service.BootReceiver
import ir.alita.assistant.AssistantManager
import ir.alita.core.domain.settings.AssistantSettings
import ir.alita.core.domain.settings.SettingsRepository
import ir.alita.engines.EngineRegistry
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class AssistantSettingsViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val repo: SettingsRepository,
    private val engines: EngineRegistry,
    manager: AssistantManager,
) : ViewModel() {
    val settings: StateFlow<AssistantSettings?> = repo.settings.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val missingEngines: StateFlow<List<String>> = engines.live.map { it.missing() }.stateIn(viewModelScope, SharingStarted.Eagerly, manager.engines.missing())
    val ttsName: StateFlow<String?> = engines.live.map { it.tts?.engineName }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun update(transform: (AssistantSettings) -> AssistantSettings) {
        viewModelScope.launch {
            val before = repo.settings.first()
            repo.update(transform)
            val after = repo.settings.first()
            if (before.listeningEnabled != after.listeningEnabled) {
                BootReceiver.remember(context, after.listeningEnabled)
                if (after.listeningEnabled) AssistantService.start(context) else AssistantService.stop(context)
            }
            val audioChanged = before.noiseSuppression != after.noiseSuppression || before.noiseEngine != after.noiseEngine ||
                before.autoGain != after.autoGain || before.echoCancellation != after.echoCancellation || before.wakeSensitivity != after.wakeSensitivity
            if (audioChanged) engines.reload()
        }
    }

    fun playSample() = viewModelScope.launch {
        val s = repo.settings.first()
        engines.engines().tts?.speak("سلام، من آلیتا هستم. ساعت ده و نیم است و سه پیام جدید داری.", ir.alita.core.domain.speech.SpeechOptions(s.ttsRate, s.ttsVolume))
    }
}
