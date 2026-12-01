package ir.alita.engines.tts

import android.content.Context
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import ir.alita.core.domain.speech.SpeechOptions
import ir.alita.core.domain.speech.SpeechSynthesizer
import ir.alita.tts.TtsTextNormalizer
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import java.util.UUID
import kotlin.coroutines.resume

/**
 * Fallback: the device's own TTS engine, used ONLY if it offers an offline Persian voice.
 * Network voices are never selected.
 */
class SystemSynthesizer private constructor(private val tts: TextToSpeech) : SpeechSynthesizer {
    override val engineName: String = "موتور صوتی دستگاه (${tts.defaultEngine})"

    override suspend fun speak(text: String, options: SpeechOptions) {
        val id = UUID.randomUUID().toString()
        tts.setSpeechRate(options.rate)
        suspendCancellableCoroutine { cont ->
            tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {}
                override fun onDone(utteranceId: String?) { if (utteranceId == id && cont.isActive) cont.resume(Unit) }
                override fun onStop(utteranceId: String?, interrupted: Boolean) { if (utteranceId == id && cont.isActive) cont.resume(Unit) }
                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) { if (utteranceId == id && cont.isActive) cont.resume(Unit) }
            })
            val params = Bundle().apply { putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, options.volume) }
            tts.speak(TtsTextNormalizer.normalize(text), TextToSpeech.QUEUE_FLUSH, params, id)
            cont.invokeOnCancellation { tts.stop() }
        }
    }

    override fun stop() { tts.stop() }

    companion object {
        /** Returns null when no offline Persian voice exists on this device. */
        suspend fun create(context: Context): SystemSynthesizer? {
            val ready = CompletableDeferred<Boolean>()
            val tts = TextToSpeech(context.applicationContext) { ready.complete(it == TextToSpeech.SUCCESS) }
            if (withTimeoutOrNull(5_000) { ready.await() } != true) { tts.shutdown(); return null }
            val voice = tts.voices.orEmpty().filter { v ->
                v.locale.language == "fa" && !v.isNetworkConnectionRequired &&
                    TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in v.features.orEmpty()
            }.maxByOrNull { it.quality }
            if (voice == null) { tts.shutdown(); return null }
            tts.voice = voice
            tts.language = Locale("fa", "IR")
            return SystemSynthesizer(tts)
        }
    }
}
