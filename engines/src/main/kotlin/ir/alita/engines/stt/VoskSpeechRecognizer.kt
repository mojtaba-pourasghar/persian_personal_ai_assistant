package ir.alita.engines.stt

import ir.alita.core.domain.audio.AudioFrame
import ir.alita.core.domain.speech.RecognitionEvent
import ir.alita.core.domain.speech.RecognitionHypothesis
import ir.alita.core.domain.speech.RecognitionMode
import ir.alita.core.domain.speech.SpeechRecognizer
import ir.alita.core.domain.speech.Vocabulary
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import org.json.JSONArray
import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer
import java.io.File

/**
 * Offline Persian STT with Vosk/Kaldi (Apache-2.0). Two modes:
 *  • DICTATION: full language model, N-best alternatives (used by the NLP for re-scoring)
 *  • COMMAND: constrained grammar (yes/no answers, wake confirmation) → very robust
 */
class VoskSpeechRecognizer(modelDir: File) : SpeechRecognizer, AutoCloseable {
    override val engineName = "Vosk (${modelDir.name})"
    private val model = Model(modelDir.absolutePath)

    override fun recognize(frames: Flow<AudioFrame>, mode: RecognitionMode, vocabulary: Vocabulary): Flow<RecognitionEvent> = flow {
        val rec = if (mode == RecognitionMode.COMMAND && vocabulary.phrases.isNotEmpty()) {
            Recognizer(model, 16000f, JSONArray(vocabulary.phrases.toList() + "[unk]").toString())
        } else {
            Recognizer(model, 16000f)
        }
        try {
            rec.setMaxAlternatives(3)
            var lastPartial = ""
            frames.collect { f ->
                if (rec.acceptWaveForm(f.samples, f.samples.size)) {
                    // Mid-utterance pause: keep accumulating; final result is produced at the end.
                } else {
                    val partial = JSONObject(rec.partialResult).optString("partial")
                    if (partial.isNotBlank() && partial != lastPartial) {
                        lastPartial = partial
                        emit(RecognitionEvent.Partial(partial))
                    }
                }
            }
            emit(RecognitionEvent.Final(parse(rec.finalResult)))
        } catch (e: CancellationException) {
            // Includes the collector stopping early (first(), take()): never emit after that.
            throw e
        } catch (e: Exception) {
            emit(RecognitionEvent.Error(e.message ?: "خطای تشخیص گفتار"))
        } finally {
            rec.close()
        }
    }.flowOn(Dispatchers.Default)

    private fun parse(json: String): List<RecognitionHypothesis> {
        val o = JSONObject(json)
        val alts = o.optJSONArray("alternatives")
        if (alts != null) {
            return (0 until alts.length()).map { i ->
                val a = alts.getJSONObject(i)
                RecognitionHypothesis(a.optString("text").replace("[unk]", "").trim(), a.optDouble("confidence", 0.0).toFloat())
            }.filter { it.text.isNotBlank() }
        }
        val text = o.optString("text").replace("[unk]", "").trim()
        return if (text.isBlank()) emptyList() else listOf(RecognitionHypothesis(text, 1f))
    }

    override fun close() = model.close()
}
