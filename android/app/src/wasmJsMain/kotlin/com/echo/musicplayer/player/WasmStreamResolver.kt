package com.echo.musicplayer.player

import com.echo.musicplayer.ai.network.PlatformHttpClient
import com.echo.musicplayer.platform.currentTimeMillis
import com.echo.musicplayer.settings.EchoPreferencesManager
import kotlinx.browser.document
import kotlinx.browser.window
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

@JsFun("(v) => encodeURIComponent(v)")
private external fun jsEncodeURIComponent(value: String): String

@JsFun("(v) => { try { return decodeURIComponent(v); } catch (e) { return v; } }")
private external fun jsDecodeURIComponent(value: String): String

@JsFun("() => (typeof window !== 'undefined' && typeof window.STREAM_RESOLVER_BASE_URL === 'string') ? window.STREAM_RESOLVER_BASE_URL : ''")
private external fun jsWindowResolverBaseUrl(): String

data class WasmResolvedStream(
    val videoId: String,
    val audioUrl: String,
    val videoUrl: String,
    val headers: Map<String, String>,
    val expiresAtMs: Long,
    val isMuxed: Boolean
) {
    fun preferredPlayableUrl(preferVideo: Boolean): String = when {
        preferVideo && isMuxed && videoUrl.isHttpUrl() -> videoUrl
        audioUrl.isHttpUrl() -> audioUrl
        videoUrl.isHttpUrl() -> videoUrl
        else -> ""
    }
}

private fun String.isHttpUrl(): Boolean =
    startsWith("https://", ignoreCase = true) || startsWith("http://", ignoreCase = true)

/**
 * Resolves online track stream URLs against the configured backend resolver
 * (`/resolve?videoId=...&video=0|1`) using CORS-safe headers.
 */
object WasmStreamResolver {
    private const val EXPIRY_SAFETY_MARGIN_MS = 30_000L
    private val json = Json { ignoreUnknownKeys = true }
    private val cache = mutableMapOf<Pair<String, Boolean>, WasmResolvedStream>()

    fun syncConfiguredBaseUrlFromEnvironment() {
        val fromQuery = readQueryParam("resolver").ifBlank { readQueryParam("streamResolver") }
        if (fromQuery.isHttpUrl()) {
            EchoPreferencesManager.instance.setStreamResolverBaseUrl(fromQuery)
            return
        }
        val currentSaved = EchoPreferencesManager.instance.streamResolverBaseUrl.value.trim()
        if (currentSaved.isBlank()) {
            val fallback = readGlobalOrMetaBaseUrl()
            if (fallback.isHttpUrl()) {
                EchoPreferencesManager.instance.setStreamResolverBaseUrl(fallback)
            }
        }
    }

    fun getConfiguredBaseUrl(): String {
        val fromPrefs = EchoPreferencesManager.instance.streamResolverBaseUrl.value.trim().trimEnd('/')
        if (fromPrefs.isHttpUrl()) return fromPrefs
        val fromQuery = readQueryParam("resolver").ifBlank { readQueryParam("streamResolver") }.trimEnd('/')
        if (fromQuery.isHttpUrl()) return fromQuery
        val fromHost = readGlobalOrMetaBaseUrl().trimEnd('/')
        return if (fromHost.isHttpUrl()) fromHost else ""
    }

    suspend fun checkHealth(): Boolean {
        val base = getConfiguredBaseUrl()
        if (!base.isHttpUrl()) return false
        val body = PlatformHttpClient.get(
            url = "$base/health",
            headers = mapOf("Accept" to "application/json")
        ) ?: return false
        return body.contains("\"ok\"", ignoreCase = true)
    }

    suspend fun resolve(videoId: String, preferVideo: Boolean = false): WasmResolvedStream? {
        val cleanId = videoId.trim()
        if (cleanId.isBlank()) return null

        val nowMs = currentTimeMillis()
        val cacheKey = cleanId to preferVideo
        cache[cacheKey]?.let { cached ->
            if (cached.expiresAtMs <= 0L || cached.expiresAtMs > nowMs + EXPIRY_SAFETY_MARGIN_MS) {
                return cached
            }
            cache.remove(cacheKey)
        }

        val base = getConfiguredBaseUrl()
        if (!base.isHttpUrl()) return null

        val videoFlag = if (preferVideo) 1 else 0
        val resolveUrl = "$base/resolve?videoId=${jsEncodeURIComponent(cleanId)}&video=$videoFlag"
        val responseBody = PlatformHttpClient.get(
            url = resolveUrl,
            headers = mapOf("Accept" to "application/json")
        ) ?: return null

        val root = (runCatching { json.parseToJsonElement(responseBody) }.getOrNull() as? JsonObject)
            ?: return null

        val expiresAtMs = root["expiresAtMs"]?.jsonPrimitive?.longOrNull ?: 0L
        if (expiresAtMs > 0L && expiresAtMs <= nowMs + 5_000L) {
            return null
        }

        val audioUrl = (root["audioUrl"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
        val videoUrl = (root["videoUrl"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
        if (!audioUrl.isHttpUrl() && !videoUrl.isHttpUrl()) {
            return null
        }

        val isMuxed = (root["isMuxed"] as? JsonPrimitive)?.contentOrNull?.toBooleanStrictOrNull() ?: true
        val headersObj = root["headers"] as? JsonObject
        val parsedHeaders = buildMap {
            headersObj?.forEach { (key, value) ->
                val v = (value as? JsonPrimitive)?.contentOrNull?.trim()
                if (!v.isNullOrBlank()) {
                    put(key, v)
                }
            }
        }

        val resolved = WasmResolvedStream(
            videoId = cleanId,
            audioUrl = audioUrl.ifBlank { videoUrl },
            videoUrl = videoUrl.ifBlank { audioUrl },
            headers = parsedHeaders,
            expiresAtMs = expiresAtMs,
            isMuxed = isMuxed
        )
        cache[cacheKey] = resolved
        return resolved
    }

    private fun readQueryParam(name: String): String {
        val search = runCatching { window.location.search }.getOrDefault("")
        if (!search.contains("$name=")) return ""
        val raw = search.substringAfter("$name=").substringBefore("&")
        return jsDecodeURIComponent(raw.replace("+", " ")).trim()
    }

    private fun readGlobalOrMetaBaseUrl(): String {
        val fromWindow = runCatching { jsWindowResolverBaseUrl() }.getOrDefault("").trim()
        if (fromWindow.isHttpUrl()) return fromWindow
        val meta = runCatching {
            document.querySelector("meta[name='stream-resolver-base-url']")?.getAttribute("content")
        }.getOrNull()?.trim().orEmpty()
        return if (meta.isHttpUrl()) meta else ""
    }
}
