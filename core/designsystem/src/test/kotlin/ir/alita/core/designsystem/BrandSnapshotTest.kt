package ir.alita.core.designsystem

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.PhonelinkLock
import androidx.compose.material.icons.outlined.Replay
import androidx.compose.material.icons.outlined.WifiOff
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import ir.alita.core.designsystem.component.AlitaBackdrop
import ir.alita.core.designsystem.component.GlassButton
import ir.alita.core.designsystem.component.GradientButton
import ir.alita.core.designsystem.component.IconTile
import ir.alita.core.designsystem.component.LevelMeter
import ir.alita.core.designsystem.component.MicOrb
import ir.alita.core.designsystem.component.PhoneIllustration
import ir.alita.core.designsystem.component.StepDots
import ir.alita.core.designsystem.component.VoiceOrb
import ir.alita.core.designsystem.component.glass
import ir.alita.core.designsystem.theme.AlitaPalette
import ir.alita.core.designsystem.theme.AlitaTheme
import ir.alita.core.domain.assistant.AssistantState
import org.junit.Rule
import org.junit.Test

/** Brand screens rendered off-device, to compare against the Canva designs. */
class BrandSnapshotTest {
    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_6, maxPercentDifference = 0.1)

    @Test
    fun welcome() = paparazzi.snapshot {
        AlitaTheme {
            AlitaBackdrop {
                Column(Modifier.fillMaxSize().padding(22.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    Box(Modifier.fillMaxWidth().height(320.dp)) {
                        PhoneIllustration(Modifier.align(AbsoluteAlignment.TopRight).padding(top = 8.dp, end = 24.dp))
                        VoiceOrb(AssistantState.Idle, Modifier.size(250.dp).align(AbsoluteAlignment.CenterLeft))
                    }
                    Spacer(Modifier.height(28.dp))
                    Text("سلام، من آلیتا هستم", style = MaterialTheme.typography.headlineMedium, color = AlitaPalette.InkHigh)
                    Text("دستیار صوتی شخصی تو — کاملاً آفلاین و خصوصی", color = AlitaTheme.colors.textSecondary)
                    Spacer(Modifier.height(80.dp))
                    GradientButton("شروع", onClick = {})
                }
            }
        }
    }

    @Test
    fun privacyAndEnroll() = paparazzi.snapshot {
        AlitaTheme {
            AlitaBackdrop {
                Column(Modifier.fillMaxSize().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        IconTile(Icons.Outlined.WifiOff, "بدون اینترنت", Modifier.weight(1f).fillMaxHeight(), tint = AlitaPalette.Violet, badge = Icons.Outlined.Block)
                        IconTile(Icons.Outlined.Dns, "بدون سرور", Modifier.weight(1f).fillMaxHeight(), tint = AlitaPalette.Violet, badge = Icons.Outlined.Block)
                        IconTile(Icons.Outlined.PhonelinkLock, "اطلاعات فقط روی گوشی تو", Modifier.weight(1f).fillMaxHeight())
                    }
                    StepDots(8, 2)
                    Box(Modifier.fillMaxWidth().glass(RoundedCornerShape(18.dp)).padding(22.dp), contentAlignment = Alignment.Center) {
                        Text("سلام آلیتا، امروز هوا چطوره؟", style = MaterialTheme.typography.titleLarge, color = AlitaPalette.InkHigh, textAlign = TextAlign.Center)
                    }
                    MicOrb(0.6f, active = true)
                    Row(Modifier.fillMaxWidth().glass(RoundedCornerShape(18.dp)).padding(16.dp), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                        LevelMeter("حجم صدا: مناسب", Icons.Outlined.Mic, 0.8f, AlitaPalette.Green, Modifier.weight(1f))
                        LevelMeter("نویز محیط: کم", Icons.Outlined.GraphicEq, 0.3f, AlitaPalette.Green, Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        GradientButton("بعدی", onClick = {}, modifier = Modifier.weight(1.4f))
                        GlassButton("تکرار", onClick = {}, icon = Icons.Outlined.Replay, modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}
