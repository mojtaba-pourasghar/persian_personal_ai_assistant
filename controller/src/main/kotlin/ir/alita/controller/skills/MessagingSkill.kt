package ir.alita.controller.skills

import android.content.Context
import android.content.Intent
import android.net.Uri
import ir.alita.controller.UiAutomation
import ir.alita.controller.service.AlitaNotificationListener
import ir.alita.controller.service.NotificationStore
import ir.alita.controller.service.ReceivedMessage
import ir.alita.core.common.PersianNumbers
import ir.alita.core.domain.action.ActionType
import ir.alita.core.domain.action.PlannedStep
import ir.alita.core.domain.action.StepResult
import ir.alita.nlp.Fuzzy
import ir.alita.nlp.Text
import kotlinx.coroutines.delay

/**
 * Messaging (Telegram, WhatsApp, SMS and any app that posts messaging notifications).
 * Order of preference for sending:
 *   1. the app's own notification reply action (official RemoteInput API, no screen automation)
 *   2. app deep link + accessibility «Send» press, with on-screen verification
 *   3. pre-filled composer and an honest «press send» answer
 * OTPs, passwords and banking messages are never read aloud.
 */
class MessagingSkill(context: Context, private val apps: AppSkill) : BaseSkill(context) {
    override val id = "messaging"
    override val displayName = "پیام‌رسان‌ها"
    override val packageNames = setOf(TELEGRAM, TELEGRAM_WEB, WHATSAPP, WHATSAPP_BIZ)
    override val supportedActions = setOf(ActionType.READ_MESSAGES, ActionType.READ_NOTIFICATIONS, ActionType.SEND_MESSAGE, ActionType.OPEN_CHAT)

    override suspend fun execute(step: PlannedStep): StepResult = when (step.action) {
        ActionType.READ_MESSAGES, ActionType.READ_NOTIFICATIONS -> read(step)
        ActionType.SEND_MESSAGE -> send(step)
        ActionType.OPEN_CHAT -> openChat(step)
        else -> unsupported(step.action)
    }

    private fun matchesSender(m: ReceivedMessage, name: String?): Boolean {
        if (name == null) return true
        val a = Text.key(m.sender); val b = Text.key(name)
        if (a.isEmpty()) return false
        return a == b || a.contains(b) || b.contains(a) || Fuzzy.similarity(a, b) >= 0.8f ||
            Text.tokens(b).firstOrNull()?.let { first -> Text.tokens(a).firstOrNull() == first } == true
    }

    private fun read(step: PlannedStep): StepResult {
        if (!AlitaNotificationListener.connected.value) {
            return StepResult.Failed("برای خواندن پیام‌ها، دسترسی «خواندن اعلان‌ها» را به آلیتا بدهید.")
        }
        val app = step.params[PlannedStep.P_APP]
        val name = step.targetLabel?.takeIf { step.target != null }
        val unread = step.params["unread"] == "true"
        var msgs = NotificationStore.all().filter { (app == null || it.packageName == app) && matchesSender(it, name) }
        if (unread) msgs = msgs.filter { !it.read }
        val count = step.params[PlannedStep.P_COUNT]?.toIntOrNull()
        val selected = msgs.take(count ?: 5)
        if (selected.isEmpty()) {
            return StepResult.Success(
                when {
                    name != null -> "پیام تازه‌ای از $name ندارم."
                    unread -> "پیام جدیدی نداری."
                    else -> "پیامی پیدا نکردم."
                },
            )
        }
        selected.forEach { it.read = true }
        val header = if (count == 1) "" else "${PersianNumbers.toWords(msgs.size.toLong())} پیام${if (unread) " جدید" else ""} داری. "
        val body = selected.joinToString(" ") { m ->
            val who = if (name != null && count == 1) "آخرین پیام ${m.sender}" else m.sender
            if (m.isSecret) "$who یک پیام امنیتی فرستاده که آن را نمی‌خوانم."
            else "$who در ${m.appLabel} نوشته: ${m.text.take(300)}."
        }
        return StepResult.Success(header + body)
    }

    private suspend fun send(step: PlannedStep): StepResult {
        val text = step.value?.takeIf { it.isNotBlank() } ?: return StepResult.Failed("متن پیام مشخص نیست.")
        val name = step.targetLabel ?: return StepResult.Failed("گیرنده مشخص نیست.")
        val app = step.params[PlannedStep.P_APP]
        val appLabel = step.params[PlannedStep.P_APP_LABEL]

        // 1) Reply through the latest notification from this person.
        NotificationStore.all().firstOrNull { (app == null || it.packageName == app) && it.reply != null && matchesSender(it, name) }?.let { m ->
            if (AlitaNotificationListener.reply(context, m.reply!!, text)) return StepResult.Success("پیام به $name در ${m.appLabel} فرستاده شد.")
        }
        val phone = step.target?.let { ContactPhones.primary(context, it) }
        val target = app ?: when {
            installed(WHATSAPP) && phone != null -> WHATSAPP
            installed(TELEGRAM) -> TELEGRAM
            else -> null
        }
        return when (target) {
            WHATSAPP, WHATSAPP_BIZ -> whatsappSend(target, phone, text, name)
            TELEGRAM, TELEGRAM_WEB -> telegramSend(target, name, text)
            else -> smsCompose(phone, text, name, appLabel)
        }
    }

    private suspend fun whatsappSend(pkg: String, phone: String?, text: String, name: String): StepResult {
        phone ?: return StepResult.Failed("برای $name شماره‌ای ثبت نشده است.")
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/${ContactPhones.international(phone)}?text=${Uri.encode(text)}")).setPackage(pkg)
        if (!launch(intent)) return StepResult.Failed("واتس‌اپ باز نشد.")
        if (!UiAutomation.available) return StepResult.Uncertain("پیام در واتس‌اپ آماده است؛ دکمه ارسال را بزنید (برای ارسال خودکار، دسترسی‌پذیری را فعال کنید).")
        if (!UiAutomation.waitForPackage(pkg, 6000)) return StepResult.Uncertain("واتس‌اپ باز نشد.")
        val sendBtn = waitFor { UiAutomation.byViewId("$pkg:id/send").firstOrNull() ?: UiAutomation.byDescription("Send", "ارسال").firstOrNull() }
            ?: return StepResult.Uncertain("دکمه ارسال پیدا نشد؛ پیام آماده است.")
        UiAutomation.click(sendBtn)
        val sent = UiAutomation.waitUntil(3000) {
            UiAutomation.byViewId("$pkg:id/entry").firstOrNull()?.text.isNullOrEmpty()
        }
        return if (sent) StepResult.Success("پیام به $name در واتس‌اپ فرستاده شد.") else StepResult.Uncertain("مطمئن نیستم پیام ارسال شده باشد.")
    }

    private suspend fun telegramOpenChat(pkg: String, name: String): StepResult? {
        if (!UiAutomation.available) return StepResult.Failed("برای کار با چت‌های تلگرام، سرویس دسترسی‌پذیری آلیتا را فعال کنید.")
        val launchIntent = context.packageManager.getLaunchIntentForPackage(pkg) ?: return StepResult.Failed("تلگرام نصب نیست.")
        launch(launchIntent)
        if (!UiAutomation.waitForPackage(pkg, 6000)) return StepResult.Uncertain("تلگرام باز نشد.")
        val search = waitFor { UiAutomation.byDescription("Search", "جستجو").firstOrNull() } ?: return StepResult.Uncertain("دکمه جستجوی تلگرام پیدا نشد.")
        UiAutomation.click(search)
        val field = waitFor { UiAutomation.editTexts().firstOrNull() } ?: return StepResult.Uncertain("کادر جستجو پیدا نشد.")
        UiAutomation.setText(field, name)
        delay(1200)
        val result = waitFor {
            UiAutomation.byText(name).firstOrNull { !it.isEditable } ?: Text.tokens(Text.key(name)).firstOrNull()?.let { first -> UiAutomation.byText(first).firstOrNull { !it.isEditable } }
        } ?: return StepResult.Uncertain("$name در تلگرام پیدا نشد.")
        UiAutomation.click(result)
        val opened = UiAutomation.waitUntil(3000) { UiAutomation.byDescription("Send", "ارسال", "Record voice message", "ضبط پیام صوتی").isNotEmpty() || UiAutomation.editTexts().any { it.hintText?.toString()?.contains("Message") == true || it.hintText?.toString()?.contains("پیام") == true } }
        return if (opened) null else StepResult.Uncertain("چت $name باز نشد.")
    }

    private suspend fun telegramSend(pkg: String, name: String, text: String): StepResult {
        telegramOpenChat(pkg, name)?.let { return it }
        val input = waitFor { UiAutomation.editTexts().lastOrNull() } ?: return StepResult.Uncertain("کادر پیام پیدا نشد.")
        UiAutomation.setText(input, text)
        val send = waitFor { UiAutomation.byDescription("Send", "ارسال").firstOrNull() } ?: return StepResult.Uncertain("دکمه ارسال پیدا نشد؛ پیام آماده است.")
        UiAutomation.click(send)
        val ok = UiAutomation.waitUntil(3000) { UiAutomation.editTexts().lastOrNull()?.text.isNullOrEmpty() && UiAutomation.visibleText().contains(text.take(20)) }
        return if (ok) StepResult.Success("پیام به $name در تلگرام فرستاده شد.") else StepResult.Uncertain("مطمئن نیستم پیام ارسال شده باشد.")
    }

    private fun smsCompose(phone: String?, text: String, name: String, appLabel: String?): StepResult {
        phone ?: return StepResult.Failed("برای $name شماره‌ای ثبت نشده است.")
        val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + Uri.encode(phone))).putExtra("sms_body", text)
        return if (launch(intent)) StepResult.Uncertain("پیامک برای $name آماده است؛ دکمه ارسال را بزنید.")
        else StepResult.Failed("برنامه ${appLabel ?: "پیامک"} پیدا نشد.")
    }

    private suspend fun openChat(step: PlannedStep): StepResult {
        val name = step.targetLabel ?: return StepResult.Failed("مخاطب مشخص نیست.")
        return when (val pkg = step.params[PlannedStep.P_APP] ?: if (installed(TELEGRAM)) TELEGRAM else WHATSAPP) {
            TELEGRAM, TELEGRAM_WEB -> telegramOpenChat(pkg, name) ?: StepResult.Success("چت $name باز شد.")
            WHATSAPP, WHATSAPP_BIZ -> {
                val phone = step.target?.let { ContactPhones.primary(context, it) } ?: return StepResult.Failed("برای $name شماره‌ای ثبت نشده است.")
                launchAndVerify(Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/${ContactPhones.international(phone)}")).setPackage(pkg), pkg, "چت $name باز شد.", "درخواست باز شدن چت $name ارسال شد.")
            }
            else -> StepResult.Failed("باز کردن چت در این برنامه پشتیبانی نمی‌شود.")
        }
    }

    private fun installed(pkg: String) = context.packageManager.getLaunchIntentForPackage(pkg) != null

    private suspend fun <T> waitFor(timeoutMs: Long = 4000, find: () -> T?): T? {
        var r: T? = null
        UiAutomation.waitUntil(timeoutMs) { r = find(); r != null }
        return r
    }

    companion object {
        const val TELEGRAM = "org.telegram.messenger"
        const val TELEGRAM_WEB = "org.telegram.messenger.web"
        const val WHATSAPP = "com.whatsapp"
        const val WHATSAPP_BIZ = "com.whatsapp.w4b"
    }
}
