package com.flexwall.core.designsystem

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.flexwall.domain.model.ThemeMode

// Violetas de la luna del logo y carmesí del bajo; el oscuro parte de negro puro para AMOLED.
private val Dark = darkColorScheme(
    primary = Color(0xFFBBA0FF), onPrimary = Color(0xFF24104F),
    primaryContainer = Color(0xFF432C82), onPrimaryContainer = Color(0xFFEADDFF),
    secondary = Color(0xFFCBC2DC), onSecondary = Color(0xFF332D41),
    secondaryContainer = Color(0xFF2C2540), onSecondaryContainer = Color(0xFFE8DEF8),
    tertiary = Color(0xFFFF8A93), onTertiary = Color(0xFF5C0A17),
    background = Color.Black, onBackground = Color(0xFFECE8F3),
    surface = Color.Black, onSurface = Color(0xFFECE8F3),
    surfaceVariant = Color(0xFF1E1A29), onSurfaceVariant = Color(0xFFC5BFD1),
    surfaceContainerLowest = Color.Black, surfaceContainerLow = Color(0xFF0D0B13),
    surfaceContainer = Color(0xFF12101A), surfaceContainerHigh = Color(0xFF1A1724),
    surfaceContainerHighest = Color(0xFF231F2F),
    outline = Color(0xFF8D869B), outlineVariant = Color(0xFF38333F),
)

private val Light = lightColorScheme(
    primary = Color(0xFF6440C4), onPrimary = Color.White,
    primaryContainer = Color(0xFFE9DDFF), onPrimaryContainer = Color(0xFF23005C),
    secondary = Color(0xFF605A70), onSecondary = Color.White,
    secondaryContainer = Color(0xFFE7DFF7), onSecondaryContainer = Color(0xFF1D182B),
    tertiary = Color(0xFFA5192D), onTertiary = Color.White,
    background = Color(0xFFFBF9FE), onBackground = Color(0xFF1B1A20),
    surface = Color(0xFFFBF9FE), onSurface = Color(0xFF1B1A20),
    surfaceVariant = Color(0xFFE8E3F0), onSurfaceVariant = Color(0xFF4A4654),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFF5F2FA),
    surfaceContainer = Color(0xFFF0EDF6), surfaceContainerHigh = Color(0xFFEAE6F1),
    surfaceContainerHighest = Color(0xFFE4E0EB),
    outline = Color(0xFF7A7585), outlineVariant = Color(0xFFCBC5D4),
)

@Composable
fun isDark(mode: ThemeMode) = when (mode) {
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
}

@Composable
fun FlexwallTheme(mode: ThemeMode, content: @Composable () -> Unit) = MaterialTheme(
    colorScheme = if (isDark(mode)) Dark else Light,
    shapes = Shapes(medium = RoundedCornerShape(14.dp), large = RoundedCornerShape(20.dp)),
    content = content,
)
