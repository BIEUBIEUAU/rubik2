package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val RubikDarkColorScheme = darkColorScheme(
    primary = NeonCyan,
    onPrimary = OnNeonDark,
    primaryContainer = SurfaceHighest,
    onPrimaryContainer = NeonCyan,
    secondary = NeonGreen,
    onSecondary = OnNeonDark,
    secondaryContainer = SurfaceElevated,
    onSecondaryContainer = NeonGreen,
    tertiary = RecordGold,
    onTertiary = OnNeonDark,
    tertiaryContainer = SurfaceElevated,
    onTertiaryContainer = RecordGold,
    background = ObsidianBg,
    onBackground = TextPrimary,
    surface = SurfaceCard,
    onSurface = TextPrimary,
    surfaceVariant = SurfaceElevated,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = VoidBlack,
    surfaceContainerLow = ObsidianBg,
    surfaceContainer = SurfaceCard,
    surfaceContainerHigh = SurfaceElevated,
    surfaceContainerHighest = SurfaceHighest,
    outline = BorderHairline,
    outlineVariant = BorderFocus,
    error = SignalRed,
    onError = TextPrimary,
)

private val RubikLightColorScheme = lightColorScheme(
    primary = Color(0xFF007A8C),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD9F3F7),
    onPrimaryContainer = Color(0xFF004F5B),
    secondary = Color(0xFF008A46),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD7F8E5),
    onSecondaryContainer = Color(0xFF00572B),
    tertiary = Color(0xFFB38600),
    onTertiary = Color.White,
    background = Color(0xFFF3F6FA),
    onBackground = Color(0xFF0F172A),
    surface = Color.White,
    onSurface = Color(0xFF0F172A),
    surfaceVariant = Color(0xFFE8EEF5),
    onSurfaceVariant = Color(0xFF475569),
    outline = Color(0xFFCBD5E1),
    error = Color(0xFFD91E41),
    onError = Color.White,
)

private val RubikShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun RubikTimerProTheme(
    darkMode: Boolean = true,
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkMode) RubikDarkColorScheme else RubikLightColorScheme,
        typography = RubikTypography,
        shapes = RubikShapes,
        content = content,
    )
}
