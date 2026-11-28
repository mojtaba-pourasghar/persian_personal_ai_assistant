package ir.aria.core.designsystem.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/** Brand palette from the Aria brand sheet (Canva designs). */
object AriaPalette {
    val Night = Color(0xFF0E1020)
    val NightSurface = Color(0xFF161A2E)
    val NightSurfaceHigh = Color(0xFF1E2340)
    val NightOutline = Color(0xFF2C3156)
    val Violet = Color(0xFF7C5CFF)
    val VioletDeep = Color(0xFF5B3DF5)
    val Aqua = Color(0xFF2EE6C5)
    val Amber = Color(0xFFFFB547)
    val Coral = Color(0xFFFF5C7A)
    val Green = Color(0xFF3DDC97)
    val Paper = Color(0xFFF6F7FB)
    val PaperSurface = Color(0xFFFFFFFF)
    val PaperOutline = Color(0xFFE1E3EE)
    val InkHigh = Color(0xFFF3F4FA)
    val InkMedium = Color(0xFFA5A9C6)
    val InkDark = Color(0xFF15172A)
    val InkDarkMedium = Color(0xFF5D6283)
}

/** Semantic colours not covered by Material's ColorScheme. */
@Immutable
data class AriaExtendedColors(
    val success: Color,
    val warning: Color,
    val danger: Color,
    val accent: Color,
    val cardBorder: Color,
    val textSecondary: Color,
)

val DarkExtended = AriaExtendedColors(
    success = AriaPalette.Green,
    warning = AriaPalette.Amber,
    danger = AriaPalette.Coral,
    accent = AriaPalette.Aqua,
    cardBorder = AriaPalette.NightOutline,
    textSecondary = AriaPalette.InkMedium,
)

val LightExtended = AriaExtendedColors(
    success = Color(0xFF1FA971),
    warning = Color(0xFFD88A0F),
    danger = Color(0xFFE23A5C),
    accent = Color(0xFF0FB497),
    cardBorder = AriaPalette.PaperOutline,
    textSecondary = AriaPalette.InkDarkMedium,
)

val LocalAriaColors = staticCompositionLocalOf { DarkExtended }
