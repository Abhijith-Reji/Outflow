package io.github.abhijithreji.outflow.core.designsystem

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Material 3 Neutral Charcoal + Calm Blue tokens aligned with Stitch DESIGN.md.
private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFF8AB4F8),
    onPrimary = Color(0xFF062E6F),
    primaryContainer = Color(0xFF1F3A60),
    onPrimaryContainer = Color(0xFFD3E3FD),
    secondary = Color(0xFF81C995),
    onSecondary = Color(0xFF062E14),
    secondaryContainer = Color(0xFF163322),
    onSecondaryContainer = Color(0xFFC2E7CC),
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
    secondary = Color(0xFF146C2E),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFD7F0DC),
    onSecondaryContainer = Color(0xFF073B17),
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

@Composable
fun OutflowTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme,
        content = content,
    )
}
