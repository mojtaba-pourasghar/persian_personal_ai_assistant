package ir.alita.assistant

import ir.alita.core.domain.settings.AssistantSettings
import ir.alita.core.domain.settings.ListeningMode

/** Decides whether the microphone may be listening right now (battery-aware modes). */
object ListeningPolicy {
    data class Device(val charging: Boolean, val screenOn: Boolean, val batteryPercent: Int, val minuteOfDay: Int)

    sealed interface Decision {
        data object Listen : Decision
        data class Pause(val reason: String) : Decision
    }

    fun decide(s: AssistantSettings, d: Device): Decision {
        if (!s.listeningEnabled) return Decision.Pause("گوش‌به‌زنگی خاموش است.")
        if (s.stopOnLowBattery && !d.charging && d.batteryPercent in 0 until s.lowBatteryPercent) {
            return Decision.Pause("به دلیل باتری کم متوقف شد.")
        }
        return when (s.listeningMode) {
            ListeningMode.ALWAYS -> Decision.Listen
            ListeningMode.CHARGING_ONLY -> if (d.charging) Decision.Listen else Decision.Pause("فقط هنگام شارژ گوش می‌دهم.")
            ListeningMode.SCREEN_ON -> if (d.screenOn) Decision.Listen else Decision.Pause("صفحه خاموش است.")
            ListeningMode.SCHEDULE -> {
                val start = s.scheduleStartMinute; val end = s.scheduleEndMinute
                val inside = if (start <= end) d.minuteOfDay in start until end else d.minuteOfDay >= start || d.minuteOfDay < end
                if (inside) Decision.Listen else Decision.Pause("خارج از برنامه زمانی گوش‌به‌زنگی.")
            }
        }
    }
}
