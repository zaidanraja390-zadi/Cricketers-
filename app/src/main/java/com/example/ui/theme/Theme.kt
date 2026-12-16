package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFF34D399),
    onPrimary = Color(0xFF003822),
    primaryContainer = Color(0xFF065F46),
    onPrimaryContainer = PitchEmeraldContainer,
    secondary = FloodlightGoldBright,
    onSecondary = Color(0xFF2E1A00),
    secondaryContainer = Color(0xFF5C3A00),
    onSecondaryContainer = FloodlightGoldContainer,
    tertiary = Color(0xFF38BDF8),
    onTertiary = Color(0xFF00334E),
    tertiaryContainer = Color(0xFF075985),
    onTertiaryContainer = TurfTealContainer,
    error = Color(0xFFFF8FA3),
    onError = Color(0xFF5C0018),
    errorContainer = Color(0xFF881337),
    onErrorContainer = CricketCrimsonContainer,
    background = NightTurfBackground,
    onBackground = NightTurfText,
    surface = NightTurfSurface,
    onSurface = NightTurfText,
    surfaceVariant = NightTurfSurfaceHigh,
    onSurfaceVariant = NightTurfMuted,
    outline = NightTurfOutline
)

private val LightColorScheme = lightColorScheme(
    primary = PitchEmerald,
    onPrimary = Color.White,
    primaryContainer = PitchEmeraldContainer,
    onPrimaryContainer = OnPitchEmeraldContainer,
    secondary = FloodlightGold,
    onSecondary = Color(0xFF231500),
    secondaryContainer = FloodlightGoldContainer,
    onSecondaryContainer = OnFloodlightGoldContainer,
    tertiary = TurfTeal,
    onTertiary = Color.White,
    tertiaryContainer = TurfTealContainer,
    onTertiaryContainer = OnTurfTealContainer,
    error = CricketCrimson,
    onError = Color.White,
    errorContainer = CricketCrimsonContainer,
    onErrorContainer = OnCricketCrimsonContainer,
    background = StadiumCream,
    onBackground = Color(0xFF0B1F16),
    surface = StadiumSurface,
    onSurface = Color(0xFF0B1F16),
    surfaceVariant = StadiumSurfaceVariant,
    onSurfaceVariant = Color(0xFF355345),
    outline = StadiumOutline
)

val PitchPulseShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun PitchPulseTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = PitchPulseTypography,
        shapes = PitchPulseShapes,
        content = content
    )
}
