package ir.alita.engines.stt

import ir.alita.core.audio.whisper.WhisperDecoder
import ir.alita.core.domain.audio.AudioFrame
import ir.alita.core.domain.speech.RecognitionEvent
import ir.alita.core.domain.speech.RecognitionHypothesis
import ir.alita.core.domain.speech.RecognitionMode
import ir.alita.core.domain.speech.SpeechRecognizer
import ir.alita.core.domain.speech.Vocabulary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import kotlin.math.exp

/**
 * Offline Whisper (Persian fine-tune, int8 ONNX). Much more robust than Vosk when other people,
 * the TV or the street are audible; Vosk stays slightly better in a quiet room.
 */
class WhisperSpeechRecognizer(modelDir: File) : SpeechRecognizer, AutoCloseable {
    private val dir = modelDir.walkTopDown().firstOrNull { it.name == "whisper.json" }?.parentFile
        ?: throw IllegalArgumentException("whisper.json not found in ${modelDir.name}")
    override val engineName = "Whisper (${modelDir.name})"
    private val decoder = WhisperDecoder(dir, threads = Runtime.getRuntime().availableProcessors().coerceIn(2, 4))
    private val lock = Mutex()

    override fun recognize(frames: Flow<AudioFrame>, mode: RecognitionMode, vocabulary: Vocabulary): Flow<RecognitionEvent> = flow {
        val chunks = mutableListOf<ShortArray>()
        frames.collect { chunks += it.samples }
        val pcm = ShortArray(chunks.sumOf { it.size }).also { out -> var o = 0; for (c in chunks) { c.copyInto(out, o); o += c.size } }
        emit(RecognitionEvent.Final(transcribe(pcm)))
    }.flowOn(Dispatchers.Default)

    suspend fun transcribe(pcm: ShortArray): List<RecognitionHypothesis> = lock.withLock {
        if (pcm.size < MIN_SAMPLES) return emptyList()
        val r = decoder.transcribe(pcm)
        // Whisper invents sentences for noise; real speech scores far above this.
        if (r.text.isBlank() || r.avgLogProb < MIN_LOG_PROB) emptyList()
        else listOf(RecognitionHypothesis(r.text, exp(r.avgLogProb).coerceIn(0f, 1f)))
    }

    override fun close() = decoder.close()

    private companion object {
        const val MIN_LOG_PROB = -1.0f
        const val MIN_SAMPLES = 16_000 / 4
    }
}
