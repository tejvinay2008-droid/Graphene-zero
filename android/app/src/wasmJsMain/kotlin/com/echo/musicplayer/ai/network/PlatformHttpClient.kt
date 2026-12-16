package com.echo.musicplayer.ai.network

import kotlinx.coroutines.suspendCancellableCoroutine
import org.khronos.webgl.ArrayBuffer
import org.khronos.webgl.Int8Array
import org.khronos.webgl.get
import org.w3c.xhr.ARRAYBUFFER
import org.w3c.xhr.XMLHttpRequest
import org.w3c.xhr.XMLHttpRequestResponseType
import kotlin.coroutines.resume

actual object PlatformHttpClient {
    actual fun isNetworkAvailable(): Boolean = true

    actual suspend fun get(url: String, headers: Map<String, String>): String? = suspendCancellableCoroutine { continuation ->
        try {
            val xhr = XMLHttpRequest()
            xhr.open("GET", url, true)
            headers.forEach { (k, v) ->
                try { xhr.setRequestHeader(k, v) } catch (_: Throwable) {}
            }
            xhr.onload = {
                if (xhr.status in 200..299) {
                    continuation.resume(xhr.responseText)
                } else {
                    continuation.resume(null)
                }
            }
            xhr.onerror = { continuation.resume(null) }
            xhr.ontimeout = { continuation.resume(null) }
            xhr.send()
        } catch (e: Throwable) {
            continuation.resume(null)
        }
    }

    actual suspend fun post(
        url: String,
        body: String,
        headers: Map<String, String>
    ): String? = suspendCancellableCoroutine { continuation ->
        try {
            val xhr = XMLHttpRequest()
            xhr.open("POST", url, true)
            try { xhr.setRequestHeader("Content-Type", "application/json; charset=UTF-8") } catch (_: Throwable) {}
            headers.forEach { (k, v) ->
                try { xhr.setRequestHeader(k, v) } catch (_: Throwable) {}
            }
            xhr.onload = {
                if (xhr.status in 200..299) {
                    continuation.resume(xhr.responseText)
                } else {
                    continuation.resume(null)
                }
            }
            xhr.onerror = { continuation.resume(null) }
            xhr.ontimeout = { continuation.resume(null) }
            xhr.send(body)
        } catch (e: Throwable) {
            continuation.resume(null)
        }
    }

    actual suspend fun getBytes(url: String): ByteArray? = suspendCancellableCoroutine { continuation ->
        try {
            val xhr = XMLHttpRequest()
            xhr.open("GET", url, true)
            xhr.responseType = XMLHttpRequestResponseType.ARRAYBUFFER
            xhr.onload = {
                if (xhr.status in 200..299) {
                    val buffer = xhr.response as? ArrayBuffer
                    if (buffer != null) {
                        val int8Array = Int8Array(buffer)
                        val bytes = ByteArray(int8Array.length)
                        for (i in 0 until int8Array.length) {
                            bytes[i] = int8Array[i]
                        }
                        continuation.resume(bytes)
                    } else {
                        continuation.resume(null)
                    }
                } else {
                    continuation.resume(null)
                }
            }
            xhr.onerror = { continuation.resume(null) }
            xhr.ontimeout = { continuation.resume(null) }
            xhr.send()
        } catch (e: Throwable) {
            continuation.resume(null)
        }
    }

    actual suspend fun downloadWithProgress(
        url: String,
        headers: Map<String, String>,
        expectedContentLength: Long,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit
    ): ByteArray? {
        val bytes = getBytes(url)
        if (bytes != null) {
            onProgress(bytes.size.toLong(), bytes.size.toLong())
        }
        return bytes
    }
}
