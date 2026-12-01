package ir.alita.core.domain.action

enum class ActionCategory(val label: String) {
    APPS("برنامه‌ها"),
    MESSAGES("پیام"),
    SETTINGS("تنظیمات"),
    FILES("فایل"),
    READ("خواندن"),
    WEB("وب"),
    FLOW("کنترل جریان"),
}

/** Parameters an action expects from the user / NLP slot filling. */
enum class ActionParam(val label: String) {
    NONE(""),
    APP("نام برنامه"),
    URL("آدرس"),
    TEXT("متن"),
    CONTACT("مخاطب"),
    QUERY("عبارت جستجو"),
    LEVEL("مقدار"),
    SECONDS("ثانیه"),
}

/**
 * Catalog of atomic actions the planner can emit. The [defaultRisk] is a floor: skills may
 * raise it, learning can never lower it.
 */
enum class ActionType(
    val label: String,
    val category: ActionCategory,
    val defaultRisk: RiskLevel,
    val param: ActionParam = ActionParam.NONE,
) {
    OPEN_APP("باز کردن برنامه", ActionCategory.APPS, RiskLevel.LOW, ActionParam.APP),
    CLOSE_APP("بستن برنامه", ActionCategory.APPS, RiskLevel.LOW, ActionParam.APP),
    GO_BACK("برگشت به صفحه قبل", ActionCategory.APPS, RiskLevel.LOW),
    GO_HOME("رفتن به صفحه اصلی", ActionCategory.APPS, RiskLevel.LOW),
    OPEN_CALENDAR("باز کردن تقویم", ActionCategory.APPS, RiskLevel.LOW),
    OPEN_CHAT("باز کردن گفتگو", ActionCategory.MESSAGES, RiskLevel.LOW, ActionParam.CONTACT),

    OPEN_URL("باز کردن آدرس", ActionCategory.WEB, RiskLevel.LOW, ActionParam.URL),
    WEB_SEARCH("جستجو در وب", ActionCategory.WEB, RiskLevel.LOW, ActionParam.QUERY),
    INPUT_TEXT("نوشتن متن", ActionCategory.WEB, RiskLevel.MEDIUM, ActionParam.TEXT),
    SUBMIT("تأیید / ارسال فرم", ActionCategory.WEB, RiskLevel.MEDIUM),

    READ_NOTIFICATIONS("خواندن اعلان‌ها", ActionCategory.READ, RiskLevel.MEDIUM),
    READ_MESSAGES("خواندن پیام‌ها", ActionCategory.READ, RiskLevel.MEDIUM, ActionParam.CONTACT),
    READ_REMINDERS("خواندن یادآوری‌ها", ActionCategory.READ, RiskLevel.MEDIUM),
    SPEAK_TEXT("گفتن متن", ActionCategory.READ, RiskLevel.LOW, ActionParam.TEXT),
    TELL_TIME("گفتن ساعت", ActionCategory.READ, RiskLevel.LOW),
    TELL_DATE("گفتن تاریخ", ActionCategory.READ, RiskLevel.LOW),
    TELL_BATTERY("گفتن میزان شارژ", ActionCategory.READ, RiskLevel.LOW),

    SEND_MESSAGE("ارسال پیام", ActionCategory.MESSAGES, RiskLevel.HIGH, ActionParam.CONTACT),
    DIAL_CONTACT("شماره‌گیری مخاطب", ActionCategory.MESSAGES, RiskLevel.MEDIUM, ActionParam.CONTACT),

    SET_VOLUME("تنظیم صدا", ActionCategory.SETTINGS, RiskLevel.LOW, ActionParam.LEVEL),
    MEDIA_PLAY_PAUSE("پخش / توقف رسانه", ActionCategory.SETTINGS, RiskLevel.LOW),
    TOGGLE_DND("حالت مزاحم نشوید", ActionCategory.SETTINGS, RiskLevel.MEDIUM),
    OPEN_SETTINGS("باز کردن تنظیمات", ActionCategory.SETTINGS, RiskLevel.LOW),
    CHANGE_SECURITY_SETTING("تغییر تنظیمات امنیتی", ActionCategory.SETTINGS, RiskLevel.HIGH),

    FIND_FILES("پیدا کردن فایل", ActionCategory.FILES, RiskLevel.MEDIUM, ActionParam.QUERY),
    DELETE_FILE("حذف فایل", ActionCategory.FILES, RiskLevel.HIGH, ActionParam.QUERY),

    WAIT("مکث", ActionCategory.FLOW, RiskLevel.LOW, ActionParam.SECONDS),

    PAYMENT("پرداخت", ActionCategory.MESSAGES, RiskLevel.FORBIDDEN),
    READ_SECRET("خواندن رمز / کد تأیید / اطلاعات بانکی", ActionCategory.READ, RiskLevel.FORBIDDEN),
    ;

    val isForbidden: Boolean get() = defaultRisk == RiskLevel.FORBIDDEN

    companion object {
        /** Actions the user can add to a workflow (forbidden actions are never offered). */
        val userSelectable: List<ActionType> = entries.filterNot { it.isForbidden }
        fun fromName(name: String): ActionType? = entries.firstOrNull { it.name == name }
    }
}
