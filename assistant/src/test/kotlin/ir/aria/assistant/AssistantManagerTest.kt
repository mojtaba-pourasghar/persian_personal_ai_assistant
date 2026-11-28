package ir.aria.assistant

import ir.aria.core.domain.assistant.AssistantState
import ir.aria.core.domain.assistant.DisabledReason
import ir.aria.core.domain.settings.AssistantSettings
import org.junit.Assert.assertEquals
import org.junit.Test

class AssistantManagerTest {
    @Test fun staysDisabledWhileEnginesAreMissing() {
        val manager = AssistantManager(object : EngineProvider { override fun engines() = EngineSet() })
        manager.refresh(AssistantSettings(listeningEnabled = true), micGranted = true)
        assertEquals(AssistantState.Disabled(DisabledReason.ENGINES_NOT_INSTALLED), manager.state.value)
        assertEquals(7, manager.engines.missing().size)
    }
}
