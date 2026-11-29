package ir.aria.core.platform

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

enum class AriaPermission(val title: String, val reason: String, val required: Boolean) {
    MICROPHONE("میکروفون", "برای گوش دادن به صدای شما", true),
    NOTIFICATIONS("اعلان‌ها", "برای اعلان دائمی گوش‌به‌زنگی و درخواست تأیید", true),
    ACCESSIBILITY("دسترسی‌پذیری", "برای اجرای دستورات داخل برنامه‌ها و بررسی نتیجه", false),
    NOTIFICATION_LISTENER("خواندن اعلان‌ها", "برای خواندن و پاسخ به پیام‌های جدید", false),
    CONTACTS("مخاطبین", "برای شناختن نام افراد در فرمان‌ها", false),
    CALENDAR("تقویم", "برای خواندن یادآوری‌ها و برنامه‌ها", false),
    MEDIA("عکس‌ها و فایل‌ها", "برای پیدا کردن فایل‌ها", false),
    BATTERY("بهینه‌سازی باتری", "برای اجرای پایدار در پس‌زمینه", false),
}

enum class GrantState { GRANTED, DENIED, NOT_NEEDED, NOT_AVAILABLE_YET }

class PermissionStatusProvider @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    fun runtimePermissions(p: AriaPermission): List<String> = when (p) {
        AriaPermission.MICROPHONE -> listOf(Manifest.permission.RECORD_AUDIO)
        AriaPermission.NOTIFICATIONS -> if (Build.VERSION.SDK_INT >= 33) listOf(Manifest.permission.POST_NOTIFICATIONS) else emptyList()
        AriaPermission.CONTACTS -> listOf(Manifest.permission.READ_CONTACTS)
        AriaPermission.CALENDAR -> listOf(Manifest.permission.READ_CALENDAR)
        AriaPermission.MEDIA -> if (Build.VERSION.SDK_INT >= 33) {
            listOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO, Manifest.permission.READ_MEDIA_AUDIO)
        } else listOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        else -> emptyList()
    }

    /** Backwards-compatible single permission accessor. */
    fun runtimePermission(p: AriaPermission): String? = runtimePermissions(p).firstOrNull()

    /** System settings screen for permissions that are not runtime dialogs. */
    fun settingsIntent(p: AriaPermission): Intent? = when (p) {
        AriaPermission.ACCESSIBILITY -> Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
        AriaPermission.NOTIFICATION_LISTENER -> Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
        AriaPermission.BATTERY -> Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${context.packageName}"))
        else -> null
    }?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun state(p: AriaPermission): GrantState = when (p) {
        AriaPermission.BATTERY -> {
            val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
            if (pm.isIgnoringBatteryOptimizations(context.packageName)) GrantState.GRANTED else GrantState.DENIED
        }
        AriaPermission.ACCESSIBILITY -> if (accessibilityEnabled()) GrantState.GRANTED else GrantState.DENIED
        AriaPermission.NOTIFICATION_LISTENER ->
            if (context.packageName in NotificationManagerCompat.getEnabledListenerPackages(context)) GrantState.GRANTED else GrantState.DENIED
        else -> {
            val perms = runtimePermissions(p)
            when {
                perms.isEmpty() -> GrantState.NOT_NEEDED
                perms.any { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED } -> GrantState.GRANTED
                else -> GrantState.DENIED
            }
        }
    }

    private fun accessibilityEnabled(): Boolean {
        val enabled = Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
        val mine = ComponentName(context.packageName, "ir.aria.controller.service.AriaAccessibilityService").flattenToString()
        return enabled.split(':').any { it.equals(mine, ignoreCase = true) }
    }

    fun all(): Map<AriaPermission, GrantState> = AriaPermission.entries.associateWith { state(it) }
}
