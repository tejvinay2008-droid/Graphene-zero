package com.echo.musicplayer.ai.network

import android.content.Context
import android.graphics.Bitmap
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.util.Size
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

actual object PlatformHttpClient {
    var appContext: Context? = null

    actual fun isNetworkAvailable(): Boolean {
        val ctx = appContext ?: return true
        return try {
            val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return true
            val network = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(network) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        } catch (_: Throwable) {
            true
        }
    }

    actual suspend fun get(url: String, headers: Map<String, String>): String? = withContext(Dispatchers.IO) {
        var conn: HttpURLConnection? = null
        try {
            conn = URL(url).openConnection() as HttpURLConnection
            conn.requestMethod = "GET"
            conn.connectTimeout = 10000
            conn.readTimeout = 12000
            conn.instanceFollowRedirects = true
            conn.setRequestProperty("User-Agent", "${com.echo.musicplayer.platform.AppBranding.userAgentName}/1.0.0 ( contact@graphene-music.org )")
            conn.setRequestProperty("Accept", "application/json")
            headers.forEach { (k, v) -> conn.setRequestProperty(k, v) }

            if (conn.responseCode in 200..299) {
                conn.inputStream.bufferedReader().use { it.readText() }
            } else {
                null
            }
        } catch (_: Exception) {
            null
        } finally {
            runCatching { conn?.disconnect() }
        }
    }

    actual suspend fun post(
        url: String,
        body: String,
        headers: Map<String, String>
    ): String? = withContext(Dispatchers.IO) {
        var conn: HttpURLConnection? = null
        try {
            conn = URL(url).openConnection() as HttpURLConnection
            conn.requestMethod = "POST"
            conn.connectTimeout = 12000
            conn.readTimeout = 15000
            conn.instanceFollowRedirects = true
            conn.doOutput = true
            conn.setRequestProperty("User-Agent", "${com.echo.musicplayer.platform.AppBranding.userAgentName}/1.0.0 ( contact@graphene-music.org )")
            conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            conn.setRequestProperty("Accept", "application/json")
            headers.forEach { (k, v) -> conn.setRequestProperty(k, v) }

            conn.outputStream.use { out ->
                out.write(body.toByteArray(Charsets.UTF_8))
                out.flush()
            }

            if (conn.responseCode in 200..299) {
                conn.inputStream.bufferedReader().use { it.readText() }
            } else {
                null
            }
        } catch (_: Exception) {
            null
        } finally {
            runCatching { conn?.disconnect() }
        }
    }

    actual suspend fun getBytes(url: String): ByteArray? = withContext(Dispatchers.IO) {
        var conn: HttpURLConnection? = null
        try {
            if (url.startsWith("content://")) {
                val ctx = appContext ?: return@withContext null
                val parsed = Uri.parse(url)
                val streamBytes = runCatching {
                    ctx.contentResolver.openInputStream(parsed)?.use { it.readBytes() }
                }.getOrNull()
                if (streamBytes != null && streamBytes.isNotEmpty()) {
                    return@withContext streamBytes
                }
                // Android 10+ (API 29+) Scoped Storage thumbnail fallback for MediaStore albumart/audio URIs
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val thumb = runCatching {
                        ctx.contentResolver.loadThumbnail(parsed, Size(640, 640), null)
                    }.getOrNull()
                    if (thumb != null) {
                        val out = ByteArrayOutputStream()
                        thumb.compress(Bitmap.CompressFormat.JPEG, 90, out)
                        thumb.recycle()
                        val bytes = out.toByteArray()
                        if (bytes.isNotEmpty()) return@withContext bytes
                    }
                }
                return@withContext null
            }
            if (url.startsWith("file://")) {
                val path = Uri.parse(url).path ?: url.removePrefix("file://")
                val file = File(path)
                if (file.exists() && file.isFile) return@withContext file.readBytes()
                return@withContext null
            }
            if (url.startsWith("/")) {
                val file = File(url)
                if (file.exists() && file.isFile) return@withContext file.readBytes()
                return@withContext null
            }

            conn = URL(url).openConnection() as HttpURLConnection
            conn.requestMethod = "GET"
            conn.connectTimeout = 10000
            conn.readTimeout = 12000
            conn.instanceFollowRedirects = true
            conn.setRequestProperty("User-Agent", "${com.echo.musicplayer.platform.AppBranding.userAgentName}/1.0.0 ( contact@graphene-music.org )")
            if (conn.responseCode in 200..299) {
                conn.inputStream.use { it.readBytes() }
            } else {
                null
            }
        } catch (_: Exception) {
            null
        } finally {
            runCatching { conn?.disconnect() }
        }
    }

    actual suspend fun downloadWithProgress(
        url: String,
        headers: Map<String, String>,
        expectedContentLength: Long,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit
    ): ByteArray? = withContext(Dispatchers.IO) {
        val ctx = currentCoroutineContext()
        // Attempt direct streaming GET first
        val direct = downloadSingleGet(ctx, url, headers, expectedContentLength, onProgress)
        if (direct != null) return@withContext direct

        // Fallback to chunked Range requests if server requires ranged requests
        if (expectedContentLength > 0L) {
            return@withContext downloadChunkedRange(ctx, url, headers, expectedContentLength, onProgress)
        }
        null
    }

    private fun downloadSingleGet(
        ctx: kotlin.coroutines.CoroutineContext,
        url: String,
        headers: Map<String, String>,
        expectedContentLength: Long,
        onProgress: (Long, Long) -> Unit
    ): ByteArray? {
        var conn: HttpURLConnection? = null
        return try {
            conn = URL(url).openConnection() as HttpURLConnection
            conn.requestMethod = "GET"
            conn.connectTimeout = 15000
            conn.readTimeout = 20000
            conn.instanceFollowRedirects = true
            conn.setRequestProperty("User-Agent", "${com.echo.musicplayer.platform.AppBranding.userAgentName}/1.0.0 ( contact@graphene-music.org )")
            headers.forEach { (k, v) -> conn.setRequestProperty(k, v) }

            val code = conn.responseCode
            if (code !in 200..299) return null

            val headerLen = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                conn.contentLengthLong
            } else {
                conn.contentLength.toLong()
            }
            val total = when {
                headerLen > 0L -> headerLen
                expectedContentLength > 0L -> expectedContentLength
                else -> -1L
            }

            val out = ByteArrayOutputStream(if (total in 1..64_000_000) total.toInt() else 65536)
            val buffer = ByteArray(16 * 1024)
            var downloaded = 0L
            conn.inputStream.use { input ->
                while (true) {
                    ctx.ensureActive()
                    val read = input.read(buffer)
                    if (read == -1) break
                    out.write(buffer, 0, read)
                    downloaded += read
                    onProgress(downloaded, total)
                }
            }
            val bytes = out.toByteArray()
            if (bytes.isEmpty()) return null
            if (expectedContentLength > 0L && bytes.size < (expectedContentLength * 0.85).toLong()) {
                return null
            }
            bytes
        } catch (ce: kotlinx.coroutines.CancellationException) {
            throw ce
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { conn?.disconnect() }
        }
    }

    private fun downloadChunkedRange(
        ctx: kotlin.coroutines.CoroutineContext,
        url: String,
        headers: Map<String, String>,
        totalLength: Long,
        onProgress: (Long, Long) -> Unit
    ): ByteArray? {
        return try {
            val out = ByteArrayOutputStream(totalLength.coerceAtMost(64_000_000L).toInt())
            val chunkSize = 512L * 1024L
            var offset = 0L
            val buffer = ByteArray(16 * 1024)
            while (offset < totalLength) {
                ctx.ensureActive()
                val end = minOf(offset + chunkSize - 1L, totalLength - 1L)
                var conn: HttpURLConnection? = null
                try {
                    conn = URL(url).openConnection() as HttpURLConnection
                    conn.requestMethod = "GET"
                    conn.connectTimeout = 15000
                    conn.readTimeout = 20000
                    conn.instanceFollowRedirects = true
                    conn.setRequestProperty("User-Agent", "${com.echo.musicplayer.platform.AppBranding.userAgentName}/1.0.0 ( contact@graphene-music.org )")
                    headers.forEach { (k, v) -> conn.setRequestProperty(k, v) }
                    conn.setRequestProperty("Range", "bytes=$offset-$end")

                    val code = conn.responseCode
                    if (code !in 200..299) return null

                    conn.inputStream.use { input ->
                        while (true) {
                            ctx.ensureActive()
                            val read = input.read(buffer)
                            if (read == -1) break
                            out.write(buffer, 0, read)
                            onProgress(out.size().toLong(), totalLength)
                        }
                    }
                } finally {
                    runCatching { conn?.disconnect() }
                }
                offset = end + 1L
            }
            val bytes = out.toByteArray()
            if (bytes.size >= (totalLength * 0.85).toLong()) bytes else null
        } catch (ce: kotlinx.coroutines.CancellationException) {
            throw ce
        } catch (_: Throwable) {
            null
        }
    }
}
