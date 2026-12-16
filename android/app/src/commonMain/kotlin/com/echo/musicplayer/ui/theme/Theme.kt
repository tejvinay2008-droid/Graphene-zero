package com.echo.musicplayer.ui.theme

import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import com.echo.musicplayer.settings.AppStyleMode
import com.echo.musicplayer.settings.EchoPreferencesManager
import com.echo.musicplayer.settings.ThemeMode

@Composable
fun EchoTheme(
    content: @Composable () -> Unit
) {
    val themeMode by EchoPreferencesManager.instance.themeMode.collectAsState()
    val appStyleMode by EchoPreferencesManager.instance.appStyleMode.collectAsState()
    val appLanguage by EchoPreferencesManager.instance.appLanguage.collectAsState()
    val strings = echoStringsFor(appLanguage)
    val basePalette = when (themeMode) {
        ThemeMode.DARK_MESH -> EchoDarkPalette
        ThemeMode.LIGHT_MODE -> EchoLightPalette
        ThemeMode.AMOLED_BLACK -> EchoAmoledPalette
    }
    // Over dark Ambient / Frost Glass backdrops, always preserve high-legibility light foreground ink
    val palette = if (appStyleMode != AppStyleMode.DEFAULT_THEME && basePalette.isLight) {
        EchoDarkPalette
    } else {
        basePalette
    }
    val glassSurfaceStyle = when (appStyleMode) {
        AppStyleMode.DEFAULT_THEME -> AppGlassSurfaceStyle(
            appStyleMode = AppStyleMode.DEFAULT_THEME,
            cardColor = EchoOriginalSurface,
            cardVariantColor = EchoOriginalSurfaceVariant,
            cardBorderColor = EchoOriginalBorder.copy(alpha = 0.5f),
            dividerColor = palette.borderSubtle,
            isTranslucentShell = false,
            hasReactiveStageBackdrop = false
        )
        AppStyleMode.AMBIENT_THEME -> AppGlassSurfaceStyle(
            appStyleMode = AppStyleMode.AMBIENT_THEME,
            cardColor = EchoOriginalSurface,
            cardVariantColor = EchoOriginalSurfaceVariant,
            cardBorderColor = EchoOriginalBorder.copy(alpha = 0.55f),
            dividerColor = Color(0xFFADA5A9).copy(alpha = 0.28f),
            isTranslucentShell = false,
            hasReactiveStageBackdrop = true
        )
        AppStyleMode.FROST_GLASS_THEME -> AppGlassSurfaceStyle(
            appStyleMode = AppStyleMode.FROST_GLASS_THEME,
            cardColor = Color(0xFF2D2328).copy(alpha = 0.58f),
            cardVariantColor = Color(0xFF382E33).copy(alpha = 0.52f),
            cardBorderColor = Color.White.copy(alpha = 0.14f),
            dividerColor = Color.White.copy(alpha = 0.16f),
            isTranslucentShell = true,
            hasReactiveStageBackdrop = true
        )
    }

    // Synchronize top-level reactive color states
    updateEchoTheme(palette)

    val colorScheme = if (palette.isLight) {
        lightColorScheme(
            primary = palette.primary,
            onPrimary = palette.surface,
            primaryContainer = palette.surfaceVariant,
            onPrimaryContainer = palette.textPrimary,
            secondary = palette.secondary,
            onSecondary = palette.surface,
            secondaryContainer = palette.surfaceVariant,
            onSecondaryContainer = palette.textPrimary,
            background = palette.background,
            onBackground = palette.textPrimary,
            surface = palette.surface,
            onSurface = palette.textPrimary,
            surfaceVariant = palette.surfaceVariant,
            onSurfaceVariant = palette.textSecondary,
            outline = palette.border
        )
    } else {
        darkColorScheme(
            primary = palette.primary,
            onPrimary = palette.background,
            primaryContainer = palette.surfaceVariant,
            onPrimaryContainer = palette.textPrimary,
            secondary = palette.secondary,
            onSecondary = palette.background,
            secondaryContainer = palette.surfaceVariant,
            onSecondaryContainer = palette.textPrimary,
            background = palette.background,
            onBackground = palette.textPrimary,
            surface = palette.surface,
            onSurface = palette.textPrimary,
            surfaceVariant = palette.surfaceVariant,
            onSurfaceVariant = palette.textSecondary,
            outline = palette.border
        )
    }

    CompositionLocalProvider(
        LocalEchoColors provides palette,
        LocalEchoStrings provides strings,
        LocalAppGlassSurface provides glassSurfaceStyle,
        LocalTextStyle provides TextStyle(fontFamily = EchoFontFamily)
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            content = content
        )
    }
}
