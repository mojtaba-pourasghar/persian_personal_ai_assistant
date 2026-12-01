package ir.alita.app.feature.commands

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ir.alita.app.util.fa
import ir.alita.core.designsystem.component.AlitaCard
import ir.alita.core.designsystem.component.AlitaTopBar
import ir.alita.core.designsystem.component.NotAvailableYetNotice
import ir.alita.core.designsystem.component.PrimaryButton
import ir.alita.core.designsystem.component.RiskBadge
import ir.alita.core.designsystem.component.SectionHeader
import ir.alita.core.designsystem.theme.AlitaTheme
import ir.alita.core.domain.action.ActionCategory
import ir.alita.core.domain.action.ActionParam
import ir.alita.core.domain.action.ActionType

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun CommandEditorScreen(onBack: () -> Unit, vm: CommandEditorViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    var newTrigger by remember { mutableStateOf("") }
    var showPicker by remember { mutableStateOf(false) }
    var paramFor by remember { mutableStateOf<ActionType?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }

    LaunchedEffect(s.saved) { if (s.saved) onBack() }

    Scaffold(
        topBar = {
            AlitaTopBar(
                if (s.id == 0L) "فرمان جدید" else "ویرایش «${s.name}»",
                onBack = onBack,
                actions = {
                    if (s.id != 0L) IconButton(onClick = { confirmDelete = true }) {
                        Icon(Icons.Outlined.Delete, "حذف", tint = AlitaTheme.colors.danger)
                    }
                },
            )
        },
    ) { pad ->
        if (!s.loaded) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            return@Scaffold
        }
        LazyColumn(
            Modifier.fillMaxSize().padding(pad).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                OutlinedTextField(s.name, vm::setName, label = { Text("نام فرمان") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(s.description, vm::setDescription, label = { Text("توضیح (اختیاری)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                SectionHeader("عبارت‌های فعال‌سازی", subtitle = "آلیتا با گفتن هر کدام از این عبارت‌ها فرمان را اجرا می‌کند.")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    s.triggers.forEach { t ->
                        InputChip(
                            selected = false, onClick = { vm.removeTrigger(t) }, label = { Text("«$t»") },
                            trailingIcon = { Icon(Icons.Outlined.Close, "حذف", Modifier.size(16.dp)) },
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        newTrigger, { newTrigger = it }, modifier = Modifier.weight(1f), singleLine = true,
                        placeholder = { Text("مثلاً «بریم سر کار»") },
                    )
                    IconButton(onClick = { vm.addTrigger(newTrigger); newTrigger = "" }, enabled = newTrigger.isNotBlank()) {
                        Icon(Icons.Outlined.Add, "افزودن عبارت")
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SectionHeader("مراحل")
                    Spacer(Modifier.weight(1f))
                    if (s.steps.isNotEmpty()) RiskBadge(vm.risk())
                }
            }
            itemsIndexed(s.steps) { i, ws ->
                val step = ws.step
                AlitaCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier.size(30.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary),
                            contentAlignment = Alignment.Center,
                        ) { Text((i + 1).fa(), color = MaterialTheme.colorScheme.onPrimary) }
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(step.action.label, style = MaterialTheme.typography.titleSmall)
                            val param = listOfNotNull(step.target, step.value).joinToString(" — ")
                            if (param.isNotEmpty()) Text(param, style = MaterialTheme.typography.bodySmall, color = AlitaTheme.colors.textSecondary)
                        }
                        RiskBadge(step.action.defaultRisk)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(ws.continueOnFailure, { vm.toggleContinue(i) })
                        Text("در صورت شکست ادامه بده", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                        IconButton(onClick = { vm.moveStep(i, -1) }, enabled = i > 0) { Icon(Icons.Outlined.KeyboardArrowUp, "بالا") }
                        IconButton(onClick = { vm.moveStep(i, 1) }, enabled = i < s.steps.lastIndex) { Icon(Icons.Outlined.KeyboardArrowDown, "پایین") }
                        IconButton(onClick = { vm.removeStep(i) }) { Icon(Icons.Outlined.Delete, "حذف مرحله", tint = AlitaTheme.colors.danger) }
                    }
                }
            }
            item {
                OutlinedButton(onClick = { showPicker = true }, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                    Icon(Icons.Outlined.Add, null)
                    Spacer(Modifier.width(8.dp))
                    Text("افزودن مرحله")
                }
                Spacer(Modifier.height(12.dp))
                val testing by vm.testing.collectAsStateWithLifecycle()
                val testResult by vm.testResult.collectAsStateWithLifecycle()
                OutlinedButton(onClick = vm::testRun, enabled = s.steps.isNotEmpty() && !testing, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Outlined.PlayArrow, null)
                    Spacer(Modifier.width(8.dp))
                    Text(if (testing) "در حال اجرا…" else "اجرای آزمایشی")
                }
                testResult?.let { Text(it, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 6.dp)) }
                s.error?.let {
                    Text(it, color = AlitaTheme.colors.danger, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 8.dp))
                }
                Spacer(Modifier.height(12.dp))
                PrimaryButton("ذخیره فرمان", onClick = vm::save, icon = Icons.Outlined.Save)
                Spacer(Modifier.height(32.dp))
            }
        }
    }

    if (showPicker) {
        ModalBottomSheet(onDismissRequest = { showPicker = false }) {
            var category by remember { mutableStateOf(ActionCategory.APPS) }
            Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 24.dp)) {
                Text("افزودن مرحله", style = MaterialTheme.typography.titleLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(vertical = 8.dp)) {
                    ActionCategory.entries.forEach { c ->
                        FilterChip(selected = category == c, onClick = { category = c }, label = { Text(c.label) })
                    }
                }
                ActionType.userSelectable.filter { it.category == category }.forEach { a ->
                    AlitaCard(onClick = {
                        showPicker = false
                        if (a.param == ActionParam.NONE) vm.addStep(a, null, null) else paramFor = a
                    }, modifier = Modifier.padding(vertical = 4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(a.label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                            RiskBadge(a.defaultRisk)
                        }
                    }
                }
            }
        }
    }

    paramFor?.let { action ->
        var value by remember(action) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { paramFor = null },
            title = { Text(action.label) },
            text = { OutlinedTextField(value, { value = it }, label = { Text(action.param.label) }, singleLine = true) },
            confirmButton = {
                TextButton(enabled = value.isNotBlank(), onClick = {
                    vm.addStep(action, target = value, value = null)
                    paramFor = null
                }) { Text("افزودن") }
            },
            dismissButton = { TextButton(onClick = { paramFor = null }) { Text("انصراف") } },
        )
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("حذف فرمان") },
            text = { Text("فرمان «${s.name}» و همه عبارت‌ها و مراحل آن حذف شود؟") },
            confirmButton = { TextButton(onClick = { confirmDelete = false; vm.delete(onBack) }) { Text("حذف", color = AlitaTheme.colors.danger) } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("انصراف") } },
        )
    }
}
