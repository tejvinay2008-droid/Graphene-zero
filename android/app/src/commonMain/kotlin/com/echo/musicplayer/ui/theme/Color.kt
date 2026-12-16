package com.echo.musicplayer.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.echo.musicplayer.settings.AppStyleMode

// Fixed navigation header colors - NEVER changed across themes
val EchoHeaderSurface = Color(0xFF2D2328)
val EchoHeaderSurfaceVariant = Color(0xFF382E33)
val EchoHeaderText = Color(0xFFADA5A9)
val EchoHeaderTextSecondary = Color(0xFF8F878B)
val EchoHeaderBorder = Color(0xFF3F353A)

// Fixed original colors & white for specific preserved elements:
// (Bottom mini-player, Home screen, Player controls, Create Playlist, Liked playlist)
val EchoOriginalSurface = Color(0xFF2D2328)
val EchoOriginalSurfaceVariant = Color(0xFF382E33)
val EchoOriginalSurfaceElevated = Color(0xFF40363B)
val EchoOriginalBorder = Color(0xFF3F353A)
val EchoOriginalTextPrimary = Color(0xFFFFFFFF)
val EchoOriginalTextSecondary = Color(0xFFADA5A9)
val EchoOriginalTextMuted = Color(0xFF8F878B)
val EchoOriginalControlTint = Color(0xFFFFFFFF)

data class EchoColorPalette(
    val background: Color,
    val surface: Color,
    val surfaceVariant: Color,
    val surfaceElevated: Color,
    val border: Color,
    val borderSubtle: Color,
    val primary: Color,
    val secondary: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val gridLineColor: Color,
    val gridLineAlpha: Float,
    val cardGradient: Brush,
    val gradientViolet: Brush,
    val gradientCrimson: Brush,
    val isLight: Boolean
)

val EchoDarkPalette = EchoColorPalette(
    background = Color(0xFF4C4B4D), // Matte Warm Charcoal Background (#4C4B4D)
    surface = Color(0xFF2D2328),    // Boxed areas, Cards, Bottom Bar
    surfaceVariant = Color(0xFF382E33), // Slightly lighter card elevation
    surfaceElevated = Color(0xFF40363B), // High elevation cards
    border = Color(0xFF3F353A),
    borderSubtle = Color(0x33ADA5A9),
    primary = Color(0xFFADA5A9),
    secondary = Color(0xFF8F878B),
    textPrimary = Color(0xFFADA5A9),
    textSecondary = Color(0xFF8F878B),
    textMuted = Color(0xFF70686C),
    gridLineColor = Color(0xFFADA5A9),
    gridLineAlpha = 0.50f,
    cardGradient = Brush.verticalGradient(listOf(Color(0xFF382E33), Color(0xFF2D2328))),
    gradientViolet = Brush.verticalGradient(listOf(Color(0xFF382E33), Color(0xFF2D2328))),
    gradientCrimson = Brush.verticalGradient(listOf(Color(0xFF382E33), Color(0xFF2D2328))),
    isLight = false
)

val EchoLightPalette = EchoColorPalette(
    background = Color(0xFFEFEEED), // Specified Light Mode Background (#EFEEED)
    surface = Color(0xFFFBFBFB),    // Clean, crisp card surface on #EFEEED
    surfaceVariant = Color(0xFFEBE8E6), // Slightly darker card/chip elevation
    surfaceElevated = Color(0xFFFFFFFF), // High elevation cards
    border = Color(0xFFD6D1CE),
    borderSubtle = Color(0x222D2328),
    primary = Color(0xFF2D2328),
    secondary = Color(0xFF6B6468),
    textPrimary = Color(0xFF2D2328), // Deep Charcoal, high-contrast & crisp
    textSecondary = Color(0xFF6B6468), // Subtitles, artist names
    textMuted = Color(0xFF8F878B),     // Timestamps, indicators
    gridLineColor = Color(0xFF2D2328), // Balanced grid in Light Mode
    gridLineAlpha = 0.14f,             // Subtle, non-intrusive
    cardGradient = Brush.verticalGradient(listOf(Color(0xFFFFFFFF), Color(0xFFF3F1EF))),
    gradientViolet = Brush.verticalGradient(listOf(Color(0xFFEBE8E6), Color(0xFFDDD9D7))),
    gradientCrimson = Brush.verticalGradient(listOf(Color(0xFFEBE8E6), Color(0xFFDDD9D7))),
    isLight = true
)

val EchoAmoledPalette = EchoColorPalette(
    background = Color(0xFF000000), // Pure AMOLED Black
    surface = Color(0xFF141213),
    surfaceVariant = Color(0xFF1F1D1E),
    surfaceElevated = Color(0xFF282526),
    border = Color(0xFF2A2728),
    borderSubtle = Color(0x33ADA5A9),
    primary = Color(0xFFADA5A9),
    secondary = Color(0xFFA0999D),
    textPrimary = Color(0xFFEDE9EB),
    textSecondary = Color(0xFFA0999D),
    textMuted = Color(0xFF70686C),
    gridLineColor = Color(0xFFADA5A9),
    gridLineAlpha = 0.22f,
    cardGradient = Brush.verticalGradient(listOf(Color(0xFF1F1D1E), Color(0xFF141213))),
    gradientViolet = Brush.verticalGradient(listOf(Color(0xFF1F1D1E), Color(0xFF141213))),
    gradientCrimson = Brush.verticalGradient(listOf(Color(0xFF1F1D1E), Color(0xFF141213))),
    isLight = false
)

val LocalEchoColors = staticCompositionLocalOf { EchoDarkPalette }

@Immutable
data class AppGlassSurfaceStyle(
    val appStyleMode: AppStyleMode = AppStyleMode.DEFAULT_THEME,
    val cardColor: Color = EchoOriginalSurface,
    val cardVariantColor: Color = EchoOriginalSurfaceVariant,
    val cardBorderColor: Color = EchoOriginalBorder.copy(alpha = 0.5f),
    val dividerColor: Color = Color(0xFFADA5A9).copy(alpha = 0.28f),
    val isTranslucentShell: Boolean = false,
    val hasReactiveStageBackdrop: Boolean = false
) {
    fun resolveSurfaceColor(defaultColor: Color = EchoOriginalSurface): Color =
        if (isTranslucentShell) cardColor else defaultColor

    fun resolveVariantColor(defaultColor: Color = EchoOriginalSurfaceVariant): Color =
        if (isTranslucentShell) cardVariantColor else defaultColor

    fun resolveBorderColor(defaultColor: Color = EchoOriginalBorder.copy(alpha = 0.5f)): Color =
        if (isTranslucentShell) cardBorderColor else defaultColor

    fun resolveScreenBackground(defaultColor: Color = EchoBackground): Color =
        if (hasReactiveStageBackdrop || isTranslucentShell) Color.Transparent else defaultColor
}

val LocalAppGlassSurface = staticCompositionLocalOf { AppGlassSurfaceStyle() }

@Composable
fun echoScreenBackgroundColor(defaultColor: Color = EchoBackground): Color =
    LocalAppGlassSurface.current.resolveScreenBackground(defaultColor)

// Reactive theme color states
var EchoBackground by mutableStateOf(Color(0xFF4C4B4D))
var EchoSurface by mutableStateOf(Color(0xFF2D2328))
var EchoSurfaceVariant by mutableStateOf(Color(0xFF382E33))
var EchoSurfaceElevated by mutableStateOf(Color(0xFF40363B))
var EchoBorder by mutableStateOf(Color(0xFF3F353A))
var EchoBorderSubtle by mutableStateOf(Color(0x33ADA5A9))

var EchoPrimary by mutableStateOf(Color(0xFFADA5A9))
var EchoPrimaryDark by mutableStateOf(Color(0xFF8F878B))
var EchoPrimaryContainer by mutableStateOf(Color(0xFF382E33))
var EchoOnPrimaryContainer by mutableStateOf(Color(0xFFADA5A9))

var EchoSecondary by mutableStateOf(Color(0xFF8F878B))
var EchoSecondaryContainer by mutableStateOf(Color(0xFF2D2328))

var EchoAccentCyan by mutableStateOf(Color(0xFFADA5A9))
var EchoAccentGreen by mutableStateOf(Color(0xFFADA5A9))

var EchoTextPrimary by mutableStateOf(Color(0xFFADA5A9))
var EchoTextSecondary by mutableStateOf(Color(0xFF8F878B))
var EchoTextMuted by mutableStateOf(Color(0xFF70686C))

var EchoGridLineColor by mutableStateOf(Color(0xFFADA5A9))
var EchoGridLineAlpha by mutableStateOf(0.50f)

var EchoCardGradient by mutableStateOf(Brush.verticalGradient(listOf(Color(0xFF382E33), Color(0xFF2D2328))))
var EchoGradientViolet by mutableStateOf(Brush.verticalGradient(listOf(Color(0xFF382E33), Color(0xFF2D2328))))
var EchoGradientCrimson by mutableStateOf(Brush.verticalGradient(listOf(Color(0xFF382E33), Color(0xFF2D2328))))
var EchoGradientDark by mutableStateOf(Brush.verticalGradient(listOf(Color(0xFF2D2328), Color(0xFF231B20))))

fun updateEchoTheme(palette: EchoColorPalette) {
    EchoBackground = palette.background
    EchoSurface = palette.surface
    EchoSurfaceVariant = palette.surfaceVariant
    EchoSurfaceElevated = palette.surfaceElevated
    EchoBorder = palette.border
    EchoBorderSubtle = palette.borderSubtle
    EchoPrimary = palette.primary
    EchoPrimaryDark = palette.secondary
    EchoPrimaryContainer = palette.surfaceVariant
    EchoOnPrimaryContainer = palette.textPrimary
    EchoSecondary = palette.secondary
    EchoSecondaryContainer = palette.surface
    EchoAccentCyan = palette.primary
    EchoAccentGreen = palette.primary
    EchoTextPrimary = palette.textPrimary
    EchoTextSecondary = palette.textSecondary
    EchoTextMuted = palette.textMuted
    EchoGridLineColor = palette.gridLineColor
    EchoGridLineAlpha = palette.gridLineAlpha
    EchoCardGradient = palette.cardGradient
    EchoGradientViolet = palette.gradientViolet
    EchoGradientCrimson = palette.gradientCrimson
    EchoGradientDark = palette.cardGradient
}
