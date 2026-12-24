package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val ViewTrackDarkColorScheme = darkColorScheme(
    primary = TelemetryCyan,
    onPrimary = Color(0xFF001E26),
    primaryContainer = CyanContainer,
    onPrimaryContainer = OnCyanContainer,
    secondary = SteelSecondary,
    onSecondary = Color(0xFF0F172A),
    secondaryContainer = SlateCard,
    onSecondaryContainer = IceText,
    tertiary = StatusMovingGreen,
    onTertiary = Color(0xFF052E16),
    background = ObsidianBg,
    onBackground = IceText,
    surface = GraphiteSurface,
    onSurface = IceText,
    surfaceVariant = SlateCard,
    onSurfaceVariant = MutedText,
    outline = SlateBorder,
    error = StatusParkedLongRed,
    onError = Color.White
)

private val ViewTrackLightColorScheme = lightColorScheme(
    primary = TelemetryCyanDark,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFCFFAFE),
    onPrimaryContainer = Color(0xFF083344),
    secondary = Color(0xFF475569),
    onSecondary = Color.White,
    secondaryContainer = LightSurfaceVariant,
    onSecondaryContainer = LightOnText,
    tertiary = StatusMovingGreen,
    onTertiary = Color.White,
    background = LightBg,
    onBackground = LightOnText,
    surface = LightSurface,
    onSurface = LightOnText,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = Color(0xFF475569),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF8FAFC),
    surfaceContainer = Color(0xFFF1F5F9),
    surfaceContainerHigh = Color(0xFFE2E8F0),
    surfaceContainerHighest = Color(0xFFE2E8F0),
    outline = Color(0xFFCBD5E1),
    error = StatusParkedLongRed,
    onError = Color.White
)

private val ViewTrackShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp)
)

@Composable
fun ViewTrackTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) ViewTrackDarkColorScheme else ViewTrackLightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = ViewTrackTypography,
        shapes = ViewTrackShapes,
        content = content
    )
}
