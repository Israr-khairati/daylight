package com.daylight.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import com.daylight.app.core.preferences.ThemeMode

@Composable
fun DaylightTheme(
    themeMode: ThemeMode = ThemeMode.MIDNIGHT_SLATE,
    content: @Composable () -> Unit,
) {
    val palette = when (themeMode) {
        ThemeMode.MIDNIGHT_SLATE -> MidnightSlatePalette
        ThemeMode.AMOLED_BLACK -> TrueBlackAmoledPalette
    }

    val colorScheme = darkColorScheme(
        primary = palette.primaryAccent,
        onPrimary = Color(0xFF071314),
        primaryContainer = palette.cardElevated,
        onPrimaryContainer = palette.primaryAccent,
        secondary = palette.sleepAccent,
        onSecondary = Color(0xFF0B1120),
        secondaryContainer = palette.cardElevated,
        onSecondaryContainer = palette.textPrimary,
        tertiary = palette.warning,
        background = palette.background,
        onBackground = palette.textPrimary,
        surface = palette.secondaryBackground,
        onSurface = palette.textPrimary,
        surfaceVariant = palette.cardBackground,
        onSurfaceVariant = palette.textSecondary,
        surfaceContainerLowest = palette.background,
        surfaceContainerLow = palette.secondaryBackground,
        surfaceContainer = palette.cardBackground,
        surfaceContainerHigh = palette.cardElevated,
        outline = palette.cardBorder,
        outlineVariant = palette.cardBorder,
        error = palette.error,
        onError = Color(0xFF1D090B),
    )

    CompositionLocalProvider(LocalDaylightColors provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = DaylightTypography,
            content = content,
        )
    }
}
