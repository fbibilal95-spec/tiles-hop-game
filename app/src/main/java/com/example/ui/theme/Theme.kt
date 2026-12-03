package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val NeonPulseDarkColorScheme = darkColorScheme(
    primary = NeonCyan,
    onPrimary = VoidMidnight,
    primaryContainer = Color(0xFF0A2A3B),
    onPrimaryContainer = NeonCyan,
    secondary = NeonMagenta,
    onSecondary = TextPrimary,
    secondaryContainer = Color(0xFF3A0E2B),
    onSecondaryContainer = NeonMagenta,
    tertiary = NeonGold,
    onTertiary = VoidMidnight,
    background = VoidMidnight,
    onBackground = TextPrimary,
    surface = DeepSpaceSurface,
    onSurface = TextPrimary,
    surfaceVariant = Color(0xFF1A1436),
    onSurfaceVariant = TextSecondary,
    outline = Color(0x44FFFFFF),
    error = Color(0xFFFF4D6D),
    onError = TextPrimary
)

@Composable
fun MyApplicationTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = NeonPulseDarkColorScheme,
        typography = NeonPulseTypography,
        content = content
    )
}
