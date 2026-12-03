package ir.alita.app.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Hearing
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.PeopleOutline
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ir.alita.app.util.fa
import ir.alita.core.designsystem.component.AlitaCard
import ir.alita.core.designsystem.component.AlitaTopBar
import ir.alita.core.designsystem.component.NotAvailableYetNotice
import ir.alita.core.designsystem.component.SectionHeader
import ir.alita.core.designsystem.component.SwitchRow
import ir.alita.core.designsystem.theme.AlitaTheme
import ir.alita.core.domain.settings.ListeningMode
import ir.alita.core.domain.settings.NoiseEngine
import ir.alita.core.domain.settings.UnknownSpeakerBehavior
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AssistantSettingsScreen(onBack: () -> Unit, vm: AssistantSettingsViewModel = hiltViewModel()) {
    val s by vm.settings.collectAsStateWithLifecycle()
    val missing by vm.missingEngines.collectAsStateWithLifecycle()
    val ttsName by vm.ttsName.collectAsStateWithLifecycle()
    Scaffold(topBar = { AlitaTopBar("تنظیمات دستیار", "تجربه آلیتا را مطابق نیاز خود تنظیم کنید.", onBack = onBack) }) { pad ->
        val settings = s ?: return@Scaffold
        Column(
            Modifier.fillMaxSize().padding(pad).padding(horizontal = 16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            SectionHeader("گوش‌به‌زنگی", Icons.Outlined.Hearing)
            AlitaCard {
                if (missing.isNotEmpty()) {
                    Text("پیش‌نیازهای باقی‌مانده: " + missing.joinToString("، "), style = MaterialTheme.typography.bodySmall, color = AlitaTheme.colors.warning)
                }
                SwitchRow(
                    "گوش‌به‌زنگی همیشه فعال",
                    settings.listeningEnabled,
                    { v -> vm.update { it.copy(listeningEnabled = v) } },
                    subtitle = "با اعلان دائمی و قابل توقف. هیچ ضبط مخفی انجام نمی‌شود.",
                )
                Text("حالت گوش‌به‌زنگی", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ListeningMode.entries.forEach { mode ->
                        FilterChip(
                            selected = settings.listeningMode == mode,
                            onClick = { vm.update { it.copy(listeningMode = mode) } },
                            label = { Text(mode.label) },
                        )
                    }
                }
                SwitchRow(
                    "توقف در باتری کم",
                    settings.stopOnLowBattery,
                    { v -> vm.update { it.copy(stopOnLowBattery = v) } },
                    subtitle = "زیر ${settings.lowBatteryPercent.fa()}٪",
                )
            }

            SectionHeader("صدا و گفتار", Icons.Outlined.RecordVoiceOver)
            AlitaCard {
                LabeledSlider("سرعت گفتار", settings.ttsRate, 0.5f..2f) { v -> vm.update { it.copy(ttsRate = v) } }
                LabeledSlider("بلندی صدا", settings.ttsVolume, 0f..1f) { v -> vm.update { it.copy(ttsVolume = v) } }
                SwitchRow("پاسخ‌های کوتاه", settings.shortReplies, { v -> vm.update { it.copy(shortReplies = v) } })
                Text("موتور صدا: " + (ttsName ?: "صدای فارسی آفلاین در دسترس نیست — مدل صدای آلیتا را از بخش مدل‌ها دریافت کنید."), style = MaterialTheme.typography.bodySmall, color = AlitaTheme.colors.textSecondary)
                androidx.compose.material3.OutlinedButton(onClick = vm::playSample, enabled = ttsName != null) { Text("پخش نمونه") }
            }

            SectionHeader("پردازش صوت", Icons.Outlined.GraphicEq)
            AlitaCard {
                SwitchRow(
                    "حذف خودکار نویز", settings.noiseSuppression, { v -> vm.update { it.copy(noiseSuppression = v) } },
                    subtitle = "نویز ثابت محیط (پنکه، کولر، خیابان) را خودکار یاد می‌گیرم و حذف می‌کنم.",
                )
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Text("موتور پردازش", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    SingleChoiceSegmentedButtonRow {
                        NoiseEngine.entries.forEachIndexed { i, e ->
                            SegmentedButton(
                                selected = settings.noiseEngine == e,
                                onClick = { vm.update { it.copy(noiseEngine = e) } },
                                shape = SegmentedButtonDefaults.itemShape(i, NoiseEngine.entries.size),
                                enabled = settings.noiseSuppression,
                            ) { Text(e.label) }
                        }
                    }
                }
                SwitchRow("حذف اکو", settings.echoCancellation, { v -> vm.update { it.copy(echoCancellation = v) } })
                SwitchRow(
                    "تنظیم خودکار بلندی صدا", settings.autoGain, { v -> vm.update { it.copy(autoGain = v) } },
                    subtitle = "خودم بلندی صدای تو را دنبال می‌کنم: صدای آهسته را تقویت می‌کنم و صدای بلند را دست نمی‌زنم.",
                )
                SwitchRow(
                    "نمایش متن تشخیص‌داده‌شده",
                    settings.showTranscript,
                    { v -> vm.update { it.copy(showTranscript = v) } },
                    subtitle = "هر جمله‌ای که می‌شنوم را در صفحه اصلی می‌نویسم تا ببینی درست فهمیده‌ام یا نه.",
                )
                SwitchRow(
                    "کمک گرفتن از سرور هوش مصنوعی",
                    settings.cloudBrain,
                    { v -> vm.update { it.copy(cloudBrain = v) } },
                    subtitle = "اگر جمله‌ای را خودم نفهمم، فقط همان جمله را به سرور شخصی تو می‌فرستم و جواب درست را یاد می‌گیرم تا دفعه‌ی بعد بدون اینترنت انجامش بدهم. مخاطبین و صدای تو هیچ‌وقت از گوشی خارج نمی‌شوند.",
                )
            }

            SectionHeader("رفتار با صدای ناشناس", Icons.Outlined.PeopleOutline)
            AlitaCard {
                UnknownSpeakerBehavior.entries.forEach { b ->
                    Row(
                        Modifier.fillMaxWidth().selectable(
                            selected = settings.unknownSpeakerBehavior == b,
                            onClick = { vm.update { it.copy(unknownSpeakerBehavior = b) } },
                        ),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = settings.unknownSpeakerBehavior == b, onClick = null)
                        Text(b.label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(start = 8.dp))
                    }
                }
                Text(
                    "در هر دو حالت، فرمان افراد دیگر اجرا نمی‌شود و اطلاعات شخصی شما گفته نمی‌شود.",
                    style = MaterialTheme.typography.bodySmall,
                    color = AlitaTheme.colors.textSecondary,
                )
            }

            SectionHeader("زبان", Icons.Outlined.Language)
            AlitaCard {
                InfoRow("زبان و لهجه", "فارسی (ایران)")
                InfoRow("عبارت بیدارباش", settings.wakePhrase)
            }
            androidx.compose.foundation.layout.Spacer(Modifier.padding(12.dp))
        }
    }
}

@Composable
private fun LabeledSlider(label: String, value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit) {
    // Local state while dragging; persisted once when the drag ends.
    var local by remember(value) { mutableFloatStateOf(value) }
    Column {
        Row(Modifier.fillMaxWidth()) {
            Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Text("${(local * 100).roundToInt().fa()}٪", style = MaterialTheme.typography.labelMedium, color = AlitaTheme.colors.textSecondary)
        }
        Slider(value = local, onValueChange = { local = it }, onValueChangeFinished = { onChange(local) }, valueRange = range)
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.bodyMedium, color = AlitaTheme.colors.textSecondary)
    }
}
