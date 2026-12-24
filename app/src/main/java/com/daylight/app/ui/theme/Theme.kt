package com.daylight.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import com.daylight.app.core.preferences.ThemeMode

@Composable
fun DaylightTheme(
    themeMode: ThemeMode = ThemeMode.CLOUD_MIST,
    content: @Composable () -> Unit,
) {
    val palette = when (themeMode) {
        ThemeMode.CLOUD_MIST -> CloudMistPalette
        ThemeMode.MIDNIGHT_SLATE -> MidnightSlatePalette
        ThemeMode.AMOLED_BLACK -> TrueBlackAmoledPalette
    }

    val colorScheme = if (palette.isDark) {
        darkColorScheme(
            primary = palette.primaryAccent,
            onPrimary = palette.buttonPrimaryContent,
            primaryContainer = palette.cardElevated,
            onPrimaryContainer = palette.primaryAccent,
            secondary = palette.sleepAccent,
            onSecondary = palette.buttonPrimaryContent,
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
            onError = palette.buttonPrimaryContent,
        )
    } else {
        lightColorScheme(
            primary = palette.buttonPrimaryContainer,
            onPrimary = palette.buttonPrimaryContent,
            primaryContainer = palette.cardElevated,
            onPrimaryContainer = palette.textPrimary,
            secondary = palette.sleepAccent,
            onSecondary = palette.buttonPrimaryContent,
            secondaryContainer = palette.cardElevated,
            onSecondaryContainer = palette.textPrimary,
            tertiary = palette.warning,
            background = palette.background,
            onBackground = palette.textPrimary,
            surface = palette.sheetSurface,
            onSurface = palette.textPrimary,
            surfaceVariant = palette.cardElevated,
            onSurfaceVariant = palette.textSecondary,
            surfaceContainerLowest = palette.sheetSurface,
            surfaceContainerLow = palette.cardBackground,
            surfaceContainer = palette.cardBackground,
            surfaceContainerHigh = palette.cardElevated,
            outline = palette.cardBorder,
            outlineVariant = palette.cardBorder,
            error = palette.error,
            onError = palette.buttonPrimaryContent,
        )
    }

    CompositionLocalProvider(LocalDaylightColors provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = DaylightTypography,
            content = content,
        )
    }
}
