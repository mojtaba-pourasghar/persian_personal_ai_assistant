package ir.alita.core.domain.settings

import kotlinx.coroutines.flow.Flow

enum class ListeningMode(val label: String) {
    ALWAYS("همیشه"),
    CHARGING_ONLY("فقط هنگام شارژ"),
    SCREEN_ON("فقط صفحه روشن"),
    SCHEDULE("برنامه زمانی"),
}

enum class NoiseEngine(val label: String) {
    HARDWARE("سخت‌افزاری"),
    SOFTWARE("نرم‌افزاری"),
}

enum class UnknownSpeakerBehavior(val label: String) {
    IGNORE_SILENTLY("بی‌صدا نادیده بگیر"),
    SHORT_REPLY("پاسخ کوتاه «شما را نمی‌شناسم»"),
}

data class AssistantSettings(
    val onboardingCompleted: Boolean = false,
    val listeningEnabled: Boolean = false,
    val listeningMode: ListeningMode = ListeningMode.ALWAYS,
    val scheduleStartMinute: Int = 8 * 60,
    val scheduleEndMinute: Int = 22 * 60,
    val stopOnLowBattery: Boolean = true,
    val lowBatteryPercent: Int = 15,
    val ttsRate: Float = 1f,
    val ttsVolume: Float = 1f,
    val shortReplies: Boolean = false,
    val noiseSuppression: Boolean = true,
    val noiseEngine: NoiseEngine = NoiseEngine.HARDWARE,
    val echoCancellation: Boolean = true,
    val autoGain: Boolean = true,
    val unknownSpeakerBehavior: UnknownSpeakerBehavior = UnknownSpeakerBehavior.IGNORE_SILENTLY,
    /** 0 = fewer false alarms, 1 = fewer missed detections. */
    val wakeSensitivity: Float = 0.5f,
    /** Cosine-similarity acceptance threshold; final default is set from real FAR/FRR tests (phase 3). */
    val speakerThreshold: Float = 0.5f,
    val mediumRiskNeedsSpokenConfirm: Boolean = true,
    val wakePhrase: String = DEFAULT_WAKE_PHRASE,
    /** 0 = only clear, close speech; 1 = also quiet, distant speech (digital boost + lower VAD thresholds). */
    val micSensitivity: Float = 0.8f,
    /** Transcribe every speech segment and show the recognized text on the dashboard (testing aid). */
    val showTranscript: Boolean = true,
    /** Send sentences the phone does not understand to the owner's LLM server. */
    val cloudBrain: Boolean = true,
) {
    companion object {
        const val DEFAULT_WAKE_PHRASE = "آلیتا"
    }
}

interface SettingsRepository {
    val settings: Flow<AssistantSettings>
    suspend fun update(transform: (AssistantSettings) -> AssistantSettings)
    suspend fun clear()
}
