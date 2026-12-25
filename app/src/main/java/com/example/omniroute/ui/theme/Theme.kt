package com.example.omniroute.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

enum class OmniAccentTheme(
    val id: String,
    val label: String,
    val shortLabel: String,
    val primary: Color,
    val glow: Color
) {
    NEON_CYAN(
        id = "neon_cyan",
        label = "Neon Cyan",
        shortLabel = "Cyan",
        primary = OmniCyan,
        glow = OmniCyanGlow
    ),
    ELECTRIC_PURPLE(
        id = "electric_purple",
        label = "Electric Purple",
        shortLabel = "Purple",
        primary = OmniPurple,
        glow = OmniPurpleGlow
    ),
    EMERALD_GREEN(
        id = "emerald_green",
        label = "Emerald Green",
        shortLabel = "Emerald",
        primary = OmniGreen,
        glow = OmniGreenGlow
    );

    companion object {
        fun fromId(id: String?): OmniAccentTheme =
            entries.firstOrNull { it.id == id } ?: NEON_CYAN
    }
}

val LocalOmniAccent = staticCompositionLocalOf { OmniAccentTheme.NEON_CYAN }

private fun buildDarkColorScheme(accent: OmniAccentTheme) = darkColorScheme(
    primary = accent.primary,
    onPrimary = OmniBg,
    primaryContainer = accent.glow,
    onPrimaryContainer = accent.primary,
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
    accentTheme: OmniAccentTheme = OmniAccentTheme.NEON_CYAN,
    content: @Composable () -> Unit
) {
    val colorScheme = buildDarkColorScheme(accentTheme)

    CompositionLocalProvider(LocalOmniAccent provides accentTheme) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            content = content
        )
    }
}
