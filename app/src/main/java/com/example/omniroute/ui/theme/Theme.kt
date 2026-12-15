package com.example.omniroute.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val DarkColorScheme = darkColorScheme(
    primary = OmniCyan,
    onPrimary = OmniBg,
    primaryContainer = OmniCyanGlow,
    onPrimaryContainer = OmniCyan,
    secondary = OmniPurple,
    onSecondary = OmniBg,
    secondaryContainer = OmniPurpleGlow,
    onSecondaryContainer = OmniPurple,
    tertiary = OmniGreen,
    onTertiary = OmniBg,
    background = OmniBg,
    onBackground = OmniTextPrimary,
    surface = OmniSurface,
    onSurface = OmniTextPrimary,
    surfaceVariant = OmniSurfaceVariant,
    onSurfaceVariant = OmniTextSecondary,
    outline = OmniBorder
)

@Composable
fun OmniRouteTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = DarkColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}
