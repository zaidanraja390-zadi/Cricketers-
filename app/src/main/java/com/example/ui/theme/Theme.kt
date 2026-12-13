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
    primary = Color(0xFF4CD68A),
    onPrimary = Color(0xFF00391D),
    primaryContainer = PitchEmerald,
    onPrimaryContainer = PitchEmeraldContainer,
    secondary = FloodlightGoldBright,
    onSecondary = Color(0xFF281B00),
    secondaryContainer = Color(0xFF4D3800),
    onSecondaryContainer = FloodlightGoldContainer,
    tertiary = Color(0xFF66D7C5),
    onTertiary = Color(0xFF003730),
    tertiaryContainer = TurfTeal,
    onTertiaryContainer = TurfTealContainer,
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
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
    onSecondary = Color(0xFF1F1600),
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
    onBackground = Color(0xFF101C15),
    surface = StadiumSurface,
    onSurface = Color(0xFF101C15),
    surfaceVariant = StadiumSurfaceVariant,
    onSurfaceVariant = Color(0xFF3E5145),
    outline = StadiumOutline
)

val PitchPulseShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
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
