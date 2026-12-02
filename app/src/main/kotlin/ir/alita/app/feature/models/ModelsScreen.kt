package ir.alita.app.feature.models

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import ir.alita.core.designsystem.component.GlassButton
import ir.alita.core.designsystem.component.GlowProgress
import ir.alita.core.designsystem.component.SectionHeader
import ir.alita.core.designsystem.component.StatusBadge
import ir.alita.core.designsystem.theme.AlitaTheme
import ir.alita.engines.models.BootstrapState
import ir.alita.engines.models.ModelStatus

@Composable
fun ModelsScreen(onBack: () -> Unit, vm: ModelsViewModel = hiltViewModel()) {
    Scaffold(topBar = { AlitaTopBar("اطلاعات آفلاین", "یک بار دریافت خودکار، بعد همیشه بدون اینترنت", onBack = onBack) }) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).padding(horizontal = 16.dp).verticalScroll(rememberScrollState())) {
            ModelsPanel(vm)
            Spacer(Modifier.height(24.dp))
        }
    }
}

/** Status of the automatic download. Nothing here asks the user for an address or a file. */
@Composable
fun ModelsPanel(vm: ModelsViewModel) {
    val s by vm.state.collectAsStateWithLifecycle()
    val boot by vm.boot.collectAsStateWithLifecycle()
    val errors by vm.loadErrors.collectAsStateWithLifecycle()

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        AlitaCard {
            val (title, detail) = when (val b = boot) {
                BootstrapState.Ready -> "همه‌چیز آماده است" to "اطلاعات لازم نصب شده و همه پردازش‌ها بدون اینترنت روی گوشی انجام می‌شود."
                BootstrapState.Checking -> "در حال بررسی…" to "آلیتا خودش به‌روزرسانی‌ها را بررسی می‌کند."
                BootstrapState.WaitingForNetwork -> "منتظر اینترنت" to "برای بار اول به اینترنت نیاز است؛ وصل که شوید خودکار ادامه می‌دهم."
                is BootstrapState.Downloading -> "در حال دریافت خودکار" to b.label
                is BootstrapState.Failed -> "دریافت کامل نشد" to "${b.message}\nخودکار دوباره تلاش می‌کنم."
            }
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = AlitaTheme.colors.textSecondary)
            (boot as? BootstrapState.Downloading)?.let { d ->
                Spacer(Modifier.height(10.dp))
                GlowProgress(d.fraction)
                Text("${(d.fraction * 100).toInt().fa()}٪", style = MaterialTheme.typography.labelSmall, color = AlitaTheme.colors.textSecondary)
            }
            if (boot is BootstrapState.Failed) {
                Spacer(Modifier.height(10.dp))
                GlassButton("تلاش دوباره", onClick = vm::retry, icon = Icons.Outlined.Refresh, height = 46.dp)
            }
            if (s.manifest != null && s.signatureVerified) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                    Icon(Icons.Outlined.Verified, null, tint = AlitaTheme.colors.success, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("امضای دیجیتال بسته‌ها تأیید شد.", style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        val specs = s.manifest?.models.orEmpty()
        if (specs.isNotEmpty()) SectionHeader("بسته‌ها")
        specs.forEach { spec ->
            val status = s.statuses[spec.id] ?: if (s.installed.containsKey(spec.id)) ModelStatus.Installed(s.installed.getValue(spec.id).version, false) else ModelStatus.NotInstalled
            AlitaCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(spec.kind.label, style = MaterialTheme.typography.titleSmall)
                        Text(
                            "نسخه ${spec.version} • ${(spec.size / 1_048_576).fa()} مگابایت",
                            style = MaterialTheme.typography.bodySmall, color = AlitaTheme.colors.textSecondary,
                        )
                    }
                    when (status) {
                        is ModelStatus.Installed -> StatusBadge("نصب شده", AlitaTheme.colors.success, Icons.Outlined.CheckCircle)
                        is ModelStatus.Failed -> StatusBadge("ناموفق", AlitaTheme.colors.danger)
                        is ModelStatus.Downloading -> StatusBadge("${(status.fraction * 100).toInt().fa()}٪", AlitaTheme.colors.accent)
                        ModelStatus.Verifying, ModelStatus.Installing -> StatusBadge("در حال نصب", AlitaTheme.colors.accent)
                        else -> StatusBadge("در صف", AlitaTheme.colors.textSecondary)
                    }
                }
                (status as? ModelStatus.Downloading)?.let { GlowProgress(it.fraction, Modifier.padding(top = 8.dp)) }
                (status as? ModelStatus.Failed)?.let { Text(it.message, color = AlitaTheme.colors.danger, style = MaterialTheme.typography.bodySmall) }
                errors[spec.kind]?.let { Text("خطای بارگذاری: $it", color = AlitaTheme.colors.danger, style = MaterialTheme.typography.bodySmall) }
            }
        }
    }
}
