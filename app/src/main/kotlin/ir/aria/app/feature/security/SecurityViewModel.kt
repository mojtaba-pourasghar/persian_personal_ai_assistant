package ir.aria.app.feature.security

import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import ir.aria.core.data.entity.VoiceProfileEntity
import ir.aria.core.data.repository.ConversationRepository
import ir.aria.core.data.repository.DataWiper
import ir.aria.core.data.repository.VoiceProfileRepository
import ir.aria.core.domain.action.Confirmation
import ir.aria.core.domain.action.RiskLevel
import ir.aria.core.domain.action.RiskPolicy
import ir.aria.core.domain.settings.AssistantSettings
import ir.aria.core.domain.settings.SettingsRepository
import ir.aria.core.security.DeviceAuthGate
import ir.aria.core.security.DeviceAuthResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class RiskRow(val level: RiskLevel, val confirmation: Confirmation, val example: String)

@HiltViewModel
class SecurityViewModel @Inject constructor(
    private val policy: RiskPolicy,
    private val settingsRepo: SettingsRepository,
    private val voice: VoiceProfileRepository,
    private val conversation: ConversationRepository,
    private val wiper: DataWiper,
    private val auth: DeviceAuthGate,
    private val engines: ir.aria.engines.EngineRegistry,
) : ViewModel() {

    val settings: StateFlow<AssistantSettings?> = settingsRepo.settings.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val voiceProfile: StateFlow<VoiceProfileEntity?> = voice.owner.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    fun riskRows(mediumSpoken: Boolean): List<RiskRow> = RiskLevel.entries.map { level ->
        RiskRow(
            level,
            policy.requiredConfirmation(level, mediumSpoken),
            policy.examples(level).firstOrNull()?.label ?: "",
        )
    }

    fun setThreshold(v: Float) = viewModelScope.launch { settingsRepo.update { it.copy(speakerThreshold = v) } }
    fun setMediumSpoken(v: Boolean) = viewModelScope.launch { settingsRepo.update { it.copy(mediumRiskNeedsSpokenConfirm = v) } }

    fun clearConversation() = viewModelScope.launch {
        conversation.clear()
        _message.value = "تاریخچه مکالمه پاک شد."
    }

    /** Sensitive: requires device authentication when a screen lock exists. */
    fun deleteVoiceProfile(activity: FragmentActivity) = viewModelScope.launch {
        if (authorize(activity, "حذف پروفایل صوتی")) {
            voice.delete()
            engines.reload()
            _message.value = "پروفایل صوتی حذف شد."
        }
    }

    fun wipeEverything(activity: FragmentActivity, onWiped: () -> Unit) = viewModelScope.launch {
        if (authorize(activity, "حذف کامل همه اطلاعات شخصی")) {
            ir.aria.app.service.AssistantService.stop(activity)
            ir.aria.app.service.BootReceiver.remember(activity, false)
            ir.aria.controller.service.NotificationStore.clear()
            wiper.wipeEverything()
            onWiped()
        }
    }

    private suspend fun authorize(activity: FragmentActivity, title: String): Boolean =
        when (val r = auth.authenticate(activity, title, "برای ادامه هویت خود را تأیید کنید")) {
            DeviceAuthResult.Success -> true
            // No screen lock configured: the user already confirmed in a dialog; deleting
            // one's own data must remain possible.
            DeviceAuthResult.NotAvailable -> true
            DeviceAuthResult.Cancelled -> false
            is DeviceAuthResult.Error -> { _message.value = r.message; false }
        }

    fun consumeMessage() { _message.value = null }
}
