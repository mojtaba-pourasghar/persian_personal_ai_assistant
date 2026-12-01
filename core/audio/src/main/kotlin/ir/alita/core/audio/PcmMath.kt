package ir.alita.core.audio

import kotlin.math.log10
import kotlin.math.sqrt

object PcmMath {
    fun rms(samples: ShortArray, from: Int = 0, to: Int = samples.size): Double {
        if (to <= from) return 0.0
        var acc = 0.0
        for (i in from until to) {
            val s = samples[i].toDouble()
            acc += s * s
        }
        return sqrt(acc / (to - from))
    }

    /** RMS level in dB relative to full scale (0 dBFS = max 16-bit amplitude). */
    fun dbfs(rms: Double): Double = if (rms <= 1e-9) -120.0 else 20 * log10(rms / 32768.0)

    fun clippingRatio(samples: ShortArray): Double {
        if (samples.isEmpty()) return 0.0
        return samples.count { it >= 32700 || it <= -32700 }.toDouble() / samples.size
    }

    fun toFloat(samples: ShortArray): FloatArray = FloatArray(samples.size) { samples[it] / 32768f }

    fun fromFloat(samples: FloatArray): ShortArray =
        ShortArray(samples.size) { (samples[it].coerceIn(-1f, 1f) * 32767f).toInt().toShort() }

    fun concat(parts: List<ShortArray>): ShortArray {
        val out = ShortArray(parts.sumOf { it.size })
        var pos = 0
        for (p in parts) {
            System.arraycopy(p, 0, out, pos, p.size)
            pos += p.size
        }
        return out
    }
}
