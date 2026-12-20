package com.echo.musicplayer.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap

data class AmbientSampledPalette(
    val topLeft: Color,
    val topRight: Color,
    val bottomLeft: Color,
    val bottomRight: Color,
    val dominant: Color
)

data class VideoAmbientSample(
    val frameBitmap: ImageBitmap? = null,
    val palette: AmbientSampledPalette? = null
)

/**
 * Extracts vibrant corner & dominant edge glow colors from an [ImageBitmap]
 * for diffused Ambient Light rendering behind cover artwork.
 */
expect suspend fun extractAmbientPaletteFromBitmap(bitmap: ImageBitmap): AmbientSampledPalette?

/**
 * Low-cost live video frame sampler returning thumbnail & quadrant colors
 * when Ambient Light Mode and Video Mode are both active inside the Player.
 */
@Composable
expect fun rememberVideoAmbientSample(enabled: Boolean): State<VideoAmbientSample>
