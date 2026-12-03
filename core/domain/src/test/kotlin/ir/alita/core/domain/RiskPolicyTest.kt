package ir.alita.core.domain

import ir.alita.core.domain.action.ActionType
import ir.alita.core.domain.action.Confirmation
import ir.alita.core.domain.action.PlannedStep
import ir.alita.core.domain.action.RiskLevel
import ir.alita.core.domain.action.RiskPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RiskPolicyTest {
    private val policy = RiskPolicy()

    @Test fun workflowRiskIsMaxOfSteps() {
        val steps = listOf(PlannedStep(ActionType.OPEN_APP, "telegram"), PlannedStep(ActionType.SEND_MESSAGE, "علی"))
        assertEquals(RiskLevel.HIGH, policy.riskOf(steps))
    }

    @Test fun voiceAloneNeverAuthorizesSensitiveAction() {
        assertFalse(policy.isAllowed(RiskLevel.HIGH, setOf(Confirmation.VOICE, Confirmation.VOICE_AND_SPOKEN)))
        assertTrue(policy.isAllowed(RiskLevel.HIGH, setOf(Confirmation.DEVICE_AUTH)))
        // Unlocked phone alone, or spoken yes alone, is not enough; both together are.
        assertFalse(policy.isAllowed(RiskLevel.HIGH, setOf(Confirmation.VOICE, Confirmation.DEVICE_UNLOCKED)))
        assertTrue(policy.isAllowed(RiskLevel.HIGH, setOf(Confirmation.VOICE, Confirmation.VOICE_AND_SPOKEN, Confirmation.DEVICE_UNLOCKED)))
    }

    @Test fun forbiddenIsNeverAllowed() {
        assertFalse(policy.isAllowed(RiskLevel.FORBIDDEN, Confirmation.entries.toSet()))
        assertFalse(ActionType.userSelectable.any { it.isForbidden })
    }

    @Test fun lowRiskNeedsOnlyVoice() {
        assertTrue(policy.isAllowed(RiskLevel.LOW, setOf(Confirmation.VOICE)))
    }
}
