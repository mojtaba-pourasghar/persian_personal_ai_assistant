package ir.alita.core.domain.action

/** Risk classification of an action. Determines the confirmation the user must give. */
enum class RiskLevel(val label: String) {
    LOW("کم‌خطر"),
    MEDIUM("متوسط"),
    HIGH("حساس"),
    FORBIDDEN("ممنوع"),
}

enum class Confirmation(val label: String) {
    /** Verified owner voice is enough. */
    VOICE("صدا"),
    /** Verified voice + an explicit spoken «بله». */
    VOICE_AND_SPOKEN("صدا + تأیید گفتاری"),
    /** Android BiometricPrompt (fingerprint/face/screen lock). Voice alone is never enough. */
    DEVICE_AUTH("اثر انگشت یا قفل صفحه"),
    /** The phone is unlocked right now (the owner already passed the screen lock). */
    DEVICE_UNLOCKED("گوشی باز است"),
    /** Never executed. */
    NEVER("هرگز"),
}
