package ir.alita.app.service

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import ir.alita.app.MainActivity
import ir.alita.app.R

/**
 * Android 15 forbids starting a microphone foreground service from BOOT_COMPLETED (and 11+
 * would deny mic access anyway). So after a reboot we only post a notification; one tap
 * resumes listening from the foreground.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (!prefs.getBoolean(KEY_WAS_LISTENING, false)) return
        Notifications.createChannels(context)
        val open = PendingIntent.getActivity(
            context, 0,
            Intent(context, MainActivity::class.java).setAction(MainActivity.ACTION_START_LISTENING),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val n = Notification.Builder(context, Notifications.CHANNEL_ALERTS)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("آلیتا")
            .setContentText("برای فعال کردن دوباره گوش‌به‌زنگی لمس کنید.")
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        context.getSystemService(NotificationManager::class.java).notify(Notifications.ID_BOOT, n)
    }

    companion object {
        const val PREFS = "alita_boot"
        const val KEY_WAS_LISTENING = "was_listening"

        fun remember(context: Context, listening: Boolean) =
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_WAS_LISTENING, listening).apply()
    }
}
