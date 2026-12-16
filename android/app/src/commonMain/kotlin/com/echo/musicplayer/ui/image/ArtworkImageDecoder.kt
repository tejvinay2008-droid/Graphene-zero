package com.echo.musicplayer.ui.image

import androidx.compose.ui.graphics.ImageBitmap
import org.jetbrains.compose.resources.ExperimentalResourceApi
import org.jetbrains.compose.resources.decodeToImageBitmap

object ArtworkImageDecoder {
    @OptIn(ExperimentalResourceApi::class)
    fun decode(bytes: ByteArray, maxDimensionPx: Int = 640): ImageBitmap? {
        PlatformArtworkCache.decodeSampledBitmap(bytes, maxDimensionPx)?.let { return it }
        return try {
            bytes.decodeToImageBitmap()
        } catch (_: Throwable) {
            null
        }
    }
}
