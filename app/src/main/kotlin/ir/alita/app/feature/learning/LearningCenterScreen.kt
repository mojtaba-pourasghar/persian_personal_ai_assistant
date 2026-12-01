package ir.alita.app.feature.learning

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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ir.alita.app.util.fa
import ir.alita.app.util.toJalaliDate
import ir.alita.core.designsystem.component.AlitaCard
import ir.alita.core.designsystem.component.AlitaTopBar
import ir.alita.core.designsystem.component.DangerButton
import ir.alita.core.designsystem.component.EmptyState
import ir.alita.core.designsystem.theme.AlitaTheme
import ir.alita.core.domain.learning.LearnedTargetType
import ir.alita.core.domain.learning.LearningSource

private val tabs = listOf("واژه‌ها", "ترجیحات", "اصلاحات", "تلفظ اسامی", "پیشنهادها")

private sealed interface EditDialog {
    data class Word(val id: Long = 0, val spoken: String = "", val type: LearnedTargetType = LearnedTargetType.APP, val target: String = "") : EditDialog
    data class Pref(val key: String? = null, val label: String = "", val value: String = "") : EditDialog
    data class Pron(val id: Long = 0, val word: String = "", val pron: String = "") : EditDialog
}

@Composable
fun LearningCenterScreen(onBack: () -> Unit, vm: LearningViewModel = hiltViewModel()) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var dialog by remember { mutableStateOf<EditDialog?>(null) }
    var confirmClear by remember { mutableStateOf(false) }

    Scaffold(
        topBar = { AlitaTopBar("مرکز یادگیری", onBack = onBack) },
        floatingActionButton = {
            if (tab in listOf(0, 1, 3)) {
                FloatingActionButton(onClick = {
                    dialog = when (tab) { 0 -> EditDialog.Word(); 1 -> EditDialog.Pref(); else -> EditDialog.Pron() }
                }) { Icon(Icons.Outlined.Add, "افزودن") }
            }
        },
    ) { pad ->
        LazyColumn(
            Modifier.fillMaxSize().padding(pad).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                Text("آلیتا چه چیزهایی از تو یاد گرفته", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
                Text(
                    "همه‌چیز قابل مشاهده، ویرایش و حذف است و فقط روی گوشی ذخیره می‌شود.",
                    style = MaterialTheme.typography.bodySmall, color = AlitaTheme.colors.textSecondary,
                    modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Stat(Icons.Outlined.MenuBook, ui.words.size, "واژه‌های یادگرفته", Modifier.weight(1f))
                    Stat(Icons.Outlined.Favorite, ui.preferences.size, "ترجیحات", Modifier.weight(1f))
                    Stat(Icons.Outlined.Keyboard, ui.commandCount, "فرمان‌ها", Modifier.weight(1f))
                    Stat(Icons.Outlined.Sync, ui.corrections.size, "اصلاحات", Modifier.weight(1f))
                }
                Spacer(Modifier.height(8.dp))
                ScrollableTabRow(selectedTabIndex = tab, edgePadding = 0.dp) {
                    tabs.forEachIndexed { i, t -> Tab(selected = tab == i, onClick = { tab = i }, text = { Text(t) }) }
                }
            }
            when (tab) {
                0 -> if (ui.words.isEmpty()) {
                    item { EmptyState(Icons.Outlined.MenuBook, "هنوز واژه‌ای یاد نگرفته‌ام", "مثلاً به من بگو «تلگ» یعنی تلگرام.") }
                } else items(ui.words, key = { it.id }) { w ->
                    val type = LearnedTargetType.entries.firstOrNull { it.name == w.targetType }
                    LearnedRow(
                        title = "${w.spoken} ← ${w.targetLabel}" + (type?.let { " (${it.label})" } ?: ""),
                        subtitle = sourceLabel(w.source),
                        date = w.createdAt,
                        onEdit = { dialog = EditDialog.Word(w.id, w.spoken, type ?: LearnedTargetType.OTHER, w.targetLabel) },
                        onDelete = { vm.deleteWord(w.id) },
                    )
                }
                1 -> if (ui.preferences.isEmpty()) {
                    item { EmptyState(Icons.Outlined.Favorite, "ترجیحی ثبت نشده", "مثلاً «مرورگر پیش‌فرض: Chrome» یا «پاسخ‌ها کوتاه باشد».") }
                } else items(ui.preferences, key = { it.key }) { p ->
                    LearnedRow(
                        title = "${p.label}: ${p.value}",
                        subtitle = sourceLabel(p.source),
                        date = p.updatedAt,
                        onEdit = { dialog = EditDialog.Pref(p.key, p.label, p.value) },
                        onDelete = { vm.deletePreference(p.key) },
                    )
                }
                2 -> if (ui.corrections.isEmpty()) {
                    item { EmptyState(Icons.Outlined.Sync, "اصلاحی ثبت نشده", "وقتی اشتباهم را اصلاح کنی (مثلاً «نه، علی احمدی»)، اینجا ثبت می‌شود.") }
                } else items(ui.corrections, key = { it.id }) { c ->
                    LearnedRow(
                        title = "«${c.heard}»: ${c.wrongValue} ← ${c.correctValue}",
                        subtitle = "${c.count.fa()} بار اصلاح شده",
                        date = c.updatedAt,
                        onEdit = null,
                        onDelete = { vm.deleteCorrection(c.id) },
                    )
                }
                3 -> if (ui.pronunciations.isEmpty()) {
                    item { EmptyState(Icons.Outlined.MenuBook, "تلفظی ثبت نشده", "برای اسامی خاص، تلفظ درست را با اعراب بنویس تا درست بخوانم.") }
                } else items(ui.pronunciations, key = { it.id }) { p ->
                    LearnedRow(
                        title = p.word,
                        subtitle = "تلفظ: ${p.pronunciation}",
                        date = p.createdAt,
                        onEdit = { dialog = EditDialog.Pron(p.id, p.word, p.pronunciation) },
                        onDelete = { vm.deletePronunciation(p.id) },
                        onPlay = if (vm.canSpeak) ({ vm.play(p.word) }) else null,
                    )
                }
                else -> if (ui.suggestions.isEmpty()) {
                    item { EmptyState(Icons.Outlined.AutoFixHigh, "پیشنهادی وجود ندارد", "وقتی کاری را مرتب تکرار کنی، ساخت میانبر صوتی پیشنهاد می‌دهم.") }
                } else items(ui.suggestions, key = { it.id }) { s ->
                    AlitaCard {
                        Text(s.title, style = MaterialTheme.typography.titleSmall)
                        Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                            TextButton(onClick = { vm.resolveSuggestion(s.id, false) }) { Text("نه") }
                            TextButton(onClick = { vm.acceptSuggestion(s.id) }) { Text("بساز") }
                        }
                    }
                }
            }
            item {
                Spacer(Modifier.height(12.dp))
                DangerButton("پاک کردن همه حافظه یادگیری", onClick = { confirmClear = true }, icon = Icons.Outlined.Delete)
                Spacer(Modifier.height(80.dp))
            }
        }
    }

    when (val d = dialog) {
        is EditDialog.Word -> WordDialog(d, onDismiss = { dialog = null }) { spoken, type, target ->
            vm.teachWord(spoken, type, target, d.id); dialog = null
        }
        is EditDialog.Pref -> TwoFieldDialog("ترجیح", "عنوان (مثلاً مرورگر پیش‌فرض)", "مقدار", d.label, d.value, { dialog = null }) { a, b ->
            vm.setPreference(a, b, d.key); dialog = null
        }
        is EditDialog.Pron -> TwoFieldDialog("تلفظ اسامی", "نام", "تلفظ با اعراب (مثلاً عَلی اَحمَدی)", d.word, d.pron, { dialog = null }) { a, b ->
            vm.setPronunciation(a, b, d.id); dialog = null
        }
        null -> Unit
    }
    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("پاک کردن حافظه یادگیری") },
            text = { Text("همه واژه‌ها، ترجیحات، اصلاحات، تلفظ‌ها و پیشنهادها حذف می‌شوند. فرمان‌های شما باقی می‌مانند.") },
            confirmButton = {
                TextButton(onClick = { vm.clearAll(); confirmClear = false }) { Text("حذف", color = AlitaTheme.colors.danger) }
            },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("انصراف") } },
        )
    }
}

private fun sourceLabel(source: String) =
    LearningSource.entries.firstOrNull { it.name == source }?.label ?: source

@Composable
private fun Stat(icon: ImageVector, count: Int, label: String, modifier: Modifier) {
    AlitaCard(modifier) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
            Text(count.fa(), style = MaterialTheme.typography.titleLarge)
            Text(label, style = MaterialTheme.typography.labelSmall, color = AlitaTheme.colors.textSecondary, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun LearnedRow(title: String, subtitle: String, date: Long, onEdit: (() -> Unit)?, onDelete: () -> Unit, onPlay: (() -> Unit)? = null) {
    AlitaCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (onPlay != null) {
                IconButton(onClick = onPlay) { Icon(androidx.compose.material.icons.Icons.Outlined.PlayCircle, "پخش", tint = MaterialTheme.colorScheme.primary) }
            }
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = AlitaTheme.colors.textSecondary)
            }
            Text(date.toJalaliDate(), style = MaterialTheme.typography.labelSmall, color = AlitaTheme.colors.textSecondary)
            if (onEdit != null) {
                IconButton(onClick = onEdit) { Icon(Icons.Outlined.Edit, "ویرایش", tint = MaterialTheme.colorScheme.primary) }
            }
            IconButton(onClick = onDelete) { Icon(Icons.Outlined.Delete, "حذف", tint = AlitaTheme.colors.danger) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WordDialog(initial: EditDialog.Word, onDismiss: () -> Unit, onSave: (String, LearnedTargetType, String) -> Unit) {
    var spoken by remember { mutableStateOf(initial.spoken) }
    var target by remember { mutableStateOf(initial.target) }
    var type by remember { mutableStateOf(initial.type) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("یاد دادن واژه") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(spoken, { spoken = it }, label = { Text("وقتی می‌گویم (مثلاً تلگ)") }, singleLine = true)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    LearnedTargetType.entries.forEach { t ->
                        FilterChip(selected = type == t, onClick = { type = t }, label = { Text(t.label) })
                    }
                }
                OutlinedTextField(target, { target = it }, label = { Text("منظورم (مثلاً تلگرام)") }, singleLine = true)
            }
        },
        confirmButton = {
            TextButton(enabled = spoken.isNotBlank() && target.isNotBlank(), onClick = { onSave(spoken, type, target) }) { Text("ذخیره") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("انصراف") } },
    )
}

@Composable
private fun TwoFieldDialog(
    title: String, labelA: String, labelB: String, a0: String, b0: String,
    onDismiss: () -> Unit, onSave: (String, String) -> Unit,
) {
    var a by remember { mutableStateOf(a0) }
    var b by remember { mutableStateOf(b0) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(a, { a = it }, label = { Text(labelA) }, singleLine = true)
                OutlinedTextField(b, { b = it }, label = { Text(labelB) }, singleLine = true)
            }
        },
        confirmButton = { TextButton(enabled = a.isNotBlank() && b.isNotBlank(), onClick = { onSave(a, b) }) { Text("ذخیره") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("انصراف") } },
    )
}
