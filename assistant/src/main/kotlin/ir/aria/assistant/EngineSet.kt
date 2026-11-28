package ir.aria.assistant

import ir.aria.core.domain.audio.AudioCapture
import ir.aria.core.domain.audio.SpeakerVerifier
import ir.aria.core.domain.audio.VoiceActivityDetector
import ir.aria.core.domain.audio.WakeWordDetector
import ir.aria.core.domain.nlp.NlpEngine
import ir.aria.core.domain.speech.SpeechRecognizer
import ir.aria.core.domain.speech.SpeechSynthesizer

/**
 * The engines currently installed. Engines arrive phase by phase; a null engine means the
 * capability is honestly not available yet (the assistant stays Disabled instead of faking it).
 */
data class EngineSet(
    val capture: AudioCapture? = null,
    val vad: VoiceActivityDetector? = null,
    val wakeWord: WakeWordDetector? = null,
    val speaker: SpeakerVerifier? = null,
    val stt: SpeechRecognizer? = null,
    val nlp: NlpEngine? = null,
    val tts: SpeechSynthesizer? = null,
) {
    /** Minimum set needed to run the hands-free loop. */
    val canListen: Boolean get() = capture != null && vad != null && wakeWord != null && speaker != null && stt != null

    fun missing(): List<String> = buildList {
        if (capture == null) add("دریافت صدا")
        if (vad == null) add("تشخیص گفتار (VAD)")
        if (wakeWord == null) add("عبارت بیدارباش")
        if (speaker == null) add("تشخیص هویت")
        if (stt == null) add("تبدیل گفتار به متن")
        if (nlp == null) add("درک زبان فارسی")
        if (tts == null) add("صحبت فارسی")
    }
}

interface EngineProvider {
    fun engines(): EngineSet
}
