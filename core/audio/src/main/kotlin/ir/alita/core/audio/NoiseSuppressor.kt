package ir.alita.core.audio

import ir.alita.core.domain.audio.AudioFrame
import ir.alita.core.domain.audio.AudioPreprocessor
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Software speech enhancement used when the device has no hardware NoiseSuppressor (or in
 * addition to it). STFT Wiener filter with decision-directed a-priori SNR (Ephraim–Malah) and
 * a noise PSD tracked during low-energy frames. 20 ms sqrt-Hann window, 10 ms hop, perfect
 * reconstruction overlap-add; latency = one 10 ms frame.
 *
 * Goal: improve recognition in stationary/semi-stationary noise (car, fan, street hum). It is
 * not claimed to remove music or competing speakers.
 */
class SpectralNoiseSuppressor(
    private val hop: Int = 160,
    private val gainFloor: Double = 0.12,
    private val alphaDd: Double = 0.98,
) : AudioPreprocessor {
    override val name = "Spectral Wiener (Alita)"

    private val win = hop * 2
    private val fftSize = 512
    private val fft = Fft(fftSize)
    private val bins = fftSize / 2 + 1
    private val window = DoubleArray(win) { sqrt(sin(PI * (it + 0.5) / win).let { s -> s * s }) }
    private val inBuf = DoubleArray(win)
    private val outBuf = DoubleArray(win)
    private val noisePsd = DoubleArray(bins)
    private val prevGainSq = DoubleArray(bins) { 1.0 }
    private val prevPost = DoubleArray(bins) { 1.0 }
    private var frames = 0
    private var minEnergy = Double.MAX_VALUE

    override fun process(frame: AudioFrame): AudioFrame {
        require(frame.samples.size == hop) { "expected $hop samples" }
        // Shift input and append new hop
        System.arraycopy(inBuf, hop, inBuf, 0, win - hop)
        for (i in 0 until hop) inBuf[win - hop + i] = frame.samples[i] / 32768.0

        val re = DoubleArray(fftSize)
        val im = DoubleArray(fftSize)
        for (i in 0 until win) re[i] = inBuf[i] * window[i]
        fft.transform(re, im)

        val power = DoubleArray(bins) { re[it] * re[it] + im[it] * im[it] }
        val energy = power.sum()
        frames++
        // Noise update: first ~200 ms unconditionally, then only in frames close to the minimum.
        minEnergy = if (energy < minEnergy) energy else minEnergy * 1.002
        val isNoiseLike = frames <= 20 || energy < minEnergy * 3.0
        if (isNoiseLike) {
            val a = if (frames <= 20) 0.5 else 0.92
            for (k in 0 until bins) noisePsd[k] = a * noisePsd[k] + (1 - a) * power[k]
        }

        for (k in 0 until bins) {
            val n = max(noisePsd[k], 1e-12)
            val post = power[k] / n
            val prior = alphaDd * prevGainSq[k] * prevPost[k] + (1 - alphaDd) * max(post - 1.0, 0.0)
            val gain = max(prior / (1.0 + prior), gainFloor)
            prevGainSq[k] = gain * gain
            prevPost[k] = post
            re[k] *= gain; im[k] *= gain
            if (k in 1 until fftSize / 2) {
                re[fftSize - k] *= gain; im[fftSize - k] *= gain
            }
        }
        fft.inverse(re, im)

        // Overlap-add (sqrt-Hann analysis * synthesis sums to 1 at 50% overlap)
        System.arraycopy(outBuf, hop, outBuf, 0, win - hop)
        for (i in win - hop until win) outBuf[i] = 0.0
        for (i in 0 until win) outBuf[i] += re[i] * window[i]

        val out = ShortArray(hop) { (outBuf[it] * 32768.0).coerceIn(-32768.0, 32767.0).toInt().toShort() }
        return AudioFrame(out, frame.timestampNanos)
    }

    override fun reset() {
        inBuf.fill(0.0); outBuf.fill(0.0); noisePsd.fill(0.0)
        prevGainSq.fill(1.0); prevPost.fill(1.0)
        frames = 0; minEnergy = Double.MAX_VALUE
    }
}

/** Slow digital AGC with a peak limiter; targets a comfortable recognition level. */
class DigitalAgc(private val targetDbfs: Double = -24.0, private val maxGainDb: Double = 18.0) : AudioPreprocessor {
    override val name = "Digital AGC (Alita)"
    private var gainDb = 0.0

    override fun process(frame: AudioFrame): AudioFrame {
        val db = PcmMath.dbfs(PcmMath.rms(frame.samples))
        if (db > -50) { // only adapt on meaningful signal
            val desired = (targetDbfs - db).coerceIn(-12.0, maxGainDb)
            gainDb += (desired - gainDb) * if (desired < gainDb) 0.2 else 0.02
        }
        val g = Math.pow(10.0, gainDb / 20.0)
        val out = ShortArray(frame.samples.size) {
            val v = frame.samples[it] * g
            // soft limiter
            val lim = if (kotlin.math.abs(v) > 24000) kotlin.math.sign(v) * (24000 + (kotlin.math.abs(v) - 24000) * 0.2) else v
            lim.coerceIn(-32768.0, 32767.0).toInt().toShort()
        }
        return AudioFrame(out, frame.timestampNanos)
    }

    override fun reset() { gainDb = 0.0 }
}

/** Runs several preprocessors in order. */
class PreprocessorChain(private val stages: List<AudioPreprocessor>) : AudioPreprocessor {
    override val name: String = stages.joinToString(" → ") { it.name }.ifEmpty { "بدون پردازش" }
    override fun process(frame: AudioFrame): AudioFrame = stages.fold(frame) { f, s -> s.process(f) }
    override fun reset() = stages.forEach { it.reset() }
}
