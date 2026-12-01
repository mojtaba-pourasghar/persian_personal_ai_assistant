package ir.alita.core.audio

import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

/** Deterministic synthetic signals for DSP tests. */
object Synth {
    fun tone(freq: Double, ms: Int, amp: Double = 8000.0, rate: Int = 16_000) =
        ShortArray(rate * ms / 1000) { (amp * sin(2 * PI * freq * it / rate)).toInt().toShort() }

    fun noise(ms: Int, amp: Double = 300.0, seed: Int = 1, rate: Int = 16_000): ShortArray {
        val r = Random(seed)
        return ShortArray(rate * ms / 1000) { (r.nextDouble(-1.0, 1.0) * amp).toInt().toShort() }
    }

    /** A crude "word": a sequence of formant-like chirps with given base frequencies. */
    fun word(pattern: List<Double>, segMs: Int = 90, amp: Double = 7000.0, rate: Int = 16_000, jitter: Double = 0.0, seed: Int = 0): ShortArray {
        val r = Random(seed)
        fun j() = if (jitter > 0) r.nextDouble(-jitter, jitter) else 0.0
        val parts = pattern.map { f ->
            val f0 = f * (1 + j())
            val len = rate * (segMs * (1 + j())).toInt() / 1000
            ShortArray(len) { i ->
                val t = i.toDouble() / rate
                (amp * (0.6 * sin(2 * PI * f0 * t) + 0.3 * sin(2 * PI * 2.3 * f0 * t) + 0.1 * sin(2 * PI * 3.7 * f0 * t))).toInt().toShort()
            }
        }
        return PcmMath.concat(parts)
    }

    fun mix(a: ShortArray, b: ShortArray): ShortArray =
        ShortArray(maxOf(a.size, b.size)) { i ->
            ((if (i < a.size) a[i].toInt() else 0) + (if (i < b.size) b[i].toInt() else 0)).coerceIn(-32768, 32767).toShort()
        }

    fun frames(pcm: ShortArray, size: Int = 160) = (0 until pcm.size / size).map {
        ir.alita.core.domain.audio.AudioFrame(pcm.copyOfRange(it * size, (it + 1) * size), it * 10_000_000L)
    }
}
