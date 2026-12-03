package ir.alita.core.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import ir.alita.core.domain.settings.AssistantSettings
import ir.alita.core.domain.settings.ListeningMode
import ir.alita.core.domain.settings.NoiseEngine
import ir.alita.core.domain.settings.SettingsRepository
import ir.alita.core.domain.settings.UnknownSpeakerBehavior
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.settingsStore: DataStore<Preferences> by preferencesDataStore(name = "assistant_settings")

/** Non-sensitive app settings. Sensitive data lives in the SQLCipher database. */
@Singleton
class DataStoreSettingsRepository @Inject constructor(
    @ApplicationContext private val context: Context,
) : SettingsRepository {

    private object K {
        val onboarding = booleanPreferencesKey("onboarding_completed")
        val listening = booleanPreferencesKey("listening_enabled")
        val mode = stringPreferencesKey("listening_mode")
        val scheduleStart = intPreferencesKey("schedule_start")
        val scheduleEnd = intPreferencesKey("schedule_end")
        val stopLowBattery = booleanPreferencesKey("stop_low_battery")
        val lowBatteryPercent = intPreferencesKey("low_battery_percent")
        val ttsRate = floatPreferencesKey("tts_rate")
        val ttsVolume = floatPreferencesKey("tts_volume")
        val shortReplies = booleanPreferencesKey("short_replies")
        val ns = booleanPreferencesKey("noise_suppression")
        val nsEngine = stringPreferencesKey("noise_engine")
        val aec = booleanPreferencesKey("echo_cancellation")
        val agc = booleanPreferencesKey("auto_gain")
        val unknown = stringPreferencesKey("unknown_speaker")
        val wakeSensitivity = floatPreferencesKey("wake_sensitivity")
        val micSensitivity = floatPreferencesKey("mic_sensitivity")
        val showTranscript = booleanPreferencesKey("show_transcript")
        val cloudBrain = booleanPreferencesKey("cloud_brain")
        val speakerThreshold = floatPreferencesKey("speaker_threshold")
        val mediumSpoken = booleanPreferencesKey("medium_spoken_confirm")
    }

    override val settings: Flow<AssistantSettings> = context.settingsStore.data.map { it.toSettings() }

    override suspend fun update(transform: (AssistantSettings) -> AssistantSettings) {
        context.settingsStore.edit { prefs ->
            val s = transform(prefs.toSettings())
            prefs[K.onboarding] = s.onboardingCompleted
            prefs[K.listening] = s.listeningEnabled
            prefs[K.mode] = s.listeningMode.name
            prefs[K.scheduleStart] = s.scheduleStartMinute
            prefs[K.scheduleEnd] = s.scheduleEndMinute
            prefs[K.stopLowBattery] = s.stopOnLowBattery
            prefs[K.lowBatteryPercent] = s.lowBatteryPercent
            prefs[K.ttsRate] = s.ttsRate
            prefs[K.ttsVolume] = s.ttsVolume
            prefs[K.shortReplies] = s.shortReplies
            prefs[K.ns] = s.noiseSuppression
            prefs[K.nsEngine] = s.noiseEngine.name
            prefs[K.aec] = s.echoCancellation
            prefs[K.agc] = s.autoGain
            prefs[K.unknown] = s.unknownSpeakerBehavior.name
            prefs[K.wakeSensitivity] = s.wakeSensitivity
            prefs[K.micSensitivity] = s.micSensitivity
            prefs[K.showTranscript] = s.showTranscript
            prefs[K.cloudBrain] = s.cloudBrain
            prefs[K.speakerThreshold] = s.speakerThreshold
            prefs[K.mediumSpoken] = s.mediumRiskNeedsSpokenConfirm
        }
    }

    override suspend fun clear() {
        context.settingsStore.edit { it.clear() }
    }

    suspend fun current(): AssistantSettings = settings.first()

    private fun Preferences.toSettings(): AssistantSettings {
        val d = AssistantSettings()
        return AssistantSettings(
            onboardingCompleted = this[K.onboarding] ?: d.onboardingCompleted,
            listeningEnabled = this[K.listening] ?: d.listeningEnabled,
            listeningMode = enumOr(this[K.mode], d.listeningMode),
            scheduleStartMinute = this[K.scheduleStart] ?: d.scheduleStartMinute,
            scheduleEndMinute = this[K.scheduleEnd] ?: d.scheduleEndMinute,
            stopOnLowBattery = this[K.stopLowBattery] ?: d.stopOnLowBattery,
            lowBatteryPercent = this[K.lowBatteryPercent] ?: d.lowBatteryPercent,
            ttsRate = this[K.ttsRate] ?: d.ttsRate,
            ttsVolume = this[K.ttsVolume] ?: d.ttsVolume,
            shortReplies = this[K.shortReplies] ?: d.shortReplies,
            noiseSuppression = this[K.ns] ?: d.noiseSuppression,
            noiseEngine = enumOr(this[K.nsEngine], d.noiseEngine),
            echoCancellation = this[K.aec] ?: d.echoCancellation,
            autoGain = this[K.agc] ?: d.autoGain,
            unknownSpeakerBehavior = enumOr(this[K.unknown], d.unknownSpeakerBehavior),
            wakeSensitivity = this[K.wakeSensitivity] ?: d.wakeSensitivity,
            micSensitivity = this[K.micSensitivity] ?: d.micSensitivity,
            showTranscript = this[K.showTranscript] ?: d.showTranscript,
            cloudBrain = this[K.cloudBrain] ?: d.cloudBrain,
            speakerThreshold = this[K.speakerThreshold] ?: d.speakerThreshold,
            mediumRiskNeedsSpokenConfirm = this[K.mediumSpoken] ?: d.mediumRiskNeedsSpokenConfirm,
        )
    }

    private inline fun <reified T : Enum<T>> enumOr(name: String?, default: T): T =
        name?.let { n -> enumValues<T>().firstOrNull { it.name == n } } ?: default
}
