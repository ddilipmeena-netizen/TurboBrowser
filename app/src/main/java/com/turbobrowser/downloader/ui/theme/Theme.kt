package com.turbobrowser.downloader.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val NavyDeep = Color(0xFF0A1124)
val NavySurface = Color(0xFF111A32)
val NavyCard = Color(0xFF162240)
val NavyElevated = Color(0xFF1D2C52)
val CyanTurbo = Color(0xFF00E5FF)
val CyanDim = Color(0xFF00A8C6)
val BlueAccent = Color(0xFF5B8DEF)
val AmberExpired = Color(0xFFFFB020)
val EmeraldDone = Color(0xFF22C55E)
val CoralError = Color(0xFFF87171)
val TextPrimary = Color(0xFFF1F5F9)
val TextSecondary = Color(0xFF94A3B8)
val OutlineSubtle = Color(0xFF2A3B66)

private val TurboDarkColorScheme = darkColorScheme(
    primary = CyanTurbo,
    onPrimary = Color(0xFF001F26),
    primaryContainer = Color(0xFF004E5C),
    onPrimaryContainer = Color(0xFFB3F7FF),
    secondary = BlueAccent,
    onSecondary = Color(0xFF081226),
    secondaryContainer = NavyElevated,
    onSecondaryContainer = TextPrimary,
    tertiary = EmeraldDone,
    background = NavyDeep,
    onBackground = TextPrimary,
    surface = NavySurface,
    onSurface = TextPrimary,
    surfaceVariant = NavyCard,
    onSurfaceVariant = TextSecondary,
    outline = OutlineSubtle,
    error = CoralError,
    onError = Color(0xFF2B0606)
)

private val TurboTypography = Typography(
    titleLarge = TextStyle(
        fontSize = 20.sp,
        fontWeight = FontWeight.Bold,
        color = TextPrimary,
        letterSpacing = (-0.2).sp
    ),
    titleMedium = TextStyle(
        fontSize = 15.sp,
        fontWeight = FontWeight.SemiBold,
        color = TextPrimary
    ),
    bodyMedium = TextStyle(
        fontSize = 14.sp,
        color = TextPrimary
    ),
    bodySmall = TextStyle(
        fontSize = 12.sp,
        color = TextSecondary
    ),
    labelMedium = TextStyle(
        fontSize = 12.sp,
        fontWeight = FontWeight.Medium
    ),
    labelSmall = TextStyle(
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold
    )
)

@Composable
fun TurboBrowserTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = TurboDarkColorScheme,
        typography = TurboTypography,
        content = content
    )
}
