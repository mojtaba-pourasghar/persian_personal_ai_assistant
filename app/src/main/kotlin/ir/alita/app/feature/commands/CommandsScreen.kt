package ir.alita.app.feature.commands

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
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
import ir.alita.core.designsystem.component.GlassChip
import ir.alita.core.designsystem.component.GradientButton
import ir.alita.core.designsystem.component.IconWell
import ir.alita.core.designsystem.component.glass
import ir.alita.core.designsystem.theme.AlitaPalette
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SwitchDefaults
import androidx.compose.ui.graphics.Color
import ir.alita.core.designsystem.component.AlitaTopBar
import ir.alita.core.designsystem.component.EmptyState
import ir.alita.core.designsystem.component.RiskBadge
import ir.alita.core.designsystem.theme.AlitaTheme

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CommandsScreen(onBack: () -> Unit, onNew: () -> Unit, onEdit: (Long) -> Unit, vm: CommandsViewModel = hiltViewModel()) {
    val items by vm.items.collectAsStateWithLifecycle()
    val query by vm.query.collectAsStateWithLifecycle()
    val filter by vm.filter.collectAsStateWithLifecycle()

    Scaffold(
        topBar = { AlitaTopBar("فرمان‌های من", onBack = onBack) },
        floatingActionButton = {
            GradientButton("فرمان جدید", onClick = onNew, icon = Icons.Outlined.Add, modifier = Modifier.width(190.dp), height = 52.dp)
        },
    ) { pad ->
        LazyColumn(
            Modifier.fillMaxSize().padding(pad).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                OutlinedTextField(
                    value = query, onValueChange = { vm.query.value = it },
                    modifier = Modifier.fillMaxWidth().glass(RoundedCornerShape(18.dp)), singleLine = true,
                    placeholder = { Text("جستجوی فرمان") },
                    leadingIcon = { Icon(Icons.Outlined.Search, null) },
                    shape = RoundedCornerShape(18.dp),
                    colors = OutlinedTextFieldDefaults.colors(unfocusedBorderColor = Color.Transparent, focusedBorderColor = AlitaPalette.Violet),
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                    CommandFilter.entries.forEach { f ->
                        GlassChip(f.label, selected = filter == f, onClick = { vm.filter.value = f })
                    }
                }
            }
            val list = items
            when {
                list == null -> item { CircularProgressIndicator(Modifier.padding(32.dp)) }
                list.isEmpty() -> item {
                    EmptyState(
                        Icons.Outlined.Bolt,
                        "هنوز فرمانی نساخته‌ای",
                        "با «فرمان جدید» یک میانبر صوتی بساز؛ مثلاً «شروع کار» که تقویم را باز کند و یادآوری‌ها را بخواند.",
                    )
                }
                else -> items(list, key = { it.command.id }) { item ->
                    val c = item.command
                    AlitaCard(onClick = { onEdit(c.id) }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconWell(Icons.Outlined.Bolt, tint = AlitaPalette.Aqua)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(c.name, style = MaterialTheme.typography.titleMedium)
                                if (c.description.isNotBlank()) {
                                    Text(c.description, style = MaterialTheme.typography.bodySmall, color = AlitaTheme.colors.textSecondary)
                                }
                            }
                            Switch(
                                checked = c.enabled, onCheckedChange = { vm.setEnabled(c.id, it) },
                                colors = SwitchDefaults.colors(checkedTrackColor = AlitaPalette.Violet, checkedThumbColor = Color.White, checkedBorderColor = Color.Transparent),
                            )
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            c.triggers.forEach {
                                Text("«$it»", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 8.dp).glass(CircleShape, strong = true).padding(horizontal = 12.dp, vertical = 6.dp))
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            RiskBadge(item.risk)
                            Icon(Icons.Outlined.Layers, null, tint = AlitaTheme.colors.textSecondary)
                            Text("${c.steps.size.fa()} مرحله", style = MaterialTheme.typography.labelMedium)
                            Icon(Icons.Outlined.GraphicEq, null, tint = AlitaTheme.colors.textSecondary)
                            Text("${c.usageCount.fa()} بار استفاده", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(88.dp)) }
        }
    }
}
