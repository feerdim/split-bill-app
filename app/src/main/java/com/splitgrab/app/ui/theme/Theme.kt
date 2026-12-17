package com.splitgrab.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val GrabGreen = Color(0xFF00B14F)
val GrabGreenDark = Color(0xFF008F3F)
val GrabGreenLight = Color(0xFFE6F7ED)
val WarningAmberBg = Color(0xFFFFF6E5)
val WarningAmberBorder = Color(0xFFE59A00)
val WarningAmberText = Color(0xFF8A5600)
val DiscountGreen = Color(0xFF0E8A44)

private val LightColors = lightColorScheme(
    primary = GrabGreen,
    onPrimary = Color.White,
    primaryContainer = GrabGreenLight,
    onPrimaryContainer = Color(0xFF003919),
    secondary = Color(0xFF2D6A4F),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD8F3DC),
    onSecondaryContainer = Color(0xFF081C15),
    background = Color(0xFFF6F8F7),
    onBackground = Color(0xFF151C18),
    surface = Color.White,
    onSurface = Color(0xFF151C18),
    surfaceVariant = Color(0xFFEDF2EF),
    onSurfaceVariant = Color(0xFF4B5B53),
    outline = Color(0xFFD0DCD5),
    error = Color(0xFFC62828),
    onError = Color.White
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF4AE085),
    onPrimary = Color(0xFF003919),
    primaryContainer = Color(0xFF005226),
    onPrimaryContainer = Color(0xFFBEFFD5),
    secondary = Color(0xFF95D5B2),
    onSecondary = Color(0xFF081C15),
    secondaryContainer = Color(0xFF1B4332),
    onSecondaryContainer = Color(0xFFD8F3DC),
    background = Color(0xFF101512),
    onBackground = Color(0xFFE6ECE8),
    surface = Color(0xFF18201C),
    onSurface = Color(0xFFE6ECE8),
    surfaceVariant = Color(0xFF222D27),
    onSurfaceVariant = Color(0xFFA9B8B0),
    outline = Color(0xFF394840),
    error = Color(0xFFFF8A80),
    onError = Color(0xFF5F0A0A)
)

private val SplitGrabTypography = Typography(
    headlineSmall = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        lineHeight = 28.sp
    ),
    titleLarge = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 19.sp,
        lineHeight = 25.sp
    ),
    titleMedium = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp
    ),
    bodyMedium = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    labelMedium = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
        lineHeight = 16.sp
    )
)

@Composable
fun SplitGrabTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = SplitGrabTypography,
        content = content
    )
}
