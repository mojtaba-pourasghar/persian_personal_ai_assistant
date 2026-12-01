package ir.alita.assistant

import ir.alita.core.domain.settings.AssistantSettings
import ir.alita.core.domain.settings.ListeningMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ListeningPolicyTest {
    private val on = AssistantSettings(listeningEnabled = true)
    private fun d(charging: Boolean = false, screen: Boolean = true, battery: Int = 80, minute: Int = 600) = ListeningPolicy.Device(charging, screen, battery, minute)

    @Test fun modes() {
        assertEquals(ListeningPolicy.Decision.Listen, ListeningPolicy.decide(on, d()))
        assertTrue(ListeningPolicy.decide(on.copy(listeningMode = ListeningMode.CHARGING_ONLY), d()) is ListeningPolicy.Decision.Pause)
        assertEquals(ListeningPolicy.Decision.Listen, ListeningPolicy.decide(on.copy(listeningMode = ListeningMode.CHARGING_ONLY), d(charging = true)))
        assertTrue(ListeningPolicy.decide(on.copy(listeningMode = ListeningMode.SCREEN_ON), d(screen = false)) is ListeningPolicy.Decision.Pause)
    }

    @Test fun lowBatteryStopsUnlessCharging() {
        assertTrue(ListeningPolicy.decide(on, d(battery = 10)) is ListeningPolicy.Decision.Pause)
        assertEquals(ListeningPolicy.Decision.Listen, ListeningPolicy.decide(on, d(battery = 10, charging = true)))
    }

    @Test fun overnightSchedule() {
        val s = on.copy(listeningMode = ListeningMode.SCHEDULE, scheduleStartMinute = 22 * 60, scheduleEndMinute = 7 * 60)
        assertEquals(ListeningPolicy.Decision.Listen, ListeningPolicy.decide(s, d(minute = 23 * 60)))
        assertEquals(ListeningPolicy.Decision.Listen, ListeningPolicy.decide(s, d(minute = 60)))
        assertTrue(ListeningPolicy.decide(s, d(minute = 12 * 60)) is ListeningPolicy.Decision.Pause)
    }
}
