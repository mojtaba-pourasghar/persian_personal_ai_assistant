package ir.alita.controller.skills

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.CalendarContract
import android.provider.Settings
import ir.alita.controller.UiAutomation
import ir.alita.core.domain.action.ActionType
import ir.alita.core.domain.action.PlannedStep
import ir.alita.core.domain.action.StepResult
import ir.alita.nlp.Lexicon
import kotlinx.coroutines.delay

/** Opening/closing apps, home/back, settings pages, calendar. Prefers intents over clicks. */
class AppSkill(context: Context) : BaseSkill(context) {
    override val id = "apps"
    override val displayName = "برنامه‌ها"
    override val supportedActions = setOf(
        ActionType.OPEN_APP, ActionType.CLOSE_APP, ActionType.GO_BACK, ActionType.GO_HOME,
        ActionType.OPEN_SETTINGS, ActionType.OPEN_CALENDAR,
    )

    fun resolveBrowser(): String? =
        context.packageManager.resolveActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com")), PackageManager.MATCH_DEFAULT_ONLY)
            ?.activityInfo?.packageName?.takeIf { it != "android" }

    override suspend fun execute(step: PlannedStep): StepResult = when (step.action) {
        ActionType.OPEN_APP -> openApp(step)
        ActionType.CLOSE_APP -> closeApp(step)
        ActionType.GO_BACK -> {
            if (!UiAutomation.available) StepResult.Failed("برای برگشت به صفحه قبل، سرویس دسترسی‌پذیری آلیتا را فعال کنید.")
            else {
                val before = UiAutomation.visibleText()
                if (!UiAutomation.back()) StepResult.Failed("دستور برگشت اجرا نشد.")
                else if (UiAutomation.waitUntil(1500) { UiAutomation.visibleText() != before }) StepResult.Success("برگشتم.")
                else StepResult.Uncertain("صفحه تغییر نکرد.")
            }
        }
        ActionType.GO_HOME -> {
            if (UiAutomation.available) {
                UiAutomation.home(); delay(400)
                StepResult.Success("به صفحه اصلی رفتم.")
            } else launchAndVerify(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), null, "", "به صفحه اصلی رفتم.")
        }
        ActionType.OPEN_SETTINGS -> {
            val action = step.target ?: Settings.ACTION_SETTINGS
            val label = step.params[PlannedStep.P_TARGET_LABEL]?.let { "تنظیمات $it" } ?: "تنظیمات"
            launchAndVerify(Intent(action), "com.android.settings", "$label باز شد.", "درخواست باز شدن $label ارسال شد.")
                .let { if (it is StepResult.Uncertain) StepResult.Success("$label باز شد.") else it } // OEM settings packages differ
        }
        ActionType.OPEN_CALENDAR -> {
            val uri = CalendarContract.CONTENT_URI.buildUpon().appendPath("time").appendPath(System.currentTimeMillis().toString()).build()
            launchAndVerify(Intent(Intent.ACTION_VIEW, uri), null, "تقویم باز شد.", "تقویم باز شد.")
        }
        else -> unsupported(step.action)
    }

    private suspend fun openApp(step: PlannedStep): StepResult {
        val pkg = (if (step.target == Lexicon.BROWSER) resolveBrowser() else step.target)
            ?: return StepResult.Failed("مرورگری روی گوشی پیدا نشد.")
        val label = persianName(pkg, step.targetLabel) ?: "برنامه"
        val intent = context.packageManager.getLaunchIntentForPackage(pkg)
            ?: return StepResult.Failed("$label روی این گوشی نصب نیست.")
        return launchAndVerify(intent, pkg, "$label باز شد.", "درخواست باز شدن $label ارسال شد.")
    }

    /** «Telegram» → «تلگرام»: spoken replies use the Persian name (also matches the recorded clips). */
    private fun persianName(pkg: String, label: String?): String? {
        if (label == Lexicon.BROWSER) return null
        val hay = (pkg + " " + (label ?: "")).lowercase()
        return Lexicon.APP_NAMES.entries.firstOrNull { (_, latin) -> latin.any { it in hay } }?.key ?: label
    }

    /** Android does not let one app kill another; we leave it and return home, and say so. */
    private suspend fun closeApp(step: PlannedStep): StepResult {
        val label = step.targetLabel ?: "برنامه"
        if (UiAutomation.available) {
            UiAutomation.home()
            val ok = UiAutomation.waitUntil(2000) { UiAutomation.foreground() != step.target }
            return if (ok) StepResult.Success("از $label خارج شدم.") else StepResult.Uncertain("$label هنوز روی صفحه است.")
        }
        return if (launch(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME))) StepResult.Success("از $label خارج شدم.")
        else StepResult.Failed("نتوانستم از $label خارج شوم.")
    }
}

/** Opening sites and web search in the user's browser (intent based, no screen scraping). */
class BrowserSkill(context: Context, private val apps: AppSkill) : BaseSkill(context) {
    override val id = "browser"
    override val displayName = "مرورگر"
    override val supportedActions = setOf(ActionType.OPEN_URL, ActionType.WEB_SEARCH)

    override suspend fun execute(step: PlannedStep): StepResult {
        val browser = step.params[PlannedStep.P_APP]?.takeIf { it != Lexicon.BROWSER } ?: apps.resolveBrowser()
        return when (step.action) {
            ActionType.OPEN_URL -> {
                val url = step.target ?: return StepResult.Failed("آدرسی مشخص نشده است.")
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply { if (!url.startsWith("geo:")) browser?.let { setPackage(it) } }
                val label = step.targetLabel ?: url
                launchAndVerify(intent, if (url.startsWith("geo:")) null else browser, "$label باز شد.", "درخواست باز شدن $label ارسال شد.")
                    .let { r -> if (r is StepResult.Failed && browser != null) launchAndVerify(Intent(Intent.ACTION_VIEW, Uri.parse(url)), null, "$label باز شد.", "$label باز شد.") else r }
            }
            ActionType.WEB_SEARCH -> {
                val q = step.value ?: return StepResult.Failed("عبارت جستجو مشخص نیست.")
                val engine = step.params[PlannedStep.P_ENGINE] ?: "https://www.google.com/search?q="
                val url = engine + Uri.encode(q)
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply { browser?.let { setPackage(it) } }
                launchAndVerify(intent, browser, "نتایج جستجوی «$q» را باز کردم.", "جستجوی «$q» را در مرورگر فرستادم.")
            }
            else -> unsupported(step.action)
        }
    }
}

/** Resolves a ComponentName for diagnostics. */
fun Context.appLabel(pkg: String): String = runCatching {
    packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
}.getOrDefault(pkg)

@Suppress("unused")
private fun component(pkg: String, cls: String) = ComponentName(pkg, cls)
