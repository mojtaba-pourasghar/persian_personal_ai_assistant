package ir.alita.app.feature.voice

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Hearing
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material.icons.outlined.Replay
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ir.alita.app.util.fa
import ir.alita.core.designsystem.component.AlitaCard
import ir.alita.core.designsystem.component.AlitaTopBar
import ir.alita.core.designsystem.component.PrimaryButton
import ir.alita.core.designsystem.component.SectionHeader
import ir.alita.core.designsystem.component.VoiceOrb
import ir.alita.core.designsystem.theme.AlitaTheme
import ir.alita.core.domain.assistant.AssistantState

@Composable
fun VoiceSetupScreen(onBack: () -> Unit, onOpenModels: () -> Unit, vm: VoiceViewModel = hiltViewModel()) {
    val s by vm.enroll.collectAsStateWithLifecycle()
    val level by vm.level.collectAsStateWithLifecycle()
    androidx.compose.runtime.LaunchedEffect(Unit) { if (vm.speakerModelReady && !vm.hasProfile) vm.promptEnroll() }
    Scaffold(topBar = { AlitaTopBar("ثبت صدا", onBack = onBack) }) { pad ->
        Column(
            Modifier.fillMaxSize().padding(pad).padding(horizontal = 16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (!vm.speakerModelReady) {
                AlitaCard {
                    Text("مدل تشخیص هویت هنوز نصب نشده است.", style = MaterialTheme.typography.titleSmall)
                    Text("ابتدا مدل‌های آفلاین را از سرور دریافت کنید.", style = MaterialTheme.typography.bodySmall, color = AlitaTheme.colors.textSecondary)
                    OutlinedButton(onClick = onOpenModels, modifier = Modifier.padding(top = 8.dp)) { Text("رفتن به مدل‌ها") }
                }
                return@Column
            }
            val report = s.report
            if (report != null) {
                ResultCard(report.acceptedSamples, report.rejectedSamples, report.qualityScore, report.issues, onRestart = vm::restartEnrollment, onBack = onBack)
                return@Column
            }
            Text("بیایید صدای شما را ثبت کنیم", style = MaterialTheme.typography.headlineSmall)
            AlitaCard {
                Tip(Icons.Outlined.Lock, "فقط ویژگی‌های صدا (نه خود صدا) رمزگذاری‌شده روی همین گوشی ذخیره می‌شود.")
                Tip(Icons.Outlined.Hearing, "در اتاقی ساکت و با فاصله معمولی از گوشی صحبت کنید.")
                Tip(Icons.Outlined.RecordVoiceOver, "با لحن عادی خودتان بخوانید.")
            }
            Text("جمله ${(s.index + 1).fa()} از ${EnrollmentSentences.size.fa()}", style = MaterialTheme.typography.labelLarge)
            LinearProgressIndicator(progress = { s.samples.count { it.value.quality.ok } / EnrollmentSentences.size.toFloat() }, modifier = Modifier.fillMaxWidth())
            AlitaCard {
                Text(EnrollmentSentences[s.index], style = MaterialTheme.typography.headlineSmall)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                VoiceOrb(if (s.recording) AssistantState.Listening() else AssistantState.Idle, Modifier.size(150.dp), audioLevel = level)
            }
            s.samples[s.index]?.let { sample ->
                QualityRow(sample)
            }
            s.error?.let { Text(it, color = AlitaTheme.colors.warning, style = MaterialTheme.typography.bodySmall) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PrimaryButton(
                    if (s.recording) "در حال ضبط…" else if (s.samples.containsKey(s.index)) "ضبط دوباره" else "شروع ضبط",
                    onClick = vm::recordSentence, enabled = !s.recording, modifier = Modifier.weight(1f),
                    icon = if (s.samples.containsKey(s.index)) Icons.Outlined.Replay else Icons.Outlined.Mic,
                )
            }
            if (s.samples[s.index]?.quality?.ok == true && s.index < EnrollmentSentences.lastIndex) {
                OutlinedButton(onClick = vm::nextSentence, modifier = Modifier.fillMaxWidth()) { Text("جمله بعدی") }
            }
            SectionHeader("نمونه‌ها")
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                EnrollmentSentences.indices.forEach { i ->
                    val ok = s.samples[i]?.quality?.ok
                    FilterChip(selected = i == s.index, onClick = { vm.goTo(i) }, label = { Text((i + 1).fa()) }, leadingIcon = {
                        when (ok) {
                            true -> Icon(Icons.Outlined.CheckCircle, null, tint = AlitaTheme.colors.success, modifier = Modifier.size(16.dp))
                            false -> Icon(Icons.Outlined.ErrorOutline, null, tint = AlitaTheme.colors.warning, modifier = Modifier.size(16.dp))
                            null -> Unit
                        }
                    })
                }
            }
            val good = s.samples.count { it.value.quality.ok }
            PrimaryButton(
                if (s.saving) "در حال ساخت پروفایل…" else "ذخیره پروفایل (${good.fa()} نمونه سالم)",
                onClick = vm::saveProfile, enabled = good >= 5 && !s.saving && !s.recording,
            )
            Text("حداقل پنج نمونه سالم لازم است؛ هشت نمونه دقت بهتری می‌دهد.", style = MaterialTheme.typography.bodySmall, color = AlitaTheme.colors.textSecondary)
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
internal fun QualityRow(sample: Sample) {
    val q = sample.quality
    AlitaCard(borderColor = if (q.ok) AlitaTheme.colors.success.copy(alpha = 0.5f) else AlitaTheme.colors.warning.copy(alpha = 0.5f)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(if (q.ok) Icons.Outlined.CheckCircle else Icons.Outlined.ErrorOutline, null, tint = if (q.ok) AlitaTheme.colors.success else AlitaTheme.colors.warning)
            Spacer(Modifier.width(8.dp))
            Column {
                Text(if (q.ok) "کیفیت مناسب" else "کیفیت کافی نیست", style = MaterialTheme.typography.titleSmall)
                Text(
                    "نسبت سیگنال به نویز: ${q.snrDb.toInt().fa()} دسی‌بل • مدت: ${(sample.clip.durationMillis / 100 / 10.0)} ثانیه",
                    style = MaterialTheme.typography.bodySmall, color = AlitaTheme.colors.textSecondary,
                )
            }
        }
    }
}

@Composable
private fun ResultCard(accepted: Int, rejected: Int, quality: Float, issues: List<String>, onRestart: () -> Unit, onBack: () -> Unit) {
    val ok = accepted >= 3 && issues.none { it.contains("حداقل") }
    AlitaCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(if (ok) Icons.Outlined.CheckCircle else Icons.Outlined.ErrorOutline, null, tint = if (ok) AlitaTheme.colors.success else AlitaTheme.colors.danger, modifier = Modifier.size(36.dp))
            Spacer(Modifier.width(12.dp))
            Column {
                Text(if (ok) "پروفایل صوتی ساخته شد" else "پروفایل ساخته نشد", style = MaterialTheme.typography.titleLarge)
                Text("نمونه‌های پذیرفته: ${accepted.fa()} • ردشده: ${rejected.fa()}", style = MaterialTheme.typography.bodyMedium)
                if (ok) Text("یکپارچگی نمونه‌ها: ${(quality * 100).toInt().fa()}٪", style = MaterialTheme.typography.bodyMedium)
            }
        }
        issues.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall, color = AlitaTheme.colors.warning) }
    }
    if (ok) {
        Text("برای اطمینان از دقت، در «آموزش صدا» تست تشخیص هویت و ارزیابی FAR/FRR را انجام دهید.", style = MaterialTheme.typography.bodySmall, color = AlitaTheme.colors.textSecondary)
        PrimaryButton("تمام", onClick = onBack)
    }
    OutlinedButton(onClick = onRestart, modifier = Modifier.fillMaxWidth()) { Text("ثبت مجدد") }
}
