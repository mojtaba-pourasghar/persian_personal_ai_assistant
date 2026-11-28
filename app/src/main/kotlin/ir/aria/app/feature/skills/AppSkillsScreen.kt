package ir.aria.app.feature.skills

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
import ir.aria.core.data.repository.SkillPermissionRepository
import ir.aria.core.designsystem.component.AriaCard
import ir.aria.core.designsystem.component.AriaTopBar
import ir.aria.core.designsystem.component.NotAvailableYetNotice
import ir.aria.core.designsystem.component.RiskBadge
import ir.aria.core.designsystem.component.StatusChip
import ir.aria.core.designsystem.component.SwitchRow
import ir.aria.core.designsystem.theme.AriaTheme
import ir.aria.core.domain.action.RiskLevel
import ir.aria.core.platform.InstalledAppsProvider
import ir.aria.core.platform.InstalledSkill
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
) : ViewModel() {
    val skills: List<InstalledSkill> = apps.skills()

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
    Scaffold(topBar = { AriaTopBar("مهارت‌ها و دسترسی برنامه‌ها", onBack = onBack) }) { pad ->
        LazyColumn(
            Modifier.fillMaxSize().padding(pad).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                AriaCard {
                    Text("وضعیت دسترسی سیستمی", style = MaterialTheme.typography.titleSmall)
                    Text("سرویس دسترسی‌پذیری: هنوز در برنامه تعریف نشده", style = MaterialTheme.typography.bodySmall, color = AriaTheme.colors.textSecondary)
                    Text("خواندن اعلان‌ها: هنوز در برنامه تعریف نشده", style = MaterialTheme.typography.bodySmall, color = AriaTheme.colors.textSecondary)
                    NotAvailableYetNotice("کنترل برنامه‌ها (Accessibility و Notification Listener)", 6, Modifier.padding(top = 8.dp))
                }
            }
            items(vm.skills, key = { it.descriptor.id }) { s ->
                val d = s.descriptor
                val installed = s.installedPackage != null
                AriaCard {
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
                            dotColor = if (installed) AriaTheme.colors.success else AriaTheme.colors.textSecondary,
                        )
                    }
                    if (installed) {
                        Column {
                            d.actions.forEach { a ->
                                val key = "${d.id}/${a.name}"
                                val allowed = perms[key] ?: (a.defaultRisk == RiskLevel.LOW)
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
