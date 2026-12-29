package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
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
    val ParkedAmber = Color(0xFFFACC15)
    val ParkedRed = Color(0xFFEF4444)
    val WarningAmber = Color(0xFFF59E0B)
    val EngineStartEmerald = Color(0xFF10B981)
    val EngineCutRed = Color(0xFFEF4444)
    val GeofenceCyan = Color(0xFF06B6D4)
    val GeofenceStrokeCyan = Color(0xFF22D3EE)
    val ClusterLineSlate = Color(0xFF94A3B8)

    // Dark theme palette matching ViewTrack web/Android design
    val DarkBg = Color(0xFF0A1018)
    val DarkSurface = Color(0xFF121B26)
    val DarkSurfaceVariant = Color(0xFF1A2534)
    val DarkBorder = Color(0xFF2B3B4E)
    val DarkText = Color(0xFFF1F5F9)
    val DarkTextMuted = Color(0xFF94A3B8)
    val DarkPrimary = Color(0xFF06B6D4)
    val DarkOnPrimary = Color(0xFF001E26)
    val DarkPrimaryContainer = Color(0xFF0E3A47)
    val DarkOnPrimaryContainer = Color(0xFFA5F3FC)

    // Light theme palette
    val LightBg = Color(0xFFFFFFFF)
    val LightSurface = Color(0xFFFFFFFF)
    val LightSurfaceVariant = Color(0xFFF1F5F9)
    val LightBorder = Color(0xFFCBD5E1)
    val LightText = Color(0xFF0F172A)
    val LightTextMuted = Color(0xFF475569)
    val LightPrimary = Color(0xFF0891B2)
    val LightOnPrimary = Color(0xFFFFFFFF)
    val LightPrimaryContainer = Color(0xFFCFFAFE)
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

@Composable
fun ViewTrackTheme(
    darkTheme: Boolean,
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme,
        typography = ViewTrackTypography,
        shapes = ViewTrackShapes,
        content = content
    )
}
