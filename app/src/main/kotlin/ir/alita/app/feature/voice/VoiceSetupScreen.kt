package ir.alita.app.feature.voice

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.MicOff
import androidx.compose.material3.IconButton
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import ir.alita.core.designsystem.component.BrandHeader
import ir.alita.core.designsystem.component.GlassButton
import ir.alita.core.designsystem.component.GradientButton
import ir.alita.core.designsystem.component.IconTile
import ir.alita.core.designsystem.component.LevelMeter
import ir.alita.core.designsystem.component.MicOrb
import ir.alita.core.designsystem.component.StepDots
import ir.alita.core.designsystem.component.TickPill
import ir.alita.core.designsystem.component.glass
import ir.alita.core.designsystem.theme.AlitaPalette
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
    var started by rememberSaveable { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(Unit) { if (vm.speakerModelReady && !vm.hasProfile) vm.promptEnroll() }
    Column(
        Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = 20.dp).verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(Modifier.fillMaxWidth().padding(top = 8.dp)) {
            BrandHeader(if (s.report != null || !started) "دستیار صوتی آفلاین" else "ثبت صدای شما")
            IconButton(onClick = onBack, modifier = Modifier.align(Alignment.CenterStart)) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, "بازگشت")
            }
        }
        val report = s.report
        when {
            !vm.speakerModelReady -> {
                MicOrb(0f, active = false)
                Text("اطلاعات اولیه هنوز در حال دریافت است", style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
                Text(
                    "آلیتا آن را خودکار دریافت می‌کند. وقتی آماده شد، همین‌جا صدای شما را ثبت می‌کنیم.",
                    style = MaterialTheme.typography.bodyMedium, color = AlitaTheme.colors.textSecondary, textAlign = TextAlign.Center,
                )
                GlassButton("مشاهده وضعیت دریافت", onClick = onOpenModels)
            }
            report != null -> ResultCard(s, report.acceptedSamples, report.qualityScore, report.issues, onRestart = { vm.restartEnrollment(); started = true }, onBack = onBack)
            !started && s.samples.isEmpty() -> EnrollIntro(onStart = { started = true })
            else -> EnrollStep(s, level, vm)
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun EnrollIntro(onStart: () -> Unit) {
    Text("بیایید صدای شما را ثبت کنیم", style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
    Text(
        "پروفایل صوتی شما به صورت رمزنگاری‌شده فقط در دستگاه شما ذخیره می‌شود.",
        style = MaterialTheme.typography.bodyMedium, color = AlitaTheme.colors.textSecondary, textAlign = TextAlign.Center,
    )
    MicOrb(0.2f, active = false)
    TickPill("کاملاً آفلاین و خصوصی", color = AlitaTheme.colors.success)
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        IconTile(Icons.Outlined.MicOff, "در اتاقی آرام باشید", Modifier.weight(1f).fillMaxHeight(), tint = AlitaPalette.Violet)
        IconTile(Icons.Outlined.RecordVoiceOver, "با فاصله‌ی معمول صحبت کنید", Modifier.weight(1f).fillMaxHeight())
    }
    GradientButton("ادامه", onClick = onStart)
}

@Composable
private fun EnrollStep(s: EnrollState, level: Float, vm: VoiceViewModel) {
    val good = s.samples.count { it.value.quality.ok }
    val total = EnrollmentSentences.size
    StepDots(total, done = s.index)
    Text("جمله ${(s.index + 1).fa()} از ${total.fa()}", style = MaterialTheme.typography.labelMedium, color = AlitaTheme.colors.textSecondary)
    Box(Modifier.fillMaxWidth().glass(RoundedCornerShape(18.dp)).padding(vertical = 22.dp, horizontal = 16.dp), contentAlignment = Alignment.Center) {
        Text(EnrollmentSentences[s.index], style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
    }
    MicOrb(level, active = s.recording, onClick = { if (!s.recording) vm.recordSentence() })
    val sample = s.samples[s.index]
    Text(
        when {
            s.recording -> "در حال ضبط…"
            sample == null -> "روی میکروفون بزنید و جمله را بخوانید"
            sample.quality.ok -> "عالی بود"
            else -> s.error ?: "دوباره امتحان کنید"
        },
        style = MaterialTheme.typography.bodySmall,
        color = if (sample != null && !sample.quality.ok && !s.recording) AlitaTheme.colors.warning else AlitaTheme.colors.textSecondary,
        textAlign = TextAlign.Center,
    )
    // Real measurements of the last take (or the live level while recording).
    val volume = if (s.recording) level else sample?.let { ((it.quality.levelDbfs + 45.0) / 39.0).toFloat().coerceIn(0f, 1f) } ?: 0f
    val noise = sample?.let { (1f - (it.quality.snrDb / 30.0).toFloat()).coerceIn(0f, 1f) } ?: 0f
    Row(Modifier.fillMaxWidth().glass(RoundedCornerShape(18.dp)).padding(16.dp), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
        LevelMeter(
            "حجم صدا: " + when { volume == 0f -> "—"; volume < 0.3f -> "کم"; volume > 0.92f -> "زیاد"; else -> "مناسب" },
            Icons.Outlined.Mic, volume, AlitaPalette.Green, Modifier.weight(1f),
        )
        LevelMeter(
            "نویز محیط: " + when { sample == null -> "—"; noise < 0.4f -> "کم"; noise < 0.7f -> "متوسط"; else -> "زیاد" },
            Icons.Outlined.GraphicEq, noise, if (noise < 0.7f) AlitaPalette.Green else AlitaPalette.Amber, Modifier.weight(1f),
        )
    }
    val last = s.index == EnrollmentSentences.lastIndex
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        GradientButton(
            text = when { s.saving -> "در حال ساخت…"; last || good >= total -> "ذخیره پروفایل"; else -> "بعدی" },
            onClick = { if (last) vm.saveProfile() else vm.nextSentence() },
            enabled = !s.recording && !s.saving && if (last) good >= 5 else sample?.quality?.ok == true,
            icon = if (last) null else Icons.AutoMirrored.Filled.ArrowBack,
            modifier = Modifier.weight(1.4f),
        )
        GlassButton("تکرار", onClick = vm::recordSentence, icon = Icons.Outlined.Replay, enabled = !s.recording, modifier = Modifier.weight(1f))
    }
    if (last && good < 5) {
        Text("حداقل پنج نمونه سالم لازم است (${good.fa()} از ۵).", style = MaterialTheme.typography.bodySmall, color = AlitaTheme.colors.warning)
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
private fun ResultCard(s: EnrollState, accepted: Int, quality: Float, issues: List<String>, onRestart: () -> Unit, onBack: () -> Unit) {
    val ok = accepted >= 3 && issues.none { it.contains("حداقل") }
    Text(if (ok) "پروفایل صوتی شما آماده است" else "پروفایل ساخته نشد", style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
    Text(
        if (ok) "صدای شما با موفقیت تحلیل و ذخیره‌سازی شد." else "چند نمونه را دوباره و در محیطی آرام‌تر ضبط کنید.",
        style = MaterialTheme.typography.bodyMedium, color = AlitaTheme.colors.textSecondary, textAlign = TextAlign.Center,
    )
    val accent = if (ok) AlitaPalette.Green else AlitaPalette.Coral
    Row(
        Modifier.fillMaxWidth().glass(RoundedCornerShape(18.dp), edge = Brush.verticalGradient(listOf(accent.copy(alpha = 0.7f), accent.copy(alpha = 0.3f)))).padding(18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("کیفیت پروفایل: ${(quality * 100).toInt().fa()}٪", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(6.dp))
            Text(
                if (ok) "صدای شما واضح و طبیعی است" else "نمونه‌ها کافی نبودند",
                style = MaterialTheme.typography.bodySmall, color = AlitaTheme.colors.textSecondary,
            )
        }
        Box(Modifier.size(84.dp).clip(CircleShape).border(3.dp, accent, CircleShape).background(accent.copy(alpha = 0.08f)), contentAlignment = Alignment.Center) {
            Icon(Icons.Outlined.GraphicEq, null, tint = accent, modifier = Modifier.size(40.dp))
        }
    }
    issues.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall, color = AlitaTheme.colors.warning, modifier = Modifier.fillMaxWidth()) }
    Text("نمونه‌های ضبط شده", style = MaterialTheme.typography.titleSmall, modifier = Modifier.fillMaxWidth())
    s.samples.toSortedMap().forEach { (i, sample) ->
        Row(Modifier.fillMaxWidth().glass(RoundedCornerShape(14.dp)).padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("نمونه ${(i + 1).fa()}", style = MaterialTheme.typography.titleSmall)
                Text(if (sample.quality.ok) "با موفقیت ضبط شد." else "کیفیت کافی نداشت.", style = MaterialTheme.typography.bodySmall, color = AlitaTheme.colors.textSecondary)
            }
            Icon(
                if (sample.quality.ok) Icons.Filled.CheckCircle else Icons.Outlined.ErrorOutline, null,
                tint = if (sample.quality.ok) AlitaPalette.Green else AlitaPalette.Amber,
            )
        }
    }
    Row(Modifier.fillMaxWidth().glass(RoundedCornerShape(14.dp)).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("کاملاً آفلاین و خصوصی", style = MaterialTheme.typography.titleSmall)
            Text("پروفایل شما فقط در دستگاه شما ذخیره می‌شود.", style = MaterialTheme.typography.bodySmall, color = AlitaTheme.colors.textSecondary)
        }
        Icon(Icons.Filled.Lock, null, tint = AlitaPalette.Aqua, modifier = Modifier.size(28.dp))
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        if (ok) GradientButton("تمام", onClick = onBack, modifier = Modifier.weight(1f))
        GlassButton("ثبت مجدد", onClick = onRestart, color = Color(0xFF9B7FFF), modifier = Modifier.weight(1f))
    }
}
