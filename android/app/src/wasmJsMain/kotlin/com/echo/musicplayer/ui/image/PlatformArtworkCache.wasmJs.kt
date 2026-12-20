package com.echo.musicplayer.ui.image

import androidx.compose.ui.graphics.ImageBitmap

actual object PlatformArtworkCache {
    private const val MAX_WASM_ENTRIES = 180
    private val memoryMap = LinkedHashMap<String, ImageBitmap>()

    actual fun getMemoryBitmap(key: String): ImageBitmap? {
        if (key.isBlank()) return null
        val existing = memoryMap.remove(key) ?: return null
        memoryMap[key] = existing
        return existing
    }

    actual fun putMemoryBitmap(key: String, bitmap: ImageBitmap) {
        if (key.isBlank()) return
        memoryMap.remove(key)
        memoryMap[key] = bitmap
        while (memoryMap.size > MAX_WASM_ENTRIES) {
            val oldestKey = memoryMap.keys.firstOrNull() ?: break
            memoryMap.remove(oldestKey)
        }
    }

    actual fun removeMemoryBitmap(key: String) {
        if (key.isBlank()) return
        memoryMap.remove(key)
    }

    actual fun clearMemoryCache() {
        memoryMap.clear()
    }

    actual fun readDiskCacheBytes(cacheKey: String): ByteArray? = null

    actual fun writeDiskCacheBytes(cacheKey: String, bytes: ByteArray) = Unit

    actual fun clearDiskCache(): Int = 0

    actual fun getDiskCacheStats(): Pair<Int, Float> = 0 to 0f

    actual fun decodeSampledBitmap(bytes: ByteArray, maxDimensionPx: Int): ImageBitmap? = null

    actual fun isLowRamDevice(): Boolean = false

    actual fun trimMemoryToFraction(keepFraction: Float) {
        if (keepFraction <= 0f) {
            memoryMap.clear()
        } else {
            val targetSize = (memoryMap.size * keepFraction.coerceIn(0f, 1f)).toInt()
            while (memoryMap.size > targetSize) {
                val oldestKey = memoryMap.keys.firstOrNull() ?: break
                memoryMap.remove(oldestKey)
            }
        }
    }
}
