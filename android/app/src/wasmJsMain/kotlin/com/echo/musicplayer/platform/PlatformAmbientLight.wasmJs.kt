package com.echo.musicplayer.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.ImageBitmap

actual suspend fun extractAmbientPaletteFromBitmap(bitmap: ImageBitmap): AmbientSampledPalette? = null

@Composable
actual fun rememberVideoAmbientSample(enabled: Boolean): State<VideoAmbientSample> {
    return remember { mutableStateOf(VideoAmbientSample()) }
}
