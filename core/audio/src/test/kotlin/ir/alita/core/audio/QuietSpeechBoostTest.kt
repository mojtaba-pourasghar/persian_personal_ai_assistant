package ir.alita.core.audio

import ir.alita.core.domain.audio.AudioFrame
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin

class QuietSpeechBoostTest {
    private fun tone(amplitude: Double, n: Int = 160, offset: Int = 0) =
        ShortArray(n) { (amplitude * sin(2 * PI * 220 * (it + offset) / 16_000.0)).toInt().toShort() }

    @Test
    fun quietSpeechIsRaised() {
        val boost = QuietSpeechBoost(sensitivity = 1f)
        repeat(100) { boost.process(AudioFrame(ShortArray(160), 0)) } // silence first
        var out = ShortArray(0)
        repeat(200) { i -> out = boost.process(AudioFrame(tone(300.0, offset = i * 160), 0)).samples } // ≈ −44 dBFS
        val before = PcmMath.dbfs(PcmMath.rms(tone(300.0)))
        val after = PcmMath.dbfs(PcmMath.rms(out))
        assertTrue("expected ≥ 15 dB boost, got ${after - before}", after - before >= 15)
    }

    @Test
    fun zeroSensitivityLeavesAudioUntouched() {
        val boost = QuietSpeechBoost(sensitivity = 0f)
        val f = AudioFrame(tone(300.0), 0)
        assertTrue(boost.process(f) === f)
    }

    @Test
    fun loudSpeechIsNotAmplified() {
        val boost = QuietSpeechBoost(sensitivity = 1f)
        repeat(200) { i ->
            val input = tone(12_000.0, offset = i * 160)
            assertEquals(PcmMath.rms(input), PcmMath.rms(boost.process(AudioFrame(input, 0)).samples), 1.0)
        }
    }

    @Test
    fun utteranceNormalization() {
        val quiet = tone(800.0, n = 16_000)
        val out = QuietSpeechBoost.normalizeUtterance(quiet)
        assertTrue(PcmMath.rms(out) > PcmMath.rms(quiet) * 5)
        val loud = tone(20_000.0, n = 16_000)
        assertTrue(QuietSpeechBoost.normalizeUtterance(loud) === loud)
    }
}
