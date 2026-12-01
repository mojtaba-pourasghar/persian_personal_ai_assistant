package ir.alita.app.feature.onboarding

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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

private const val STEP_COUNT = 6
private const val STEP_DEVICE_CHECK = 4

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
        Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp),
    ) {
        if (!startAtDeviceCheck) StepIndicator(step)
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when (step) {
                0 -> WelcomeStep()
                1 -> PrivacyStep()
                2 -> PermissionsStep(vm)
                3 -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                    Text("دریافت مدل‌های آفلاین", style = MaterialTheme.typography.headlineMedium)
                    Spacer(Modifier.height(8.dp))
                    ir.alita.app.feature.models.ModelsPanel(hiltViewModel())
                }
                4 -> DeviceCheckStep(vm)
                else -> BatteryStep(vm)
            }
        }
        PrimaryButton(
            text = when {
                startAtDeviceCheck -> "بازگشت"
                step == 0 -> "شروع"
                step == STEP_COUNT - 1 -> "ورود به آلیتا"
                else -> "ادامه"
            },
            onClick = next,
        )
        if (!startAtDeviceCheck && step in 1 until STEP_COUNT - 1) {
            TextButton(onClick = { step-- }, modifier = Modifier.align(Alignment.CenterHorizontally)) { Text("قبلی") }
        }
    }
}

@Composable
private fun StepIndicator(step: Int) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.Center) {
        repeat(STEP_COUNT) { i ->
            Box(
                Modifier
                    .padding(horizontal = 3.dp)
                    .size(width = if (i == step) 24.dp else 8.dp, height = 8.dp)
                    .clip(CircleShape)
                    .background(if (i <= step) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline),
            )
        }
    }
}

@Composable
private fun WelcomeStep() {
    Column(
        Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        VoiceOrb(AssistantState.Idle, Modifier.size(240.dp))
        Spacer(Modifier.height(24.dp))
        Text("سلام، من آلیتا هستم", style = MaterialTheme.typography.headlineLarge)
        Spacer(Modifier.height(8.dp))
        Text(
            "دستیار صوتی شخصی تو — کاملاً آفلاین و خصوصی",
            style = MaterialTheme.typography.bodyLarge,
            color = AlitaTheme.colors.textSecondary,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun PrivacyStep() {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically),
    ) {
        Text("حریم خصوصی تو، اولویت ماست", style = MaterialTheme.typography.headlineMedium)
        PromiseCard(Icons.Outlined.CloudOff, "بدون اینترنت", "اینترنت فقط یک بار برای دریافت مدل‌ها از سرور شما استفاده می‌شود. بعد از آن همه پردازش‌ها روی گوشی و بدون اینترنت انجام می‌شود.")
        PromiseCard(Icons.Outlined.Dns, "بدون سرور", "هیچ صدا یا متنی به سرور یا سرویس هوش مصنوعی ابری ارسال نمی‌شود.")
        PromiseCard(Icons.Outlined.PhoneAndroid, "اطلاعات فقط روی گوشی تو", "پایگاه داده با کلید محافظت‌شده در Android Keystore رمزگذاری شده و از پشتیبان‌گیری ابری مستثنی است.")
    }
}

@Composable
private fun PromiseCard(icon: ImageVector, title: String, body: String) {
    AlitaCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(48.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)),
                contentAlignment = Alignment.Center,
            ) { Icon(icon, null, tint = MaterialTheme.colorScheme.primary) }
            Spacer(Modifier.width(14.dp))
            Column {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(body, style = MaterialTheme.typography.bodySmall, color = AlitaTheme.colors.textSecondary)
            }
        }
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
        Text("مجوزهای مورد نیاز", style = MaterialTheme.typography.headlineMedium)
        Text(
            "برای تجربه کامل آلیتا، مجوزهای زیر را فعال کنید. همه داده‌ها فقط روی دستگاه شما باقی می‌ماند.",
            style = MaterialTheme.typography.bodyMedium, color = AlitaTheme.colors.textSecondary,
        )
        Text(
            "نکته: در اندروید ۱۳ به بعد، برای برنامه‌ای که از خارج Play نصب شده، اگر گزینه دسترسی‌پذیری یا خواندن اعلان‌ها غیرفعال بود: " +
                "تنظیمات ← برنامه‌ها ← آلیتا ← منوی ⋮ ← «اجازه تنظیمات محدود» را بزنید.",
            style = MaterialTheme.typography.bodySmall, color = AlitaTheme.colors.warning,
        )
        AlitaPermission.entries.forEach { p ->
            val state = grants[p] ?: GrantState.DENIED
            AlitaCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(p.icon(), null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(p.title, style = MaterialTheme.typography.titleSmall)
                            Spacer(Modifier.width(6.dp))
                            Text(
                                if (p.required) "ضروری" else "اختیاری",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (p.required) MaterialTheme.colorScheme.primary else AlitaTheme.colors.textSecondary,
                            )
                        }
                        Text(p.reason, style = MaterialTheme.typography.bodySmall, color = AlitaTheme.colors.textSecondary)
                    }
                    when (state) {
                        GrantState.GRANTED, GrantState.NOT_NEEDED -> Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.CheckCircle, null, tint = AlitaTheme.colors.success)
                            Spacer(Modifier.width(4.dp))
                            Text("اعطا شده", style = MaterialTheme.typography.labelMedium, color = AlitaTheme.colors.success)
                        }
                        GrantState.NOT_AVAILABLE_YET -> Unit
                        GrantState.DENIED -> FilledTonalButton(onClick = {
                            val runtime = vm.runtimePermissions(p)
                            if (runtime.isNotEmpty()) launcher.launch(runtime.toTypedArray())
                            else vm.settingsIntent(p)?.let { runCatching { context.startActivity(it) } }
                        }) { Text("اعطا کن") }
                    }
                }
            }
        }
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

@SuppressLint("BatteryLife")
@Composable
private fun BatteryStep(vm: OnboardingViewModel) {
    val context = LocalContext.current
    val guide = remember { vm.batteryGuide }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("راهنمای باتری", style = MaterialTheme.typography.headlineMedium)
        Text(
            "برخی سازندگان گوشی برنامه‌های پس‌زمینه را می‌بندند. برای پایداری گوش‌به‌زنگی، این مراحل را انجام دهید.",
            style = MaterialTheme.typography.bodyMedium, color = AlitaTheme.colors.textSecondary,
        )
        AssistChip(onClick = {}, label = { Text("دستگاه شما: ${guide.brand}") })
        guide.steps.forEachIndexed { i, s ->
            AlitaCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(32.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary),
                        contentAlignment = Alignment.Center,
                    ) { Text((i + 1).fa(), color = MaterialTheme.colorScheme.onPrimary) }
                    Spacer(Modifier.width(12.dp))
                    Text(s, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        FilledTonalButton(
            onClick = {
                val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${context.packageName}"))
                runCatching { context.startActivity(intent) }
                    .onFailure { context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
            },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(Icons.Outlined.BatteryChargingFull, null)
            Spacer(Modifier.width(8.dp))
            Text("باز کردن تنظیمات باتری")
        }
    }
}
