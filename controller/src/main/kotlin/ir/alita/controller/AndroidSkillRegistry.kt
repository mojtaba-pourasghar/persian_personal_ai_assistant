package ir.alita.controller

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import ir.alita.controller.skills.AppSkill
import ir.alita.controller.skills.BrowserSkill
import ir.alita.controller.skills.CalendarSkill
import ir.alita.controller.skills.DialerSkill
import ir.alita.controller.skills.FilesSkill
import ir.alita.controller.skills.MessagingSkill
import ir.alita.controller.skills.SettingsSkill
import ir.alita.controller.skills.SystemConsent
import ir.alita.controller.skills.SystemInfoSkill
import ir.alita.core.domain.action.ActionType
import ir.alita.core.domain.action.Skill
import ir.alita.core.domain.action.SkillRegistry
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AndroidSkillRegistry @Inject constructor(
    @ApplicationContext context: Context,
    consent: SystemConsent,
) : SkillRegistry {
    private val apps = AppSkill(context)
    private val skills: List<Skill> = listOf(
        MessagingSkill(context, apps),
        apps,
        BrowserSkill(context, apps),
        SettingsSkill(context),
        SystemInfoSkill(context),
        CalendarSkill(context),
        DialerSkill(context),
        FilesSkill(context, consent),
    )

    override fun all(): List<Skill> = skills

    /** App-specific skill first (e.g. messaging for Telegram), otherwise the generic one. */
    override fun find(action: ActionType, targetPackage: String?): Skill? =
        skills.firstOrNull { action in it.supportedActions && targetPackage != null && targetPackage in it.packageNames }
            ?: skills.firstOrNull { action in it.supportedActions }
}
