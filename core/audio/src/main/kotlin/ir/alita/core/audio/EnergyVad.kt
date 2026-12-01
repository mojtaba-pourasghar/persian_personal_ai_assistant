package ir.alita.core.audio

import ir.alita.core.domain.audio.AudioFrame
import ir.alita.core.domain.audio.VadDecision
import ir.alita.core.domain.audio.VoiceActivityDetector
import kotlin.math.max
import kotlin.math.min

/**
 * Lightweight adaptive energy VAD (always available, no model). It tracks the background noise
 * floor and declares speech when the frame energy exceeds the floor by [thresholdDb], with a
 * hangover so word-internal pauses do not split utterances.
 *
 * Cost: one RMS per 10 ms frame — this is the stage that runs 95%+ of the time in standby.
 */
class EnergyVad(
    private val thresholdDb: Double = 9.0,
    private val hangoverFrames: Int = 25,
    private val minAbsoluteDbfs: Double = -55.0,
) : VoiceActivityDetector {
    private var noiseFloorDb = -60.0
    private var hangover = 0
    private var initialized = false

    /** Current noise estimate, exposed for diagnostics and adaptive thresholds. */
    val noiseFloorDbfs: Double get() = noiseFloorDb

    override fun process(frame: AudioFrame): VadDecision {
        val db = PcmMath.dbfs(PcmMath.rms(frame.samples))
        if (!initialized) {
            noiseFloorDb = db
            initialized = true
        }
        val snr = db - noiseFloorDb
        val raw = snr > thresholdDb && db > minAbsoluteDbfs
        // Noise floor: fast down, slow up (and only when not speech).
        noiseFloorDb = if (db < noiseFloorDb) {
            0.9 * noiseFloorDb + 0.1 * db
        } else if (!raw) {
            0.995 * noiseFloorDb + 0.005 * db
        } else {
            noiseFloorDb
        }
        if (raw) hangover = hangoverFrames else if (hangover > 0) hangover--
        val probability = FeatureOps.softmaxLike((snr - thresholdDb) / 3.0).toFloat()
        return VadDecision(isSpeech = raw || hangover > 0, probability = max(0f, min(1f, probability)))
    }

    override fun reset() {
        initialized = false
        hangover = 0
        noiseFloorDb = -60.0
    }
}
