package ir.alita.engines.stt

import ir.alita.core.domain.audio.AudioFrame
import ir.alita.core.domain.speech.RecognitionEvent
import ir.alita.core.domain.speech.RecognitionHypothesis
import ir.alita.core.domain.speech.RecognitionMode
import ir.alita.core.domain.speech.SpeechRecognizer
import ir.alita.core.domain.speech.Vocabulary
import ir.alita.nlp.Text
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.asFlow
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlin.math.log10

/**
 * Two ears. Listening for the name (WAKE) and yes/no answers (COMMAND) use light Vosk only.
 * For what the owner asks (DICTATION): in a quiet room Vosk alone (more accurate there, and
 * instant); with noise around (TV, people, street) both run in parallel and Whisper's text comes
 * first. The other one is kept as an alternative, so the parser can still use it when the first
 * one does not make sense.
 *
 * Measured on FLEURS Persian (word error rate, Vosk vs Whisper base): quiet 14 % vs 21 %,
 * babble at 10 dB 54 % vs 35 %, at 5 dB 79 % vs 55 %.
 */
class HybridSpeechRecognizer(
    private val vosk: SpeechRecognizer,
    private val whisper: WhisperSpeechRecognizer?,
) : SpeechRecognizer {
    override val engineName = vosk.engineName + (whisper?.let { " + " + it.engineName } ?: "")

    override fun recognize(frames: Flow<AudioFrame>, mode: RecognitionMode, vocabulary: Vocabulary): Flow<RecognitionEvent> {
        if (whisper == null || mode != RecognitionMode.DICTATION) return vosk.recognize(frames, mode, vocabulary)
        return flow {
            val list = mutableListOf<AudioFrame>()
            frames.collect { list += it }
            val pcm = ShortArray(list.sumOf { it.samples.size }).also { out -> var o = 0; for (f in list) { f.samples.copyInto(out, o); o += f.samples.size } }
            suspend fun voskText() =
                (vosk.recognize(list.asFlow(), mode, vocabulary).filterIsInstance<RecognitionEvent.Final>().firstOrNull()?.alternatives).orEmpty()
            suspend fun whisperText() = runCatching { whisper.transcribe(pcm) }.getOrDefault(emptyList())
            val snr = snrDb(pcm)
            val (v, w) = if (snr < NOISY_SNR_DB) {
                coroutineScope {
                    val vj = async { voskText() }
                    val wj = async { whisperText() }
                    vj.await() to wj.await()
                }
            } else {
                // Quiet room: Vosk is the more accurate (and much lighter) ear; Whisper only if it heard nothing.
                val v = voskText()
                v to if (v.isEmpty()) whisperText() else emptyList()
            }
            emit(RecognitionEvent.Final(merge(v, w, snr)))
        }.flowOn(Dispatchers.Default)
    }

    companion object {
        /** Below this, background sound is loud enough that Whisper hears better. */
        const val NOISY_SNR_DB = 18.0

        fun merge(vosk: List<RecognitionHypothesis>, whisper: List<RecognitionHypothesis>, snrDb: Double): List<RecognitionHypothesis> {
            val ordered = if (snrDb < NOISY_SNR_DB || vosk.isEmpty()) whisper + vosk else vosk.take(1) + whisper + vosk.drop(1)
            return ordered.filter { it.text.isNotBlank() }.distinctBy { Text.key(it.text) }
        }

        /** Speech level vs. the quietest 10 ms frames of the same clip. */
        fun snrDb(pcm: ShortArray): Double {
            val n = 160
            val levels = (0 until pcm.size / n).map { i ->
                var s = 0.0
                for (j in i * n until (i + 1) * n) s += pcm[j].toDouble() * pcm[j]
                10 * log10(s / n + 1.0)
            }.sorted()
            if (levels.size < 10) return 99.0
            val noise = levels[levels.size / 10]
            val speech = levels[levels.size * 9 / 10]
            return speech - noise
        }
    }
}
