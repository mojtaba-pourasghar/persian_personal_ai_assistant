package ir.alita.app.feature.voice

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Hearing
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import ir.alita.app.util.fa
import ir.alita.core.designsystem.component.AlitaCard
import ir.alita.core.designsystem.component.AlitaTopBar
import ir.alita.core.designsystem.component.NotAvailableYetNotice
import ir.alita.core.designsystem.component.PrimaryButton
import ir.alita.core.designsystem.component.SectionHeader
import ir.alita.core.designsystem.theme.AlitaTheme

/** Enrollment sentences: phonetically varied, includes the wake phrase (used by phase 3). */
val EnrollmentSentences = listOf(
    "سلام آلیتا، امروز هوا چطوره؟",
    "تلگرام رو باز کن و پیام‌های جدید رو بخون.",
    "فردا ساعت هشت صبح یادم بنداز به مادرم زنگ بزنم.",
    "صدای گوشی رو کم کن و برو به صفحه اصلی.",
    "سلام آلیتا، فایل‌های امروز رو پیدا کن.",
    "قرار جلسه با تیم ساعت ده و نیمه.",
    "یک، دو، سه، چهار، پنج، شش، هفت، هشت، نه، ده.",
    "سلام آلیتا، گوش کن.",
)

@Composable
internal fun Tip(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String) {
    Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = AlitaTheme.colors.accent)
        Spacer(Modifier.width(10.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium)
    }
}
