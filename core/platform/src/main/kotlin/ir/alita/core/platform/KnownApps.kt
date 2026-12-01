package ir.alita.core.platform

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import dagger.hilt.android.qualifiers.ApplicationContext
import ir.alita.core.domain.action.ActionType
import javax.inject.Inject

/** Static description of an app skill (the executable skill itself arrives in phase 6). */
data class SkillDescriptor(
    val id: String,
    val displayName: String,
    val packages: List<String>,
    val actions: List<ActionType>,
)

data class InstalledSkill(val descriptor: SkillDescriptor, val installedPackage: String?)

object KnownSkills {
    val all = listOf(
        SkillDescriptor("telegram", "تلگرام", listOf("org.telegram.messenger", "org.telegram.messenger.web"),
            listOf(ActionType.OPEN_APP, ActionType.READ_MESSAGES, ActionType.SEND_MESSAGE)),
        SkillDescriptor("whatsapp", "واتس‌اپ", listOf("com.whatsapp", "com.whatsapp.w4b"),
            listOf(ActionType.OPEN_APP, ActionType.READ_MESSAGES, ActionType.SEND_MESSAGE)),
        SkillDescriptor("chrome", "کروم", listOf("com.android.chrome"),
            listOf(ActionType.OPEN_APP, ActionType.OPEN_URL, ActionType.WEB_SEARCH)),
        SkillDescriptor("firefox", "فایرفاکس", listOf("org.mozilla.firefox"),
            listOf(ActionType.OPEN_APP, ActionType.OPEN_URL, ActionType.WEB_SEARCH)),
        SkillDescriptor("settings", "تنظیمات", listOf("com.android.settings"),
            listOf(ActionType.OPEN_SETTINGS, ActionType.SET_VOLUME, ActionType.TOGGLE_DND)),
        SkillDescriptor("calendar", "تقویم", emptyList(),
            listOf(ActionType.OPEN_CALENDAR, ActionType.READ_REMINDERS)),
        SkillDescriptor("contacts", "مخاطبین", emptyList(),
            listOf(ActionType.DIAL_CONTACT)),
        SkillDescriptor("files", "فایل‌ها", emptyList(),
            listOf(ActionType.FIND_FILES, ActionType.DELETE_FILE)),
    )
}

class InstalledAppsProvider @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    /** Uses the `<queries>` manifest declarations (no QUERY_ALL_PACKAGES). */
    fun skills(): List<InstalledSkill> = KnownSkills.all.map { d ->
        // System-level skills (calendar/contacts/files) use standard intents / SAF, not a package.
        val pkg = if (d.packages.isEmpty()) "system" else d.packages.firstOrNull { isInstalled(it) }
        InstalledSkill(d, pkg)
    }

    private fun isInstalled(pkg: String): Boolean = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.packageManager.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageInfo(pkg, 0)
        }
    }.isSuccess
}
