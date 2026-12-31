package io.github.abhijithreji.outflow.core.designsystem

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Density
import io.github.abhijithreji.outflow.domain.model.FontScaleOption
import io.github.abhijithreji.outflow.domain.model.ThemeMode

@Immutable
data class OutflowSemanticColors(
    val savings: Color,
    val savingsContainer: Color,
    val onSavingsContainer: Color,
    val warning: Color,
    val warningContainer: Color,
    val onWarningContainer: Color,
    val error: Color,
    val errorContainer: Color,
    val onErrorContainer: Color,
    val isDark: Boolean,
)

private val DarkSemanticColors = OutflowSemanticColors(
    savings = Color(0xFF81C995),
    savingsContainer = Color(0xFF163322),
    onSavingsContainer = Color(0xFFC2E7CC),
    warning = Color(0xFFF5BE62),
    warningContainer = Color(0xFF382A0E),
    onWarningContainer = Color(0xFFFFE0A3),
    error = Color(0xFFF28B82),
    errorContainer = Color(0xFF3D1C1B),
    onErrorContainer = Color(0xFFFAD2CF),
    isDark = true,
)

private val LightSemanticColors = OutflowSemanticColors(
    savings = Color(0xFF146C2E),
    savingsContainer = Color(0xFFD7F0DC),
    onSavingsContainer = Color(0xFF073B17),
    warning = Color(0xFF9A5B00),
    warningContainer = Color(0xFFFEF1D6),
    onWarningContainer = Color(0xFF4E2B00),
    error = Color(0xFFB3261E),
    errorContainer = Color(0xFFFCE8E6),
    onErrorContainer = Color(0xFF601410),
    isDark = false,
)

val LocalOutflowColors = compositionLocalOf { DarkSemanticColors }

// Material 3 Neutral Charcoal + Calm Blue tokens aligned with Stitch DESIGN.md.
private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFF8AB4F8),
    onPrimary = Color(0xFF062E6F),
    primaryContainer = Color(0xFF1F3A60),
    onPrimaryContainer = Color(0xFFD3E3FD),
    secondary = Color(0xFFB4C5E4),
    onSecondary = Color(0xFF142947),
    secondaryContainer = Color(0xFF1F3A60),
    onSecondaryContainer = Color(0xFFD3E3FD),
    tertiary = Color(0xFFF5BE62),
    onTertiary = Color(0xFF2E1B00),
    tertiaryContainer = Color(0xFF382A0E),
    onTertiaryContainer = Color(0xFFFFE0A3),
    error = Color(0xFFF28B82),
    onError = Color(0xFF3D0609),
    errorContainer = Color(0xFF3D1C1B),
    onErrorContainer = Color(0xFFFAD2CF),
    background = Color(0xFF121316),
    onBackground = Color(0xFFE6E8EC),
    surface = Color(0xFF1A1C1F),
    onSurface = Color(0xFFE6E8EC),
    surfaceVariant = Color(0xFF23262A),
    onSurfaceVariant = Color(0xFFB0B5BD),
    surfaceContainerLowest = Color(0xFF121316),
    surfaceContainerLow = Color(0xFF1A1C1F),
    surfaceContainer = Color(0xFF23262A),
    surfaceContainerHigh = Color(0xFF2D3035),
    outline = Color(0xFF5C6066),
    outlineVariant = Color(0xFF34373D),
)

private val LightColorScheme = lightColorScheme(
    primary = Color(0xFF0B57D0),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD3E3FD),
    onPrimaryContainer = Color(0xFF041E49),
    secondary = Color(0xFF3E5F90),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFD3E3FD),
    onSecondaryContainer = Color(0xFF041E49),
    tertiary = Color(0xFF9A5B00),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFEF1D6),
    onTertiaryContainer = Color(0xFF4E2B00),
    error = Color(0xFFB3261E),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFCE8E6),
    onErrorContainer = Color(0xFF601410),
    background = Color(0xFFF7F8FA),
    onBackground = Color(0xFF1A1C1E),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF1A1C1E),
    surfaceVariant = Color(0xFFF0F2F5),
    onSurfaceVariant = Color(0xFF45494F),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF7F8FA),
    surfaceContainer = Color(0xFFF0F2F5),
    surfaceContainerHigh = Color(0xFFE5E8EC),
    outline = Color(0xFF74777F),
    outlineVariant = Color(0xFFD3D6DC),
)

fun TextStyle.tabularNums(): TextStyle = copy(fontFeatureSettings = "tnum")

@Composable
fun resolveIsDark(themeMode: ThemeMode): Boolean = when (themeMode) {
    ThemeMode.DARK -> true
    ThemeMode.LIGHT -> false
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
}

@Composable
fun OutflowTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    fontScaleOption: FontScaleOption = FontScaleOption.DEFAULT,
    content: @Composable () -> Unit,
) {
    val isDark = resolveIsDark(themeMode)
    val baseDensity = LocalDensity.current
    val scaledDensity = remember(baseDensity.density, baseDensity.fontScale, fontScaleOption) {
        Density(
            density = baseDensity.density,
            fontScale = baseDensity.fontScale * fontScaleOption.scale,
        )
    }
    CompositionLocalProvider(
        LocalOutflowColors provides if (isDark) DarkSemanticColors else LightSemanticColors,
        LocalDensity provides scaledDensity,
    ) {
        MaterialTheme(
            colorScheme = if (isDark) DarkColorScheme else LightColorScheme,
            typography = Typography(),
            content = content,
        )
    }
}
