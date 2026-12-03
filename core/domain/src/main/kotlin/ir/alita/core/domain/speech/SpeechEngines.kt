package ir.alita.core.domain.speech

import ir.alita.core.domain.audio.AudioFrame
import kotlinx.coroutines.flow.Flow

enum class RecognitionMode {
    /** Quick, light pass that only needs to find the name «آلیتا» (runs on every speech segment). */
    WAKE,
    /** Constrained grammar: commands, app names, contacts, learned words. */
    COMMAND,
    /** Free dictation, e.g. message text. */
    DICTATION,
}

/** Vocabulary injected into constrained recognition (grows with the learning engine). */
data class Vocabulary(val phrases: Set<String>)

data class RecognitionHypothesis(val text: String, val confidence: Float)

sealed interface RecognitionEvent {
    data class Partial(val text: String) : RecognitionEvent
    data class Final(val alternatives: List<RecognitionHypothesis>) : RecognitionEvent
    data class Error(val reason: String) : RecognitionEvent
}

interface SpeechRecognizer {
    val engineName: String
    fun recognize(
        frames: Flow<AudioFrame>,
        mode: RecognitionMode,
        vocabulary: Vocabulary,
    ): Flow<RecognitionEvent>
}

data class SpeechOptions(
    val rate: Float = 1f,
    val volume: Float = 1f,
)

interface SpeechSynthesizer {
    val engineName: String
    suspend fun speak(text: String, options: SpeechOptions = SpeechOptions())
    fun stop()
}
