package ir.alita.core.designsystem.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import ir.alita.core.designsystem.R

val Vazirmatn = FontFamily(
    Font(R.font.vazirmatn_regular, FontWeight.Normal),
    Font(R.font.vazirmatn_medium, FontWeight.Medium),
    Font(R.font.vazirmatn_bold, FontWeight.Bold),
    Font(R.font.vazirmatn_black, FontWeight.Black),
)

private fun style(size: Int, weight: FontWeight, line: Int) =
    TextStyle(fontFamily = Vazirmatn, fontWeight = weight, fontSize = size.sp, lineHeight = line.sp)

val AlitaTypography = Typography(
    displayLarge = style(40, FontWeight.Black, 52),
    displayMedium = style(34, FontWeight.Bold, 44),
    displaySmall = style(28, FontWeight.Bold, 38),
    headlineLarge = style(26, FontWeight.Bold, 36),
    headlineMedium = style(22, FontWeight.Bold, 32),
    headlineSmall = style(20, FontWeight.Bold, 30),
    titleLarge = style(18, FontWeight.Bold, 28),
    titleMedium = style(16, FontWeight.Bold, 26),
    titleSmall = style(14, FontWeight.Medium, 22),
    bodyLarge = style(16, FontWeight.Normal, 26),
    bodyMedium = style(14, FontWeight.Normal, 23),
    bodySmall = style(12, FontWeight.Normal, 20),
    labelLarge = style(14, FontWeight.Medium, 20),
    labelMedium = style(12, FontWeight.Medium, 18),
    labelSmall = style(11, FontWeight.Medium, 16),
)
