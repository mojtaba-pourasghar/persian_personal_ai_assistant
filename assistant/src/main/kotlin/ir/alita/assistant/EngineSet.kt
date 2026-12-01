package ir.alita.assistant

import ir.alita.core.domain.audio.AudioCapture
import ir.alita.core.domain.audio.AudioPreprocessor
import ir.alita.core.domain.audio.SpeakerVerifier
import ir.alita.core.domain.audio.VoiceActivityDetector
import ir.alita.core.domain.audio.WakeWordDetector
import ir.alita.core.domain.speech.SpeechRecognizer
import ir.alita.core.domain.speech.SpeechSynthesizer

/**
 * The engines currently installed. A null engine means the capability is honestly not
 * available yet (model not downloaded, wake phrase not recorded…) and the assistant stays
 * disabled for hands-free use instead of faking it.
 */
data class EngineSet(
    val capture: AudioCapture? = null,
    val preprocessor: AudioPreprocessor? = null,
    val vad: VoiceActivityDetector? = null,
    val wakeWord: WakeWordDetector? = null,
    val speaker: SpeakerVerifier? = null,
    val stt: SpeechRecognizer? = null,
    val tts: SpeechSynthesizer? = null,
) {
    val canListen: Boolean
        get() = capture != null && vad != null && wakeWord?.isReady == true && speaker?.hasProfile == true && stt != null

    fun missing(): List<String> = buildList {
        if (capture == null) add("دریافت صدا")
        if (vad == null) add("تشخیص گفتار (VAD)")
        if (stt == null) add("مدل تبدیل گفتار به متن (دانلود مدل‌ها)")
        if (speaker == null) add("مدل تشخیص هویت (دانلود مدل‌ها)")
        else if (!speaker.hasProfile) add("ثبت صدای صاحب گوشی")
        if (wakeWord?.isReady != true) add("ضبط عبارت بیدارباش «سلام آلیتا»")
        if (tts == null) add("صحبت فارسی (TTS)")
    }
}

interface EngineProvider {
    fun engines(): EngineSet
}
