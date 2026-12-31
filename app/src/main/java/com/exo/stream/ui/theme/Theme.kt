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
    val Background = Color(0xFF0A0A0C)
    val PureBlack = Color(0xFF000000)
    val Surface = Color(0xFF141418)
    val SurfaceElevated = Color(0xFF1E1E24)
    val SurfaceBorder = Color(0xFF2B2B36)
    val Accent = Color(0xFFFF2D55)
    val AccentSoft = Color(0x33FF2D55)
    val Cyan = Color(0xFF00E5FF)
    val CyanSoft = Color(0x2A00E5FF)
    val Gold = Color(0xFFFFC107)
    val Green = Color(0xFF00E676)
    val TextPrimary = Color(0xFFF5F5F7)
    val TextSecondary = Color(0xFFA0A0B0)
    val TextMuted = Color(0xFF6E6E80)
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
