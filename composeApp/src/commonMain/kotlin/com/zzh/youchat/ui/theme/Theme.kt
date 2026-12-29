package com.zzh.youchat.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LightColors = lightColorScheme(
    primary = Color(0xFF1D6CE0),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDCE9FF),
    onPrimaryContainer = Color(0xFF0A2E63),
    secondary = Color(0xFF3E6385),
    surface = Color(0xFFFFFFFF),
    background = Color(0xFFF6F8FB),
    surfaceVariant = Color(0xFFEDF2F7),
    error = Color(0xFFD93025)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF7CB2FF),
    onPrimary = Color(0xFF002D6B),
    primaryContainer = Color(0xFF144382),
    onPrimaryContainer = Color(0xFFDCE9FF),
    secondary = Color(0xFF9FBBD8),
    surface = Color(0xFF14181F),
    background = Color(0xFF0E1116),
    surfaceVariant = Color(0xFF1F2630),
    error = Color(0xFFF28B82)
)

@Composable
fun YouChatTheme(content: @Composable () -> Unit) {
    val colors = if (isSystemInDarkTheme()) DarkColors else LightColors
    MaterialTheme(colorScheme = colors, content = content)
}
