package ir.alita.core.domain.audio

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/** Microphone capture (implemented in phase 2 with AudioRecord inside a foreground service). */
interface AudioCapture {
    val status: StateFlow<CaptureStatus>
    /** Hot stream of frames while running. */
    fun frames(): Flow<AudioFrame>
    suspend fun start()
    suspend fun stop()
}

/** Noise suppression / AEC / AGC chain. Must be independent from the speech recognizer. */
interface AudioPreprocessor {
    val name: String
    fun process(frame: AudioFrame): AudioFrame
    fun reset()
}

data class VadDecision(val isSpeech: Boolean, val probability: Float)

interface VoiceActivityDetector {
    fun process(frame: AudioFrame): VadDecision
    fun reset()
    /** 0..1: higher = also accept quiet speech (lower decision thresholds). */
    fun setSensitivity(value: Float) {}
}

data class WakeScore(val score: Float, val detected: Boolean, val distance: Double = Double.NaN)

/**
 * Segment-based wake word detection: the cheap VAD/segmenter runs continuously and only a
 * finished speech segment is passed here, so the detector costs nothing during silence.
 */
interface WakeWordDetector {
    val phrase: String
    /** False until the owner has recorded the wake phrase (personal few-shot model). */
    val isReady: Boolean
    fun detect(segment: AudioClip): WakeScore
}

data class EnrollmentReport(
    val acceptedSamples: Int,
    val rejectedSamples: Int,
    val qualityScore: Float,
    val issues: List<String>,
)

sealed interface VerificationResult {
    val score: Float
    data class Accepted(override val score: Float) : VerificationResult
    data class Rejected(override val score: Float) : VerificationResult
    data class NoProfile(override val score: Float = 0f) : VerificationResult
}

interface SpeakerVerifier {
    val hasProfile: Boolean
    suspend fun enroll(samples: List<AudioClip>): EnrollmentReport
    suspend fun verify(audio: AudioClip): VerificationResult
    /** Raw similarity against the owner profile (used by the FAR/FRR evaluation tool). */
    suspend fun score(audio: AudioClip): Float?
    suspend fun deleteProfile()
}
