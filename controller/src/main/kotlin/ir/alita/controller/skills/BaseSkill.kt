package ir.alita.controller.skills

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import ir.alita.controller.UiAutomation
import ir.alita.core.domain.action.ActionType
import ir.alita.core.domain.action.Skill
import ir.alita.core.domain.action.SkillState
import ir.alita.core.domain.action.StepResult

abstract class BaseSkill(protected val context: Context) : Skill {
    override val packageNames: Set<String> = emptySet()

    override suspend fun currentState(): SkillState =
        SkillState(UiAutomation.foreground(), if (UiAutomation.available) "دسترسی‌پذیری فعال" else "دسترسی‌پذیری غیرفعال")

    protected fun launch(intent: Intent): Boolean = try {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (e: ActivityNotFoundException) {
        false
    } catch (e: SecurityException) {
        false
    }

    /**
     * Launch + verify. With the accessibility service we confirm the app actually came to the
     * foreground; without it we say honestly that the request was sent.
     */
    protected suspend fun launchAndVerify(intent: Intent, expectedPackage: String?, verified: String, unverified: String): StepResult {
        if (!launch(intent)) return StepResult.Failed("برنامه‌ای برای انجام این کار پیدا نشد.")
        if (!UiAutomation.available || expectedPackage == null) return StepResult.Success(unverified)
        return if (UiAutomation.waitForPackage(expectedPackage)) StepResult.Success(verified)
        else StepResult.Uncertain("صفحه مورد نظر باز نشد.")
    }

    protected fun unsupported(action: ActionType) = StepResult.Failed("«${action.label}» در این مهارت پشتیبانی نمی‌شود.")
}
