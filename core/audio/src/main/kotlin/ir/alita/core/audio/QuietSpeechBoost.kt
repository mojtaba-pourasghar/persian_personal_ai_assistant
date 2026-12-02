package ir.alita.core.audio

import ir.alita.core.domain.audio.AudioFrame
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.sign

/**
 * Digital microphone boost for quiet or distant speech, applied before the VAD so soft voices
 * are detected at all. It follows the loudness of the *speech* (not the silence), raises it
 * towards [targetDbfs] by at most `24 dB × sensitivity`, and never lets the gain pump on
 * silence. A soft limiter keeps loud speech from clipping.
 */
class QuietSpeechBoost(sensitivity: Float = 0.8f, private val targetDbfs: Double = -26.0) {
    private var maxGainDb = 0.0
    private var gainDb = 0.0
    private var floorDb = -70.0

    init { setSensitivity(sensitivity) }

    fun setSensitivity(value: Float) {
        maxGainDb = 24.0 * value.coerceIn(0f, 1f)
        gainDb = gainDb.coerceAtMost(maxGainDb)
    }

    fun process(frame: AudioFrame): AudioFrame {
        if (maxGainDb <= 0.0) return frame
        val db = PcmMath.dbfs(PcmMath.rms(frame.samples))
        // Background floor: fast down, slow up.
        floorDb = if (db < floorDb) 0.8 * floorDb + 0.2 * db else 0.998 * floorDb + 0.002 * db
        if (db > floorDb + 6 && db > -80) {
            val desired = (targetDbfs - db).coerceIn(0.0, maxGainDb)
            // Loud speech: drop gain quickly. Quiet speech: raise it gently.
            gainDb += (desired - gainDb) * if (desired < gainDb) 0.3 else 0.05
        }
        if (gainDb < 0.5) return frame
        val g = 10.0.pow(gainDb / 20.0)
        return AudioFrame(ShortArray(frame.samples.size) { limit(frame.samples[it] * g) }, frame.timestampNanos)
    }

    fun reset() { gainDb = 0.0; floorDb = -70.0 }

    companion object {
        internal fun limit(v: Double): Short {
            val a = abs(v)
            val out = if (a > 24_000) sign(v) * (24_000 + (a - 24_000) * 0.15) else v
            return out.coerceIn(-32768.0, 32767.0).toInt().toShort()
        }

        /**
         * Brings a finished utterance to a level the recognizer handles well: the 99.5th
         * percentile of |sample| is raised to −6 dBFS, by at most [maxGainDb]. Loud clips are
         * left unchanged.
         */
        fun normalizeUtterance(samples: ShortArray, maxGainDb: Double = 20.0): ShortArray {
            if (samples.isEmpty()) return samples
            val sorted = IntArray(samples.size) { abs(samples[it].toInt()) }.also { it.sort() }
            val peak = sorted[((sorted.size - 1) * 0.995).toInt()].coerceAtLeast(1)
            val gain = (16_384.0 / peak).coerceAtMost(10.0.pow(maxGainDb / 20.0))
            if (gain <= 1.1) return samples
            return ShortArray(samples.size) { limit(samples[it] * gain) }
        }
    }
}
