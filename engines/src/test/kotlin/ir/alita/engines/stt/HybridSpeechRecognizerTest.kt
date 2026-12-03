package ir.alita.engines.stt

import ir.alita.core.domain.speech.RecognitionHypothesis
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

class HybridSpeechRecognizerTest {
    private fun h(t: String) = RecognitionHypothesis(t, 1f)

    @Test fun quietRoomPrefersVoskNoisyPrefersWhisper() {
        val v = listOf(h("تلگرام رو باز کن"), h("تلگرام رو بازم"))
        val w = listOf(h("تلگرام را باز کن"))
        assertEquals(listOf("تلگرام رو باز کن", "تلگرام را باز کن", "تلگرام رو بازم"), HybridSpeechRecognizer.merge(v, w, 30.0).map { it.text })
        assertEquals("تلگرام را باز کن", HybridSpeechRecognizer.merge(v, w, 8.0).first().text)
        assertEquals("تلگرام را باز کن", HybridSpeechRecognizer.merge(emptyList(), w, 30.0).single().text)
        assertEquals(1, HybridSpeechRecognizer.merge(listOf(h("سلام")), listOf(h("سلام.")), 30.0).size)
    }

    @Test fun snrSeparatesCleanFromNoisy() {
        val rnd = Random(3)
        fun clip(noise: Double) = ShortArray(16000) { i ->
            val speech = if (i in 3000..13000) 8000 * sin(2 * PI * 220 * i / 16000) else 0.0
            (speech + rnd.nextDouble(-noise, noise)).toInt().toShort()
        }
        assertTrue(HybridSpeechRecognizer.snrDb(clip(30.0)) > HybridSpeechRecognizer.NOISY_SNR_DB)
        assertTrue(HybridSpeechRecognizer.snrDb(clip(4000.0)) < HybridSpeechRecognizer.NOISY_SNR_DB)
    }
}
