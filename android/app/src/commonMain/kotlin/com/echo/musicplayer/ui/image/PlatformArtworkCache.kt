package com.echo.musicplayer.ui.image

import androidx.compose.ui.graphics.ImageBitmap

/**
 * Platform-backed RAM LruCache, SHA-256 persistent disk cover cache,
 * and target-sized bitmap decoder for zero-blank instant artwork rendering.
 */
expect object PlatformArtworkCache {
    fun getMemoryBitmap(key: String): ImageBitmap?
    fun putMemoryBitmap(key: String, bitmap: ImageBitmap)
    fun removeMemoryBitmap(key: String)
    fun clearMemoryCache()

    fun readDiskCacheBytes(cacheKey: String): ByteArray?
    fun writeDiskCacheBytes(cacheKey: String, bytes: ByteArray)
    fun clearDiskCache(): Int
    fun getDiskCacheStats(): Pair<Int, Float>

    fun decodeSampledBitmap(bytes: ByteArray, maxDimensionPx: Int): ImageBitmap?
    fun isLowRamDevice(): Boolean
    fun trimMemoryToFraction(keepFraction: Float)
}
