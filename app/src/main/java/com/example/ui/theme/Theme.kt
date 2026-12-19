package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf

val LocalIdeColors = staticCompositionLocalOf { DarkPlusPalette }

@Composable
fun VSCodroidTheme(
    palette: IdeColorPalette = DarkPlusPalette,
    content: @Composable () -> Unit,
) {
    val colorScheme = if (palette.isDark) {
        darkColorScheme(
            primary = palette.accent,
            onPrimary = palette.editorBg,
            primaryContainer = palette.accentSoft,
            onPrimaryContainer = palette.textPrimary,
            secondary = palette.info,
            onSecondary = palette.editorBg,
            background = palette.editorBg,
            onBackground = palette.textPrimary,
            surface = palette.sidebarBg,
            onSurface = palette.textPrimary,
            surfaceVariant = palette.panelBg,
            onSurfaceVariant = palette.textSecondary,
            outline = palette.border,
            error = palette.error,
        )
    } else {
        lightColorScheme(
            primary = palette.accent,
            onPrimary = palette.editorBg,
            primaryContainer = palette.accentSoft,
            onPrimaryContainer = palette.textPrimary,
            secondary = palette.info,
            onSecondary = palette.editorBg,
            background = palette.editorBg,
            onBackground = palette.textPrimary,
            surface = palette.sidebarBg,
            onSurface = palette.textPrimary,
            surfaceVariant = palette.panelBg,
            onSurfaceVariant = palette.textSecondary,
            outline = palette.border,
            error = palette.error,
        )
    }

    CompositionLocalProvider(LocalIdeColors provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            content = content,
        )
    }
}
