package ir.alita.assistant

import ir.alita.core.domain.action.ActionType
import ir.alita.core.domain.action.PlannedStep
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LearningAndCodecTest {
    @Test fun codecRoundTrip() {
        val steps = listOf(
            PlannedStep(ActionType.SEND_MESSAGE, "1", "سلام;\tخوبی=؟", mapOf("app" to "org.telegram.messenger", "targetLabel" to "علی")),
            PlannedStep(ActionType.GO_HOME),
        )
        assertEquals(steps, StepCodec.decode(StepCodec.encode(steps)))
    }

    @Test fun minerSuggestsRepeatedRequestsAndChains() {
        val open = listOf(PlannedStep(ActionType.OPEN_APP, "org.telegram.messenger"))
        val vol = listOf(PlannedStep(ActionType.SET_VOLUME, "auto", "down"))
        val day = 24 * 3600_000L
        val runs = (0 until 3).flatMap { d ->
            listOf(
                BehaviorMiner.Run("تلگرام رو باز کن", open, d * day, true, false),
                BehaviorMiner.Run("صدا رو کم کن", vol, d * day + 30_000, true, false),
            )
        }
        val s = BehaviorMiner.mine(runs, emptySet(), now = 3 * day)
        assertTrue(s.any { it.steps == open && it.occurrences == 3 })
        assertTrue(s.any { it.steps == open + vol })
    }
}
