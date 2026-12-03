package ir.alita.core.audio

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.sin

/**
 * Whisper's log-mel front end (identical to the reference implementation): 30 s window,
 * 25 ms Hann frames every 10 ms, 80 mel bins, log10, dynamic range 8, scaled to ~[-1, 1].
 * The mel filter bank is shipped with the model (`mel_filters.bin`, 80 × 201).
 */
class WhisperFeatures(private val melFilters: FloatArray) {
    init {
        require(melFilters.size == MELS * BINS) { "mel filters must be $MELS × $BINS" }
    }

    private val window = FloatArray(N_FFT) { (0.5 - 0.5 * cos(2 * PI * it / N_FFT)).toFloat() }
    private val cosT = FloatArray(BINS * N_FFT)
    private val sinT = FloatArray(BINS * N_FFT)

    init {
        for (k in 0 until BINS) for (n in 0 until N_FFT) {
            val a = 2 * PI * ((k.toLong() * n) % N_FFT) / N_FFT
            cosT[k * N_FFT + n] = cos(a).toFloat()
            sinT[k * N_FFT + n] = sin(a).toFloat()
        }
    }

    /** @return features laid out as [80][3000] (row-major), ready for a [1, 80, 3000] tensor. */
    fun compute(pcm16: ShortArray): FloatArray {
        val n = minOf(pcm16.size, SAMPLES)
        val audio = FloatArray(SAMPLES)
        for (i in 0 until n) audio[i] = pcm16[i] / 32768f
        // Frames whose window lies entirely in the zero padding have an all-zero spectrum, so
        // only the frames covering real audio need a DFT (a 3 s command: ~300 of 3000 frames).
        val busyFrames = minOf(FRAMES, (n + N_FFT / 2) / HOP + 1)
        val mel = FloatArray(MELS * FRAMES) { log10(EPS) }
        val frame = FloatArray(N_FFT)
        val power = FloatArray(BINS)
        for (t in 0 until busyFrames) {
            val start = t * HOP - N_FFT / 2
            for (i in 0 until N_FFT) frame[i] = reflect(audio, start + i) * window[i]
            for (k in 0 until BINS) {
                var re = 0f
                var im = 0f
                val base = k * N_FFT
                for (i in 0 until N_FFT) {
                    re += frame[i] * cosT[base + i]
                    im -= frame[i] * sinT[base + i]
                }
                power[k] = re * re + im * im
            }
            for (m in 0 until MELS) {
                var s = 0f
                val base = m * BINS
                for (k in 0 until BINS) s += melFilters[base + k] * power[k]
                mel[m * FRAMES + t] = log10(max(s, EPS))
            }
        }
        var peak = Float.NEGATIVE_INFINITY
        for (v in mel) if (v > peak) peak = v
        val floor = peak - 8f
        for (i in mel.indices) mel[i] = (max(mel[i], floor) + 4f) / 4f
        return mel
    }

    /** numpy `mode="reflect"` padding of the 30 s signal. */
    private fun reflect(a: FloatArray, i: Int): Float = when {
        i < 0 -> a[-i]
        i >= a.size -> a[2 * a.size - i - 2]
        else -> a[i]
    }

    companion object {
        const val SAMPLE_RATE = 16_000
        const val N_FFT = 400
        const val HOP = 160
        const val BINS = N_FFT / 2 + 1
        const val MELS = 80
        const val SAMPLES = 30 * SAMPLE_RATE
        const val FRAMES = SAMPLES / HOP
        private const val EPS = 1e-10f
    }
}
