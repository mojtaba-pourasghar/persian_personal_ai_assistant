package ir.alita.app.feature.security

import android.content.Intent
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
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ir.alita.app.util.fa
import ir.alita.app.util.toJalaliDate
import ir.alita.core.designsystem.component.AlitaCard
import ir.alita.core.designsystem.component.AlitaTopBar
import ir.alita.core.designsystem.component.DangerButton
import ir.alita.core.designsystem.component.PrivacyFooter
import ir.alita.core.designsystem.component.RiskBadge
import ir.alita.core.designsystem.component.SectionHeader
import ir.alita.core.designsystem.component.SwitchRow
import ir.alita.core.designsystem.theme.AlitaTheme
import kotlin.math.roundToInt
import kotlin.system.exitProcess

private enum class Confirm { HISTORY, VOICE, WIPE }

@Composable
fun SecurityScreen(onBack: () -> Unit, vm: SecurityViewModel = hiltViewModel()) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val profile by vm.voiceProfile.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    val activity = LocalContext.current as FragmentActivity
    val snackbar = remember { SnackbarHostState() }
    var confirm by remember { mutableStateOf<Confirm?>(null) }

    LaunchedEffect(message) {
        message?.let { snackbar.showSnackbar(it); vm.consumeMessage() }
    }

    Scaffold(
        topBar = { AlitaTopBar("امنیت و حریم خصوصی", onBack = onBack) },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { pad ->
        val s = settings ?: return@Scaffold
        Column(
            Modifier.fillMaxSize().padding(pad).padding(horizontal = 16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            AlitaCard(borderColor = AlitaTheme.colors.success.copy(alpha = 0.5f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.VerifiedUser, null, tint = AlitaTheme.colors.success, modifier = Modifier.size(36.dp))
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text("حالت امن: فعال", style = MaterialTheme.typography.titleMedium, color = AlitaTheme.colors.success)
                        Text("پایگاه داده رمزگذاری‌شده، بدون اینترنت، بدون پشتیبان ابری.", style = MaterialTheme.typography.bodySmall, color = AlitaTheme.colors.textSecondary)
                    }
                }
            }

            SectionHeader("تأیید عملیات حساس", Icons.Outlined.Shield, "تشخیص صدا به‌تنهایی برای عملیات حساس کافی نیست.")
            AlitaCard {
                vm.riskRows(s.mediumRiskNeedsSpokenConfirm).forEach { row ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        RiskBadge(row.level)
                        Spacer(Modifier.width(10.dp))
                        Text(row.confirmation.label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        Text("مثال: ${row.example}", style = MaterialTheme.typography.labelSmall, color = AlitaTheme.colors.textSecondary)
                    }
                }
                SwitchRow(
                    "تأیید گفتاری برای عملیات متوسط",
                    s.mediumRiskNeedsSpokenConfirm,
                    vm::setMediumSpoken,
                    subtitle = "مثلاً پیش از خواندن پیام‌ها می‌پرسد «بخونم؟»",
                )
            }

            SectionHeader("پروفایل صوتی", Icons.Outlined.GraphicEq)
            AlitaCard {
                Text(
                    profile?.let { "پروفایل ثبت‌شده: ${it.sampleCount.fa()} نمونه — ${it.updatedAt.toJalaliDate()}" }
                        ?: "هنوز پروفایل صوتی ثبت نشده است. از تنظیمات ← ثبت صدا اقدام کنید.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(Modifier.height(8.dp))
                var threshold by remember(s.speakerThreshold) { mutableFloatStateOf(s.speakerThreshold) }
                Row {
                    Text("آستانه تشخیص", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    Text("${(threshold * 100).roundToInt().fa()}٪", style = MaterialTheme.typography.labelMedium)
                }
                Slider(threshold, { threshold = it }, onValueChangeFinished = { vm.setThreshold(threshold) }, valueRange = 0.2f..0.9f)
                Row(Modifier.fillMaxWidth()) {
                    Text("کم (پذیرش آسان‌تر)", style = MaterialTheme.typography.labelSmall, color = AlitaTheme.colors.textSecondary, modifier = Modifier.weight(1f))
                    Text("زیاد (سخت‌گیرانه‌تر)", style = MaterialTheme.typography.labelSmall, color = AlitaTheme.colors.textSecondary)
                }
                Text(
                    "مقدار پیش‌فرض نهایی پس از اندازه‌گیری FAR/FRR روی گوشی واقعی تعیین می‌شود.",
                    style = MaterialTheme.typography.bodySmall, color = AlitaTheme.colors.textSecondary,
                )
                if (profile != null) {
                    Spacer(Modifier.height(8.dp))
                    DangerButton("حذف پروفایل صوتی", onClick = { confirm = Confirm.VOICE }, icon = Icons.Outlined.DeleteForever)
                }
            }

            SectionHeader("حریم خصوصی", Icons.Outlined.Lock)
            DangerButton("پاک کردن تاریخچه مکالمه", onClick = { confirm = Confirm.HISTORY }, icon = Icons.Outlined.History)
            Spacer(Modifier.height(4.dp))
            DangerButton("حذف کامل همه اطلاعات شخصی", onClick = { confirm = Confirm.WIPE }, icon = Icons.Outlined.DeleteForever)
            Spacer(Modifier.height(8.dp))
            PrivacyFooter("هیچ اطلاعاتی از گوشی خارج نمی‌شود")
            Spacer(Modifier.height(24.dp))
        }
    }

    confirm?.let { c ->
        val (title, body) = when (c) {
            Confirm.HISTORY -> "پاک کردن تاریخچه" to "همه مکالمه‌ها و حافظه کوتاه‌مدت گفت‌وگو حذف می‌شود."
            Confirm.VOICE -> "حذف پروفایل صوتی" to "تا ثبت دوباره صدا، آلیتا شما را نمی‌شناسد و فرمانی اجرا نمی‌کند."
            Confirm.WIPE -> "حذف کامل اطلاعات" to "پایگاه داده رمزگذاری‌شده، کلید آن، پروفایل صوتی، فرمان‌ها، حافظه یادگیری و تنظیمات برای همیشه حذف می‌شوند و برنامه از ابتدا شروع می‌شود."
        }
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text(title) },
            text = { Text(body) },
            confirmButton = {
                TextButton(onClick = {
                    confirm = null
                    when (c) {
                        Confirm.HISTORY -> vm.clearConversation()
                        Confirm.VOICE -> vm.deleteVoiceProfile(activity)
                        Confirm.WIPE -> vm.wipeEverything(activity) {
                            val intent = activity.packageManager.getLaunchIntentForPackage(activity.packageName)
                            activity.startActivity(Intent.makeRestartActivityTask(intent!!.component))
                            exitProcess(0)
                        }
                    }
                }) { Text("تأیید", color = AlitaTheme.colors.danger) }
            },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text("انصراف") } },
        )
    }
}
