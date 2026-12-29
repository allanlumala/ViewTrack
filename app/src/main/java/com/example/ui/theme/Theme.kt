package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R

object ViewTrackColors {
    val MovingGreen = Color(0xFF22C55E)
    val ParkedAmber = Color(0xFFF59E0B)
    val ParkedRed = Color(0xFFEF4444)
    val WarningAmber = Color(0xFFF59E0B)
    val EngineStartEmerald = Color(0xFF10B981)
    val EngineCutRed = Color(0xFFEF4444)
    val LightMovingGreen = Color(0xFF16A34A)
    val LightParkedAmber = Color(0xFFD97706)
    val LightParkedRed = Color(0xFFDC2626)
    val GeofenceCyan = Color(0xFF06B6D4)
    val GeofenceStrokeCyan = Color(0xFF22D3EE)
    val ClusterLineSlate = Color(0xFF94A3B8)

    // Dark theme palette (Deep Maritime Navy matching #0E2130 logo)
    val DarkBg = Color(0xFF0B1520)
    val DarkSurface = Color(0xFF132231)
    val DarkSurfaceVariant = Color(0xFF1B2E40)
    val DarkBorder = Color(0xFF22364A)
    val DarkText = Color(0xFFF1F5F9)
    val DarkTextMuted = Color(0xFF94A3B8)
    val DarkPrimary = Color(0xFF22D3EE)
    val DarkOnPrimary = Color(0xFF052028)
    val DarkPrimaryContainer = Color(0xFF0E3A47)
    val DarkOnPrimaryContainer = Color(0xFFA5F3FC)

    // Light theme palette (Crisp Cool Slate with Sea Breath selected container accent)
    val LightBg = Color(0xFFF4F7F9)
    val LightSurface = Color(0xFFFFFFFF)
    val LightSurfaceVariant = Color(0xFFEAF0F4)
    val LightBorder = Color(0xFFE2E8F0)
    val LightText = Color(0xFF0F172A)
    val LightTextMuted = Color(0xFF475569)
    val LightPrimary = Color(0xFF0E7490)
    val LightOnPrimary = Color(0xFFFFFFFF)
    val LightPrimaryContainer = Color(0xFFC7E4E2)
    val LightOnPrimaryContainer = Color(0xFF083344)
}

private val DarkColorScheme = darkColorScheme(
    primary = ViewTrackColors.DarkPrimary,
    onPrimary = ViewTrackColors.DarkOnPrimary,
    primaryContainer = ViewTrackColors.DarkPrimaryContainer,
    onPrimaryContainer = ViewTrackColors.DarkOnPrimaryContainer,
    secondary = ViewTrackColors.DarkPrimary,
    onSecondary = ViewTrackColors.DarkOnPrimary,
    background = ViewTrackColors.DarkBg,
    onBackground = ViewTrackColors.DarkText,
    surface = ViewTrackColors.DarkSurface,
    onSurface = ViewTrackColors.DarkText,
    surfaceVariant = ViewTrackColors.DarkSurfaceVariant,
    onSurfaceVariant = ViewTrackColors.DarkTextMuted,
    outline = ViewTrackColors.DarkBorder,
    outlineVariant = ViewTrackColors.DarkBorder,
    error = ViewTrackColors.ParkedRed,
    onError = Color.White
)

private val LightColorScheme = lightColorScheme(
    primary = ViewTrackColors.LightPrimary,
    onPrimary = ViewTrackColors.LightOnPrimary,
    primaryContainer = ViewTrackColors.LightPrimaryContainer,
    onPrimaryContainer = ViewTrackColors.LightOnPrimaryContainer,
    secondary = ViewTrackColors.LightPrimary,
    onSecondary = ViewTrackColors.LightOnPrimary,
    background = ViewTrackColors.LightBg,
    onBackground = ViewTrackColors.LightText,
    surface = ViewTrackColors.LightSurface,
    onSurface = ViewTrackColors.LightText,
    surfaceVariant = ViewTrackColors.LightSurfaceVariant,
    onSurfaceVariant = ViewTrackColors.LightTextMuted,
    outline = ViewTrackColors.LightBorder,
    outlineVariant = ViewTrackColors.LightBorder,
    error = ViewTrackColors.ParkedRed,
    onError = Color.White
)

val DisplayFontFamily = FontFamily(
    Font(R.font.space_grotesk, FontWeight.Normal),
    Font(R.font.space_grotesk, FontWeight.Medium),
    Font(R.font.space_grotesk, FontWeight.SemiBold),
    Font(R.font.space_grotesk, FontWeight.Bold)
)

val BodyFontFamily = FontFamily(
    Font(R.font.plus_jakarta_sans, FontWeight.Normal),
    Font(R.font.plus_jakarta_sans, FontWeight.Medium),
    Font(R.font.plus_jakarta_sans, FontWeight.SemiBold),
    Font(R.font.plus_jakarta_sans, FontWeight.Bold)
)

val MonoFontFamily = FontFamily(
    Font(R.font.jetbrains_mono, FontWeight.Normal),
    Font(R.font.jetbrains_mono, FontWeight.Medium),
    Font(R.font.jetbrains_mono, FontWeight.SemiBold),
    Font(R.font.jetbrains_mono, FontWeight.Bold)
)

val ViewTrackTypography = Typography(
    headlineMedium = TextStyle(
        fontFamily = DisplayFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        lineHeight = 30.sp
    ),
    titleLarge = TextStyle(
        fontFamily = DisplayFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 20.sp,
        lineHeight = 26.sp
    ),
    titleMedium = TextStyle(
        fontFamily = DisplayFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 17.sp,
        lineHeight = 22.sp
    ),
    titleSmall = TextStyle(
        fontFamily = DisplayFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 20.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = BodyFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = BodyFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodySmall = TextStyle(
        fontFamily = BodyFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelLarge = TextStyle(
        fontFamily = BodyFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 18.sp
    ),
    labelMedium = TextStyle(
        fontFamily = BodyFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelSmall = TextStyle(
        fontFamily = BodyFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp
    )
)

val ViewTrackShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

val LocalIsDarkTheme = staticCompositionLocalOf { true }

@Composable
fun ViewTrackTheme(
    darkTheme: Boolean,
    content: @Composable () -> Unit
) {
    CompositionLocalProvider(LocalIsDarkTheme provides darkTheme) {
        MaterialTheme(
            colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme,
            typography = ViewTrackTypography,
            shapes = ViewTrackShapes,
            content = content
        )
    }
}
