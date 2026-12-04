package com.example.myqiblaprayer.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

val LocalAppPalette = staticCompositionLocalOf { AppThemePalette.EMERALD_GOLD }

fun AppThemePalette.toColorScheme() = if (isDark) {
    darkColorScheme(
        primary = accent,
        onPrimary = onAccent,
        primaryContainer = activePill,
        onPrimaryContainer = primaryInk,
        secondary = this.secondary,
        onSecondary = onAccent,
        secondaryContainer = activePill,
        onSecondaryContainer = primaryInk,
        tertiary = accent,
        onTertiary = onAccent,
        background = background,
        onBackground = primaryInk,
        surface = cardSurface,
        onSurface = primaryInk,
        surfaceVariant = activePill,
        onSurfaceVariant = secondary,
        outline = secondary.copy(alpha = 0.45f),
        error = Color(0xFFFFB4AB),
        onError = Color(0xFF690005),
    )
} else {
    lightColorScheme(
        primary = accent,
        onPrimary = onAccent,
        primaryContainer = activePill,
        onPrimaryContainer = primaryInk,
        secondary = this.secondary,
        onSecondary = cardSurface,
        secondaryContainer = activePill,
        onSecondaryContainer = primaryInk,
        tertiary = accent,
        onTertiary = onAccent,
        background = background,
        onBackground = primaryInk,
        surface = cardSurface,
        onSurface = primaryInk,
        surfaceVariant = activePill,
        onSurfaceVariant = secondary,
        outline = secondary.copy(alpha = 0.45f),
        error = Color(0xFFB3261E),
        onError = Color.White,
    )
}

@Composable
fun MyQiblaPrayerTheme(
    palette: AppThemePalette = AppThemePalette.EMERALD_GOLD,
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(LocalAppPalette provides palette) {
        MaterialTheme(
            colorScheme = palette.toColorScheme(),
            typography = Typography,
            content = content,
        )
    }
}
