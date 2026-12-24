package com.echo.musicplayer.ai.network

import com.echo.musicplayer.platform.toByteArray
import com.echo.musicplayer.platform.toNSData
import kotlinx.coroutines.suspendCancellableCoroutine
import platform.Foundation.NSHTTPURLResponse
import platform.Foundation.NSMutableURLRequest
import platform.Foundation.NSURL
import platform.Foundation.NSURLRequestUseProtocolCachePolicy
import platform.Foundation.NSURLSession
import platform.Foundation.dataTaskWithRequest
import platform.Foundation.setHTTPBody
import platform.Foundation.setHTTPMethod
import platform.Foundation.setValue
import kotlin.coroutines.resume

actual object PlatformHttpClient {
    actual fun isNetworkAvailable(): Boolean = true

    actual suspend fun get(url: String, headers: Map<String, String>): String? =
        executeRequest(method = "GET", url = url, body = null, headers = headers)
            ?.decodeToString()

    actual suspend fun post(
        url: String,
        body: String,
        headers: Map<String, String>
    ): String? {
        val mergedHeaders = buildMap {
            put("Content-Type", "application/json; charset=UTF-8")
            putAll(headers)
        }
        return executeRequest(
            method = "POST",
            url = url,
            body = body.encodeToByteArray(),
            headers = mergedHeaders
        )?.decodeToString()
    }

    actual suspend fun getBytes(url: String): ByteArray? =
        executeRequest(method = "GET", url = url, body = null, headers = emptyMap())

    actual suspend fun downloadWithProgress(
        url: String,
        headers: Map<String, String>,
        expectedContentLength: Long,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit
    ): ByteArray? {
        val bytes = executeRequest(method = "GET", url = url, body = null, headers = headers)
        if (bytes != null) {
            onProgress(bytes.size.toLong(), bytes.size.toLong())
        }
        return bytes
    }

    private suspend fun executeRequest(
        method: String,
        url: String,
        body: ByteArray?,
        headers: Map<String, String>
    ): ByteArray? = suspendCancellableCoroutine { continuation ->
        val nsUrl = NSURL.URLWithString(url)
        if (nsUrl == null) {
            if (continuation.isActive) continuation.resume(null)
            return@suspendCancellableCoroutine
        }

        val request = NSMutableURLRequest.requestWithURL(
            URL = nsUrl,
            cachePolicy = NSURLRequestUseProtocolCachePolicy,
            timeoutInterval = 20.0
        ).apply {
            setHTTPMethod(method)
            headers.forEach { (key, value) ->
                setValue(value, forHTTPHeaderField = key)
            }
            if (body != null) {
                setHTTPBody(body.toNSData())
            }
        }

        val task = NSURLSession.sharedSession.dataTaskWithRequest(request) { data, response, error ->
            if (!continuation.isActive) return@dataTaskWithRequest
            if (error != null || data == null) {
                continuation.resume(null)
                return@dataTaskWithRequest
            }
            val httpResponse = response as? NSHTTPURLResponse
            if (httpResponse != null && httpResponse.statusCode !in 200L..299L) {
                continuation.resume(null)
                return@dataTaskWithRequest
            }
            continuation.resume(data.toByteArray())
        }

        continuation.invokeOnCancellation {
            task.cancel()
        }
        task.resume()
    }
}
