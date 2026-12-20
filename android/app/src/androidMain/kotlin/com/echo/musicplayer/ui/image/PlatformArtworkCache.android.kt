package com.echo.musicplayer.ui.image

import android.app.ActivityManager
import android.content.ComponentCallbacks2
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.echo.musicplayer.platform.PlatformStorage
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest

actual object PlatformArtworkCache {
    private const val DISK_CACHE_DIR_NAME = "artwork_disk_cache"
    private const val MAX_DISK_CACHE_BYTES = 160L * 1024L * 1024L

    @Volatile
    private var cachedIsLowRam: Boolean = false

    @Volatile
    private var cachedMemoryClassMb: Int = 0

    fun configureMemoryBudget(context: Context) {
        runCatching {
            val am = context.applicationContext.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
                ?: return@runCatching
            cachedIsLowRam = am.isLowRamDevice
            cachedMemoryClassMb = am.memoryClass
        }
    }

    @Suppress("DEPRECATION")
    fun onSystemTrimMemory(level: Int) {
        when {
            level >= ComponentCallbacks2.TRIM_MEMORY_MODERATE ||
                level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL -> {
                memoryLruCache.evictAll()
            }
            level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN ||
                level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW -> {
                trimMemoryToFraction(0.5f)
            }
        }
    }

    actual fun isLowRamDevice(): Boolean =
        cachedIsLowRam || (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P && cachedMemoryClassMb in 1..192)

    actual fun trimMemoryToFraction(keepFraction: Float) {
        val targetKb = (memoryLruCache.maxSize() * keepFraction.coerceIn(0f, 1f)).toInt()
        if (targetKb <= 0) {
            memoryLruCache.evictAll()
        } else {
            memoryLruCache.trimToSize(targetKb)
        }
    }

    private val memoryLruCache: LruCache<String, ImageBitmap> by lazy {
        // RAM-aware sizing: ~10% of heap, capped conservatively on low-RAM & Android 8-9 devices (8–20 MiB)
        // and <= 64 MiB on standard devices to comply with Android 17 strict runtime memory budgets.
        val runtimeMaxBytes = Runtime.getRuntime().maxMemory().coerceAtLeast(32L * 1024L * 1024L)
        val classBytes = if (cachedMemoryClassMb > 0) cachedMemoryClassMb.toLong() * 1024L * 1024L else runtimeMaxBytes
        val effectiveHeapBytes = minOf(runtimeMaxBytes, classBytes)
        val maxBytes = if (isLowRamDevice()) {
            (effectiveHeapBytes / 12L).coerceIn(8L * 1024L * 1024L, 20L * 1024L * 1024L)
        } else {
            (effectiveHeapBytes / 10L).coerceIn(12L * 1024L * 1024L, 64L * 1024L * 1024L)
        }
        val maxKb = (maxBytes / 1024L).toInt().coerceAtLeast(8 * 1024)
        object : LruCache<String, ImageBitmap>(maxKb) {
            override fun sizeOf(key: String, value: ImageBitmap): Int {
                val kb = runCatching {
                    value.asAndroidBitmap().allocationByteCount / 1024
                }.getOrElse {
                    (value.width * value.height * 4) / 1024
                }
                return kb.coerceAtLeast(1)
            }
        }
    }

    private fun diskCacheDir(): File {
        val dir = File(PlatformStorage.resolveCacheRootDir(), DISK_CACHE_DIR_NAME)
        if (!dir.exists()) {
            dir.mkdirs()
        }
        return dir
    }

    private fun sha256Hex(rawKey: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(rawKey.toByteArray(Charsets.UTF_8))
        val sb = StringBuilder(digest.size * 2)
        for (b in digest) {
            val hex = (b.toInt() and 0xFF).toString(16)
            if (hex.length == 1) sb.append('0')
            sb.append(hex)
        }
        return sb.toString()
    }

    actual fun getMemoryBitmap(key: String): ImageBitmap? {
        if (key.isBlank()) return null
        return memoryLruCache.get(key)
    }

    actual fun putMemoryBitmap(key: String, bitmap: ImageBitmap) {
        if (key.isBlank()) return
        memoryLruCache.put(key, bitmap)
    }

    actual fun removeMemoryBitmap(key: String) {
        if (key.isBlank()) return
        memoryLruCache.remove(key)
    }

    actual fun clearMemoryCache() {
        memoryLruCache.evictAll()
    }

    actual fun readDiskCacheBytes(cacheKey: String): ByteArray? {
        if (cacheKey.isBlank()) return null
        return runCatching {
            val file = File(diskCacheDir(), "${sha256Hex(cacheKey)}.bin")
            if (!file.exists() || !file.isFile || file.length() <= 0L) return@runCatching null
            runCatching { file.setLastModified(System.currentTimeMillis()) }
            file.readBytes()
        }.getOrNull()
    }

    actual fun writeDiskCacheBytes(cacheKey: String, bytes: ByteArray) {
        if (cacheKey.isBlank() || bytes.isEmpty()) return
        runCatching {
            val dir = diskCacheDir()
            val hashed = sha256Hex(cacheKey)
            val target = File(dir, "$hashed.bin")
            if (target.exists() && target.length() == bytes.size.toLong()) {
                target.setLastModified(System.currentTimeMillis())
                return@runCatching
            }
            val tmp = File(dir, "$hashed.tmp")
            FileOutputStream(tmp).use { out ->
                out.write(bytes)
                out.flush()
            }
            if (target.exists()) target.delete()
            if (!tmp.renameTo(target)) {
                tmp.copyTo(target, overwrite = true)
                tmp.delete()
            }
            trimDiskCacheIfNeeded(dir)
        }
    }

    private fun trimDiskCacheIfNeeded(dir: File) {
        val files = dir.listFiles()?.filter { it.isFile && it.name.endsWith(".bin") } ?: return
        var totalSize = files.sumOf { it.length() }
        if (totalSize <= MAX_DISK_CACHE_BYTES) return
        val sortedOldest = files.sortedBy { it.lastModified() }
        val targetBytes = (MAX_DISK_CACHE_BYTES * 0.80).toLong()
        for (file in sortedOldest) {
            if (totalSize <= targetBytes) break
            val len = file.length()
            if (file.delete()) {
                totalSize -= len
            }
        }
    }

    actual fun clearDiskCache(): Int {
        return runCatching {
            val dir = diskCacheDir()
            var removed = 0
            dir.listFiles()?.forEach { file ->
                if (file.isFile && file.delete()) removed++
            }
            removed
        }.getOrDefault(0)
    }

    actual fun getDiskCacheStats(): Pair<Int, Float> {
        return runCatching {
            val dir = diskCacheDir()
            val files = dir.listFiles()?.filter { it.isFile && it.name.endsWith(".bin") } ?: emptyList()
            val totalMb = files.sumOf { it.length() } / (1024f * 1024f)
            files.size to ((totalMb * 10f).toInt() / 10f)
        }.getOrDefault(0 to 0f)
    }

    actual fun decodeSampledBitmap(bytes: ByteArray, maxDimensionPx: Int): ImageBitmap? {
        if (bytes.isEmpty()) return null
        val targetPx = maxDimensionPx.coerceIn(64, 1440)
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            val srcW = bounds.outWidth
            val srcH = bounds.outHeight
            if (srcW <= 0 || srcH <= 0) return null

            var inSampleSize = 1
            val maxEdge = maxOf(srcW, srcH)
            if (maxEdge > targetPx) {
                while ((maxEdge / (inSampleSize * 2)) >= targetPx) {
                    inSampleSize *= 2
                }
            }

            val decodeOpts = BitmapFactory.Options().apply {
                this.inSampleSize = inSampleSize
                this.inPreferredConfig = Bitmap.Config.ARGB_8888
                this.inMutable = false
            }
            val decoded = try {
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts)
            } catch (_: OutOfMemoryError) {
                decodeOpts.inSampleSize = (inSampleSize * 2).coerceAtLeast(2)
                runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts) }.getOrNull()
            }
            decoded?.asImageBitmap()
        } catch (_: Throwable) {
            null
        }
    }
}
