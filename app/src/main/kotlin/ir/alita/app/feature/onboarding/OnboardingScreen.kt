package ir.alita.app.feature.onboarding

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.outlined.BatteryStd
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PhonelinkLock
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.ToggleOn
import androidx.compose.material.icons.outlined.WifiOff
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import ir.alita.core.designsystem.component.GlassButton
import ir.alita.core.designsystem.component.GradientButton
import ir.alita.core.designsystem.component.HeroGlow
import ir.alita.core.designsystem.component.IconTile
import ir.alita.core.designsystem.component.IconWell
import ir.alita.core.designsystem.component.PhoneIllustration
import ir.alita.core.designsystem.component.PillAction
import ir.alita.core.designsystem.component.TickPill
import ir.alita.core.designsystem.component.glass
import ir.alita.core.designsystem.theme.AlitaPalette
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccessibilityNew
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Contacts
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.Sms
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ir.alita.app.util.fa
import ir.alita.core.designsystem.component.AlitaCard
import ir.alita.core.designsystem.component.PrimaryButton
import ir.alita.core.designsystem.component.VoiceOrb
import ir.alita.core.designsystem.theme.AlitaTheme
import ir.alita.core.domain.assistant.AssistantState
import ir.alita.core.platform.AlitaPermission
import ir.alita.core.platform.CapabilityStatus
import ir.alita.core.platform.GrantState

private const val STEP_COUNT = 5
private const val STEP_DEVICE_CHECK = 3

@Composable
fun OnboardingScreen(
    onFinished: () -> Unit,
    startAtDeviceCheck: Boolean = false,
    vm: OnboardingViewModel = hiltViewModel(),
) {
    var step by rememberSaveable { mutableIntStateOf(if (startAtDeviceCheck) STEP_DEVICE_CHECK else 0) }
    val next: () -> Unit = {
        when {
            startAtDeviceCheck -> onFinished()
            step < STEP_COUNT - 1 -> step++
            else -> vm.finish(onFinished)
        }
    }
    Column(
        Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = 22.dp, vertical = 12.dp),
    ) {
        Box(Modifier.weight(1f).fillMaxWidth()) {
            AnimatedContent(step, label = "onboarding") { s ->
                when (s) {
                    0 -> WelcomeStep(onSpeak = vm::speakWelcome)
                    1 -> PrivacyStep()
                    2 -> PermissionsStep(vm)
                    3 -> DeviceCheckStep(vm)
                    else -> BatteryStep(vm)
                }
            }
        }
        if (!startAtDeviceCheck) StepIndicator(step)
        Spacer(Modifier.height(10.dp))
        GradientButton(
            text = when {
                startAtDeviceCheck -> "بازگشت"
                step == 0 -> "شروع"
                step == STEP_COUNT - 1 -> "ورود به آلیتا"
                else -> "ادامه"
            },
            onClick = next,
        )
        if (!startAtDeviceCheck && step in 1 until STEP_COUNT) {
            TextButton(onClick = { step-- }, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                Text("قبلی", color = AlitaTheme.colors.textSecondary)
            }
        } else {
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun StepIndicator(step: Int) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.Center) {
        repeat(STEP_COUNT) { i ->
            Box(
                Modifier
                    .padding(horizontal = 3.dp)
                    .size(width = if (i == step) 22.dp else 6.dp, height = 6.dp)
                    .clip(CircleShape)
                    .background(if (i == step) AlitaPalette.Violet else AlitaPalette.NightOutline),
            )
        }
    }
}

@Composable
private fun Title(text: String) =
    Text(text, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())

@Composable
private fun Lead(text: String) =
    Text(text, style = MaterialTheme.typography.bodyMedium, color = AlitaTheme.colors.textSecondary, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())

@Composable
private fun WelcomeStep(onSpeak: () -> Unit) {
    LaunchedEffect(Unit) { onSpeak() }
    Column(
        Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        // Hero: the orb with the locked, offline phone leaning behind it (as in the design).
        Box(Modifier.fillMaxWidth().height(320.dp)) {
            PhoneIllustration(Modifier.align(AbsoluteAlignment.TopRight).padding(top = 8.dp, end = 24.dp))
            VoiceOrb(AssistantState.Idle, Modifier.size(250.dp).align(AbsoluteAlignment.CenterLeft).padding(start = 8.dp))
        }
        Spacer(Modifier.height(28.dp))
        Title("سلام، من آلیتا هستم")
        Spacer(Modifier.height(10.dp))
        Lead("دستیار صوتی شخصی تو — کاملاً آفلاین و خصوصی")
    }
}

@Composable
private fun PrivacyStep() {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically),
    ) {
        OrbDome(Modifier.fillMaxWidth().height(230.dp))
        Title("حریم خصوصی تو، اولویت ماست")
        Lead("آلیتا کاملاً روی گوشی تو کار می‌کند.\nساده، امن و بدون نیاز به اینترنت.")
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            IconTile(Icons.Outlined.WifiOff, "بدون اینترنت", Modifier.weight(1f).fillMaxHeight(), tint = AlitaPalette.Violet, badge = Icons.Outlined.Block)
            IconTile(Icons.Outlined.Dns, "بدون سرور", Modifier.weight(1f).fillMaxHeight(), tint = AlitaPalette.Violet, badge = Icons.Outlined.Block)
            IconTile(Icons.Outlined.PhonelinkLock, "اطلاعات فقط روی گوشی تو", Modifier.weight(1f).fillMaxHeight())
        }
        Text(
            "اینترنت فقط یک بار برای دریافت اطلاعات اولیه لازم است؛ هیچ صدا یا متنی از گوشی خارج نمی‌شود.",
            style = MaterialTheme.typography.bodySmall, color = AlitaTheme.colors.textSecondary, textAlign = TextAlign.Center,
        )
    }
}

/** The orb under a glass dome standing on a glowing platform (privacy design). */
@Composable
private fun OrbDome(modifier: Modifier) {
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width; val h = size.height
            val baseY = h * 0.86f
            val r = h * 0.78f
            val c = Offset(w / 2, baseY)
            // Dome glass and rim
            drawArc(
                Brush.verticalGradient(listOf(AlitaPalette.Aqua.copy(alpha = 0.10f), AlitaPalette.Violet.copy(alpha = 0.18f)), baseY - r, baseY),
                180f, 180f, useCenter = true, topLeft = Offset(c.x - r, c.y - r), size = Size(r * 2, r * 2),
            )
            drawArc(
                Brush.horizontalGradient(listOf(AlitaPalette.Violet.copy(alpha = 0.3f), AlitaPalette.Aqua, AlitaPalette.Violet.copy(alpha = 0.3f)), c.x - r, c.x + r),
                180f, 180f, useCenter = false, topLeft = Offset(c.x - r, c.y - r), size = Size(r * 2, r * 2), style = Stroke(2.dp.toPx()),
            )
            // Platform
            drawOval(Brush.radialGradient(listOf(AlitaPalette.Aqua.copy(alpha = 0.45f), Color.Transparent), Offset(c.x, baseY), r * 1.1f),
                topLeft = Offset(c.x - r * 1.15f, baseY - 14.dp.toPx()), size = Size(r * 2.3f, 28.dp.toPx()))
            drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF2A2F66), Color(0xFF12142E)), baseY - 4.dp.toPx(), baseY + 12.dp.toPx()),
                topLeft = Offset(c.x - r * 0.55f, baseY - 4.dp.toPx()), size = Size(r * 1.1f, 14.dp.toPx()), cornerRadius = androidx.compose.ui.geometry.CornerRadius(12f))
        }
        VoiceOrb(AssistantState.Idle, Modifier.size(150.dp).padding(bottom = 22.dp))
    }
}

private fun AlitaPermission.icon(): ImageVector = when (this) {
    AlitaPermission.MICROPHONE -> Icons.Outlined.Mic
    AlitaPermission.NOTIFICATIONS -> Icons.Outlined.Notifications
    AlitaPermission.CONTACTS -> Icons.Outlined.Contacts
    AlitaPermission.BATTERY -> Icons.Outlined.BatteryChargingFull
    AlitaPermission.ACCESSIBILITY -> Icons.Outlined.AccessibilityNew
    AlitaPermission.NOTIFICATION_LISTENER -> Icons.Outlined.Sms
    AlitaPermission.CALENDAR -> Icons.Outlined.CalendarMonth
    AlitaPermission.MEDIA -> Icons.Outlined.PhotoLibrary
}

@SuppressLint("BatteryLife")
@Composable
private fun PermissionsStep(vm: OnboardingViewModel) {
    val grants by vm.grants.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LifecycleResumeEffect(Unit) {
        vm.refreshGrants()
        onPauseOrDispose { }
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { vm.refreshGrants() }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("مجوزهای مورد نیاز", style = MaterialTheme.typography.headlineSmall)
                Spacer(Modifier.height(6.dp))
                Text(
                    "برای تجربه کامل آلیتا، مجوزهای زیر را فعال کنید. همه داده‌ها فقط روی دستگاه شما باقی می‌ماند.",
                    style = MaterialTheme.typography.bodySmall, color = AlitaTheme.colors.textSecondary,
                )
            }
            VoiceOrb(AssistantState.Idle, Modifier.size(120.dp))
        }
        AlitaPermission.entries.forEach { p ->
            val state = grants[p] ?: GrantState.DENIED
            Row(
                Modifier.fillMaxWidth().glass(RoundedCornerShape(18.dp)).padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconWell(p.icon(), size = 40.dp)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(p.title, style = MaterialTheme.typography.titleSmall)
                        Spacer(Modifier.width(6.dp))
                        Text(
                            if (p.required) "ضروری" else "اختیاری",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (p.required) Color(0xFF9B7FFF) else AlitaTheme.colors.textSecondary,
                        )
                    }
                    Text(p.reason, style = MaterialTheme.typography.bodySmall, color = AlitaTheme.colors.textSecondary)
                }
                Spacer(Modifier.width(8.dp))
                when (state) {
                    GrantState.GRANTED, GrantState.NOT_NEEDED -> TickPill("اعطا شده")
                    GrantState.NOT_AVAILABLE_YET -> Unit
                    GrantState.DENIED -> PillAction("اعطا کن", onClick = {
                        val runtime = vm.runtimePermissions(p)
                        if (runtime.isNotEmpty()) launcher.launch(runtime.toTypedArray())
                        else vm.settingsIntent(p)?.let { runCatching { context.startActivity(it) } }
                    })
                }
            }
        }
        Text(
            "اگر دسترسی‌پذیری یا خواندن اعلان‌ها غیرفعال بود: تنظیمات ← برنامه‌ها ← آلیتا ← منوی ⋮ ← «اجازه تنظیمات محدود».",
            style = MaterialTheme.typography.bodySmall, color = AlitaTheme.colors.warning,
        )
    }
}

@Composable
private fun DeviceCheckStep(vm: OnboardingViewModel) {
    val report by vm.report.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { vm.runDeviceCheck() }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("بررسی قابلیت‌های دستگاه", style = MaterialTheme.typography.headlineMedium)
        Text(
            "این نتایج همین الان روی گوشی شما اندازه‌گیری شد.",
            style = MaterialTheme.typography.bodyMedium, color = AlitaTheme.colors.textSecondary,
        )
        val r = report
        if (r == null) {
            Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        } else {
            r.capabilities.forEach { cap ->
                val (icon, color) = when (cap.status) {
                    CapabilityStatus.SUPPORTED -> Icons.Outlined.CheckCircle to AlitaTheme.colors.success
                    CapabilityStatus.USING_BUILT_IN -> Icons.Outlined.Info to AlitaTheme.colors.accent
                    CapabilityStatus.NOT_SUPPORTED -> Icons.Outlined.WarningAmber to AlitaTheme.colors.warning
                    CapabilityStatus.UNKNOWN -> Icons.Outlined.HelpOutline to AlitaTheme.colors.textSecondary
                }
                AlitaCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(icon, null, tint = color)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(cap.title, style = MaterialTheme.typography.titleSmall)
                            Text(cap.detail, style = MaterialTheme.typography.bodySmall, color = AlitaTheme.colors.textSecondary)
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(cap.status.label, style = MaterialTheme.typography.labelSmall, color = color)
                    }
                }
            }
            AlitaCard {
                Text("مشخصات دستگاه", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(4.dp))
                val info = "${r.manufacturer} ${r.model}\nاندروید ${r.androidVersion} (API ${r.sdkInt.fa()})\n" +
                    "حافظه: ${r.totalRamMb.fa()} مگابایت\nمعماری: ${r.abis.joinToString("، ")}"
                Text(info, style = MaterialTheme.typography.bodySmall, color = AlitaTheme.colors.textSecondary)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@SuppressLint("BatteryLife")
@Composable
private fun BatteryStep(vm: OnboardingViewModel) {
    val context = LocalContext.current
    val guide = remember { vm.batteryGuide }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Title("برای همیشه همراه شما")
        Lead("برای اینکه آلیتا همیشه در پس‌زمینه فعال بماند، تنظیمات صرفه‌جویی باتری ${guide.brand} را تغییر دهید.")
        BatteryHero(Modifier.fillMaxWidth().height(190.dp))
        val icons = listOf(Icons.Outlined.Settings, Icons.Outlined.BatteryStd, Icons.Outlined.ToggleOn, Icons.Outlined.Lock)
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            maxItemsInEachRow = 3,
        ) {
            guide.steps.forEachIndexed { i, text ->
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box {
                        Box(
                            Modifier.padding(top = 8.dp, end = 8.dp).size(76.dp).glass(RoundedCornerShape(16.dp), strong = true),
                            contentAlignment = Alignment.Center,
                        ) { Icon(icons[i % icons.size], null, tint = if (i == 1) AlitaPalette.Green else AlitaPalette.InkHigh, modifier = Modifier.size(34.dp)) }
                        Box(
                            Modifier.align(Alignment.TopEnd).size(24.dp).clip(CircleShape).background(AlitaPalette.Violet),
                            contentAlignment = Alignment.Center,
                        ) { Text((i + 1).fa(), style = MaterialTheme.typography.labelMedium, color = Color.White) }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(text, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
                }
            }
        }
        GlassButton(
            "باز کردن تنظیمات باتری",
            icon = Icons.Outlined.BatteryChargingFull,
            onClick = {
                val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${context.packageName}"))
                runCatching { context.startActivity(intent) }
                    .onFailure { runCatching { context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) } }
            },
        )
    }
}

/** Phone and a glowing battery (battery-guide design). */
@Composable
private fun BatteryHero(modifier: Modifier) {
    Box(modifier, contentAlignment = Alignment.Center) {
        HeroGlow(Modifier.size(200.dp), color = Color(0xFF3B82F6))
        Row(verticalAlignment = Alignment.CenterVertically) {
            PhoneIllustration(Modifier.size(width = 90.dp, height = 160.dp))
            Spacer(Modifier.width(14.dp))
            Box(
                Modifier.size(110.dp).clip(CircleShape)
                    .background(Brush.radialGradient(listOf(Color(0xFF1E3A8A).copy(alpha = 0.8f), Color(0xFF101233))))
                    .border(2.dp, Brush.sweepGradient(listOf(AlitaPalette.Aqua, Color(0xFF3B82F6), AlitaPalette.Violet, AlitaPalette.Aqua)), CircleShape),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Outlined.BatteryChargingFull, null, tint = AlitaPalette.Aqua, modifier = Modifier.size(64.dp)) }
        }
    }
}
