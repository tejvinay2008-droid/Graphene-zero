package com.echo.musicplayer.ai.network

/**
 * Cross-platform asynchronous HTTP client for ECHO metadata, lyrics, artwork,
 * online search, and streaming audio downloads.
 * Supported on both native Android and Compose Wasm targets.
 */
expect object PlatformHttpClient {
    suspend fun get(url: String, headers: Map<String, String> = emptyMap()): String?
    suspend fun post(url: String, body: String, headers: Map<String, String> = emptyMap()): String?
    suspend fun getBytes(url: String): ByteArray?
    suspend fun downloadWithProgress(
        url: String,
        headers: Map<String, String> = emptyMap(),
        expectedContentLength: Long = -1L,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit = { _, _ -> }
    ): ByteArray?
    fun isNetworkAvailable(): Boolean
}
