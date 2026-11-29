package ir.aria.app.feature.onboarding

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import ir.aria.core.domain.settings.SettingsRepository
import ir.aria.core.platform.AriaPermission
import ir.aria.core.platform.BatteryGuide
import ir.aria.core.platform.BatteryGuides
import ir.aria.core.platform.DeviceCapabilityChecker
import ir.aria.core.platform.DeviceReport
import ir.aria.core.platform.GrantState
import ir.aria.core.platform.PermissionStatusProvider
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
) : ViewModel() {

    private val _grants = MutableStateFlow(permissions.all())
    val grants: StateFlow<Map<AriaPermission, GrantState>> = _grants.asStateFlow()

    private val _report = MutableStateFlow<DeviceReport?>(null)
    val report: StateFlow<DeviceReport?> = _report.asStateFlow()

    val batteryGuide: BatteryGuide = BatteryGuides.forThisDevice()

    fun runtimePermissions(p: AriaPermission) = permissions.runtimePermissions(p)
    fun settingsIntent(p: AriaPermission) = permissions.settingsIntent(p)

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
