package ir.alita.controller.skills

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.media.AudioManager
import android.net.Uri
import android.os.BatteryManager
import android.os.SystemClock
import android.provider.CalendarContract
import android.provider.ContactsContract
import android.view.KeyEvent
import androidx.core.content.ContextCompat
import ir.alita.core.common.JalaliDate
import ir.alita.core.common.PersianNumbers
import ir.alita.core.domain.action.ActionType
import ir.alita.core.domain.action.PlannedStep
import ir.alita.core.domain.action.StepResult
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToInt

/** Volume, media keys and Do-Not-Disturb, each verified by reading the state back. */
class SettingsSkill(context: Context) : BaseSkill(context) {
    override val id = "settings"
    override val displayName = "تنظیمات صدا"
    override val supportedActions = setOf(ActionType.SET_VOLUME, ActionType.MEDIA_PLAY_PAUSE, ActionType.TOGGLE_DND)
    private val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    override suspend fun execute(step: PlannedStep): StepResult = when (step.action) {
        ActionType.SET_VOLUME -> volume(step)
        ActionType.MEDIA_PLAY_PAUSE -> media(step.value ?: "play")
        ActionType.TOGGLE_DND -> dnd(step.value != "off")
        else -> unsupported(step.action)
    }

    private fun volume(step: PlannedStep): StepResult {
        val stream = when (step.target) {
            "ring" -> AudioManager.STREAM_RING
            "alarm" -> AudioManager.STREAM_ALARM
            "music" -> AudioManager.STREAM_MUSIC
            else -> if (audio.isMusicActive) AudioManager.STREAM_MUSIC else AudioManager.STREAM_RING
        }
        val name = when (stream) { AudioManager.STREAM_MUSIC -> "صدای رسانه"; AudioManager.STREAM_ALARM -> "صدای هشدار"; else -> "صدای زنگ" }
        val max = audio.getStreamMaxVolume(stream)
        val before = audio.getStreamVolume(stream)
        try {
            when (val v = step.value ?: "down") {
                "mute", "vibrate" -> {
                    if (stream == AudioManager.STREAM_RING) {
                        val mode = if (v == "vibrate" || !nm.isNotificationPolicyAccessGranted) AudioManager.RINGER_MODE_VIBRATE else AudioManager.RINGER_MODE_SILENT
                        audio.ringerMode = mode
                        return if (audio.ringerMode == mode) StepResult.Success(if (mode == AudioManager.RINGER_MODE_VIBRATE) "گوشی روی ویبره رفت." else "گوشی بی‌صدا شد.")
                        else StepResult.Failed("تغییر حالت زنگ مجاز نشد.")
                    }
                    audio.adjustStreamVolume(stream, AudioManager.ADJUST_MUTE, 0)
                }
                "unmute" -> audio.adjustStreamVolume(stream, AudioManager.ADJUST_UNMUTE, 0)
                "max" -> audio.setStreamVolume(stream, max, AudioManager.FLAG_SHOW_UI)
                "up" -> repeat(2) { audio.adjustStreamVolume(stream, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI) }
                "down" -> repeat(2) { audio.adjustStreamVolume(stream, AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI) }
                else -> {
                    val target = if (v.endsWith("%")) (v.dropLast(1).toIntOrNull() ?: 50) * max / 100 else (v.toIntOrNull() ?: 5).coerceIn(0, max)
                    audio.setStreamVolume(stream, target.coerceIn(0, max), AudioManager.FLAG_SHOW_UI)
                }
            }
        } catch (e: SecurityException) {
            return StepResult.Failed("برای این تغییر، اجازه دسترسی «مزاحم نشوید» لازم است.")
        }
        val after = audio.getStreamVolume(stream)
        val percent = if (max > 0) (after * 100f / max).roundToInt() else 0
        return when {
            after != before || step.value in setOf("max", "unmute") && after == max ->
                StepResult.Success("$name روی ${PersianNumbers.toWords(percent.toLong())} درصد است.")
            step.value == "down" && before == 0 -> StepResult.Success("$name از قبل کمترین مقدار بود.")
            step.value == "up" && before == max -> StepResult.Success("$name از قبل حداکثر بود.")
            else -> StepResult.Success("$name روی ${PersianNumbers.toWords(percent.toLong())} درصد است.")
        }
    }

    private suspend fun media(cmd: String): StepResult {
        val key = when (cmd) {
            "next" -> KeyEvent.KEYCODE_MEDIA_NEXT
            "previous" -> KeyEvent.KEYCODE_MEDIA_PREVIOUS
            "pause" -> KeyEvent.KEYCODE_MEDIA_PAUSE
            else -> KeyEvent.KEYCODE_MEDIA_PLAY
        }
        val wasActive = audio.isMusicActive
        val t = SystemClock.uptimeMillis()
        audio.dispatchMediaKeyEvent(KeyEvent(t, t, KeyEvent.ACTION_DOWN, key, 0))
        audio.dispatchMediaKeyEvent(KeyEvent(t, t, KeyEvent.ACTION_UP, key, 0))
        delay(700)
        val active = audio.isMusicActive
        return when (cmd) {
            "pause" -> if (!active) StepResult.Success("پخش متوقف شد.") else StepResult.Uncertain("پخش هنوز ادامه دارد.")
            "play" -> if (active) StepResult.Success("پخش شروع شد.") else StepResult.Uncertain(if (wasActive) "" else "برنامه پخشی فعال نیست.")
            else -> StepResult.Success(if (cmd == "next") "رفتم سراغ بعدی." else "برگشتم به قبلی.")
        }
    }

    private fun dnd(on: Boolean): StepResult {
        if (!nm.isNotificationPolicyAccessGranted) {
            launch(Intent(android.provider.Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
            return StepResult.Failed("برای حالت مزاحم نشوید، اجازه دسترسی را در صفحه‌ای که باز شد به آلیتا بدهید.")
        }
        nm.setInterruptionFilter(if (on) NotificationManager.INTERRUPTION_FILTER_PRIORITY else NotificationManager.INTERRUPTION_FILTER_ALL)
        val ok = (nm.currentInterruptionFilter != NotificationManager.INTERRUPTION_FILTER_ALL) == on
        return if (ok) StepResult.Success(if (on) "حالت مزاحم نشوید روشن شد." else "حالت مزاحم نشوید خاموش شد.") else StepResult.Uncertain("وضعیت تغییر نکرد.")
    }
}

/** Time, date and battery — answered locally. */
class SystemInfoSkill(context: Context) : BaseSkill(context) {
    override val id = "info"
    override val displayName = "اطلاعات"
    override val supportedActions = setOf(ActionType.TELL_TIME, ActionType.TELL_DATE, ActionType.TELL_BATTERY, ActionType.SPEAK_TEXT, ActionType.WAIT)

    override suspend fun execute(step: PlannedStep): StepResult = when (step.action) {
        ActionType.TELL_TIME -> {
            val t = java.time.LocalTime.now()
            val m = if (t.minute == 0) "" else " و ${PersianNumbers.toWords(t.minute.toLong())} دقیقه"
            StepResult.Success("ساعت ${PersianNumbers.toWords(t.hour.toLong())}$m است.")
        }
        ActionType.TELL_DATE -> {
            val j = JalaliDate.today()
            StepResult.Success("امروز ${JalaliDate.weekdayName(j.dayOfWeek)}، ${ir.alita.tts.TtsTextNormalizer.ordinal(j.day)} ${j.monthName} ${PersianNumbers.toWords(j.year.toLong())} است.")
        }
        ActionType.TELL_BATTERY -> {
            val i = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            val level = i?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
            val scale = i?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
            val charging = i?.getIntExtra(BatteryManager.EXTRA_STATUS, -1).let { it == BatteryManager.BATTERY_STATUS_CHARGING || it == BatteryManager.BATTERY_STATUS_FULL }
            if (level < 0) StepResult.Failed("میزان شارژ خوانده نشد.")
            else StepResult.Success("شارژ گوشی ${PersianNumbers.toWords((level * 100L / scale))} درصد است" + if (charging) " و در حال شارژ است." else ".")
        }
        ActionType.SPEAK_TEXT -> StepResult.Success(step.value)
        ActionType.WAIT -> { delay((step.target?.toLongOrNull() ?: step.value?.toLongOrNull() ?: 1L).coerceIn(1, 60) * 1000); StepResult.Success(null) }
        else -> unsupported(step.action)
    }
}

/** Reads today's/tomorrow's calendar events (READ_CALENDAR). */
class CalendarSkill(context: Context) : BaseSkill(context) {
    override val id = "calendar"
    override val displayName = "تقویم"
    override val supportedActions = setOf(ActionType.READ_REMINDERS)

    override suspend fun execute(step: PlannedStep): StepResult {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) != PackageManager.PERMISSION_GRANTED) {
            return StepResult.Failed("برای خواندن یادآوری‌ها، اجازه دسترسی به تقویم را در صفحه مجوزهای آلیتا بدهید.")
        }
        val offset = step.value?.toLongOrNull() ?: 0
        val zone = ZoneId.systemDefault()
        val day = LocalDate.now(zone).plusDays(offset)
        val start = day.atStartOfDay(zone).toInstant().toEpochMilli()
        val end = day.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val uri = CalendarContract.Instances.CONTENT_URI.buildUpon().also {
            android.content.ContentUris.appendId(it, start); android.content.ContentUris.appendId(it, end)
        }.build()
        val events = mutableListOf<Pair<Long, String>>()
        context.contentResolver.query(uri, arrayOf(CalendarContract.Instances.BEGIN, CalendarContract.Instances.TITLE, CalendarContract.Instances.ALL_DAY), null, null, CalendarContract.Instances.BEGIN)?.use { c ->
            while (c.moveToNext()) {
                val title = c.getString(1)?.takeIf { it.isNotBlank() } ?: "بدون عنوان"
                events += (if (c.getInt(2) == 1) -1L else c.getLong(0)) to title
            }
        }
        val dayName = when (offset) { 0L -> "امروز"; 1L -> "فردا"; else -> JalaliDate.from(day).formatLong() }
        if (events.isEmpty()) return StepResult.Success("$dayName برنامه یا یادآوری‌ای نداری.")
        val parts = events.take(6).map { (begin, title) ->
            if (begin < 0) title else {
                val t = Instant.ofEpochMilli(begin).atZone(zone)
                "ساعت ${PersianNumbers.toWords(t.hour.toLong())}" + (if (t.minute > 0) " و ${PersianNumbers.toWords(t.minute.toLong())} دقیقه" else "") + " $title"
            }
        }
        return StepResult.Success("$dayName ${PersianNumbers.toWords(events.size.toLong())} برنامه داری: ${parts.joinToString("، ")}.")
    }
}

/** Opens the dialer with the contact's number (no CALL_PHONE: the user presses call). */
class DialerSkill(context: Context) : BaseSkill(context) {
    override val id = "contacts"
    override val displayName = "تماس"
    override val supportedActions = setOf(ActionType.DIAL_CONTACT)

    override suspend fun execute(step: PlannedStep): StepResult {
        val phone = ContactPhones.primary(context, step.target ?: return StepResult.Failed("مخاطب مشخص نیست."))
            ?: return StepResult.Failed("برای ${step.targetLabel} شماره‌ای ثبت نشده است.")
        return if (launch(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(phone))))) {
            StepResult.Success("شماره ${step.targetLabel} آماده تماس است؛ دکمه تماس را بزن.")
        } else StepResult.Failed("برنامه تلفن پیدا نشد.")
    }
}

object ContactPhones {
    fun primary(context: Context, contactId: String): String? {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) return null
        context.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER, ContactsContract.CommonDataKinds.Phone.IS_PRIMARY),
            "${ContactsContract.CommonDataKinds.Phone.CONTACT_ID} = ?", arrayOf(contactId),
            "${ContactsContract.CommonDataKinds.Phone.IS_PRIMARY} DESC",
        )?.use { c -> if (c.moveToFirst()) return c.getString(0) }
        return null
    }

    /** International digits for wa.me links (Iran default when the number is local). */
    fun international(number: String): String {
        val d = PersianNumbers.toLatinDigits(number).filter { it.isDigit() || it == '+' }
        return when {
            d.startsWith("+") -> d.drop(1)
            d.startsWith("00") -> d.drop(2)
            d.startsWith("0") -> "98" + d.drop(1)
            else -> d
        }
    }
}
