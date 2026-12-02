package ir.alita.core.data.repository

import ir.alita.core.domain.action.ActionType
import ir.alita.core.domain.action.PlannedStep
import ir.alita.core.domain.command.VoiceCommand
import ir.alita.core.domain.command.WorkflowStep

/**
 * Ready-made routines (the «پیش‌فرض» filter), installed once on first launch. They are ordinary
 * commands: the owner can edit, disable or delete them, and they are never re-added after that.
 */
object DefaultCommands {
    private fun step(a: ActionType, target: String? = null, value: String? = null, continueOnFailure: Boolean = true) =
        WorkflowStep(PlannedStep(a, target, value), continueOnFailure)

    val all: List<VoiceCommand> = listOf(
        VoiceCommand(
            name = "شروع کار",
            description = "تقویم، یادآوری‌ها و اعلان‌های امروز",
            iconKey = "work",
            isBuiltIn = true,
            triggers = listOf("بریم سر کار", "کار رو شروع کن"),
            steps = listOf(step(ActionType.OPEN_CALENDAR), step(ActionType.READ_REMINDERS), step(ActionType.READ_NOTIFICATIONS)),
        ),
        VoiceCommand(
            name = "حالت تمرکز",
            description = "مزاحم نشوید روشن و گوشی روی ویبره",
            iconKey = "focus",
            isBuiltIn = true,
            triggers = listOf("تمرکز کن", "حالت تمرکز"),
            steps = listOf(step(ActionType.TOGGLE_DND, value = "on"), step(ActionType.SET_VOLUME, target = "ring", value = "vibrate")),
        ),
        VoiceCommand(
            name = "پایان تمرکز",
            description = "مزاحم نشوید خاموش و صدای زنگ برمی‌گردد",
            iconKey = "focus_off",
            isBuiltIn = true,
            triggers = listOf("تمرکز تموم شد", "حالت تمرکز رو خاموش کن"),
            steps = listOf(step(ActionType.TOGGLE_DND, value = "off"), step(ActionType.SET_VOLUME, target = "ring", value = "unmute")),
        ),
        VoiceCommand(
            name = "خواب شب",
            description = "مزاحم نشوید روشن و صدای رسانه قطع",
            iconKey = "night",
            isBuiltIn = true,
            triggers = listOf("شب بخیر", "وقت خوابه"),
            steps = listOf(step(ActionType.TOGGLE_DND, value = "on"), step(ActionType.SET_VOLUME, target = "music", value = "mute")),
        ),
        VoiceCommand(
            name = "وضعیت گوشی",
            description = "ساعت، تاریخ و میزان شارژ",
            iconKey = "status",
            isBuiltIn = true,
            triggers = listOf("وضعیت گوشی", "گزارش بده"),
            steps = listOf(step(ActionType.TELL_TIME), step(ActionType.TELL_DATE), step(ActionType.TELL_BATTERY)),
        ),
        VoiceCommand(
            name = "سکوت",
            description = "گوشی بی‌صدا و پخش رسانه متوقف",
            iconKey = "mute",
            isBuiltIn = true,
            triggers = listOf("ساکت شو", "همه چی ساکت"),
            steps = listOf(step(ActionType.MEDIA_PLAY_PAUSE), step(ActionType.SET_VOLUME, target = "ring", value = "mute")),
        ),
    )
}
