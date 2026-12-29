package com.echo.musicplayer.ui.image

import androidx.compose.ui.graphics.ImageBitmap
import com.echo.musicplayer.platform.IosFilePaths
import com.echo.musicplayer.platform.toByteArray
import com.echo.musicplayer.platform.toNSData
import kotlinx.cinterop.ExperimentalForeignApi
import org.jetbrains.compose.resources.ExperimentalResourceApi
import org.jetbrains.compose.resources.decodeToImageBitmap
import platform.Foundation.NSData
import platform.Foundation.NSFileManager
import platform.Foundation.NSFileSize
import platform.Foundation.NSNumber
import platform.Foundation.NSProcessInfo
import platform.Foundation.NSRecursiveLock
import platform.Foundation.dataWithContentsOfFile
import platform.Foundation.writeToFile

@OptIn(ExperimentalForeignApi::class)
actual object PlatformArtworkCache {
    private const val MAX_IOS_MEMORY_ENTRIES = 220
    private val lock = NSRecursiveLock()
    private val memoryMap = LinkedHashMap<String, ImageBitmap>()

    private val fileManager: NSFileManager
        get() = NSFileManager.defaultManager

    private inline fun <T> withLock(block: () -> T): T {
        lock.lock()
        return try {
            block()
        } finally {
            lock.unlock()
        }
    }

    private fun diskCacheDir(): String =
        IosFilePaths.ensureDirectory("${IosFilePaths.cachesRootDir()}/artwork_disk_cache")

    private fun cacheFileName(cacheKey: String): String {
        val h1 = cacheKey.hashCode().toUInt().toString(16)
        val h2 = cacheKey.reversed().hashCode().toUInt().toString(16)
        return "art_${h1}_${h2}_${cacheKey.length}.bin"
    }

    actual fun getMemoryBitmap(key: String): ImageBitmap? {
        if (key.isBlank()) return null
        return withLock {
            val existing = memoryMap.remove(key) ?: return@withLock null
            memoryMap[key] = existing
            existing
        }
    }

    actual fun putMemoryBitmap(key: String, bitmap: ImageBitmap) {
        if (key.isBlank()) return
        withLock {
            memoryMap.remove(key)
            memoryMap[key] = bitmap
            while (memoryMap.size > MAX_IOS_MEMORY_ENTRIES) {
                val oldestKey = memoryMap.keys.firstOrNull() ?: break
                memoryMap.remove(oldestKey)
            }
        }
    }

    actual fun removeMemoryBitmap(key: String) {
        if (key.isBlank()) return
        withLock {
            memoryMap.remove(key)
        }
    }

    actual fun clearMemoryCache() {
        withLock {
            memoryMap.clear()
        }
    }

    actual fun readDiskCacheBytes(cacheKey: String): ByteArray? {
        if (cacheKey.isBlank()) return null
        val path = "${diskCacheDir()}/${cacheFileName(cacheKey)}"
        if (!fileManager.fileExistsAtPath(path)) return null
        return NSData.dataWithContentsOfFile(path)?.toByteArray()
    }

    actual fun writeDiskCacheBytes(cacheKey: String, bytes: ByteArray) {
        if (cacheKey.isBlank() || bytes.isEmpty()) return
        val path = "${diskCacheDir()}/${cacheFileName(cacheKey)}"
        bytes.toNSData().writeToFile(path, atomically = true)
    }

    actual fun clearDiskCache(): Int {
        val dir = diskCacheDir()
        val entries = fileManager.contentsOfDirectoryAtPath(dir, error = null) ?: return 0
        var removed = 0
        for (entry in entries) {
            val name = entry as? String ?: continue
            if (fileManager.removeItemAtPath("$dir/$name", error = null)) {
                removed++
            }
        }
        return removed
    }

    actual fun getDiskCacheStats(): Pair<Int, Float> {
        val dir = diskCacheDir()
        val entries = fileManager.contentsOfDirectoryAtPath(dir, error = null) ?: return 0 to 0f
        var count = 0
        var totalBytes = 0L
        for (entry in entries) {
            val name = entry as? String ?: continue
            val attrs = fileManager.attributesOfItemAtPath("$dir/$name", error = null)
            val sizeNum = attrs?.get(NSFileSize) as? NSNumber
            if (sizeNum != null) {
                count++
                totalBytes += sizeNum.longLongValue
            }
        }
        return count to (totalBytes / (1024f * 1024f))
    }

    @OptIn(ExperimentalResourceApi::class)
    actual fun decodeSampledBitmap(bytes: ByteArray, maxDimensionPx: Int): ImageBitmap? {
        if (bytes.isEmpty()) return null
        return runCatching { bytes.decodeToImageBitmap() }.getOrNull()
    }

    actual fun isLowRamDevice(): Boolean {
        val physicalRam = NSProcessInfo.processInfo.physicalMemory
        return physicalRam in 1UL until (2600UL * 1024UL * 1024UL)
    }

    actual fun trimMemoryToFraction(keepFraction: Float) {
        withLock {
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
}
