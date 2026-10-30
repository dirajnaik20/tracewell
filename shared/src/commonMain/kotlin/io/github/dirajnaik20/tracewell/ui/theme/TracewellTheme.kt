package io.github.dirajnaik20.tracewell.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/** Roles, not raw colours: each has light, dark and increased-contrast values. */
@Immutable
class TracewellColors(
    val background: Color,
    val surface: Color,
    val tile: Color,
    val tileStrong: Color,
    val divider: Color,
    val content: Color,
    val contentSecondary: Color,
    val accent: Color,
    val onAccent: Color,
    val accentContainer: Color,
    val error: Color,
    val errorContainer: Color,
    val warning: Color,
    val info: Color,
    val chrome: Color,
    val isDark: Boolean,
)

private val LightColors = TracewellColors(
    background = Color(0xFFFAF9FE),
    surface = Color(0xFFFFFFFF),
    tile = Color(0xFFEEEDF3),
    tileStrong = Color(0xFFE3E2E7),
    divider = Color(0xFFE9E7ED),
    content = Color(0xFF1A1B1F),
    contentSecondary = Color(0xFF3E4949),
    accent = Color(0xFF005E5F),
    onAccent = Color(0xFFFFFFFF),
    accentContainer = Color(0xFFD5E6E4),
    error = Color(0xFFD70015),
    errorContainer = Color(0xFFFFE5E3),
    warning = Color(0xFF9A5B00),
    info = Color(0xFF0060C0),
    chrome = Color(0xCCFAF9FE),
    isDark = false,
)

private val DarkColors = TracewellColors(
    background = Color(0xFF000000),
    surface = Color(0xFF1C1C1E),
    tile = Color(0xFF2C2C2E),
    tileStrong = Color(0xFF3A3A3C),
    divider = Color(0xFF38383A),
    content = Color(0xFFFFFFFF),
    contentSecondary = Color(0xFF98989D),
    accent = Color(0xFF3CD3C6),
    onAccent = Color(0xFF00201F),
    accentContainer = Color(0xFF123F3C),
    error = Color(0xFFFF453A),
    errorContainer = Color(0xFF3A1614),
    warning = Color(0xFFFFB340),
    info = Color(0xFF64A8FF),
    chrome = Color(0xCC000000),
    isDark = true,
)

private fun TracewellColors.highContrast(accent: Color, content: Color, secondary: Color, divider: Color) =
    TracewellColors(
        background, surface, tile, tileStrong, divider, content, secondary, accent, onAccent,
        accentContainer, error, errorContainer, warning, info, chrome, isDark,
    )

private val LightHighContrast = LightColors.highContrast(
    accent = Color(0xFF005C5C), content = Color(0xFF000000),
    secondary = Color(0xFF263030), divider = Color(0xFF8A8A8E),
)

private val DarkHighContrast = DarkColors.highContrast(
    accent = Color(0xFF7EEDE3), content = Color(0xFFFFFFFF),
    secondary = Color(0xFFD1D1D6), divider = Color(0xFF8E8E93),
)

/** Reduce Motion / Increase Contrast / Reduce Transparency, fed by small platform hooks. */
@Immutable
data class AccessibilitySettings(
    val reduceMotion: Boolean = false,
    val increaseContrast: Boolean = false,
    val reduceTransparency: Boolean = false,
)

@Immutable
class TracewellType(
    val navTitle: TextStyle,
    val title: TextStyle,
    val body: TextStyle,
    val bodyMedium: TextStyle,
    val bodyStrong: TextStyle,
    val caption: TextStyle,
    val captionStrong: TextStyle,
    val sectionLabel: TextStyle,
    val tabLabel: TextStyle,
    val mono: TextStyle,
    val monoStrong: TextStyle,
    val monoItalic: TextStyle,
)

/** Platform font for UI; monospace only for data, SQL and logs. All sizes are sp so they follow system text size. */
private val Type = TracewellType(
    navTitle = TextStyle(fontSize = 17.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.025).em),
    title = TextStyle(fontSize = 17.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold),
    body = TextStyle(fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Normal),
    bodyMedium = TextStyle(fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium),
    bodyStrong = TextStyle(fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold),
    caption = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium),
    captionStrong = TextStyle(fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.025.em),
    sectionLabel = TextStyle(fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.05.em),
    tabLabel = TextStyle(fontSize = 11.sp, lineHeight = 13.sp, fontWeight = FontWeight.SemiBold),
    mono = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.Medium),
    monoStrong = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.Bold),
    monoItalic = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.Medium, fontStyle = FontStyle.Italic),
)

object TracewellSpacing {
    val screenEdge = 16.dp
    val cardRadius = 12.dp
    val tileRadius = 8.dp
    val chipRadius = 4.dp
    val minTouchTarget = 44.dp
}

private val LocalColors = staticCompositionLocalOf { LightColors }
private val LocalType = staticCompositionLocalOf { Type }
private val LocalAccessibility = staticCompositionLocalOf { AccessibilitySettings() }

object Tracewell {
    val colors: TracewellColors
        @Composable @ReadOnlyComposable get() = LocalColors.current
    val type: TracewellType
        @Composable @ReadOnlyComposable get() = LocalType.current
    val accessibility: AccessibilitySettings
        @Composable @ReadOnlyComposable get() = LocalAccessibility.current
}

@Composable
fun TracewellTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    accessibility: AccessibilitySettings = AccessibilitySettings(),
    content: @Composable () -> Unit,
) {
    val colors = when {
        darkTheme && accessibility.increaseContrast -> DarkHighContrast
        darkTheme -> DarkColors
        accessibility.increaseContrast -> LightHighContrast
        else -> LightColors
    }
    val scheme = if (darkTheme) {
        darkColorScheme(
            primary = colors.accent, onPrimary = colors.onAccent, background = colors.background,
            surface = colors.surface, onSurface = colors.content, error = colors.error,
        )
    } else {
        lightColorScheme(
            primary = colors.accent, onPrimary = colors.onAccent, background = colors.background,
            surface = colors.surface, onSurface = colors.content, error = colors.error,
        )
    }
    CompositionLocalProvider(
        LocalColors provides colors,
        LocalType provides Type,
        LocalAccessibility provides accessibility,
    ) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}
