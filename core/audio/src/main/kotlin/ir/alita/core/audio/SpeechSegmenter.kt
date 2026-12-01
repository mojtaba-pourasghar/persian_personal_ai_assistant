package ir.alita.core.audio

import ir.alita.core.domain.audio.AudioClip
import ir.alita.core.domain.audio.AudioFrame
import ir.alita.core.domain.audio.VadDecision

/**
 * Turns a VAD-labelled frame stream into utterance segments, including a pre-roll taken from a
 * ring buffer (so the first syllable is not clipped) and a silence tail.
 */
class SpeechSegmenter(
    private val preRollMs: Int = 300,
    private val endSilenceMs: Int = 600,
    private val minSpeechMs: Int = 250,
    private val maxSegmentMs: Int = 10_000,
    sampleRate: Int = 16_000,
) {
    sealed interface Event {
        data object SpeechStarted : Event
        data class SegmentEnded(val clip: AudioClip, val truncated: Boolean) : Event
    }

    private val samplesPerMs = sampleRate / 1000
    private val history = RingBuffer(samplesPerMs * preRollMs)
    private val current = ArrayList<ShortArray>()
    private var inSpeech = false
    private var speechMs = 0
    private var silenceMs = 0
    private var totalMs = 0

    fun process(frame: AudioFrame, vad: VadDecision): Event? {
        val ms = frame.samples.size / samplesPerMs
        if (!inSpeech) {
            if (vad.isSpeech) {
                inSpeech = true
                current.clear()
                current += history.readLast(history.capacity)
                current += frame.samples
                speechMs = ms; silenceMs = 0; totalMs = ms
                history.write(frame.samples)
                return Event.SpeechStarted
            }
            history.write(frame.samples)
            return null
        }
        current += frame.samples
        totalMs += ms
        if (vad.isSpeech) { speechMs += ms; silenceMs = 0 } else silenceMs += ms
        history.write(frame.samples)
        val truncated = totalMs >= maxSegmentMs
        if (silenceMs >= endSilenceMs || truncated) {
            inSpeech = false
            val clip = AudioClip(PcmMath.concat(current))
            current.clear()
            return if (speechMs >= minSpeechMs) Event.SegmentEnded(clip, truncated) else null
        }
        return null
    }

    val isInSpeech: Boolean get() = inSpeech

    fun reset() {
        inSpeech = false
        current.clear()
        history.clear()
    }
}
