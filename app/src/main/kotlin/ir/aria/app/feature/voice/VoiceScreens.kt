package ir.aria.app.feature.voice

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
import ir.aria.app.util.fa
import ir.aria.core.designsystem.component.AriaCard
import ir.aria.core.designsystem.component.AriaTopBar
import ir.aria.core.designsystem.component.NotAvailableYetNotice
import ir.aria.core.designsystem.component.PrimaryButton
import ir.aria.core.designsystem.component.SectionHeader
import ir.aria.core.designsystem.theme.AriaTheme

/** Enrollment sentences: phonetically varied, includes the wake phrase (used by phase 3). */
val EnrollmentSentences = listOf(
    "سلام آریا، امروز هوا چطوره؟",
    "تلگرام رو باز کن و پیام‌های جدید رو بخون.",
    "فردا ساعت هشت صبح یادم بنداز به مادرم زنگ بزنم.",
    "صدای گوشی رو کم کن و برو به صفحه اصلی.",
    "سلام آریا، فایل‌های امروز رو پیدا کن.",
    "قرار جلسه با تیم ساعت ده و نیمه.",
    "یک، دو، سه، چهار، پنج، شش، هفت، هشت، نه، ده.",
    "سلام آریا، گوش کن.",
)

@Composable
fun VoiceSetupScreen(onBack: () -> Unit) {
    Scaffold(topBar = { AriaTopBar("ثبت صدا", onBack = onBack) }) { pad ->
        Column(
            Modifier.fillMaxSize().padding(pad).padding(horizontal = 16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("بیایید صدای شما را ثبت کنیم", style = MaterialTheme.typography.headlineSmall)
            Text(
                "آریا با چند جمله کوتاه، ویژگی‌های صدای شما را یاد می‌گیرد تا فقط به فرمان شما پاسخ دهد.",
                style = MaterialTheme.typography.bodyMedium, color = AriaTheme.colors.textSecondary,
            )
            AriaCard {
                Tip(Icons.Outlined.Lock, "پروفایل صوتی رمزگذاری‌شده و فقط روی همین گوشی ذخیره می‌شود. صدای خام پس از ساخت پروفایل حذف می‌شود.")
                Tip(Icons.Outlined.Hearing, "در اتاقی ساکت و با فاصله معمولی از گوشی صحبت کنید.")
                Tip(Icons.Outlined.RecordVoiceOver, "با لحن عادی خودتان بخوانید؛ لازم نیست رسمی صحبت کنید.")
            }
            SectionHeader("جمله‌هایی که خوانده می‌شوند")
            EnrollmentSentences.forEachIndexed { i, s ->
                AriaCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("${(i + 1).fa()}.", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Text(s, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
            NotAvailableYetNotice("ضبط و ساخت پروفایل صوتی (Speaker Verification)", 3)
            PrimaryButton("شروع ضبط", onClick = {}, enabled = false, icon = Icons.Outlined.Mic)
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
fun VoiceTrainingScreen(onBack: () -> Unit) {
    Scaffold(topBar = { AriaTopBar("آموزش صدا", onBack = onBack) }) { pad ->
        Column(
            Modifier.fillMaxSize().padding(pad).padding(horizontal = 16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            SectionHeader("عبارت بیدارباش", Icons.Outlined.Hearing)
            AriaCard {
                Text("«سلام آریا»", style = MaterialTheme.typography.headlineSmall)
                Text(
                    "نسخه اول به‌صورت شخصی (Few-shot) کار می‌کند: عبارت را ۱۰ بار می‌گویید و آریا الگوی صدای شما را می‌سازد. " +
                        "مدل عمومی بعداً با داده‌های جمع‌آوری‌شده (فقط با اجازه شما) آموزش داده می‌شود.",
                    style = MaterialTheme.typography.bodySmall, color = AriaTheme.colors.textSecondary,
                )
            }
            NotAvailableYetNotice("ضبط نمونه‌های بیدارباش و تست زنده", 2)
            SectionHeader("تست تشخیص هویت", Icons.Outlined.RecordVoiceOver)
            AriaCard {
                Text("نرخ پذیرش اشتباه (FAR): اندازه‌گیری نشده", style = MaterialTheme.typography.bodyMedium)
                Text("نرخ رد اشتباه (FRR): اندازه‌گیری نشده", style = MaterialTheme.typography.bodyMedium)
                Text(
                    "این اعداد فقط از آزمایش واقعی روی همین گوشی محاسبه می‌شوند.",
                    style = MaterialTheme.typography.bodySmall, color = AriaTheme.colors.textSecondary,
                )
            }
            NotAvailableYetNotice("ارزیابی FAR/FRR", 3)
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun Tip(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String) {
    Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = AriaTheme.colors.accent)
        Spacer(Modifier.width(10.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium)
    }
}
