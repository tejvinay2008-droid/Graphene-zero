package com.echo.musicplayer.music.providers.ytm

import com.echo.musicplayer.core.AppResult
import com.echo.musicplayer.core.DispatcherProvider
import com.echo.musicplayer.core.NetworkError
import com.echo.musicplayer.music.domain.ProviderErrorCategory
import com.echo.musicplayer.music.domain.ProviderHealthStatus
import com.echo.musicplayer.music.health.ProviderHealthMonitor
import com.echo.musicplayer.network.OfflineIOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.SocketTimeoutException
import java.net.URLDecoder
import java.net.UnknownHostException

/**
 * Capability matrix and lifecycle manager for verified InnerTube API clients.
 * Tracks compatibility per operation (Search/Browse/Next vs. Audio/Video Player) and
 * consults [ProviderHealthMonitor] so cooling-down or rate-limited clients are skipped gracefully
 * without permanent blacklisting after isolated transient errors.
 */
class InnerTubeClientManager(
    internal val httpClient: OkHttpClient,
    private val musicBaseUrl: String,
    private val playerBaseUrl: String,
    private val healthMonitor: ProviderHealthMonitor? = null,
    dispatchers: DispatcherProvider
) {
    data class ClientSpec(
        val clientName: String,
        val clientVersion: String,
        val clientHeaderId: String,
        val userAgent: String,
        val supportsSearch: Boolean = false,
        val supportsBrowse: Boolean = false,
        val supportsNext: Boolean = false,
        val supportsAudioStream: Boolean = true,
        val supportsVideoStream: Boolean = true,
        val requiresWebPo: Boolean = false,
        val requiresVisitorData: Boolean = false,
        val extraClientFields: Map<String, Any> = emptyMap()
    ) {
        val healthId: String get() = "YTM_CLIENT_$clientName"
        val streamHealthId: String get() = "YTM_STREAM_$clientName"
    }

    companion object {
        const val WEB_REMIX_CLIENT_NAME = "WEB_REMIX"
        const val WEB_REMIX_CLIENT_VERSION = "1.20250310.01.00"
        const val WEB_REMIX_STREAM_CLIENT_VERSION = "1.20250310.01.00"
        const val WEB_REMIX_CLIENT_ID = "67"
        const val WEB_USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Safari/537.36"

        const val ANDROID_VR_CLIENT_NAME = "ANDROID_VR"
        const val ANDROID_VR_CLIENT_VERSION = "1.61.48"
        const val ANDROID_VR_CLIENT_ID = "28"
        const val ANDROID_VR_USER_AGENT =
            "com.google.android.apps.youtube.vr.oculus/1.61.48 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip"

        const val MWEB_CLIENT_NAME = "MWEB"
        const val MWEB_CLIENT_VERSION = "2.20250310.01.00"
        const val MWEB_CLIENT_ID = "2"
        const val MWEB_USER_AGENT =
            "Mozilla/5.0 (iPhone; CPU iPhone OS 18_3_1 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.3 Mobile/15E148 Safari/604.1"

        const val IOS_CLIENT_NAME = "IOS"
        const val IOS_CLIENT_VERSION = "20.10.4"
        const val IOS_CLIENT_ID = "5"
        const val IOS_USER_AGENT =
            "com.google.ios.youtube/20.10.4 (iPhone16,2; U; CPU iOS 18_3_1 like Mac OS X)"

        const val ANDROID_CLIENT_NAME = "ANDROID"
        const val ANDROID_CLIENT_VERSION = "20.10.38"
        const val ANDROID_CLIENT_ID = "3"
        const val ANDROID_USER_AGENT =
            "com.google.android.youtube/20.10.38 (Linux; U; Android 15; en_US) gzip"

        val JSON_MEDIA_TYPE = "application/json; charset=UTF-8".toMediaType()
        private val VISITOR_DATA_JSON_REGEX = Regex("""\"VISITOR_DATA\"\s*:\s*\"([^\"]+)\"""")
        private val SW_JS_VISITOR_REGEX = Regex("""\"(Cg[A-Za-z0-9%_-]{12,})\"|'(Cg[A-Za-z0-9%_-]{12,})'""")

        val WEB_REMIX_SPEC = ClientSpec(
            clientName = WEB_REMIX_CLIENT_NAME,
            clientVersion = WEB_REMIX_CLIENT_VERSION,
            clientHeaderId = WEB_REMIX_CLIENT_ID,
            userAgent = WEB_USER_AGENT,
            supportsSearch = true,
            supportsBrowse = true,
            supportsNext = true,
            supportsAudioStream = true,
            supportsVideoStream = true,
            requiresWebPo = true,
            requiresVisitorData = true
        )

        val ANDROID_VR_SPEC = ClientSpec(
            clientName = ANDROID_VR_CLIENT_NAME,
            clientVersion = ANDROID_VR_CLIENT_VERSION,
            clientHeaderId = ANDROID_VR_CLIENT_ID,
            userAgent = ANDROID_VR_USER_AGENT,
            extraClientFields = mapOf(
                "deviceMake" to "Oculus",
                "deviceModel" to "Quest 3",
                "osName" to "Android",
                "osVersion" to "12L",
                "androidSdkVersion" to 32
            )
        )

        val MWEB_SPEC = ClientSpec(
            clientName = MWEB_CLIENT_NAME,
            clientVersion = MWEB_CLIENT_VERSION,
            clientHeaderId = MWEB_CLIENT_ID,
            userAgent = MWEB_USER_AGENT,
            requiresWebPo = true,
            requiresVisitorData = true
        )

        val IOS_SPEC = ClientSpec(
            clientName = IOS_CLIENT_NAME,
            clientVersion = IOS_CLIENT_VERSION,
            clientHeaderId = IOS_CLIENT_ID,
            userAgent = IOS_USER_AGENT,
            extraClientFields = mapOf(
                "deviceMake" to "Apple",
                "deviceModel" to "iPhone16,2",
                "osName" to "iPhone",
                "osVersion" to "18.3.1.22D72"
            )
        )

        val ANDROID_SPEC = ClientSpec(
            clientName = ANDROID_CLIENT_NAME,
            clientVersion = ANDROID_CLIENT_VERSION,
            clientHeaderId = ANDROID_CLIENT_ID,
            userAgent = ANDROID_USER_AGENT,
            extraClientFields = mapOf(
                "osName" to "Android",
                "osVersion" to "15",
                "androidSdkVersion" to 35
            )
        )
    }

    internal val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    internal val playerApiClient: OkHttpClient by lazy {
        httpClient.newBuilder()
            .connectTimeout(2500L, java.util.concurrent.TimeUnit.MILLISECONDS)
            .readTimeout(3500L, java.util.concurrent.TimeUnit.MILLISECONDS)
            .writeTimeout(2500L, java.util.concurrent.TimeUnit.MILLISECONDS)
            .callTimeout(3500L, java.util.concurrent.TimeUnit.MILLISECONDS)
            .build()
    }

    internal val searchApiClient: OkHttpClient by lazy {
        httpClient.newBuilder()
            .connectTimeout(3000L, java.util.concurrent.TimeUnit.MILLISECONDS)
            .readTimeout(5000L, java.util.concurrent.TimeUnit.MILLISECONDS)
            .writeTimeout(3000L, java.util.concurrent.TimeUnit.MILLISECONDS)
            .callTimeout(5500L, java.util.concurrent.TimeUnit.MILLISECONDS)
            .build()
    }

    private val visitorMutex = Mutex()
    @Volatile
    internal var cachedVisitorData: String? = null
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private val telemetryScope = CoroutineScope(SupervisorJob() + dispatchers.io.limitedParallelism(1))

    fun invalidateVisitorData() {
        cachedVisitorData = null
    }

    fun isRemoteProductionEndpoint(): Boolean {
        val lower = playerBaseUrl.lowercase()
        return !lower.contains("127.0.0.1") && !lower.contains("localhost")
    }

    fun isClientCoolingDown(spec: ClientSpec): Boolean =
        healthMonitor?.isInCooldown(spec.streamHealthId) == true

    /**
     * Orders compatible stream clients: promotes `WEB_REMIX` when WebPO session is already warm,
     * otherwise tries `ANDROID_VR -> WEB_REMIX -> MWEB -> IOS -> ANDROID`, placing non-cooling
     * clients first while preserving a last-chance fallback order if every client has cooled.
     */
    fun orderedPlayerClients(isWebSessionWarm: Boolean, hasWebBridge: Boolean): List<ClientSpec> {
        val preferWebRemixFirst = hasWebBridge && (isWebSessionWarm || !isRemoteProductionEndpoint())
        val baseOrder = buildList {
            if (preferWebRemixFirst) add(WEB_REMIX_SPEC)
            add(ANDROID_VR_SPEC)
            if (hasWebBridge && !preferWebRemixFirst) add(WEB_REMIX_SPEC)
            if (hasWebBridge) add(MWEB_SPEC)
            add(IOS_SPEC)
            add(ANDROID_SPEC)
        }
        val healthy = baseOrder.filterNot(::isClientCoolingDown)
        return healthy.ifEmpty { baseOrder }
    }

    private fun isStreamOperation(operation: String): Boolean =
        operation.equals("player_resolve", ignoreCase = true) ||
            operation.equals("stream_resolve", ignoreCase = true)

    fun reportClientSuccess(spec: ClientSpec, operation: String) {
        val monitor = healthMonitor ?: return
        val streamOp = isStreamOperation(operation)
        telemetryScope.launch {
            monitor.recordSuccess(
                providerId = if (streamOp) spec.streamHealthId else spec.healthId,
                displayName = if (streamOp) "InnerTube Stream (${spec.clientName})" else "InnerTube (${spec.clientName})",
                operation = operation,
                searchSupported = !streamOp && spec.supportsSearch,
                streamSupported = spec.supportsAudioStream,
                downloadSupported = spec.supportsAudioStream
            )
            if (streamOp) {
                monitor.recordSuccess(
                    providerId = "YOUTUBE_MUSIC_STREAM",
                    displayName = "YT Music Stream",
                    operation = operation,
                    searchSupported = false,
                    streamSupported = true,
                    downloadSupported = true
                )
                if (monitor.getStatus("YOUTUBE_MUSIC")?.status == ProviderHealthStatus.RateLimited) {
                    monitor.recordSuccess(
                        providerId = "YOUTUBE_MUSIC",
                        displayName = "YT Music",
                        operation = operation,
                        searchSupported = true,
                        streamSupported = true,
                        downloadSupported = true
                    )
                }
            } else {
                monitor.recordSuccess(
                    providerId = "YOUTUBE_MUSIC",
                    displayName = "YT Music",
                    operation = operation,
                    searchSupported = true,
                    streamSupported = true,
                    downloadSupported = true
                )
            }
        }
    }

    fun reportClientFailure(
        spec: ClientSpec,
        operation: String,
        error: NetworkError?,
        throwable: Throwable? = null,
        explicitCategory: ProviderErrorCategory? = null,
        explicitMessage: String? = null,
        retryCount: Int = 0,
        fallbackSucceeded: Boolean = false
    ) {
        val monitor = healthMonitor ?: return
        val streamOp = isStreamOperation(operation)
        val (classifiedCat, httpCode) = if (explicitCategory != null) {
            explicitCategory to ((error as? NetworkError.HttpError)?.statusCode)
        } else {
            ProviderHealthMonitor.classifyNetworkError(error, throwable)
        }
        val retryAfter = (error as? NetworkError.RateLimited)?.retryAfterSeconds
        // Only invalidate catalog visitorData on Search/Browse/Next failures, never on /player stream failures
        if (!streamOp &&
            (spec.clientName == WEB_REMIX_CLIENT_NAME || spec.clientName == MWEB_CLIENT_NAME) &&
            httpCode in listOf(400, 403)
        ) {
            invalidateVisitorData()
        }
        val rawMsg = explicitMessage ?: error?.userMessage ?: throwable?.message ?: classifiedCat.displayName
        telemetryScope.launch {
            monitor.recordFailure(
                providerId = if (streamOp) spec.streamHealthId else spec.healthId,
                displayName = if (streamOp) "InnerTube Stream (${spec.clientName})" else "InnerTube (${spec.clientName})",
                operation = operation,
                category = classifiedCat,
                httpStatusCode = httpCode,
                rawMessage = rawMsg,
                retryCount = retryCount,
                fallbackSucceeded = fallbackSucceeded,
                retryAfterSeconds = retryAfter,
                searchSupported = !streamOp && spec.supportsSearch,
                streamSupported = spec.supportsAudioStream,
                downloadSupported = spec.supportsAudioStream
            )
        }
    }

    fun reportAggregateProviderOutcome(
        operation: String,
        succeeded: Boolean,
        error: NetworkError? = null,
        explicitCategory: ProviderErrorCategory? = null,
        message: String? = null,
        fallbackSucceeded: Boolean = false
    ) {
        val monitor = healthMonitor ?: return
        val streamOp = isStreamOperation(operation)
        telemetryScope.launch {
            if (succeeded) {
                if (streamOp) {
                    monitor.recordSuccess(
                        providerId = "YOUTUBE_MUSIC_STREAM",
                        displayName = "YT Music Stream",
                        operation = operation,
                        searchSupported = false,
                        streamSupported = true,
                        downloadSupported = true,
                        note = if (fallbackSucceeded) "Recovered via fallback" else ""
                    )
                    if (monitor.getStatus("YOUTUBE_MUSIC")?.status == ProviderHealthStatus.RateLimited) {
                        monitor.recordSuccess(
                            providerId = "YOUTUBE_MUSIC",
                            displayName = "YT Music",
                            operation = operation,
                            note = if (fallbackSucceeded) "Recovered via fallback" else ""
                        )
                    }
                } else {
                    monitor.recordSuccess(
                        providerId = "YOUTUBE_MUSIC",
                        displayName = "YT Music",
                        operation = operation,
                        note = if (fallbackSucceeded) "Recovered via fallback" else ""
                    )
                }
            } else {
                val (cat, code) = if (explicitCategory != null) {
                    explicitCategory to ((error as? NetworkError.HttpError)?.statusCode)
                } else {
                    ProviderHealthMonitor.classifyNetworkError(error, null)
                }
                // Keep catalog Search/Browse metadata decoupled from per-track /player LOGIN_REQUIRED or 403 rejections.
                // Propagate only host-wide rate limiting (429) or device offline onto YOUTUBE_MUSIC.
                val isolateStreamFailure = streamOp &&
                    cat != ProviderErrorCategory.Http429 &&
                    cat != ProviderErrorCategory.NetworkUnavailable
                monitor.recordFailure(
                    providerId = if (isolateStreamFailure) "YOUTUBE_MUSIC_STREAM" else "YOUTUBE_MUSIC",
                    displayName = if (isolateStreamFailure) "YT Music Stream" else "YT Music",
                    operation = operation,
                    category = cat,
                    httpStatusCode = code,
                    rawMessage = message ?: error?.userMessage,
                    retryAfterSeconds = (error as? NetworkError.RateLimited)?.retryAfterSeconds,
                    fallbackSucceeded = fallbackSucceeded,
                    searchSupported = !isolateStreamFailure,
                    streamSupported = true,
                    downloadSupported = true
                )
            }
        }
    }

    suspend fun ensureVisitorData(): String? {
        cachedVisitorData?.takeIf { it.isNotBlank() }?.let { return it }
        return visitorMutex.withLock {
            cachedVisitorData?.takeIf { it.isNotBlank() }?.let { return it }
            val fetched = withTimeoutOrNull(2_000L) {
                val base = normalizedBase(musicBaseUrl)
                val swReq = Request.Builder()
                    .url("${base}sw.js_data")
                    .header("User-Agent", WEB_USER_AGENT)
                    .header("Accept", "*/*")
                    .build()
                val fromSw = runCatching {
                    playerApiClient.newCall(swReq).execute().use { resp ->
                        if (!resp.isSuccessful) return@use null
                        val body = resp.body?.string().orEmpty()
                        val match = SW_JS_VISITOR_REGEX.find(body)
                        (match?.groupValues?.getOrNull(1)?.takeIf { it.isNotBlank() }
                            ?: match?.groupValues?.getOrNull(2)?.takeIf { it.isNotBlank() })
                            ?.let { raw -> URLDecoder.decode(raw, "UTF-8") }
                    }
                }.getOrNull()

                if (!fromSw.isNullOrBlank()) return@withTimeoutOrNull fromSw

                val visitorEndpointRes = runCatching {
                    val vPayload = buildJsonObject {
                        put("context", buildJsonObject {
                            put("client", buildJsonObject {
                                put("clientName", WEB_REMIX_CLIENT_NAME)
                                put("clientVersion", WEB_REMIX_CLIENT_VERSION)
                                put("hl", "en")
                                put("gl", "US")
                            })
                        })
                    }.toString()
                    val vReq = Request.Builder()
                        .url("${base}youtubei/v1/visitor_id?prettyPrint=false")
                        .post(vPayload.toRequestBody(JSON_MEDIA_TYPE))
                        .header("User-Agent", WEB_USER_AGENT)
                        .header("Content-Type", "application/json; charset=UTF-8")
                        .build()
                    playerApiClient.newCall(vReq).execute().use { resp ->
                        if (!resp.isSuccessful) return@use null
                        val body = resp.body?.string().orEmpty()
                        (json.parseToJsonElement(body) as? JsonObject)
                            ?.let { it["responseContext"] as? JsonObject }
                            ?.let { (it["visitorData"] as? JsonPrimitive)?.contentOrNull }
                            ?.takeIf { it.isNotBlank() }
                    }
                }.getOrNull()

                if (!visitorEndpointRes.isNullOrBlank()) return@withTimeoutOrNull visitorEndpointRes

                val homeReq = Request.Builder()
                    .url(base)
                    .header("User-Agent", WEB_USER_AGENT)
                    .header("Accept", "text/html,*/*")
                    .build()
                runCatching {
                    playerApiClient.newCall(homeReq).execute().use { resp ->
                        if (!resp.isSuccessful) return@use null
                        val body = resp.body?.string().orEmpty()
                        VISITOR_DATA_JSON_REGEX.find(body)
                            ?.groupValues
                            ?.getOrNull(1)
                            ?.replace("\\u003d", "=")
                            ?.takeIf { it.isNotBlank() }
                    }
                }.getOrNull()
            }
            if (!fetched.isNullOrBlank()) {
                cachedVisitorData = fetched
            }
            cachedVisitorData
        }
    }

    fun executePostJson(
        url: String,
        payload: String,
        headers: Map<String, String>,
        client: OkHttpClient = httpClient
    ): AppResult<JsonObject> {
        return try {
            val reqBuilder = Request.Builder()
                .url(url)
                .post(payload.toRequestBody(JSON_MEDIA_TYPE))
            headers.forEach { (k, v) -> reqBuilder.header(k, v) }

            client.newCall(reqBuilder.build()).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return if (resp.code == 429 || resp.code == 503) {
                        val retryAfter = resp.header("Retry-After")?.toLongOrNull()
                        AppResult.Error(NetworkError.RateLimited(retryAfter))
                    } else if (resp.code == 400) {
                        val errorBody = runCatching { resp.body?.string().orEmpty() }.getOrDefault("")
                        AppResult.Error(NetworkError.HttpError(resp.code, errorBody.take(200).ifBlank { resp.message }))
                    } else {
                        AppResult.Error(NetworkError.HttpError(resp.code, resp.message))
                    }
                }
                val rawBody = resp.body?.string().orEmpty()
                if (rawBody.isBlank()) {
                    return AppResult.Error(NetworkError.SerializationError("Empty JSON response"))
                }
                val element = try {
                    json.parseToJsonElement(rawBody)
                } catch (t: Throwable) {
                    return AppResult.Error(NetworkError.SerializationError("Malformed JSON: ${t.message}"), t)
                }
                val parsed = element as? JsonObject
                    ?: return AppResult.Error(NetworkError.SerializationError("Expected JSON object root"))
                AppResult.Success(parsed)
            }
        } catch (c: CancellationException) {
            throw c
        } catch (_: OfflineIOException) {
            AppResult.Error(NetworkError.Offline)
        } catch (_: UnknownHostException) {
            AppResult.Error(NetworkError.Offline)
        } catch (t: SocketTimeoutException) {
            AppResult.Error(NetworkError.Timeout, t)
        } catch (t: Throwable) {
            AppResult.Error(NetworkError.Unknown(t.message), t)
        }
    }

    fun webRemixContext(visitorData: String? = cachedVisitorData): JsonObject = buildJsonObject {
        put("client", buildJsonObject {
            put("clientName", WEB_REMIX_CLIENT_NAME)
            put("clientVersion", WEB_REMIX_CLIENT_VERSION)
            put("hl", "en")
            put("gl", "US")
            if (!visitorData.isNullOrBlank()) {
                put("visitorData", visitorData)
            }
        })
    }

    fun webHeaders(visitorData: String? = cachedVisitorData): Map<String, String> = buildMap {
        put("User-Agent", WEB_USER_AGENT)
        put("Origin", "https://music.youtube.com")
        put("Referer", "https://music.youtube.com/")
        put("X-YouTube-Client-Name", WEB_REMIX_CLIENT_ID)
        put("X-YouTube-Client-Version", WEB_REMIX_CLIENT_VERSION)
        if (!visitorData.isNullOrBlank()) {
            put("X-Goog-Visitor-Id", visitorData)
        }
        put("Content-Type", "application/json; charset=UTF-8")
        put("Accept", "application/json")
        com.echo.musicplayer.platform.PlatformYouTubeAccountSession
            .getAuthenticatedInnerTubeHeaders()
            .forEach { (k, v) -> put(k, v) }
    }

    fun normalizedBase(base: String): String =
        if (base.endsWith("/")) base else "$base/"
}
