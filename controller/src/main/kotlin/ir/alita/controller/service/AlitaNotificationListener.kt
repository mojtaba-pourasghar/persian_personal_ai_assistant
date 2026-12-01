package ir.alita.controller.service

import android.app.Notification
import android.app.PendingIntent
import android.app.RemoteInput
import android.content.Intent
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.flow.MutableStateFlow

/** A received message, kept in memory only (never written to disk). */
data class ReceivedMessage(
    val key: String,
    val packageName: String,
    val appLabel: String,
    val sender: String,
    val text: String,
    val time: Long,
    val isSecret: Boolean,
    val conversation: String?,
    val reply: ReplyHandle?,
    var read: Boolean = false,
)

data class ReplyHandle(val intent: PendingIntent, val remoteInput: RemoteInput)

/**
 * Captures messaging notifications so Alita can answer «پیام‌های جدیدم رو بخون» and reply via
 * the app's own RemoteInput action (the same official API used by Android Auto / wearables).
 * One-time codes, passwords and banking messages are flagged and never read aloud.
 */
class AlitaNotificationListener : NotificationListenerService() {
    override fun onListenerConnected() {
        connected.value = true
        runCatching { activeNotifications?.forEach { onNotificationPosted(it) } }
    }

    override fun onListenerDisconnected() {
        connected.value = false
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (sbn.packageName == packageName) return
        val n = sbn.notification ?: return
        if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        val extras = n.extras ?: return
        val appLabel = runCatching { packageManager.getApplicationLabel(packageManager.getApplicationInfo(sbn.packageName, 0)).toString() }.getOrDefault(sbn.packageName)
        val reply = replyHandle(n)
        val style = NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(n)
        val conversation = style?.conversationTitle?.toString() ?: extras.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)?.toString()
        val messages = style?.messages?.takeIf { it.isNotEmpty() }?.map { m ->
            (m.person?.name?.toString() ?: conversation ?: extras.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: "") to (m.text?.toString() ?: "") to m.timestamp
        } ?: listOf(
            (extras.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: "") to
                ((extras.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: extras.getCharSequence(Notification.EXTRA_TEXT))?.toString() ?: "") to
                sbn.postTime,
        )
        val isMessaging = style != null || n.category == Notification.CATEGORY_MESSAGE || reply != null
        if (!isMessaging) return
        messages.forEachIndexed { i, (pair, t) ->
            val (sender, text) = pair
            if (text.isBlank()) return@forEachIndexed
            NotificationStore.add(
                ReceivedMessage(
                    key = "${sbn.key}#$i#$t", packageName = sbn.packageName, appLabel = appLabel, sender = sender.trim(),
                    text = text.trim(), time = t, isSecret = SecretFilter.isSecret(text), conversation = conversation, reply = reply,
                ),
            )
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) = Unit

    private fun replyHandle(n: Notification): ReplyHandle? {
        val actions = n.actions ?: return null
        for (a in actions) {
            val inputs = a.remoteInputs ?: continue
            val ri = inputs.firstOrNull { it.allowFreeFormInput } ?: continue
            return ReplyHandle(a.actionIntent, ri)
        }
        return null
    }

    companion object {
        val connected = MutableStateFlow(false)

        /** Sends [text] through the app's notification reply action. */
        fun reply(context: android.content.Context, handle: ReplyHandle, text: String): Boolean = runCatching {
            val intent = Intent().addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
            val bundle = Bundle().apply { putCharSequence(handle.remoteInput.resultKey, text) }
            RemoteInput.addResultsToIntent(arrayOf(handle.remoteInput), intent, bundle)
            handle.intent.send(context, 0, intent)
            true
        }.getOrDefault(false)
    }
}

object NotificationStore {
    private const val MAX = 300
    private const val TTL = 24L * 3600 * 1000
    private val items = LinkedHashMap<String, ReceivedMessage>()

    @Synchronized fun add(m: ReceivedMessage) {
        items[m.key] = m
        val now = System.currentTimeMillis()
        items.values.removeAll { now - it.time > TTL }
        while (items.size > MAX) items.remove(items.keys.first())
    }

    @Synchronized fun all(): List<ReceivedMessage> = items.values.sortedByDescending { it.time }

    @Synchronized fun clear() = items.clear()
}

/** Detects messages that must never be spoken: OTPs, passwords, bank/card data. */
object SecretFilter {
    private val keywords = Regex(
        "(کد|رمز|پسورد|گذرواژه|code|otp|password|pin|cvv2?|کارت|حساب|بانک|واریز|برداشت|موجودی|تراکنش|پرداخت|شبا|verification|تایید|تأیید)",
        RegexOption.IGNORE_CASE,
    )
    private val digits = Regex("(?<![0-9۰-۹])[0-9۰-۹]{4,8}(?![0-9۰-۹])")
    private val card = Regex("[0-9۰-۹]{4}[-\\s]?[0-9۰-۹]{4}[-\\s]?[0-9۰-۹]{4}[-\\s]?[0-9۰-۹]{4}")

    fun isSecret(text: String): Boolean = card.containsMatchIn(text) || (keywords.containsMatchIn(text) && digits.containsMatchIn(text))
}
