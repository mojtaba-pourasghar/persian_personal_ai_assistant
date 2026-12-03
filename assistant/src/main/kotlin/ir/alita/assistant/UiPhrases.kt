package ir.alita.assistant

/**
 * Sentences Alita says on its own (welcome, setup progress, prompts). Each must exist,
 * character for character, in tools/avasho/phrases.json so a recorded clip is played;
 * UiPhrasesTest enforces that.
 */
enum class UiPhrase(val text: String) {
    WELCOME("سلام! من آلیتا هستم، دستیار صوتی شما."),
    SETUP_STARTED("الان خودم را آماده می‌کنم. چند دقیقه طول می‌کشد."),
    NEED_INTERNET("برای بار اول به اینترنت نیاز دارم."),
    SETUP_FAILED("دریافت اطلاعات کامل نشد. دوباره تلاش می‌کنم."),
    MODELS_READY("آماده‌سازی تمام شد."),
    NEXT_ENROLL("حالا صدای تو را یاد می‌گیرم. چند جمله بخوان."),
    NEXT_WAKE("حالا عبارت «سلام آلیتا» را چند بار بگو."),
    ALL_READY("همه‌چیز آماده است. هر وقت کاری داشتی فقط بگو آلیتا."),
    NOT_READY("هنوز آماده نیستم. چند لحظه صبر کن."),
}
