package com.example.myqiblaprayer.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp

enum class AppThemePalette(
    val displayName: String,
    val isDark: Boolean,
    val background: Color,
    val cardSurface: Color,
    val activePill: Color,
    val accent: Color,
    val primaryInk: Color,
    val secondary: Color,
) {
    EMERALD_GOLD(
        displayName = "Emerald & Gold",
        isDark = true,
        background = Color(0xFF08110D),
        cardSurface = Color(0xFF101A15),
        activePill = Color(0xFF163A2C),
        accent = Color(0xFFE0C17A),
        primaryInk = Color(0xFFF6F1E6),
        secondary = Color(0xFF9EB0A4),
    ),
    MIDNIGHT_SAPPHIRE(
        displayName = "Midnight Blue",
        isDark = true,
        background = Color(0xFF0A0F1D),
        cardSurface = Color(0xFF131B2E),
        activePill = Color(0xFF1E325C),
        accent = Color(0xFF7DD3FC),
        primaryInk = Color(0xFFF1F5F9),
        secondary = Color(0xFF94A3B8),
    ),
    ROSE_PEARL(
        displayName = "Pink & White",
        isDark = false,
        background = Color(0xFFFFF7F9),
        cardSurface = Color(0xFFFFFFFF),
        activePill = Color(0xFFFCE4EC),
        accent = Color(0xFFC23B6B),
        primaryInk = Color(0xFF23151B),
        secondary = Color(0xFF6E4E5B),
    ),
    ALABASTER_SAGE(
        displayName = "White & Emerald",
        isDark = false,
        background = Color(0xFFF6F8F7),
        cardSurface = Color(0xFFFFFFFF),
        activePill = Color(0xFFE1F2EA),
        accent = Color(0xFF1B6B4A),
        primaryInk = Color(0xFF101D17),
        secondary = Color(0xFF52665C),
    ),
    ;

    val onAccent: Color
        get() = if (isDark) background else cardSurface

    val aligned: Color
        get() = if (isDark) lerp(accent, Color.White, 0.25f) else accent

    val warningSurface: Color
        get() = if (isDark) lerp(background, accent, 0.20f) else lerp(cardSurface, accent, 0.16f)

    val warningInk: Color
        get() = accent

    val kaabaBody: Color
        get() = if (isDark) background else primaryInk

    companion object {
        fun fromStored(value: String?): AppThemePalette =
            entries.firstOrNull { it.name == value } ?: EMERALD_GOLD
    }
}
