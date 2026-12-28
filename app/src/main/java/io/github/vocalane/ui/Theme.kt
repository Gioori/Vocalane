package io.github.vocalane.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Light = lightColorScheme(
    primary = Color(0xFF2B4C9B),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDAE2FF),
    onPrimaryContainer = Color(0xFF0A1B45),
    secondary = Color(0xFF4A5878),
    secondaryContainer = Color(0xFFDCE2F5),
    onSecondaryContainer = Color(0xFF18233F),
    background = Color(0xFFF8F9FE),
    surface = Color(0xFFF8F9FE),
    surfaceVariant = Color(0xFFE2E6F2),
    onSurfaceVariant = Color(0xFF434A5C),
    surfaceContainer = Color(0xFFEAEDF8),
    surfaceContainerLow = Color(0xFFF1F3FB)
)

private val Dark = darkColorScheme(
    primary = Color(0xFFB3C5FF),
    onPrimary = Color(0xFF0F2560),
    primaryContainer = Color(0xFF2A4080),
    onPrimaryContainer = Color(0xFFDAE2FF),
    secondary = Color(0xFFBEC8E4),
    secondaryContainer = Color(0xFF323D5C),
    onSecondaryContainer = Color(0xFFDCE2F5),
    background = Color(0xFF11141D),
    surface = Color(0xFF11141D),
    surfaceVariant = Color(0xFF2C3242),
    onSurfaceVariant = Color(0xFFC2C9DB),
    surfaceContainer = Color(0xFF1D2230),
    surfaceContainerLow = Color(0xFF171B26)
)

@Composable
fun VocalaneTheme(dark: Boolean, content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (dark) Dark else Light, content = content)
}
