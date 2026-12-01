package ir.alita.core.designsystem

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import ir.alita.core.designsystem.component.AlitaCard
import ir.alita.core.designsystem.component.DangerButton
import ir.alita.core.designsystem.component.NotAvailableYetNotice
import ir.alita.core.designsystem.component.PrimaryButton
import ir.alita.core.designsystem.component.PrivacyFooter
import ir.alita.core.designsystem.component.RiskBadge
import ir.alita.core.designsystem.component.StatusChip
import ir.alita.core.designsystem.component.SwitchRow
import ir.alita.core.designsystem.component.VoiceOrb
import ir.alita.core.designsystem.theme.AlitaTheme
import ir.alita.core.domain.action.RiskLevel
import ir.alita.core.domain.assistant.AssistantState
import ir.alita.core.domain.assistant.DisabledReason
import org.junit.Rule
import org.junit.Test

/** Off-device rendering of the design system (RTL, Vazirmatn, all orb states). */
class DesignSystemSnapshotTest {
    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_6, maxPercentDifference = 0.1)

    private val states = listOf(
        AssistantState.Idle,
        AssistantState.WakeDetected,
        AssistantState.VerifyingSpeaker,
        AssistantState.Listening("تلگرام رو باز کن"),
        AssistantState.Processing("..."),
        AssistantState.Executing("در حال باز کردن تلگرام…", 1, 2),
        AssistantState.Speaking("تلگرام باز شد."),
        AssistantState.Error("مشکلی پیش آمد."),
        AssistantState.Disabled(DisabledReason.ENGINES_NOT_INSTALLED),
    )

    @OptIn(ExperimentalLayoutApi::class)
    @Test
    fun orbStates() = paparazzi.snapshot {
        AlitaTheme(darkTheme = true) {
            Surface(color = MaterialTheme.colorScheme.background) { FlowRow(
                Modifier.padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                states.forEach { s ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        VoiceOrb(s, Modifier.size(118.dp), audioLevel = 0.6f)
                        Text(s.label, style = MaterialTheme.typography.labelMedium)
                    }
                }
            } }
        }
    }

    @Test fun componentsDark() = paparazzi.snapshot { Components(dark = true) }

    @Test fun componentsLight() = paparazzi.snapshot { Components(dark = false) }

    @androidx.compose.runtime.Composable
    private fun Components(dark: Boolean) {
        AlitaTheme(darkTheme = dark) {
            Surface(color = MaterialTheme.colorScheme.background) { Column(
                Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("تنظیمات امنیتی", style = MaterialTheme.typography.headlineSmall)
                StatusChip("گوش‌به‌زنگ فعال", dotColor = AlitaTheme.colors.success)
                AlitaCard {
                    SwitchRow("گوش‌به‌زنگی همیشه فعال", true, {}, subtitle = "با اعلان دائمی و قابل توقف")
                    RiskLevel.entries.forEach { RiskBadge(it, Modifier.padding(vertical = 2.dp)) }
                }
                NotAvailableYetNotice("سرویس گوش‌به‌زنگی", 2)
                PrimaryButton("ادامه", {})
                DangerButton("حذف کامل همه اطلاعات شخصی", {})
                PrivacyFooter()
            } }
        }
    }
}
