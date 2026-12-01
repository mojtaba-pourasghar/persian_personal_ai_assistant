package ir.alita.core.domain.learning

/** What a learned word / alias points to. */
enum class LearnedTargetType(val label: String) {
    APP("برنامه"),
    CONTACT("مخاطب"),
    PLACE("مکان"),
    COMMAND("فرمان"),
    OTHER("سایر"),
}

enum class LearningSource(val label: String) {
    USER_TAUGHT("آموزش مستقیم شما"),
    CORRECTION("یادگیری از اصلاح شما"),
    BEHAVIOR("یادگیری از رفتار شما"),
}

enum class SuggestionStatus { PENDING, ACCEPTED, DISMISSED }
