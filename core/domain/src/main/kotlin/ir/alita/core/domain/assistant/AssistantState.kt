package ir.alita.core.domain.assistant

/**
 * The real state of the assistant. The UI renders exactly this; no decorative state exists.
 */
sealed interface AssistantState {
    val label: String

    /** Listening is off: by user choice or because required engines/permissions are missing. */
    data class Disabled(val reason: DisabledReason) : AssistantState {
        override val label = "غیرفعال"
    }
    data object Idle : AssistantState { override val label = "آماده‌باش" }
    data object WakeDetected : AssistantState { override val label = "تشخیص عبارت بیدارباش" }
    data object VerifyingSpeaker : AssistantState { override val label = "تشخیص هویت" }
    data class Listening(val partialText: String = "") : AssistantState { override val label = "در حال شنیدن" }
    data class Processing(val text: String) : AssistantState { override val label = "در حال پردازش" }
    data class NeedsConfirmation(val prompt: String) : AssistantState { override val label = "در انتظار تأیید" }
    data class Executing(val stepLabel: String, val stepIndex: Int, val stepCount: Int) : AssistantState {
        override val label = "در حال اجرای عملیات"
    }
    data class Speaking(val text: String) : AssistantState { override val label = "در حال صحبت" }
    data class Error(val message: String) : AssistantState { override val label = "خطا" }
}

enum class DisabledReason(val message: String) {
    USER_DISABLED("گوش‌به‌زنگی از تنظیمات خاموش است."),
    MISSING_MIC_PERMISSION("مجوز میکروفون داده نشده است."),
    ENGINES_NOT_INSTALLED("موتورهای صوتی هنوز نصب نشده‌اند."),
    LOW_BATTERY("به دلیل باتری کم متوقف شد."),
}

sealed interface AssistantEvent {
    data object EnginesReady : AssistantEvent
    data class Disable(val reason: DisabledReason) : AssistantEvent
    data object WakeWordDetected : AssistantEvent
    data object VerificationStarted : AssistantEvent
    data object PushToTalk : AssistantEvent
    data object SpeakerAccepted : AssistantEvent
    data object SpeakerRejected : AssistantEvent
    data class PartialTranscript(val text: String) : AssistantEvent
    data class FinalTranscript(val text: String) : AssistantEvent
    data class ConfirmationRequired(val prompt: String) : AssistantEvent
    data object Confirmed : AssistantEvent
    data object Denied : AssistantEvent
    data class StepStarted(val label: String, val index: Int, val count: Int) : AssistantEvent
    data class Speak(val text: String) : AssistantEvent
    data object SpeechFinished : AssistantEvent
    data class Failure(val message: String) : AssistantEvent
    data object Cancel : AssistantEvent
}
