package ir.alita.core.audio

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * Kaldi-compatible log-mel filterbank ("fbank") extractor. This is the input format expected
 * by common speaker-embedding models (WeSpeaker, 3D-Speaker, SpeechBrain exports) and is also
 * the basis for the MFCC features used by the personal wake-word matcher.
 *
 * Defaults mirror `kaldi.fbank`: 25 ms frames, 10 ms shift, DC removal, pre-emphasis 0.97,
 * Povey window, 512-point FFT, 80 triangular mel bins, natural log with energy floor.
 */
class FbankExtractor(
    val sampleRate: Int = 16_000,
    val numMelBins: Int = 80,
    val frameLengthMs: Int = 25,
    val frameShiftMs: Int = 10,
    val lowFreq: Double = 20.0,
    highFreq: Double = 0.0,
    private val preemph: Double = 0.97,
) {
    val frameLength = sampleRate * frameLengthMs / 1000
    val frameShift = sampleRate * frameShiftMs / 1000
    private val fftSize = Integer.highestOneBit(frameLength - 1) shl 1
    private val fft = Fft(fftSize)
    private val window = DoubleArray(frameLength) { i ->
        (0.5 - 0.5 * cos(2 * PI * i / (frameLength - 1))).pow(0.85) // Povey window
    }
    private val nyquist = sampleRate / 2.0
    private val high = if (highFreq <= 0) nyquist + highFreq else highFreq
    private val melBanks: Array<DoubleArray> = buildMelBanks()

    private fun mel(f: Double) = 1127.0 * ln(1.0 + f / 700.0)

    private fun buildMelBanks(): Array<DoubleArray> {
        val bins = fftSize / 2 + 1
        val melLow = mel(lowFreq)
        val melHigh = mel(high)
        val delta = (melHigh - melLow) / (numMelBins + 1)
        return Array(numMelBins) { m ->
            val left = melLow + m * delta
            val center = melLow + (m + 1) * delta
            val right = melLow + (m + 2) * delta
            DoubleArray(bins) { k ->
                val mk = mel(k * sampleRate.toDouble() / fftSize)
                when {
                    mk <= left || mk >= right -> 0.0
                    mk <= center -> (mk - left) / (center - left)
                    else -> (right - mk) / (right - center)
                }
            }
        }
    }

    fun numFrames(samples: Int): Int = if (samples < frameLength) 0 else 1 + (samples - frameLength) / frameShift

    /** Returns [frames][numMelBins] log-mel energies. Input is 16-bit PCM. */
    fun compute(pcm: ShortArray): Array<FloatArray> {
        val n = numFrames(pcm.size)
        val frame = DoubleArray(frameLength)
        val power = DoubleArray(fftSize / 2 + 1)
        return Array(n) { f ->
            val start = f * frameShift
            var mean = 0.0
            for (i in 0 until frameLength) {
                frame[i] = pcm[start + i].toDouble() // Kaldi scale (no /32768)
                mean += frame[i]
            }
            mean /= frameLength
            for (i in 0 until frameLength) frame[i] -= mean
            for (i in frameLength - 1 downTo 1) frame[i] -= preemph * frame[i - 1]
            frame[0] -= preemph * frame[0]
            for (i in 0 until frameLength) frame[i] *= window[i]
            fft.powerSpectrum(frame, power)
            FloatArray(numMelBins) { m ->
                var e = 0.0
                val bank = melBanks[m]
                for (k in bank.indices) if (bank[k] != 0.0) e += bank[k] * power[k]
                ln(max(e, EPS)).toFloat()
            }
        }
    }

    private companion object {
        const val EPS = 1.1920928955078125e-07 // float epsilon, as in Kaldi
    }
}

object FeatureOps {
    /** Cepstral (per-utterance) mean normalization, in place. */
    fun meanNormalize(features: Array<FloatArray>): Array<FloatArray> {
        if (features.isEmpty()) return features
        val dim = features[0].size
        val mean = DoubleArray(dim)
        for (f in features) for (d in 0 until dim) mean[d] += f[d].toDouble()
        for (d in 0 until dim) mean[d] /= features.size
        for (f in features) for (d in 0 until dim) f[d] = (f[d] - mean[d]).toFloat()
        return features
    }

    /** Mean and variance normalization, in place. */
    fun meanVarianceNormalize(features: Array<FloatArray>): Array<FloatArray> {
        if (features.size < 2) return meanNormalize(features)
        meanNormalize(features)
        val dim = features[0].size
        val variance = DoubleArray(dim)
        for (f in features) for (d in 0 until dim) variance[d] += (f[d] * f[d]).toDouble()
        for (d in 0 until dim) {
            val std = sqrt(variance[d] / features.size).coerceAtLeast(1e-5)
            for (f in features) f[d] = (f[d] / std).toFloat()
        }
        return features
    }

    /** DCT-II of log-mel frames → MFCC (with Kaldi-style cepstral liftering). */
    fun mfcc(logMel: Array<FloatArray>, numCeps: Int = 13, lifter: Double = 22.0): Array<FloatArray> {
        if (logMel.isEmpty()) return logMel
        val m = logMel[0].size
        val dct = Array(numCeps) { c ->
            DoubleArray(m) { j -> sqrt(2.0 / m) * cos(PI * c * (j + 0.5) / m) * (if (c == 0) sqrt(0.5) else 1.0) }
        }
        val lift = DoubleArray(numCeps) { c -> 1.0 + 0.5 * lifter * kotlin.math.sin(PI * c / lifter) }
        return Array(logMel.size) { t ->
            FloatArray(numCeps) { c ->
                var s = 0.0
                for (j in 0 until m) s += dct[c][j] * logMel[t][j]
                (s * lift[c]).toFloat()
            }
        }
    }

    /** Appends first-order deltas (regression over ±2 frames). */
    fun withDeltas(features: Array<FloatArray>, window: Int = 2): Array<FloatArray> {
        val n = features.size
        if (n == 0) return features
        val dim = features[0].size
        val denom = 2.0 * (1..window).sumOf { it * it }
        return Array(n) { t ->
            val out = FloatArray(dim * 2)
            System.arraycopy(features[t], 0, out, 0, dim)
            for (d in 0 until dim) {
                var acc = 0.0
                for (k in 1..window) {
                    val next = features[minOf(n - 1, t + k)][d]
                    val prev = features[maxOf(0, t - k)][d]
                    acc += k * (next - prev)
                }
                out[dim + d] = (acc / denom).toFloat()
            }
            out
        }
    }

    fun softmaxLike(x: Double): Double = 1.0 / (1.0 + exp(-x))
}
