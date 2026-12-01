package ir.alita.core.domain.audio

/** Canonical audio format of the whole pipeline: 16 kHz, mono, 16-bit PCM. */
object AudioFormatSpec {
    const val SAMPLE_RATE = 16_000
    const val CHANNELS = 1
    /** 10 ms frames are the smallest unit processed by VAD / KWS. */
    const val FRAME_SAMPLES = 160
}

/** One frame of PCM audio with its capture timestamp. */
class AudioFrame(
    val samples: ShortArray,
    val timestampNanos: Long,
) {
    val durationMillis: Long get() = samples.size * 1000L / AudioFormatSpec.SAMPLE_RATE
}

/** A contiguous clip (e.g. a wake-word window or an enrollment sentence). */
class AudioClip(val samples: ShortArray, val sampleRate: Int = AudioFormatSpec.SAMPLE_RATE) {
    val durationMillis: Long get() = samples.size * 1000L / sampleRate
}

/** Live capture status, surfaced to the UI and to the assistant state machine. */
sealed interface CaptureStatus {
    data object Stopped : CaptureStatus
    data object Running : CaptureStatus
    /** Another app (phone call, recorder) took the microphone; we are silenced. */
    data object Silenced : CaptureStatus
    data class Failed(val reason: String) : CaptureStatus
}
