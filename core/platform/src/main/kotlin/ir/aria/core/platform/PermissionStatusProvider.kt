package ir.aria.core.platform

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

enum class AriaPermission(val title: String, val reason: String, val required: Boolean) {
    MICROPHONE("میکروفون", "برای گوش دادن به صدای شما", true),
    NOTIFICATIONS("اعلان‌ها", "برای اعلان دائمی گوش‌به‌زنگی", true),
    CONTACTS("مخاطبین", "برای شناختن نام افراد در فرمان‌ها", false),
    BATTERY("بهینه‌سازی باتری", "برای اجرای پایدار در پس‌زمینه", false),
    ACCESSIBILITY("دسترسی‌پذیری", "برای اجرای دستورات در برنامه‌های دیگر", false),
    NOTIFICATION_LISTENER("خواندن اعلان‌ها", "برای خواندن پیام‌های جدید با صدای آریا", false),
}

enum class GrantState { GRANTED, DENIED, NOT_NEEDED, NOT_AVAILABLE_YET }

class PermissionStatusProvider @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    fun runtimePermission(p: AriaPermission): String? = when (p) {
        AriaPermission.MICROPHONE -> Manifest.permission.RECORD_AUDIO
        AriaPermission.NOTIFICATIONS ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) Manifest.permission.POST_NOTIFICATIONS else null
        AriaPermission.CONTACTS -> Manifest.permission.READ_CONTACTS
        else -> null
    }

    fun state(p: AriaPermission): GrantState = when (p) {
        AriaPermission.MICROPHONE, AriaPermission.CONTACTS -> granted(runtimePermission(p)!!)
        AriaPermission.NOTIFICATIONS ->
            runtimePermission(p)?.let { granted(it) } ?: GrantState.NOT_NEEDED
        AriaPermission.BATTERY -> {
            val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
            if (pm.isIgnoringBatteryOptimizations(context.packageName)) GrantState.GRANTED else GrantState.DENIED
        }
        // These system services are declared in phase 6 (Android controller). Until then they
        // cannot be enabled, and we say so instead of pretending.
        AriaPermission.ACCESSIBILITY, AriaPermission.NOTIFICATION_LISTENER -> GrantState.NOT_AVAILABLE_YET
    }

    fun all(): Map<AriaPermission, GrantState> = AriaPermission.entries.associateWith { state(it) }

    private fun granted(permission: String) =
        if (ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED) {
            GrantState.GRANTED
        } else {
            GrantState.DENIED
        }
}
