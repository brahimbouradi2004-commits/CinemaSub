package com.cinemasub.livetranslate.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import com.cinemasub.livetranslate.R

object CinemaColors {
    val Background = Color(0xFF080B10)
    val Surface = Color(0xFF101620)
    val SurfaceElevated = Color(0xFF161E2B)
    val Border = Color(0xFF222E42)
    val Gold = Color(0xFFE5A93C)
    val GoldDim = Color(0x33E5A93C)
    val Cyan = Color(0xFF38BDF8)
    val CyanDim = Color(0x2638BDF8)
    val Emerald = Color(0xFF22C55E)
    val Amber = Color(0xFFF59E0B)
    val Coral = Color(0xFFFF6B6B)
    val TextPrimary = Color(0xFFF3F5F8)
    val TextSecondary = Color(0xFF9AA7BC)
    val TextMuted = Color(0xFF6B788E)
}

val TajawalFontFamily = FontFamily(
    Font(R.font.tajawal_regular, FontWeight.Normal),
    Font(R.font.tajawal_medium, FontWeight.Medium),
    Font(R.font.tajawal_bold, FontWeight.Bold)
)

private val CinemaDarkColorScheme = darkColorScheme(
    primary = CinemaColors.Gold,
    onPrimary = Color(0xFF120C02),
    primaryContainer = Color(0xFF3A2A10),
    onPrimaryContainer = CinemaColors.Gold,
    secondary = CinemaColors.Cyan,
    onSecondary = Color(0xFF041A24),
    background = CinemaColors.Background,
    onBackground = CinemaColors.TextPrimary,
    surface = CinemaColors.Surface,
    onSurface = CinemaColors.TextPrimary,
    surfaceVariant = CinemaColors.SurfaceElevated,
    onSurfaceVariant = CinemaColors.TextSecondary,
    outline = CinemaColors.Border,
    error = CinemaColors.Coral,
    onError = Color(0xFF290606)
)

private val CinemaTypography = Typography(
    headlineLarge = TextStyle(
        fontFamily = TajawalFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 26.sp,
        lineHeight = 34.sp,
        color = CinemaColors.TextPrimary
    ),
    headlineSmall = TextStyle(
        fontFamily = TajawalFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 20.sp,
        lineHeight = 28.sp,
        color = CinemaColors.TextPrimary
    ),
    titleMedium = TextStyle(
        fontFamily = TajawalFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
        color = CinemaColors.TextPrimary
    ),
    titleSmall = TextStyle(
        fontFamily = TajawalFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        color = CinemaColors.TextPrimary
    ),
    bodyMedium = TextStyle(
        fontFamily = TajawalFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        color = CinemaColors.TextSecondary
    ),
    bodySmall = TextStyle(
        fontFamily = TajawalFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 18.sp,
        color = CinemaColors.TextMuted
    ),
    labelLarge = TextStyle(
        fontFamily = TajawalFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 14.sp
    ),
    labelSmall = TextStyle(
        fontFamily = TajawalFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp
    )
)

@Composable
fun CinemaSubTheme(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        MaterialTheme(
            colorScheme = CinemaDarkColorScheme,
            typography = CinemaTypography,
            content = content
        )
    }
}
