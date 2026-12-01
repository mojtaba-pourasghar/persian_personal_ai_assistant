package ir.alita.core.audio

import ir.alita.core.domain.audio.AudioClip
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

class DspTest {
    @Test fun ringBufferKeepsMostRecent() {
        val rb = RingBuffer(5)
        rb.write(shortArrayOf(1, 2, 3))
        rb.write(shortArrayOf(4, 5, 6, 7))
        assertArrayEquals(shortArrayOf(3, 4, 5, 6, 7), rb.readLast(10))
        assertArrayEquals(shortArrayOf(6, 7), rb.readLast(2))
        rb.write(ShortArray(12) { it.toShort() })
        assertArrayEquals(shortArrayOf(7, 8, 9, 10, 11), rb.readLast(5))
        assertEquals(19L, rb.totalWritten)
    }

    @Test fun fftMatchesNaiveDft() {
        val n = 64
        val x = DoubleArray(n) { sin(2 * PI * 5 * it / n) + 0.3 * cos(2 * PI * 11 * it / n) + 0.1 * it }
        val re = x.copyOf(); val im = DoubleArray(n)
        Fft(n).transform(re, im)
        for (k in 0 until n) {
            var r = 0.0; var i = 0.0
            for (t in 0 until n) { r += x[t] * cos(2 * PI * k * t / n); i -= x[t] * sin(2 * PI * k * t / n) }
            assertEquals(r, re[k], 1e-9); assertEquals(i, im[k], 1e-9)
        }
        Fft(n).inverse(re, im)
        for (t in 0 until n) assertEquals(x[t], re[t], 1e-9)
    }

    @Test fun fbankShapeAndToneEnergyLocation() {
        val ex = FbankExtractor()
        val f = ex.compute(Synth.tone(1000.0, 1000))
        assertEquals(98, f.size) // 1 + (16000-400)/160
        assertEquals(80, f[0].size)
        // The strongest mel bin for a 1 kHz tone must be in the lower-middle bands.
        val peak = f[50].indices.maxBy { f[50][it] }
        assertTrue("peak bin $peak", peak in 20..40)
    }

    @Test fun vadDetectsSpeechOverNoise() {
        val vad = EnergyVad()
        val pcm = PcmMath.concat(listOf(Synth.noise(1000), Synth.mix(Synth.word(listOf(300.0, 500.0, 700.0, 400.0), 120), Synth.noise(480, seed = 2)), Synth.noise(1000, seed = 3)))
        val decisions = Synth.frames(pcm).map { vad.process(it).isSpeech }
        assertFalse("silence start", decisions.subList(20, 95).any { it })
        assertTrue("speech middle", decisions.subList(105, 140).all { it })
        assertFalse("silence end after hangover", decisions.subList(200, 240).any { it })
    }

    @Test fun segmenterEmitsOneSegmentWithPreRoll() {
        val vad = EnergyVad()
        val seg = SpeechSegmenter(preRollMs = 300, endSilenceMs = 400)
        val speech = Synth.word(listOf(300.0, 500.0, 700.0, 400.0, 350.0), 120)
        val pcm = PcmMath.concat(listOf(Synth.noise(800), Synth.mix(speech, Synth.noise(600, seed = 4)), Synth.noise(1500, seed = 5)))
        val events = Synth.frames(pcm).mapNotNull { seg.process(it, vad.process(it)) }
        val ended = events.filterIsInstance<SpeechSegmenter.Event.SegmentEnded>()
        assertEquals(1, ended.size)
        assertTrue("segment ${ended[0].clip.durationMillis} ms", ended[0].clip.durationMillis in 900..1800)
    }

    @Test fun noiseSuppressorImprovesSnr() {
        val clean = PcmMath.concat(listOf(ShortArray(8000), Synth.word(listOf(300.0, 450.0, 600.0, 380.0, 520.0, 410.0), 150, amp = 5000.0), ShortArray(8000)))
        val noise = Synth.noise(clean.size * 1000 / 16000, amp = 1500.0, seed = 9)
        val noisy = Synth.mix(clean, noise)
        val ns = SpectralNoiseSuppressor()
        val out = PcmMath.concat(Synth.frames(noisy).map { ns.process(it).samples })
        // Compensate the one-hop latency when comparing with the clean reference.
        fun snr(sig: ShortArray, delay: Int): Double {
            var s = 0.0; var e = 0.0
            for (i in 4000 until clean.size - 4000) {
                val c = clean[i].toDouble(); val y = sig[i + delay].toDouble()
                s += c * c; e += (y - c) * (y - c)
            }
            return 10 * kotlin.math.log10(s / e)
        }
        val before = snr(noisy, 0)
        val after = snr(out, 160)
        assertTrue("SNR before=$before after=$after", after > before + 3)
    }

    @Test fun wavRoundTrip() {
        val pcm = Synth.tone(440.0, 100)
        val d = Wav.decode(Wav.encode(pcm))
        assertEquals(16000, d.sampleRate)
        assertArrayEquals(pcm, d.pcm)
    }

    @Test fun qualityFlagsQuietAndNoisy() {
        val good = PcmMath.concat(listOf(Synth.noise(300, amp = 30.0), Synth.word(listOf(300.0, 500.0, 400.0, 600.0, 350.0, 450.0, 520.0, 380.0, 410.0, 330.0), 150), Synth.noise(300, amp = 30.0)))
        assertTrue(AudioQuality.assess(good).issues.toString(), AudioQuality.assess(good).ok)
        val quiet = ShortArray(good.size) { (good[it] / 200).toShort() }
        assertFalse(AudioQuality.assess(quiet).ok)
        assertTrue(abs(AudioQuality.assess(AudioClip(good).samples).snrDb) > 12)
    }
}
