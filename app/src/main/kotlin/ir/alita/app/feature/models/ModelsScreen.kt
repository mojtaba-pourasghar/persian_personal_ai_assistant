package ir.alita.app.feature.models

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.FileOpen
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.CompositionLocalProvider
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ir.alita.app.util.fa
import ir.alita.core.designsystem.component.AlitaCard
import ir.alita.core.designsystem.component.AlitaTopBar
import ir.alita.core.designsystem.component.PrimaryButton
import ir.alita.core.designsystem.component.SectionHeader
import ir.alita.core.designsystem.theme.AlitaTheme
import ir.alita.engines.models.ModelStatus

@Composable
fun ModelsScreen(onBack: () -> Unit, vm: ModelsViewModel = hiltViewModel()) {
    val snackbar = remember { SnackbarHostState() }
    val message by vm.message.collectAsStateWithLifecycle()
    LaunchedEffect(message) { message?.let { snackbar.showSnackbar(it); vm.consumeMessage() } }
    Scaffold(topBar = { AlitaTopBar("مدل‌های آفلاین", "یک بار دریافت، همیشه بدون اینترنت", onBack = onBack) }, snackbarHost = { SnackbarHost(snackbar) }) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).padding(horizontal = 16.dp).verticalScroll(rememberScrollState())) {
            ModelsPanel(vm)
            Spacer(Modifier.height(24.dp))
        }
    }
}

/** Reusable content (also shown as an onboarding step). */
@Composable
fun ModelsPanel(vm: ModelsViewModel) {
    val s by vm.state.collectAsStateWithLifecycle()
    val errors by vm.loadErrors.collectAsStateWithLifecycle()
    var server by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { server = vm.currentServer() }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(vm::import) }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            "مدل‌های تشخیص گفتار، تشخیص هویت و صدای فارسی فقط یک بار از سرور شما دریافت می‌شوند. " +
                "پس از نصب، همه پردازش‌ها بدون اینترنت روی گوشی انجام می‌شود.",
            style = MaterialTheme.typography.bodyMedium, color = AlitaTheme.colors.textSecondary,
        )
        AlitaCard {
            Text("آدرس سرور مدل‌ها", style = MaterialTheme.typography.titleSmall)
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                OutlinedTextField(
                    value = server ?: "", onValueChange = { server = it }, singleLine = true,
                    placeholder = { Text("https://models.example.com/alita") }, modifier = Modifier.fillMaxWidth(),
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                FilledTonalButton(onClick = { server?.let(vm::setServer) }) {
                    Icon(Icons.Outlined.Refresh, null); Spacer(Modifier.width(6.dp)); Text("دریافت فهرست")
                }
                OutlinedButton(onClick = { picker.launch(arrayOf("application/zip", "application/octet-stream")) }) {
                    Icon(Icons.Outlined.FileOpen, null); Spacer(Modifier.width(6.dp)); Text("نصب از فایل")
                }
            }
            s.manifestError?.let { Text(it, color = AlitaTheme.colors.danger, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp)) }
            if (s.manifest != null) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
                    val ok = s.signatureVerified
                    Icon(if (ok) Icons.Outlined.Verified else Icons.Outlined.WarningAmber, null, tint = if (ok) AlitaTheme.colors.success else AlitaTheme.colors.warning)
                    Spacer(Modifier.width(6.dp))
                    Text(
                        if (ok) "امضای فهرست مدل‌ها تأیید شد." else "فهرست امضا نشده است (فقط در نسخه آزمایشی مجاز).",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }

        val manifest = s.manifest
        if (manifest != null) {
            val missingRequired = manifest.models.filter { it.required && s.installed[it.id]?.version != it.version }
            if (missingRequired.isNotEmpty()) {
                val total = missingRequired.sumOf { it.size }
                PrimaryButton(
                    "دریافت مدل‌های ضروری (${(total / 1_048_576).fa()} مگابایت)",
                    onClick = vm::installRequired, enabled = !s.busy, icon = Icons.Outlined.CloudDownload,
                )
            }
            SectionHeader("مدل‌ها")
            manifest.models.forEach { spec ->
                val status = s.statuses[spec.id] ?: if (s.installed.containsKey(spec.id)) ModelStatus.Installed(s.installed.getValue(spec.id).version, false) else ModelStatus.NotInstalled
                AlitaCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(spec.name, style = MaterialTheme.typography.titleSmall)
                            Text(
                                "${spec.kind.label} • نسخه ${spec.version} • ${(spec.size / 1_048_576).fa()} مگابایت" +
                                    (if (spec.required) " • ضروری" else "") + (spec.license.takeIf { it.isNotBlank() }?.let { " • مجوز $it" } ?: ""),
                                style = MaterialTheme.typography.bodySmall, color = AlitaTheme.colors.textSecondary,
                            )
                        }
                        when (status) {
                            is ModelStatus.Installed -> {
                                if (status.version != spec.version) FilledTonalButton(onClick = { vm.install(spec.id) }, enabled = !s.busy) { Text("به‌روزرسانی") }
                                IconButton(onClick = { vm.delete(spec.id) }, enabled = !s.busy) { Icon(Icons.Outlined.Delete, "حذف", tint = AlitaTheme.colors.danger) }
                            }
                            ModelStatus.NotInstalled, is ModelStatus.Failed -> FilledTonalButton(onClick = { vm.install(spec.id) }, enabled = !s.busy) { Text("دریافت") }
                            else -> Unit
                        }
                    }
                    when (status) {
                        is ModelStatus.Downloading -> {
                            LinearProgressIndicator(progress = { status.fraction }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
                            Text("${(status.fraction * 100).toInt().fa()}٪", style = MaterialTheme.typography.labelSmall)
                        }
                        ModelStatus.Verifying -> Text("در حال بررسی سلامت فایل…", style = MaterialTheme.typography.labelSmall)
                        ModelStatus.Installing -> Text("در حال نصب…", style = MaterialTheme.typography.labelSmall)
                        is ModelStatus.Failed -> Text(status.message, color = AlitaTheme.colors.danger, style = MaterialTheme.typography.bodySmall)
                        is ModelStatus.Installed -> Text("نصب شده", color = AlitaTheme.colors.success, style = MaterialTheme.typography.labelSmall)
                        else -> Unit
                    }
                    errors[spec.kind]?.let { Text("خطای بارگذاری: $it", color = AlitaTheme.colors.danger, style = MaterialTheme.typography.bodySmall) }
                }
            }
        } else if (s.installed.isNotEmpty()) {
            SectionHeader("مدل‌های نصب‌شده")
            s.installed.values.forEach { m ->
                AlitaCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("${m.kind} • ${m.id} • نسخه ${m.version}", modifier = Modifier.weight(1f))
                        IconButton(onClick = { vm.delete(m.id) }) { Icon(Icons.Outlined.Delete, "حذف", tint = AlitaTheme.colors.danger) }
                    }
                }
            }
        }
    }
}
