package ir.alita.app.feature.onboarding

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import ir.alita.core.domain.settings.SettingsRepository
import ir.alita.core.platform.AlitaPermission
import ir.alita.core.platform.BatteryGuide
import ir.alita.core.platform.BatteryGuides
import ir.alita.core.platform.DeviceCapabilityChecker
import ir.alita.core.platform.DeviceReport
import ir.alita.core.platform.GrantState
import ir.alita.core.platform.PermissionStatusProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class OnboardingViewModel @Inject constructor(
    private val permissions: PermissionStatusProvider,
    private val checker: DeviceCapabilityChecker,
    private val settings: SettingsRepository,
    private val voice: ir.alita.app.service.AlitaVoice,
) : ViewModel() {
    fun speakWelcome() = voice.say(ir.alita.assistant.UiPhrase.WELCOME)


    private val _grants = MutableStateFlow(permissions.all())
    val grants: StateFlow<Map<AlitaPermission, GrantState>> = _grants.asStateFlow()

    private val _report = MutableStateFlow<DeviceReport?>(null)
    val report: StateFlow<DeviceReport?> = _report.asStateFlow()

    val batteryGuide: BatteryGuide = BatteryGuides.forThisDevice()

    fun runtimePermissions(p: AlitaPermission) = permissions.runtimePermissions(p)
    fun settingsIntent(p: AlitaPermission) = permissions.settingsIntent(p)

    fun refreshGrants() { _grants.value = permissions.all() }

    fun runDeviceCheck() {
        if (_report.value != null) return
        viewModelScope.launch { _report.value = checker.check() }
    }

    fun finish(onDone: () -> Unit) {
        viewModelScope.launch {
            settings.update { it.copy(onboardingCompleted = true) }
            onDone()
        }
    }
}
