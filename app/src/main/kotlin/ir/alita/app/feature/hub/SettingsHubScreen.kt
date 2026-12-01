package ir.alita.app.feature.hub

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Hearing
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import ir.alita.app.navigation.Routes
import ir.alita.core.designsystem.component.AlitaCard
import ir.alita.core.designsystem.component.AlitaTopBar
import ir.alita.core.designsystem.theme.AlitaTheme

private data class HubItem(val icon: ImageVector, val title: String, val subtitle: String, val route: String)

private val items = listOf(
    HubItem(Icons.Outlined.Tune, "تنظیمات دستیار", "گوش‌به‌زنگی، صدا، پردازش صوت", Routes.SETTINGS),
    HubItem(Icons.Outlined.CloudDownload, "مدل‌های آفلاین", "دریافت یک‌باره از سرور، نصب، به‌روزرسانی", Routes.MODELS),
    HubItem(Icons.Outlined.RecordVoiceOver, "ثبت صدا", "ساخت پروفایل صوتی صاحب گوشی", Routes.VOICE_SETUP),
    HubItem(Icons.Outlined.Hearing, "آموزش صدا", "عبارت بیدارباش و تست تشخیص هویت", Routes.VOICE_TRAINING),
    HubItem(Icons.Outlined.Apps, "مهارت‌ها و دسترسی برنامه‌ها", "عملیات مجاز در هر برنامه", Routes.SKILLS),
    HubItem(Icons.Outlined.Security, "امنیت و حریم خصوصی", "تأیید عملیات حساس، حذف اطلاعات", Routes.SECURITY),
    HubItem(Icons.Outlined.BarChart, "آمار استفاده", "فرمان‌ها و نتایج اجرا", Routes.STATS),
    HubItem(Icons.Outlined.Memory, "بررسی قابلیت‌های دستگاه", "STT، TTS، حذف نویز سخت‌افزاری", Routes.DEVICE_CHECK),
)

@Composable
fun SettingsHubScreen(onBack: () -> Unit, onNavigate: (String) -> Unit) {
    Scaffold(topBar = { AlitaTopBar("تنظیمات", onBack = onBack) }) { pad ->
        LazyColumn(
            Modifier.fillMaxSize().padding(pad).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(items) { item ->
                AlitaCard(onClick = { onNavigate(item.route) }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(item.icon, null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(14.dp))
                        androidx.compose.foundation.layout.Column(Modifier.weight(1f)) {
                            Text(item.title, style = MaterialTheme.typography.titleSmall)
                            Text(item.subtitle, style = MaterialTheme.typography.bodySmall, color = AlitaTheme.colors.textSecondary)
                        }
                        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, tint = AlitaTheme.colors.textSecondary)
                    }
                }
            }
            item {
                Spacer(Modifier.width(1.dp))
                Text(
                    "نسخه ۰.۲ — آزمایشی",
                    style = MaterialTheme.typography.bodySmall,
                    color = AlitaTheme.colors.textSecondary,
                    modifier = Modifier.padding(vertical = 16.dp),
                )
                Icon(Icons.Outlined.GraphicEq, null, tint = AlitaTheme.colors.textSecondary)
            }
        }
    }
}
