package com.turbobrowser.downloader.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

// Legacy named tokens kept for download/status semantic clarity
val NavyDeep = Color(0xFF0A1124)
val NavySurface = Color(0xFF111A32)
val NavyCard = Color(0xFF162240)
val NavyElevated = Color(0xFF1D2C52)
val CyanTurbo = Color(0xFF1E88E5)
val CyanDim = Color(0xFF1565C0)
val BlueAccent = Color(0xFF3B82F6)
val AmberExpired = Color(0xFFF59E0B)
val EmeraldDone = Color(0xFF16A34A)
val CoralError = Color(0xFFEF4444)
val TextPrimary = Color(0xFF1F2937)
val TextSecondary = Color(0xFF6B7280)
val OutlineSubtle = Color(0xFFE5E7EB)

@Immutable
data class TurboPalette(
    val isDark: Boolean,
    val background: Color,
    val surface: Color,
    val card: Color,
    val elevated: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val outline: Color,
    val primary: Color,
    val divider: Color,
    val incognitoBg: Color,
    val incognitoSurface: Color,
    val incognitoCard: Color,
    val incognitoAccent: Color
)

val LightTurboPalette = TurboPalette(
    isDark = false,
    background = Color(0xFFFFFFFF),
    surface = Color(0xFFFFFFFF),
    card = Color(0xFFF6F7F9),
    elevated = Color(0xFFF1F3F6),
    textPrimary = Color(0xFF1F2329),
    textSecondary = Color(0xFF6B7280),
    outline = Color(0xFFE2E6EC),
    primary = Color(0xFF2196F3),
    divider = Color(0xFFECEFF3),
    incognitoBg = Color(0xFF171126),
    incognitoSurface = Color(0xFF22183A),
    incognitoCard = Color(0xFF2D204B),
    incognitoAccent = Color(0xFFC084FC)
)

val DarkTurboPalette = TurboPalette(
    isDark = true,
    background = Color(0xFF0E131F),
    surface = Color(0xFF141B2D),
    card = Color(0xFF1A233A),
    elevated = Color(0xFF222D4A),
    textPrimary = Color(0xFFF1F5F9),
    textSecondary = Color(0xFF94A3B8),
    outline = Color(0xFF2C3A5C),
    primary = Color(0xFF38BDF8),
    divider = Color(0xFF222D4A),
    incognitoBg = Color(0xFF140D24),
    incognitoSurface = Color(0xFF1E1336),
    incognitoCard = Color(0xFF271A45),
    incognitoAccent = Color(0xFFC084FC)
)

val LocalTurboPalette = staticCompositionLocalOf { LightTurboPalette }

private val TurboLightColorScheme = lightColorScheme(
    primary = Color(0xFF2196F3),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE3F2FD),
    onPrimaryContainer = Color(0xFF0D47A1),
    secondary = Color(0xFF00BFA5),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFF1F3F6),
    onSecondaryContainer = Color(0xFF1F2329),
    tertiary = EmeraldDone,
    background = Color(0xFFFFFFFF),
    onBackground = Color(0xFF1F2329),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF1F2329),
    surfaceVariant = Color(0xFFF5F6F8),
    onSurfaceVariant = Color(0xFF6B7280),
    outline = Color(0xFFE2E6EC),
    inverseSurface = Color.White,
    inverseOnSurface = Color(0xFF1F2329),
    inversePrimary = Color(0xFF1565C0),
    error = CoralError,
    onError = Color.White
)

private val TurboDarkColorScheme = darkColorScheme(
    primary = Color(0xFF38BDF8),
    onPrimary = Color(0xFF001F2E),
    primaryContainer = Color(0xFF0C4A6E),
    onPrimaryContainer = Color(0xFFBAE6FD),
    secondary = Color(0xFF60A5FA),
    onSecondary = Color(0xFF081226),
    secondaryContainer = Color(0xFF222D4A),
    onSecondaryContainer = Color(0xFFF1F5F9),
    tertiary = Color(0xFF22C55E),
    background = Color(0xFF0E131F),
    onBackground = Color(0xFFF1F5F9),
    surface = Color(0xFF141B2D),
    onSurface = Color(0xFFF1F5F9),
    surfaceVariant = Color(0xFF1A233A),
    onSurfaceVariant = Color(0xFF94A3B8),
    outline = Color(0xFF2C3A5C),
    inverseSurface = Color.White,
    inverseOnSurface = Color(0xFF1F2329),
    inversePrimary = Color(0xFF1565C0),
    error = Color(0xFFF87171),
    onError = Color(0xFF2B0606)
)

private fun buildTypography(primary: Color, secondary: Color) = Typography(
    titleLarge = TextStyle(
        fontSize = 20.sp,
        fontWeight = FontWeight.Bold,
        color = primary,
        letterSpacing = (-0.2).sp
    ),
    titleMedium = TextStyle(
        fontSize = 15.sp,
        fontWeight = FontWeight.SemiBold,
        color = primary
    ),
    bodyMedium = TextStyle(
        fontSize = 14.sp,
        color = primary
    ),
    bodySmall = TextStyle(
        fontSize = 12.sp,
        color = secondary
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
fun TurboBrowserTheme(
    nightMode: Boolean = false,
    content: @Composable () -> Unit
) {
    val palette = if (nightMode) DarkTurboPalette else LightTurboPalette
    val colorScheme = if (nightMode) TurboDarkColorScheme else TurboLightColorScheme
    val typography = buildTypography(palette.textPrimary, palette.textSecondary)

    CompositionLocalProvider(LocalTurboPalette provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typography,
            content = content
        )
    }
}
