package com.exo.stream.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object ExoColors {
    val Background = Color(0xFF07070B)
    val PureBlack = Color(0xFF000000)
    val Surface = Color(0xFF101018)
    val SurfaceElevated = Color(0xFF1A1926)
    val SurfaceBorder = Color(0xFF28243A)
    val CardBorder = Color(0xFF2A2242)
    val Accent = Color(0xFFFF2D55)
    val AccentSoft = Color(0x33FF2D55)
    val Purple = Color(0xFF9D4EDD)
    val PurpleGlow = Color(0xFFBB6BFF)
    val PurpleSoft = Color(0x2E9D4EDD)
    val Cyan = Color(0xFF00E5FF)
    val CyanSoft = Color(0x2A00E5FF)
    val Gold = Color(0xFFFFC107)
    val Green = Color(0xFF00E676)
    val TextPrimary = Color(0xFFF5F5F7)
    val TextSecondary = Color(0xFFA0A0B5)
    val TextMuted = Color(0xFF6E6E85)
}

private val ExoDarkColorScheme = darkColorScheme(
    primary = ExoColors.Accent,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF4B1220),
    onPrimaryContainer = Color(0xFFFFD9DF),
    secondary = ExoColors.Cyan,
    onSecondary = Color(0xFF002026),
    secondaryContainer = Color(0xFF0A323B),
    onSecondaryContainer = Color(0xFFB3F7FF),
    background = ExoColors.Background,
    onBackground = ExoColors.TextPrimary,
    surface = ExoColors.Surface,
    onSurface = ExoColors.TextPrimary,
    surfaceVariant = ExoColors.SurfaceElevated,
    onSurfaceVariant = ExoColors.TextSecondary,
    outline = ExoColors.SurfaceBorder
)

private val ExoTypography = Typography(
    headlineSmall = TextStyle(
        fontSize = 22.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.3).sp,
        color = ExoColors.TextPrimary
    ),
    titleMedium = TextStyle(
        fontSize = 16.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.sp,
        color = ExoColors.TextPrimary
    ),
    titleSmall = TextStyle(
        fontSize = 14.sp,
        fontWeight = FontWeight.Medium,
        color = ExoColors.TextPrimary
    ),
    bodyMedium = TextStyle(
        fontSize = 13.sp,
        fontWeight = FontWeight.Normal,
        lineHeight = 18.sp,
        color = ExoColors.TextSecondary
    ),
    labelSmall = TextStyle(
        fontSize = 11.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.2.sp,
        color = ExoColors.TextSecondary
    )
)

@Composable
fun ExoStreamTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = ExoDarkColorScheme,
        typography = ExoTypography,
        content = content
    )
}
