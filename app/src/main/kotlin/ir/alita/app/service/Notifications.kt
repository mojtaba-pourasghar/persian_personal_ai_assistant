package ir.alita.app.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context

object Notifications {
    const val CHANNEL_LISTENING = "listening"
    const val CHANNEL_ALERTS = "alerts"
    const val ID_LISTENING = 1
    const val ID_CONSENT = 2
    const val ID_BOOT = 3

    fun createChannels(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_LISTENING, "گوش‌به‌زنگی آلیتا", NotificationManager.IMPORTANCE_LOW).apply {
                description = "اعلان دائمی هنگام فعال بودن میکروفون"
                setShowBadge(false)
            },
        )
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ALERTS, "تأییدها و هشدارها", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "درخواست تأیید عملیات حساس"
            },
        )
    }
}
