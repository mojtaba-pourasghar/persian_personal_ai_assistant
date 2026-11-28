package ir.aria.core.designsystem.theme

import androidx.compose.foundation.isSystemInDarkTheme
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
    primary = AriaPalette.Violet,
    onPrimary = Color.White,
    primaryContainer = AriaPalette.VioletDeep,
    onPrimaryContainer = Color.White,
    secondary = AriaPalette.Aqua,
    onSecondary = AriaPalette.Night,
    tertiary = AriaPalette.Amber,
    error = AriaPalette.Coral,
    onError = Color.White,
    background = AriaPalette.Night,
    onBackground = AriaPalette.InkHigh,
    surface = AriaPalette.NightSurface,
    onSurface = AriaPalette.InkHigh,
    surfaceVariant = AriaPalette.NightSurfaceHigh,
    onSurfaceVariant = AriaPalette.InkMedium,
    surfaceContainer = AriaPalette.NightSurface,
    surfaceContainerHigh = AriaPalette.NightSurfaceHigh,
    surfaceContainerHighest = AriaPalette.NightSurfaceHigh,
    surfaceContainerLow = AriaPalette.NightSurface,
    outline = AriaPalette.NightOutline,
    outlineVariant = AriaPalette.NightOutline,
)

private val LightScheme = lightColorScheme(
    primary = AriaPalette.VioletDeep,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE6E0FF),
    onPrimaryContainer = AriaPalette.InkDark,
    secondary = Color(0xFF0FB497),
    onSecondary = Color.White,
    tertiary = Color(0xFFD88A0F),
    error = Color(0xFFE23A5C),
    background = AriaPalette.Paper,
    onBackground = AriaPalette.InkDark,
    surface = AriaPalette.PaperSurface,
    onSurface = AriaPalette.InkDark,
    surfaceVariant = Color(0xFFEEF0F7),
    onSurfaceVariant = AriaPalette.InkDarkMedium,
    surfaceContainer = AriaPalette.PaperSurface,
    surfaceContainerHigh = Color(0xFFEEF0F7),
    surfaceContainerHighest = Color(0xFFE8EAF3),
    surfaceContainerLow = AriaPalette.PaperSurface,
    outline = AriaPalette.PaperOutline,
    outlineVariant = AriaPalette.PaperOutline,
)

val AriaShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

/** Aria theme. The whole app is forced RTL because all content is Persian. */
@Composable
fun AriaTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    CompositionLocalProvider(
        LocalLayoutDirection provides LayoutDirection.Rtl,
        LocalAriaColors provides if (darkTheme) DarkExtended else LightExtended,
    ) {
        MaterialTheme(
            colorScheme = if (darkTheme) DarkScheme else LightScheme,
            typography = AriaTypography,
            shapes = AriaShapes,
            content = content,
        )
    }
}

object AriaTheme {
    val colors: AriaExtendedColors
        @Composable get() = LocalAriaColors.current
}
