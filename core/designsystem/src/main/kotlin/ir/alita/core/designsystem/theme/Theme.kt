package ir.alita.core.designsystem.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

private val DarkScheme = darkColorScheme(
    primary = AlitaPalette.Violet,
    onPrimary = Color.White,
    primaryContainer = AlitaPalette.VioletDeep,
    onPrimaryContainer = Color.White,
    secondary = AlitaPalette.Aqua,
    onSecondary = AlitaPalette.Night,
    tertiary = AlitaPalette.Amber,
    error = AlitaPalette.Coral,
    onError = Color.White,
    // Transparent so every Scaffold shows the shared AlitaBackdrop (night gradient + horizon).
    background = Color.Transparent,
    onBackground = AlitaPalette.InkHigh,
    surface = AlitaPalette.NightSurface,
    onSurface = AlitaPalette.InkHigh,
    surfaceVariant = AlitaPalette.NightSurfaceHigh,
    onSurfaceVariant = AlitaPalette.InkMedium,
    surfaceContainer = AlitaPalette.NightSurface,
    surfaceContainerHigh = AlitaPalette.NightSurfaceHigh,
    surfaceContainerHighest = AlitaPalette.NightSurfaceHigh,
    surfaceContainerLow = AlitaPalette.NightSurface,
    outline = AlitaPalette.NightOutline,
    outlineVariant = AlitaPalette.NightOutline,
)

private val LightScheme = lightColorScheme(
    primary = AlitaPalette.VioletDeep,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE6E0FF),
    onPrimaryContainer = AlitaPalette.InkDark,
    secondary = Color(0xFF0FB497),
    onSecondary = Color.White,
    tertiary = Color(0xFFD88A0F),
    error = Color(0xFFE23A5C),
    background = AlitaPalette.Paper,
    onBackground = AlitaPalette.InkDark,
    surface = AlitaPalette.PaperSurface,
    onSurface = AlitaPalette.InkDark,
    surfaceVariant = Color(0xFFEEF0F7),
    onSurfaceVariant = AlitaPalette.InkDarkMedium,
    surfaceContainer = AlitaPalette.PaperSurface,
    surfaceContainerHigh = Color(0xFFEEF0F7),
    surfaceContainerHighest = Color(0xFFE8EAF3),
    surfaceContainerLow = AlitaPalette.PaperSurface,
    outline = AlitaPalette.PaperOutline,
    outlineVariant = AlitaPalette.PaperOutline,
)

val AlitaShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

/**
 * Alita theme. The brand is night-only (every Canva design is dark), so dark is the default
 * whatever the system setting is. The whole app is forced RTL because all content is Persian.
 */
@Composable
fun AlitaTheme(darkTheme: Boolean = true, content: @Composable () -> Unit) {
    CompositionLocalProvider(
        LocalLayoutDirection provides LayoutDirection.Rtl,
        LocalAriaColors provides if (darkTheme) DarkExtended else LightExtended,
    ) {
        MaterialTheme(
            colorScheme = if (darkTheme) DarkScheme else LightScheme,
            typography = AlitaTypography,
            shapes = AlitaShapes,
            content = content,
        )
    }
}

object AlitaTheme {
    val colors: AlitaExtendedColors
        @Composable get() = LocalAriaColors.current
}
