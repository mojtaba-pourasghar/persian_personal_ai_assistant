package ir.alita.app.service

import ir.alita.assistant.AssistantManager
import ir.alita.assistant.UiPhrase
import ir.alita.core.domain.assistant.AssistantState
import ir.alita.core.domain.settings.SettingsRepository
import ir.alita.core.domain.speech.SpeechOptions
import ir.alita.engines.EngineRegistry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Lets Alita speak on its own (welcome, setup progress, prompts). It never talks over a running
 * conversation, and two announcements never overlap.
 */
@Singleton
class AlitaVoice @Inject constructor(
    private val engines: EngineRegistry,
    private val manager: AssistantManager,
    private val settings: SettingsRepository,
    @ir.alita.app.di.AppScope private val scope: CoroutineScope,
) {
    private val gate = Mutex()

    fun say(phrase: UiPhrase) {
        scope.launch {
            gate.lock()
            try {
                val busy = when (manager.state.value) {
                    is AssistantState.Disabled, AssistantState.Idle, is AssistantState.Error -> false
                    else -> true
                }
                if (busy) return@launch
                // On first launch the voice engine is still loading: wait for it instead of
                // dropping the sentence, so Alita talks from the very first screen.
                val tts = engines.live.value.tts
                    ?: withTimeoutOrNull(TTS_WAIT_MS) { engines.live.first { it.tts != null } }?.tts
                    ?: return@launch
                val s = settings.settings.first()
                tts.speak(phrase.text, SpeechOptions(s.ttsRate, s.ttsVolume))
            } finally {
                gate.unlock()
            }
        }
    }

    private companion object {
        const val TTS_WAIT_MS = 15_000L
    }
}
