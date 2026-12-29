package com.zzh.youchat.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Immutable
data class YouChatColors(
    val canvas: Color,
    val surface: Color,
    val surfaceSubtle: Color,
    val surfacePressed: Color,
    val surfacePinned: Color,
    val chatCanvas: Color,
    val hairline: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val accent: Color,
    val accentPressed: Color,
    val accentSoft: Color,
    val onAccent: Color,
    val bubbleMineStart: Color,
    val bubbleMineEnd: Color,
    val bubbleMineText: Color,
    val bubblePeer: Color,
    val bubblePeerText: Color,
    val online: Color,
    val warning: Color,
    val warningSoft: Color,
    val danger: Color,
    val dangerSoft: Color,
    val success: Color,
    val successSoft: Color,
    val scrim: Color,
    val isDark: Boolean
)

val LightYouChatColors = YouChatColors(
    canvas = Color(0xFFF4F6FA),
    surface = Color(0xFFFFFFFF),
    surfaceSubtle = Color(0xFFEEF1F6),
    surfacePressed = Color(0xFFE4E9F2),
    surfacePinned = Color(0xFFF0F5FF),
    chatCanvas = Color(0xFFF1F4F9),
    hairline = Color(0xFFE5EAF2),
    textPrimary = Color(0xFF0F172A),
    textSecondary = Color(0xFF5B6577),
    textTertiary = Color(0xFF94A3B8),
    accent = Color(0xFF2563EB),
    accentPressed = Color(0xFF1D4ED8),
    accentSoft = Color(0xFFEBF2FF),
    onAccent = Color(0xFFFFFFFF),
    bubbleMineStart = Color(0xFF2F78FF),
    bubbleMineEnd = Color(0xFF1E5CE6),
    bubbleMineText = Color(0xFFFFFFFF),
    bubblePeer = Color(0xFFFFFFFF),
    bubblePeerText = Color(0xFF0F172A),
    online = Color(0xFF10B981),
    warning = Color(0xFFF59E0B),
    warningSoft = Color(0xFFFEF3C7),
    danger = Color(0xFFEF4444),
    dangerSoft = Color(0xFFFEE2E2),
    success = Color(0xFF10B981),
    successSoft = Color(0xFFDCFCE7),
    scrim = Color(0x730F172A),
    isDark = false
)

val DarkYouChatColors = YouChatColors(
    canvas = Color(0xFF0B0E14),
    surface = Color(0xFF131822),
    surfaceSubtle = Color(0xFF1C2331),
    surfacePressed = Color(0xFF242D3F),
    surfacePinned = Color(0xFF131C2E),
    chatCanvas = Color(0xFF0B0E14),
    hairline = Color(0xFF232B3A),
    textPrimary = Color(0xFFF1F5F9),
    textSecondary = Color(0xFF94A3B8),
    textTertiary = Color(0xFF64748B),
    accent = Color(0xFF4C8BFF),
    accentPressed = Color(0xFF3B7BF2),
    accentSoft = Color(0xFF18294A),
    onAccent = Color(0xFFFFFFFF),
    bubbleMineStart = Color(0xFF3B7BF2),
    bubbleMineEnd = Color(0xFF2563EB),
    bubbleMineText = Color(0xFFFFFFFF),
    bubblePeer = Color(0xFF1A2130),
    bubblePeerText = Color(0xFFF1F5F9),
    online = Color(0xFF34D399),
    warning = Color(0xFFFBBF24),
    warningSoft = Color(0xFF3B2D10),
    danger = Color(0xFFF87171),
    dangerSoft = Color(0xFF3B181E),
    success = Color(0xFF34D399),
    successSoft = Color(0xFF0F3325),
    scrim = Color(0xA6000000),
    isDark = true
)

val LocalYouChatColors = staticCompositionLocalOf { LightYouChatColors }

object YouChatTheme {
    val colors: YouChatColors
        @Composable
        @ReadOnlyComposable
        get() = LocalYouChatColors.current
}

private val YouChatTypography = Typography(
    displaySmall = TextStyle(
        fontSize = 28.sp,
        lineHeight = 34.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.4).sp
    ),
    headlineMedium = TextStyle(
        fontSize = 24.sp,
        lineHeight = 30.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.3).sp
    ),
    headlineSmall = TextStyle(
        fontSize = 20.sp,
        lineHeight = 26.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.25).sp
    ),
    titleLarge = TextStyle(
        fontSize = 18.sp,
        lineHeight = 24.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.2).sp
    ),
    titleMedium = TextStyle(
        fontSize = 16.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.15).sp
    ),
    titleSmall = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.1).sp
    ),
    bodyLarge = TextStyle(
        fontSize = 15.sp,
        lineHeight = 21.sp,
        fontWeight = FontWeight.Normal
    ),
    bodyMedium = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.Normal
    ),
    bodySmall = TextStyle(
        fontSize = 12.5.sp,
        lineHeight = 17.sp,
        fontWeight = FontWeight.Normal
    ),
    labelLarge = TextStyle(
        fontSize = 14.sp,
        lineHeight = 18.sp,
        fontWeight = FontWeight.Medium
    ),
    labelMedium = TextStyle(
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Medium
    ),
    labelSmall = TextStyle(
        fontSize = 11.sp,
        lineHeight = 14.sp,
        fontWeight = FontWeight.Medium
    )
)

private val YouChatShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

private val LightMaterialColors = lightColorScheme(
    primary = LightYouChatColors.accent,
    onPrimary = LightYouChatColors.onAccent,
    primaryContainer = LightYouChatColors.accentSoft,
    onPrimaryContainer = LightYouChatColors.accent,
    secondary = LightYouChatColors.textSecondary,
    onSecondary = Color.White,
    secondaryContainer = LightYouChatColors.surfaceSubtle,
    onSecondaryContainer = LightYouChatColors.textPrimary,
    tertiary = LightYouChatColors.warning,
    onTertiary = Color.White,
    tertiaryContainer = LightYouChatColors.warningSoft,
    onTertiaryContainer = LightYouChatColors.textPrimary,
    background = LightYouChatColors.canvas,
    onBackground = LightYouChatColors.textPrimary,
    surface = LightYouChatColors.surface,
    onSurface = LightYouChatColors.textPrimary,
    surfaceVariant = LightYouChatColors.surfaceSubtle,
    onSurfaceVariant = LightYouChatColors.textSecondary,
    outline = LightYouChatColors.hairline,
    outlineVariant = LightYouChatColors.hairline,
    error = LightYouChatColors.danger,
    onError = Color.White,
    errorContainer = LightYouChatColors.dangerSoft,
    onErrorContainer = LightYouChatColors.danger,
    scrim = LightYouChatColors.scrim
)

private val DarkMaterialColors = darkColorScheme(
    primary = DarkYouChatColors.accent,
    onPrimary = DarkYouChatColors.onAccent,
    primaryContainer = DarkYouChatColors.accentSoft,
    onPrimaryContainer = DarkYouChatColors.accent,
    secondary = DarkYouChatColors.textSecondary,
    onSecondary = DarkYouChatColors.canvas,
    secondaryContainer = DarkYouChatColors.surfaceSubtle,
    onSecondaryContainer = DarkYouChatColors.textPrimary,
    tertiary = DarkYouChatColors.warning,
    onTertiary = DarkYouChatColors.canvas,
    tertiaryContainer = DarkYouChatColors.warningSoft,
    onTertiaryContainer = DarkYouChatColors.warning,
    background = DarkYouChatColors.canvas,
    onBackground = DarkYouChatColors.textPrimary,
    surface = DarkYouChatColors.surface,
    onSurface = DarkYouChatColors.textPrimary,
    surfaceVariant = DarkYouChatColors.surfaceSubtle,
    onSurfaceVariant = DarkYouChatColors.textSecondary,
    outline = DarkYouChatColors.hairline,
    outlineVariant = DarkYouChatColors.hairline,
    error = DarkYouChatColors.danger,
    onError = DarkYouChatColors.canvas,
    errorContainer = DarkYouChatColors.dangerSoft,
    onErrorContainer = DarkYouChatColors.danger,
    scrim = DarkYouChatColors.scrim
)

@Composable
fun YouChatTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val youChatColors = if (darkTheme) DarkYouChatColors else LightYouChatColors
    val materialColors = if (darkTheme) DarkMaterialColors else LightMaterialColors

    CompositionLocalProvider(LocalYouChatColors provides youChatColors) {
        MaterialTheme(
            colorScheme = materialColors,
            typography = YouChatTypography,
            shapes = YouChatShapes,
            content = content
        )
    }
}
