package ir.alita.app.service

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.IntentSender
import dagger.hilt.android.qualifiers.ApplicationContext
import ir.alita.app.R
import ir.alita.controller.skills.SystemConsent
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Obtains explicit consent while the assistant runs in the background: device authentication
 * (BiometricPrompt / screen lock) for HIGH-risk actions, and system dialogs (e.g. file deletion).
 * Shows [ConsentActivity] directly when allowed, otherwise a high-priority notification the
 * user taps. Times out safely (= denied).
 */
@Singleton
class ConsentCoordinator @Inject constructor(
    @ApplicationContext private val context: Context,
) : SystemConsent {
    sealed interface Request {
        val id: Int
        data class DeviceAuth(override val id: Int, val title: String, val description: String) : Request
        data class Sender(override val id: Int, val sender: IntentSender) : Request
    }

    private val ids = AtomicInteger(1)
    private val pending = ConcurrentHashMap<Int, Pair<Request, CompletableDeferred<Boolean>>>()

    fun request(id: Int): Request? = pending[id]?.first

    fun complete(id: Int, ok: Boolean) {
        pending.remove(id)?.second?.complete(ok)
        context.getSystemService(NotificationManager::class.java).cancel(Notifications.ID_CONSENT)
    }

    suspend fun deviceAuth(title: String, description: String): Boolean =
        run(Request.DeviceAuth(ids.getAndIncrement(), title, description), description)

    override suspend fun launch(sender: IntentSender): Boolean =
        run(Request.Sender(ids.getAndIncrement(), sender), "تأیید درخواست سیستم")

    private suspend fun run(req: Request, text: String): Boolean {
        val done = CompletableDeferred<Boolean>()
        pending[req.id] = req to done
        val intent = Intent(context, ConsentActivity::class.java)
            .putExtra(ConsentActivity.EXTRA_ID, req.id)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        runCatching { context.startActivity(intent) }
        // Background activity starts may be blocked: also offer a notification to tap.
        val pi = PendingIntent.getActivity(context, req.id, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = Notification.Builder(context, Notifications.CHANNEL_ALERTS)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("آلیتا: تأیید لازم است")
            .setContentText(text)
            .setContentIntent(pi)
            .setFullScreenIntent(pi, true)
            .setAutoCancel(true)
            .setCategory(Notification.CATEGORY_CALL)
            .build()
        runCatching { context.getSystemService(NotificationManager::class.java).notify(Notifications.ID_CONSENT, n) }
        val result = withTimeoutOrNull(60_000) { done.await() } ?: false
        pending.remove(req.id)
        context.getSystemService(NotificationManager::class.java).cancel(Notifications.ID_CONSENT)
        return result
    }
}
