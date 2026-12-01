package ir.alita.core.audio

import ir.alita.core.domain.audio.AudioClip
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BiometricTest {
    private val phrase = listOf(320.0, 520.0, 410.0, 610.0, 380.0) // «سلام آلیتا» stand-in
    private val other = listOf(700.0, 250.0, 800.0, 260.0, 900.0)

    private fun take(p: List<Double>, seed: Int) = AudioClip(
        PcmMath.concat(listOf(Synth.noise(200, amp = 50.0, seed = seed), Synth.word(p, 110, jitter = 0.06, seed = seed), Synth.noise(200, amp = 50.0, seed = seed + 100))),
    )

    @Test fun personalWakeWordAcceptsSamePhraseRejectsOther() {
        val matcher = WakeWordMatcher()
        val cal = matcher.enroll((1..8).map { take(phrase, it) })
        val model = cal.model
        val thr = matcher.threshold(model, 0.5f)
        val genuine = (20..29).map { matcher.detectDistance(model, take(phrase, it)) }
        val impostor = (40..49).map { matcher.detectDistance(model, take(other, it)) }
        assertTrue("genuine=$genuine thr=$thr", genuine.count { it <= thr } >= 9)
        assertTrue("impostor=$impostor thr=$thr", impostor.none { it <= thr })
    }

    @Test fun wakeWordMatchesPrefixOfLongerUtterance() {
        val matcher = WakeWordMatcher()
        val model = matcher.enroll((1..6).map { take(phrase, it) }).model
        val followed = AudioClip(PcmMath.concat(listOf(take(phrase, 77).samples, Synth.word(other, 110, seed = 5))))
        val d = matcher.detectDistance(model, followed)
        assertTrue("d=$d thr=${matcher.threshold(model, 0.5f)}", d <= matcher.threshold(model, 0.5f))
    }

    @Test fun wakeModelSerializationRoundTrip() {
        val matcher = WakeWordMatcher()
        val model = matcher.enroll((1..4).map { take(phrase, it) }).model
        val back = matcher.deserialize(matcher.serialize(model))
        assertEquals(model.meanSelf, back.meanSelf, 0.0)
        assertEquals(model.templates.size, back.templates.size)
        assertArrayEquals(model.templates[0][3], back.templates[0][3], 0f)
    }

    @Test fun evaluationComputesFarFrrAndEer() {
        val genuine = listOf(0.8f, 0.75f, 0.7f, 0.65f, 0.4f)
        val impostor = listOf(0.1f, 0.2f, 0.3f, 0.5f, 0.72f)
        val r = BiometricEvaluation.evaluate(genuine, impostor, 0.6f)
        assertEquals(0.2, r.atThreshold.far, 1e-9) // 0.72
        assertEquals(0.2, r.atThreshold.frr, 1e-9) // 0.4
        assertEquals(0.2, r.eer, 1e-9)
    }

    @Test fun speakerMath() {
        val a = SpeakerMath.l2Normalize(floatArrayOf(3f, 4f))
        assertEquals(1f, SpeakerMath.cosine(a, floatArrayOf(6f, 8f)), 1e-6f)
        assertArrayEquals(a, SpeakerMath.fromBytes(SpeakerMath.toBytes(a)), 0f)
        assertEquals(0f, SpeakerMath.cosine(floatArrayOf(1f, 0f), floatArrayOf(0f, 1f)), 1e-6f)
    }
}
