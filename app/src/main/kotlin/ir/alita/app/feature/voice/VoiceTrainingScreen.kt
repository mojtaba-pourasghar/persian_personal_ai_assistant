package ir.alita.app.feature.voice

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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
import kotlin.math.roundToInt

private fun pct(v: Double) = if (v.isNaN()) "—" else "${(v * 1000).roundToInt() / 10.0}٪"

@Composable
fun VoiceTrainingScreen(onBack: () -> Unit, vm: VoiceViewModel = hiltViewModel()) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    Scaffold(topBar = { AlitaTopBar("آموزش صدا", onBack = onBack) }) { pad ->
        Column(Modifier.fillMaxSize().padding(pad)) {
            TabRow(selectedTabIndex = tab) {
                listOf("عبارت بیدارباش", "تست هویت", "ارزیابی FAR/FRR").forEachIndexed { i, t -> Tab(tab == i, { tab = i }, text = { Text(t) }) }
            }
            Column(
                Modifier.fillMaxSize().padding(horizontal = 16.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Spacer(Modifier.height(4.dp))
                when (tab) {
                    0 -> WakeTab(vm)
                    1 -> SpeakerTab(vm)
                    else -> EvalTab(vm)
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WakeTab(vm: VoiceViewModel) {
    val s by vm.wakeState.collectAsStateWithLifecycle()
    val level by vm.level.collectAsStateWithLifecycle()
    val sens by vm.sensitivity.collectAsStateWithLifecycle()
    androidx.compose.runtime.LaunchedEffect(Unit) { if (vm.hasProfile && !vm.wakeReady) vm.promptWake() }
    AlitaCard {
        Text("«سلام آلیتا»", style = MaterialTheme.typography.headlineSmall)
        Text(
            "عبارت را حدود ۱۰ بار با لحن‌های کمی متفاوت بگویید. آلیتا الگوی صدای شما را می‌سازد (بدون دانلود مدل). " +
                "پس از آن، تشخیص با سه مرحله انجام می‌شود: الگوی شخصی، تأیید متنی و تشخیص هویت.",
            style = MaterialTheme.typography.bodySmall, color = AlitaTheme.colors.textSecondary,
        )
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
        VoiceOrb(if (s.recording) AssistantState.Listening() else if (s.testDetected == true) AssistantState.WakeDetected else AssistantState.Idle, Modifier.size(130.dp), audioLevel = level)
    }
    Text("نمونه‌ها: ${s.samples.size.fa()} از ۱۰", style = MaterialTheme.typography.labelLarge)
    LinearProgressIndicator(progress = { (s.samples.size / 10f).coerceAtMost(1f) }, modifier = Modifier.fillMaxWidth())
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        s.samples.forEachIndexed { i, _ ->
            InputChip(selected = i in s.rejected, onClick = { vm.removeWakeSample(i) }, label = { Text((i + 1).fa()) }, trailingIcon = { Icon(Icons.Outlined.Close, "حذف", Modifier.size(14.dp)) })
        }
    }
    PrimaryButton(if (s.recording) "در حال ضبط…" else "ضبط «سلام آلیتا»", onClick = vm::recordWake, enabled = !s.recording, icon = Icons.Outlined.Mic)
    FilledTonalButton(onClick = vm::trainWake, enabled = s.samples.size >= 5 && !s.recording, modifier = Modifier.fillMaxWidth()) {
        Text("ساخت مدل بیدارباش")
    }
    s.trainedCount?.let { Text("مدل با ${it.fa()} نمونه ساخته شد.", color = AlitaTheme.colors.success) }
    s.error?.let { Text(it, color = AlitaTheme.colors.warning, style = MaterialTheme.typography.bodySmall) }

    SectionHeader("حساسیت")
    var local by remember(sens) { mutableFloatStateOf(sens) }
    Slider(local, { local = it }, onValueChangeFinished = { vm.setSensitivity(local) })
    Row(Modifier.fillMaxWidth()) {
        Text("کم (هشدار اشتباه کمتر)", style = MaterialTheme.typography.labelSmall, color = AlitaTheme.colors.textSecondary, modifier = Modifier.weight(1f))
        Text("زیاد (از دست رفتن کمتر)", style = MaterialTheme.typography.labelSmall, color = AlitaTheme.colors.textSecondary)
    }
    SectionHeader("تست زنده")
    OutlinedButton(onClick = vm::testWake, enabled = vm.wakeReady && !s.recording, modifier = Modifier.fillMaxWidth()) { Text("بگو «سلام آلیتا» و تست کن") }
    s.testScore?.let { score ->
        AlitaCard(borderColor = if (s.testDetected == true) AlitaTheme.colors.success else AlitaTheme.colors.danger) {
            Text(if (s.testDetected == true) "تشخیص داده شد ✓" else "تشخیص داده نشد", style = MaterialTheme.typography.titleMedium)
            LinearProgressIndicator(progress = { score }, modifier = Modifier.fillMaxWidth().padding(top = 6.dp))
            Text("امتیاز: ${(score * 100).roundToInt().fa()}٪", style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun SpeakerTab(vm: VoiceViewModel) {
    val s by vm.speaker.collectAsStateWithLifecycle()
    val thr by vm.threshold.collectAsStateWithLifecycle()
    val level by vm.level.collectAsStateWithLifecycle()
    if (!vm.hasProfile) {
        AlitaCard { Text("ابتدا در «ثبت صدا» پروفایل صوتی بسازید.") }
        return
    }
    Text("یک جمله دلخواه بگویید تا شباهت آن با پروفایل شما سنجیده شود.", style = MaterialTheme.typography.bodyMedium)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
        VoiceOrb(if (s.recording) AssistantState.VerifyingSpeaker else AssistantState.Idle, Modifier.size(130.dp), audioLevel = level)
    }
    PrimaryButton(if (s.recording) "در حال ضبط…" else "شروع تست", onClick = vm::testSpeaker, enabled = !s.recording, icon = Icons.Outlined.Mic)
    s.score?.let { score ->
        AlitaCard(borderColor = if (s.accepted == true) AlitaTheme.colors.success else AlitaTheme.colors.danger) {
            Text(if (s.accepted == true) "پذیرفته شد (ACCEPT)" else "رد شد (REJECT)", style = MaterialTheme.typography.titleMedium,
                color = if (s.accepted == true) AlitaTheme.colors.success else AlitaTheme.colors.danger)
            LinearProgressIndicator(progress = { score.coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth().padding(top = 6.dp))
            Text("شباهت: ${(score * 100).roundToInt().fa()}٪ • آستانه: ${(thr * 100).roundToInt().fa()}٪", style = MaterialTheme.typography.labelSmall)
        }
    }
    s.error?.let { Text(it, color = AlitaTheme.colors.warning) }
}

@Composable
private fun EvalTab(vm: VoiceViewModel) {
    val s by vm.eval.collectAsStateWithLifecycle()
    val last by vm.latestEval.collectAsStateWithLifecycle()
    if (!vm.hasProfile) {
        AlitaCard { Text("ابتدا در «ثبت صدا» پروفایل صوتی بسازید.") }
        return
    }
    AlitaCard {
        Text("ارزیابی واقعی روی همین گوشی", style = MaterialTheme.typography.titleSmall)
        Text(
            "۱) خودتان حداقل ۱۰ بار جمله‌های مختلف بگویید. ۲) از چند نفر دیگر بخواهید (یا صدای ضبط‌شده دیگران را پخش کنید) حداقل ۱۰ بار صحبت کنند. " +
                "سپس نرخ پذیرش اشتباه (FAR) و رد اشتباه (FRR) از همین آزمایش‌ها محاسبه می‌شود؛ هیچ عددی فرضی نیست.",
            style = MaterialTheme.typography.bodySmall, color = AlitaTheme.colors.textSecondary,
        )
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilledTonalButton(onClick = { vm.recordTrial(true) }, enabled = !s.recording, modifier = Modifier.weight(1f)) { Text("صاحب گوشی (${s.genuine.size.fa()})") }
        FilledTonalButton(onClick = { vm.recordTrial(false) }, enabled = !s.recording, modifier = Modifier.weight(1f)) { Text("فرد دیگر (${s.impostor.size.fa()})") }
    }
    if (s.recording) Text("در حال ضبط…", color = AlitaTheme.colors.accent)
    PrimaryButton("محاسبه FAR / FRR", onClick = vm::computeEvaluation, enabled = s.genuine.size >= 3 && s.impostor.size >= 3 && !s.recording)
    s.error?.let { Text(it, color = AlitaTheme.colors.warning) }
    s.report?.let { r ->
        AlitaCard {
            Text("نتیجه (${r.genuineTrials.fa()} آزمایش صاحب، ${r.impostorTrials.fa()} آزمایش دیگران)", style = MaterialTheme.typography.titleSmall)
            Text("در آستانه فعلی ${(r.atThreshold.threshold * 100).roundToInt().fa()}٪: FAR = ${pct(r.atThreshold.far)} • FRR = ${pct(r.atThreshold.frr)}")
            Text("نرخ خطای برابر (EER) = ${pct(r.eer)} در آستانه ${(r.eerThreshold * 100).roundToInt().fa()}٪")
            OutlinedButton(onClick = vm::applyEerThreshold, modifier = Modifier.padding(top = 6.dp)) { Text("استفاده از آستانه EER") }
            Text(
                "برای امنیت بیشتر آستانه را کمی بالاتر از EER بگذارید. یادآوری: تشخیص صدا جلوی پخش صدای ضبط‌شده را نمی‌گیرد؛ عملیات حساس همیشه با اثر انگشت/قفل صفحه تأیید می‌شود.",
                style = MaterialTheme.typography.bodySmall, color = AlitaTheme.colors.textSecondary,
            )
        }
        OutlinedButton(onClick = vm::resetEvaluation, modifier = Modifier.fillMaxWidth()) { Text("ارزیابی جدید") }
    }
    last?.let { e ->
        SectionHeader("آخرین ارزیابی ذخیره‌شده")
        AlitaCard {
            Text("FAR = ${pct(e.far)} • FRR = ${pct(e.frr)} • EER = ${pct(e.eer)}")
            Text("${e.genuineTrials.fa()} آزمایش صاحب گوشی، ${e.impostorTrials.fa()} آزمایش دیگران", style = MaterialTheme.typography.bodySmall, color = AlitaTheme.colors.textSecondary)
        }
    }
}
