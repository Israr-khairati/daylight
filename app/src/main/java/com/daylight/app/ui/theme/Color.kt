package com.daylight.app.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

@Immutable
data class DaylightColorPalette(
    val background: Color,
    val secondaryBackground: Color,
    val cardBackground: Color,
    val cardElevated: Color,
    val cardBorder: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val primaryAccent: Color,
    val sleepAccent: Color,
    val warning: Color,
    val error: Color,
    val isAmoled: Boolean,
)

val MidnightSlatePalette = DaylightColorPalette(
    background = Color(0xFF0B1018),
    secondaryBackground = Color(0xFF121B26),
    cardBackground = Color(0xFF172330),
    cardElevated = Color(0xFF1D2A3A),
    cardBorder = Color(0x14F4F7FA),
    textPrimary = Color(0xFFF4F7FA),
    textSecondary = Color(0xFF9BA9B8),
    textMuted = Color(0xFF778699),
    primaryAccent = Color(0xFF64C5C0),
    sleepAccent = Color(0xFF91A9E8),
    warning = Color(0xFFE7B86B),
    error = Color(0xFFE17D83),
    isAmoled = false,
)

val TrueBlackAmoledPalette = DaylightColorPalette(
    background = Color(0xFF000000),
    secondaryBackground = Color(0xFF0A0E14),
    cardBackground = Color(0xFF111720),
    cardElevated = Color(0xFF17202C),
    cardBorder = Color(0x14FFFFFF),
    textPrimary = Color(0xFFF4F7FA),
    textSecondary = Color(0xFF9BA9B8),
    textMuted = Color(0xFF778699),
    primaryAccent = Color(0xFF64C5C0),
    sleepAccent = Color(0xFF91A9E8),
    warning = Color(0xFFE7B86B),
    error = Color(0xFFE17D83),
    isAmoled = true,
)

val LocalDaylightColors = staticCompositionLocalOf { MidnightSlatePalette }
