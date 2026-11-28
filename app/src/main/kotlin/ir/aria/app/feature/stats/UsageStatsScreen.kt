package ir.aria.app.feature.stats

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import ir.aria.app.util.fa
import ir.aria.core.common.JalaliDate
import ir.aria.core.data.entity.ExecutionStatus
import ir.aria.core.data.repository.ExecutionRepository
import ir.aria.core.designsystem.component.AriaCard
import ir.aria.core.designsystem.component.AriaTopBar
import ir.aria.core.designsystem.component.EmptyState
import ir.aria.core.designsystem.component.NotAvailableYetNotice
import ir.aria.core.designsystem.component.SectionHeader
import ir.aria.core.designsystem.theme.AriaTheme
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

enum class StatsRange(val label: String, val days: Long) { TODAY("امروز", 1), WEEK("هفته", 7), MONTH("ماه", 30) }

data class DayBar(val label: String, val count: Int)

data class StatsUi(
    val total: Int = 0,
    val success: Int = 0,
    val failed: Int = 0,
    val bars: List<DayBar> = emptyList(),
    val top: List<Pair<String, Int>> = emptyList(),
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class UsageStatsViewModel @Inject constructor(repo: ExecutionRepository) : ViewModel() {
    val range = MutableStateFlow(StatsRange.WEEK)

    val ui: StateFlow<StatsUi> = range.flatMapLatest { r ->
        val zone = ZoneId.systemDefault()
        val firstDay = LocalDate.now(zone).minusDays(r.days - 1)
        val since = firstDay.atStartOfDay(zone).toInstant().toEpochMilli()
        repo.since(since).map { list ->
            val byDay = list.groupBy { Instant.ofEpochMilli(it.startedAt).atZone(zone).toLocalDate() }
            val barDays = minOf(r.days, 7L)
            val bars = (0 until barDays).map { i ->
                val d = LocalDate.now(zone).minusDays(barDays - 1 - i)
                DayBar(JalaliDate.weekdayName(d.dayOfWeek), byDay[d]?.size ?: 0)
            }
            StatsUi(
                total = list.size,
                success = list.count { it.status == ExecutionStatus.SUCCESS.name },
                failed = list.count { it.status == ExecutionStatus.FAILED.name || it.status == ExecutionStatus.REJECTED.name },
                bars = bars,
                top = list.groupingBy { it.title }.eachCount().entries.sortedByDescending { it.value }.take(5).map { it.key to it.value },
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), StatsUi())
}

@Composable
fun UsageStatsScreen(onBack: () -> Unit, vm: UsageStatsViewModel = hiltViewModel()) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val range by vm.range.collectAsStateWithLifecycle()
    Scaffold(topBar = { AriaTopBar("آمار استفاده", onBack = onBack) }) { pad ->
        Column(
            Modifier.fillMaxSize().padding(pad).padding(horizontal = 16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatsRange.entries.forEach { r ->
                    FilterChip(selected = range == r, onClick = { vm.range.value = r }, label = { Text(r.label) })
                }
            }
            if (ui.total == 0) {
                EmptyState(Icons.Outlined.BarChart, "هنوز داده‌ای ثبت نشده", "آمار فقط از اجرای واقعی فرمان‌ها ساخته می‌شود؛ هیچ عدد نمایشی وجود ندارد.")
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Tile("کل فرمان‌ها", ui.total.fa(), Modifier.weight(1f))
                    Tile("موفق", ui.success.fa(), Modifier.weight(1f))
                    Tile("ناموفق", ui.failed.fa(), Modifier.weight(1f))
                }
                SectionHeader("فرمان‌های روزانه")
                AriaCard { Bars(ui.bars) }
                SectionHeader("پرکاربردترین فرمان‌ها")
                AriaCard {
                    ui.top.forEach { (name, count) ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                            Text(name, modifier = Modifier.weight(1f))
                            Text("${count.fa()} بار", color = AriaTheme.colors.textSecondary)
                        }
                    }
                }
            }
            NotAvailableYetNotice("آمار عبارت بیدارباش، باتری و زمان پاسخ", 8)
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun Tile(label: String, value: String, modifier: Modifier) {
    AriaCard(modifier) {
        Text(value, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
        Text(label, style = MaterialTheme.typography.labelSmall, color = AriaTheme.colors.textSecondary, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
    }
}

@Composable
private fun Bars(bars: List<DayBar>) {
    val max = (bars.maxOfOrNull { it.count } ?: 0).coerceAtLeast(1)
    val color = MaterialTheme.colorScheme.primary
    val track = MaterialTheme.colorScheme.surfaceVariant
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
        bars.forEach { b ->
            Column(horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally) {
                Text(b.count.fa(), style = MaterialTheme.typography.labelSmall)
                Canvas(Modifier.height(120.dp).padding(vertical = 4.dp).fillMaxWidth(0.1f)) {
                    val w = size.width.coerceAtMost(28f)
                    val x = (size.width - w) / 2
                    drawRoundRect(track, Offset(x, 0f), Size(w, size.height), CornerRadius(8f))
                    val h = size.height * b.count / max
                    drawRoundRect(color, Offset(x, size.height - h), Size(w, h), CornerRadius(8f))
                }
                Text(b.label, style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}
