package ir.alita.app.feature.skills

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import ir.alita.core.data.repository.SkillPermissionRepository
import ir.alita.core.designsystem.component.AlitaCard
import ir.alita.core.designsystem.component.AlitaTopBar
import ir.alita.core.designsystem.component.NotAvailableYetNotice
import ir.alita.core.designsystem.component.RiskBadge
import ir.alita.core.designsystem.component.StatusChip
import ir.alita.core.designsystem.component.SwitchRow
import ir.alita.core.designsystem.theme.AlitaTheme
import ir.alita.core.domain.action.RiskLevel
import ir.alita.core.platform.InstalledAppsProvider
import ir.alita.core.platform.InstalledSkill
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class AppSkillsViewModel @Inject constructor(
    apps: InstalledAppsProvider,
    private val repo: SkillPermissionRepository,
    private val systemPermissions: ir.alita.core.platform.PermissionStatusProvider,
) : ViewModel() {
    val skills: List<InstalledSkill> = apps.skills()
    fun state(p: ir.alita.core.platform.AlitaPermission) = systemPermissions.state(p)
    fun settingsIntent(p: ir.alita.core.platform.AlitaPermission) = systemPermissions.settingsIntent(p)

    /** key "skillId/ACTION" -> allowed. Default: LOW actions allowed, others need explicit opt-in. */
    val permissions: StateFlow<Map<String, Boolean>> = repo.all
        .map { list -> list.associate { "${it.skillId}/${it.action}" to it.allowed } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    fun set(skillId: String, action: String, allowed: Boolean) {
        viewModelScope.launch { repo.set(skillId, action, allowed) }
    }
}

@Composable
fun AppSkillsScreen(onBack: () -> Unit, vm: AppSkillsViewModel = hiltViewModel()) {
    val perms by vm.permissions.collectAsStateWithLifecycle()
    val context = androidx.compose.ui.platform.LocalContext.current
    var tick by androidx.compose.runtime.remember { androidx.compose.runtime.mutableIntStateOf(0) }
    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) { tick++; onPauseOrDispose { } }
    Scaffold(topBar = { AlitaTopBar("مهارت‌ها و دسترسی برنامه‌ها", onBack = onBack) }) { pad ->
        LazyColumn(
            Modifier.fillMaxSize().padding(pad).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                AlitaCard {
                    Text("وضعیت دسترسی سیستمی", style = MaterialTheme.typography.titleSmall)
                    tick.let { }
                    listOf(ir.alita.core.platform.AlitaPermission.ACCESSIBILITY, ir.alita.core.platform.AlitaPermission.NOTIFICATION_LISTENER).forEach { p ->
                        val on = vm.state(p) == ir.alita.core.platform.GrantState.GRANTED
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
                            Text("${p.title}: ${if (on) "فعال" else "غیرفعال"}", modifier = Modifier.weight(1f),
                                color = if (on) AlitaTheme.colors.success else AlitaTheme.colors.warning)
                            if (!on) androidx.compose.material3.TextButton(onClick = { vm.settingsIntent(p)?.let { runCatching { context.startActivity(it) } } }) { Text("فعال‌سازی") }
                        }
                    }
                    Text(
                        "بدون دسترسی‌پذیری، آلیتا برنامه‌ها را باز می‌کند اما نمی‌تواند نتیجه را بررسی کند یا داخل برنامه‌ها دکمه بزند.",
                        style = MaterialTheme.typography.bodySmall, color = AlitaTheme.colors.textSecondary,
                    )
                }
            }
            items(vm.skills, key = { it.descriptor.id }) { s ->
                val d = s.descriptor
                val installed = s.installedPackage != null
                AlitaCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        // Generic placeholder (no third-party logos), as specified in the design brief.
                        Box(
                            Modifier.size(44.dp).clip(MaterialTheme.shapes.small).background(placeholderColor(d.id)),
                            contentAlignment = Alignment.Center,
                        ) { Text(d.displayName.take(1), color = Color.White, style = MaterialTheme.typography.titleMedium) }
                        Spacer(Modifier.width(12.dp))
                        Text(d.displayName, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        StatusChip(
                            if (installed) "نصب شده" else "نصب نیست",
                            dotColor = if (installed) AlitaTheme.colors.success else AlitaTheme.colors.textSecondary,
                        )
                    }
                    if (installed) {
                        Column {
                            d.actions.forEach { a ->
                                val key = "${d.id}/${a.name}"
                                val allowed = perms[key] ?: ir.alita.controller.RoomPermissionChecker.defaultAllowed(a)
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(Modifier.weight(1f)) {
                                        SwitchRow(a.label, allowed, { vm.set(d.id, a.name, it) })
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    RiskBadge(a.defaultRisk)
                                }
                            }
                        }
                    }
                }
            }
            item { Spacer(Modifier.size(24.dp)) }
        }
    }
}

private fun placeholderColor(id: String): Color {
    val palette = listOf(0xFF7C5CFF, 0xFF2EA6E6, 0xFF3DDC97, 0xFFFF8A4C, 0xFF8B93B8, 0xFFE2557B, 0xFF5B3DF5, 0xFF0FB497)
    return Color(palette[(id.hashCode() and 0x7fffffff) % palette.size])
}
