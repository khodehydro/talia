package com.talia.voice.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val DarkColors = darkColorScheme(
    primary = Color(0xFF8B7CF7),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFF2B2353),
    onPrimaryContainer = Color(0xFFDCD6FF),
    secondary = Color(0xFF4CC9F0),
    onSecondary = Color(0xFF0A2A38),
    secondaryContainer = Color(0xFF103A4D),
    onSecondaryContainer = Color(0xFFCDEFFF),
    tertiary = Color(0xFFF08CB4),
    background = Color(0xFF000000),
    onBackground = Color(0xFFEDEDF2),
    surface = Color(0xFF141418),
    onSurface = Color(0xFFEDEDF2),
    surfaceVariant = Color(0xFF1F1F24),
    onSurfaceVariant = Color(0xFFA5A5B0),
    surfaceTint = Color(0xFF8B7CF7),
    outline = Color(0xFF44444C),
    error = Color(0xFFFF6B6B),
    onError = Color(0xFF3B0F0F),
)

private val LightColors = lightColorScheme(
    primary = Color(0xFF5A4BD8),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE4E0FF),
    onPrimaryContainer = Color(0xFF1B1450),
    secondary = Color(0xFF0B8FBF),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFD4F1FF),
    onSecondaryContainer = Color(0xFF06344A),
    tertiary = Color(0xFFB0366F),
    background = Color(0xFFF6F6FB),
    onBackground = Color(0xFF191C26),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF191C26),
    surfaceVariant = Color(0xFFE9E9F3),
    onSurfaceVariant = Color(0xFF5A6072),
    outline = Color(0xFFB0B4C4),
    error = Color(0xFFB3261E),
)

@Composable
fun TaliaTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (dark) DarkColors else LightColors,
        typography = StudioTypography,
        content = content,
    )
}
