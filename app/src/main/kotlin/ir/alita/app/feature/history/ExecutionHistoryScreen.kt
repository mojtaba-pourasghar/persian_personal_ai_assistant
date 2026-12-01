package ir.alita.app.feature.history

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Error
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.HourglassTop
import androidx.compose.material.icons.outlined.PauseCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import ir.alita.app.util.fa
import ir.alita.app.util.toJalaliDateTime
import ir.alita.core.data.dao.ExecutionWithSteps
import ir.alita.core.data.entity.ExecutionStatus
import ir.alita.core.data.repository.ExecutionRepository
import ir.alita.core.designsystem.component.AlitaCard
import ir.alita.core.designsystem.component.AlitaTopBar
import ir.alita.core.designsystem.component.EmptyState
import ir.alita.core.designsystem.theme.AlitaTheme
import ir.alita.core.domain.action.ActionType
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@HiltViewModel
class ExecutionHistoryViewModel @Inject constructor(repo: ExecutionRepository) : ViewModel() {
    val items: StateFlow<List<ExecutionWithSteps>> =
        repo.recent(200).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
}

@Composable
private fun statusVisual(status: String): Pair<androidx.compose.ui.graphics.vector.ImageVector, Color> =
    when (ExecutionStatus.entries.firstOrNull { it.name == status }) {
        ExecutionStatus.SUCCESS -> Icons.Outlined.CheckCircle to AlitaTheme.colors.success
        ExecutionStatus.FAILED -> Icons.Outlined.Error to AlitaTheme.colors.danger
        ExecutionStatus.CANCELLED -> Icons.Outlined.PauseCircle to AlitaTheme.colors.warning
        ExecutionStatus.REJECTED -> Icons.Outlined.Block to AlitaTheme.colors.danger
        ExecutionStatus.RUNNING, null -> Icons.Outlined.HourglassTop to AlitaTheme.colors.textSecondary
    }

@Composable
fun ExecutionHistoryScreen(onBack: () -> Unit, vm: ExecutionHistoryViewModel = hiltViewModel()) {
    val items by vm.items.collectAsStateWithLifecycle()
    Scaffold(topBar = { AlitaTopBar("سابقه اجرا", onBack = onBack) }) { pad ->
        LazyColumn(
            Modifier.fillMaxSize().padding(pad).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (items.isEmpty()) {
                item {
                    EmptyState(
                        Icons.Outlined.History, "هنوز عملیاتی اجرا نشده",
                        "هر فرمانی که آلیتا اجرا کند، با نتیجه دقیق هر مرحله اینجا ثبت می‌شود.",
                    )
                }
            }
            items(items, key = { it.execution.id }) { e ->
                val (icon, color) = statusVisual(e.execution.status)
                AlitaCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(icon, null, tint = color)
                        Spacer(Modifier.width(10.dp))
                        androidx.compose.foundation.layout.Column(Modifier.weight(1f)) {
                            Text(e.execution.title, style = MaterialTheme.typography.titleSmall)
                            Text("«${e.execution.utterance}»", style = MaterialTheme.typography.bodySmall, color = AlitaTheme.colors.textSecondary)
                        }
                        Text(e.execution.startedAt.toJalaliDateTime(), style = MaterialTheme.typography.labelSmall, color = AlitaTheme.colors.textSecondary)
                    }
                    e.steps.sortedBy { it.position }.forEach { st ->
                        val (si, sc) = statusVisual(st.status)
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 12.dp, top = 4.dp)) {
                            Icon(si, null, tint = sc, modifier = Modifier.padding(end = 6.dp))
                            Text(
                                "${(st.position + 1).fa()}. " + (ActionType.fromName(st.action)?.label ?: st.action) +
                                    (st.message?.let { " — $it" } ?: ""),
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                    e.execution.error?.let { Text(it, color = AlitaTheme.colors.danger, style = MaterialTheme.typography.bodySmall) }
                }
            }
        }
    }
}
