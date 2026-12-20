package com.echo.musicplayer.music.providers.ytm

import com.echo.musicplayer.core.AppResult
import com.echo.musicplayer.core.DispatcherProvider
import com.echo.musicplayer.core.NetworkError
import com.echo.musicplayer.music.domain.ProviderErrorCategory
import com.echo.musicplayer.music.health.ProviderHealthMonitor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap

/**
 * Resolves fresh audio/video streams across verified InnerTube player clients
 * (`WEB_REMIX`, `ANDROID_VR`, `MWEB`, `IOS`, `ANDROID`), WebPO attestation/cipher
 * bridges, optional remote resolver endpoint, and mirror/secondary fallbacks under
 * [ControlledFallbackManager] strict track-matching rules.
 */
class InnerTubeStreamResolver(
    private val clientManager: InnerTubeClientManager,
    private val dispatchers: DispatcherProvider,
    private val playerBaseUrl: String,
    private val musicBaseUrl: String,
    private val streamCipherBridge: YouTubeStreamCipherBridge? = null,
    private val secondaryAudioFallback: (suspend (title: String, artist: String) -> YouTubeMusicCatalogProvider.ResolvedAudioStream?)? = null
) {
    companion object {
        private const val STREAM_CACHE_TTL_MS = 5L * 60L * 1000L
        private const val STREAM_EXPIRY_SAFETY_MARGIN_MS = 5L * 60L * 1000L
        private const val STREAM_CACHE_MAX_ENTRIES = 64
        private val STREAM_EXPIRE_PARAM_REGEX = Regex("""(?:^|[?&])expire=(\d+)""")
        private const val VIDEO_LOG_TAG = "GrapheneZeroVideo"
        private val YOUTUBE_ID_REGEX = Regex("^[A-Za-z0-9_-]{11}$")

        private val PIPED_INSTANCES = listOf(
            "https://pipedapi.kavin.rocks",
            "https://api.piped.private.coffee",
            "https://pipedapi.r4fo.com",
            "https://pipedapi.adminforge.de",
            "https://pipedapi.smnz.de"
        )
        private val INVIDIOUS_INSTANCES = listOf(
            "https://inv.nadeko.net",
            "https://yewtu.be",
            "https://invidious.perennialte.ch",
            "https://inv.tux.pizza",
            "https://invidious.jing.rocks"
        )
    }

    private data class StreamCacheKey(
        val videoId: String,
        val preferVideo: Boolean
    )

    private data class CachedStreamEntry(
        val key: StreamCacheKey,
        val stream: YouTubeMusicCatalogProvider.ResolvedAudioStream,
        val cachedAtMs: Long,
        val expiresAtMs: Long
    )

    private val resolvedStreamCache: MutableMap<StreamCacheKey, CachedStreamEntry> =
        java.util.Collections.synchronizedMap(
            object : LinkedHashMap<StreamCacheKey, CachedStreamEntry>(STREAM_CACHE_MAX_ENTRIES + 1, 0.75f, true) {
                override fun removeEldestEntry(eldest: MutableMap.MutableEntry<StreamCacheKey, CachedStreamEntry>?): Boolean =
                    size > STREAM_CACHE_MAX_ENTRIES
            }
        )
    private val failedClientsByTrack = ConcurrentHashMap<String, MutableSet<String>>()
    private val failedItagsByTrack = ConcurrentHashMap<String, MutableSet<Int>>()
    private val failedClientItagsByTrack = ConcurrentHashMap<String, MutableSet<Pair<String, Int>>>()

    private val remoteResolverClient: OkHttpClient by lazy {
        clientManager.httpClient.newBuilder()
            .connectTimeout(2500L, java.util.concurrent.TimeUnit.MILLISECONDS)
            .readTimeout(2500L, java.util.concurrent.TimeUnit.MILLISECONDS)
            .writeTimeout(2500L, java.util.concurrent.TimeUnit.MILLISECONDS)
            .callTimeout(2500L, java.util.concurrent.TimeUnit.MILLISECONDS)
            .build()
    }
    private val fastPreflightClient: OkHttpClient by lazy {
        clientManager.httpClient.newBuilder()
            .connectTimeout(2500L, java.util.concurrent.TimeUnit.MILLISECONDS)
            .readTimeout(3500L, java.util.concurrent.TimeUnit.MILLISECONDS)
            .writeTimeout(2500L, java.util.concurrent.TimeUnit.MILLISECONDS)
            .callTimeout(4500L, java.util.concurrent.TimeUnit.MILLISECONDS)
            .build()
    }

    fun invalidateCachedStream(trackId: String) {
        val clean = trackId.trim()
        val removedAudio = resolvedStreamCache.remove(StreamCacheKey(clean, false))
        val removedVideo = resolvedStreamCache.remove(StreamCacheKey(clean, true))
        val usedWebRemix = removedAudio?.stream?.clientLabel?.startsWith("WEB_REMIX") == true ||
            removedVideo?.stream?.clientLabel?.startsWith("WEB_REMIX") == true
        if (usedWebRemix) {
            streamCipherBridge?.invalidateSession()
        }
    }

    fun clearFailedClients(trackId: String) {
        val clean = trackId.trim()
        if (clean.isEmpty()) return
        failedClientsByTrack.remove(clean)
        failedItagsByTrack.remove(clean)
        failedClientItagsByTrack.remove(clean)
        resolvedStreamCache.remove(StreamCacheKey(clean, false))
        resolvedStreamCache.remove(StreamCacheKey(clean, true))
    }

    fun markClientFailed(trackId: String, clientLabel: String, failedItag: Int = 0) {
        val clean = trackId.trim()
        if (clean.isEmpty()) return
        val baseClient = clientLabel.substringBefore('+').trim()
        val pairSet = if (baseClient.isNotBlank()) {
            failedClientItagsByTrack.getOrPut(clean) { java.util.Collections.synchronizedSet(mutableSetOf()) }.apply {
                add(baseClient to failedItag)
            }
        } else null
        if (failedItag > 0) {
            failedItagsByTrack.getOrPut(clean) { java.util.Collections.synchronizedSet(mutableSetOf()) }
                .add(failedItag)
        }
        if (clientLabel.isNotBlank()) {
            val isVideoCandidateFailure = clientLabel.contains("adaptive-merged") || clientLabel.contains("+video")
            val failCountForBase = pairSet?.count { it.first == baseClient } ?: 0
            // Exclude the whole client for this track on API-level rejections (itag == 0),
            // audio-mode failures, or repeated format failures on the same client.
            // Video-only itag rejections (e.g. 136/18) still allow the same client to serve audio.
            if (failedItag <= 0 || !isVideoCandidateFailure || failCountForBase >= 2) {
                failedClientsByTrack.getOrPut(clean) { java.util.Collections.synchronizedSet(mutableSetOf()) }
                    .apply {
                        add(clientLabel)
                        add(baseClient)
                    }
            }
        }
        resolvedStreamCache.remove(StreamCacheKey(clean, false))
        resolvedStreamCache.remove(StreamCacheKey(clean, true))
        if (clientLabel.startsWith("WEB_REMIX")) {
            streamCipherBridge?.invalidateSession()
        }
    }

    fun invalidateOtherStreams(activeTrackId: String) {
        val clean = activeTrackId.trim()
        val now = System.currentTimeMillis()
        val entries = synchronized(resolvedStreamCache) { resolvedStreamCache.entries.map { it.key to it.value } }
        entries.forEach { (key, entry) ->
            if (key.videoId != clean && now >= (entry.expiresAtMs - STREAM_EXPIRY_SAFETY_MARGIN_MS)) {
                resolvedStreamCache.remove(key)
            }
        }
        failedClientsByTrack.keys.removeIf { it != clean }
        failedItagsByTrack.keys.removeIf { it != clean }
        failedClientItagsByTrack.keys.removeIf { it != clean }
    }

    suspend fun resolveFreshStream(
        trackId: String,
        preferVideo: Boolean = false,
        trackTitle: String = "",
        trackArtist: String = "",
        searchCoordinator: InnerTubeSearchCoordinator
    ): AppResult<YouTubeMusicCatalogProvider.ResolvedAudioStream?> = withContext(dispatchers.io) {
        val rawClean = trackId.trim()
            .removePrefix("dl_youtube_music:")
            .removePrefix("dl_youtube_music_")
            .removePrefix("youtube_music:")
            .removePrefix("youtube_music_")
            .removePrefix("yt_")
            .trim()
        if (rawClean.isEmpty()) return@withContext AppResult.Success(null)

        val cleanId = if (!YOUTUBE_ID_REGEX.matches(rawClean) && clientManager.isRemoteProductionEndpoint()) {
            val query = listOf(trackTitle.trim(), trackArtist.trim())
                .filter { it.isNotBlank() }
                .joinToString(" ")
                .ifBlank { rawClean }
            val candidates = if (preferVideo) {
                (searchCoordinator.searchVideos(query, limit = 5, offset = 0) as? AppResult.Success)?.data?.items.orEmpty()
            } else {
                (searchCoordinator.searchTracks(query, limit = 5, offset = 0) as? AppResult.Success)?.data?.items.orEmpty()
            }
            val matched = if (trackTitle.isNotBlank()) {
                candidates.firstOrNull { cand ->
                    YOUTUBE_ID_REGEX.matches(cand.id) &&
                        ControlledFallbackManager.isStrictTrackMatch(
                            expectedTitle = trackTitle,
                            expectedArtist = trackArtist,
                            candidateTitle = cand.title,
                            candidateArtist = cand.artistName
                        )
                }
            } else null
            matched?.id ?: rawClean
        } else {
            rawClean
        }

        val excludedForTrack = failedClientsByTrack[cleanId].orEmpty()
        val excludedPairsForTrack = failedClientItagsByTrack[cleanId].orEmpty()

        val cacheKey = StreamCacheKey(cleanId, preferVideo)
        val now = System.currentTimeMillis()
        val cached = resolvedStreamCache[cacheKey]
        if (cached != null) {
            val safeExpiryDeadline = (cached.expiresAtMs - STREAM_EXPIRY_SAFETY_MARGIN_MS)
            val withinTtl = (now - cached.cachedAtMs) <= STREAM_CACHE_TTL_MS
            val validUrl = cached.stream.url.startsWith("https://") || cached.stream.url.startsWith("http://")
            val cachedBaseClient = cached.stream.clientLabel.substringBefore('+')
            val notFailedForTrack = cachedBaseClient !in excludedForTrack &&
                (cachedBaseClient to cached.stream.itag) !in excludedPairsForTrack
            if (validUrl &&
                notFailedForTrack &&
                cached.key.videoId == cleanId &&
                cached.key.preferVideo == preferVideo &&
                now < safeExpiryDeadline &&
                withinTtl
            ) {
                logVideoDebug("Cache hit videoId=$cleanId preferVideo=$preferVideo client=${cached.stream.clientLabel} mime=${cached.stream.mimeType}")
                return@withContext AppResult.Success(cached.stream)
            }
            resolvedStreamCache.remove(cacheKey)
        }

        logVideoDebug("Resolving fresh stream videoId=$cleanId preferVideo=$preferVideo excluded=$excludedForTrack excludedPairs=$excludedPairsForTrack")

        tryResolveFromRemoteBackend(cleanId, preferVideo)?.let { remoteStream ->
            clientManager.reportAggregateProviderOutcome("stream_resolve", succeeded = true)
            return@withContext AppResult.Success(cacheResolvedStream(cacheKey, remoteStream))
        }

        var hadEarlierFailure = false

        suspend fun tryClientsForTarget(
            targetVideoId: String,
            wantVideo: Boolean,
            requireVideoOnly: Boolean,
            excludedClients: Set<String>,
            onAudioFallback: ((YouTubeMusicCatalogProvider.ResolvedAudioStream) -> Unit)? = null
        ): Pair<YouTubeMusicCatalogProvider.ResolvedAudioStream?, AppResult.Error?> {
            var firstError: AppResult.Error? = null
            val orderedClients = clientManager.orderedPlayerClients(
                isWebSessionWarm = streamCipherBridge?.isSessionWarm() == true,
                hasWebBridge = streamCipherBridge != null
            )

            for (spec in orderedClients) {
                if (spec.clientName in excludedClients) continue

                val clientRes: AppResult<YouTubeMusicCatalogProvider.ResolvedAudioStream?> = when (spec.clientName) {
                    InnerTubeClientManager.WEB_REMIX_CLIENT_NAME -> tryWebClientWithPoT(
                        spec = spec,
                        originBase = clientManager.normalizedBase(musicBaseUrl),
                        videoId = targetVideoId,
                        preferVideo = wantVideo,
                        requireVideoOnly = requireVideoOnly,
                        onAudioFallback = onAudioFallback
                    )
                    InnerTubeClientManager.MWEB_CLIENT_NAME -> requestPlayerStream(
                        spec = spec,
                        videoId = targetVideoId,
                        preferVideo = wantVideo,
                        requireVideoOnly = requireVideoOnly,
                        onAudioFallback = onAudioFallback,
                        webOriginBase = if (clientManager.isRemoteProductionEndpoint()) "https://m.youtube.com/" else clientManager.normalizedBase(playerBaseUrl)
                    )
                    else -> requestPlayerStream(
                        spec = spec,
                        videoId = targetVideoId,
                        preferVideo = wantVideo,
                        requireVideoOnly = requireVideoOnly,
                        onAudioFallback = onAudioFallback
                    )
                }

                when (clientRes) {
                    is AppResult.Success -> {
                        val stream = clientRes.data
                        if (stream != null) {
                            clientManager.reportClientSuccess(spec, "player_resolve")
                            clientManager.reportAggregateProviderOutcome(
                                operation = "stream_resolve",
                                succeeded = true,
                                fallbackSucceeded = hadEarlierFailure
                            )
                            return stream to firstError
                        }
                    }
                    is AppResult.Error -> {
                        hadEarlierFailure = true
                        if (firstError == null) firstError = clientRes
                        val (cat, _) = ProviderHealthMonitor.classifyNetworkError(clientRes.error, clientRes.throwable)
                        if (cat == ProviderErrorCategory.NetworkUnavailable) {
                            clientManager.reportAggregateProviderOutcome(
                                operation = "stream_resolve",
                                succeeded = false,
                                error = clientRes.error
                            )
                            return null to clientRes
                        }
                    }
                    AppResult.Loading -> Unit
                }
            }
            return null to firstError
        }

        var lastError: AppResult.Error? = null
        if (preferVideo) {
            var capturedAudioFallback: YouTubeMusicCatalogProvider.ResolvedAudioStream? = null
            val (videoResolved, vErr) = tryClientsForTarget(
                targetVideoId = cleanId,
                wantVideo = true,
                requireVideoOnly = true,
                excludedClients = excludedForTrack,
                onAudioFallback = { candidate ->
                    if (capturedAudioFallback == null) capturedAudioFallback = candidate
                }
            )
            if (videoResolved != null) {
                return@withContext AppResult.Success(cacheResolvedStream(cacheKey, videoResolved))
            }

            capturedAudioFallback?.let { audioFromPass1 ->
                return@withContext AppResult.Success(cacheResolvedStream(cacheKey, audioFromPass1))
            }

            val isBlockedHttp403 = (vErr?.error as? NetworkError.HttpError)?.statusCode == 403
            val isOffline = vErr?.error is NetworkError.Offline
            if (!isBlockedHttp403 && !isOffline && clientManager.isRemoteProductionEndpoint() && trackTitle.isNotBlank()) {
                val videoSearchQuery = listOf(trackTitle.trim(), trackArtist.trim(), "official video")
                    .filter { it.isNotBlank() }
                    .joinToString(" ")
                val altCandidates = withTimeoutOrNull(2_000L) {
                    (searchCoordinator.searchVideos(videoSearchQuery, limit = 5, offset = 0) as? AppResult.Success)
                        ?.data?.items.orEmpty()
                }.orEmpty()
                val strictAltVideo = altCandidates.firstOrNull { cand ->
                    cand.id.isNotBlank() &&
                        cand.id != cleanId &&
                        ControlledFallbackManager.isStrictTrackMatch(
                            expectedTitle = trackTitle,
                            expectedArtist = trackArtist,
                            candidateTitle = cand.title,
                            candidateArtist = cand.artistName
                        )
                }
                if (strictAltVideo != null) {
                    val (altResolved, _) = tryClientsForTarget(
                        targetVideoId = strictAltVideo.id,
                        wantVideo = true,
                        requireVideoOnly = true,
                        excludedClients = emptySet()
                    )
                    if (altResolved != null) {
                        val tagged = altResolved.copy(videoId = cleanId)
                        return@withContext AppResult.Success(cacheResolvedStream(cacheKey, tagged))
                    }
                }
            }

            if (!isOffline && clientManager.isRemoteProductionEndpoint()) {
                resolveViaPipedAndInvidious(cleanId, preferVideo = true)?.let { externalVid ->
                    clientManager.reportAggregateProviderOutcome(
                        operation = "stream_resolve",
                        succeeded = true,
                        fallbackSucceeded = true
                    )
                    return@withContext AppResult.Success(cacheResolvedStream(cacheKey, externalVid))
                }
            }

            logVideoWarn("Video streams blocked/unavailable for $cleanId; falling back automatically to audio")
            lastError = vErr
        }

        val (fallbackResolved, fErr) = tryClientsForTarget(
            targetVideoId = cleanId,
            wantVideo = false,
            requireVideoOnly = false,
            excludedClients = excludedForTrack
        )
        if (fallbackResolved != null) {
            return@withContext AppResult.Success(cacheResolvedStream(cacheKey, fallbackResolved))
        }

        if (fErr?.error !is NetworkError.Offline && clientManager.isRemoteProductionEndpoint()) {
            resolveViaPipedAndInvidious(cleanId, preferVideo = false)?.let { externalAudio ->
                clientManager.reportAggregateProviderOutcome(
                    operation = "stream_resolve",
                    succeeded = true,
                    fallbackSucceeded = true
                )
                return@withContext AppResult.Success(cacheResolvedStream(cacheKey, externalAudio))
            }

            val fallbackMeta = if (trackTitle.isBlank()) {
                val pm = com.echo.musicplayer.playback.EchoPlaybackManager.instance
                val repo = com.echo.musicplayer.data.MusicRepository.instance
                pm.currentTrack.value?.takeIf { it.id == cleanId || it.id.endsWith(cleanId) }
                    ?: pm.queue.value.firstOrNull { it.id == cleanId || it.id.endsWith(cleanId) }
                    ?: repo.tracks.value.firstOrNull { it.id == cleanId || it.id.endsWith(cleanId) }
                    ?: repo.playlists.value.asSequence().flatMap { it.tracks.asSequence() }
                        .firstOrNull { it.id == cleanId || it.id.endsWith(cleanId) }
            } else null
            val effectiveTitle = trackTitle.ifBlank { fallbackMeta?.title.orEmpty() }
            val effectiveArtist = trackArtist.ifBlank { fallbackMeta?.artist.orEmpty() }
            if (effectiveTitle.isNotBlank() && secondaryAudioFallback != null) {
                val altStream = withTimeoutOrNull(4_500L) {
                    secondaryAudioFallback.invoke(effectiveTitle, effectiveArtist)
                }
                if (altStream != null &&
                    (altStream.url.startsWith("https://") || altStream.url.startsWith("http://"))
                ) {
                    val tagged = altStream.copy(videoId = cleanId)
                    clientManager.reportAggregateProviderOutcome(
                        operation = "stream_resolve",
                        succeeded = true,
                        fallbackSucceeded = true
                    )
                    return@withContext AppResult.Success(cacheResolvedStream(cacheKey, tagged))
                }
            }
        }

        if (lastError == null) lastError = fErr
        clientManager.reportAggregateProviderOutcome(
            operation = "stream_resolve",
            succeeded = false,
            error = lastError?.error,
            explicitCategory = if (lastError == null) ProviderErrorCategory.StreamResolutionFailure else null,
            message = lastError?.error?.userMessage ?: "All stream resolvers exhausted for videoId=$cleanId"
        )
        lastError ?: AppResult.Success(null)
    }

    private suspend fun tryWebClientWithPoT(
        spec: InnerTubeClientManager.ClientSpec,
        originBase: String,
        videoId: String,
        preferVideo: Boolean,
        requireVideoOnly: Boolean,
        onAudioFallback: ((YouTubeMusicCatalogProvider.ResolvedAudioStream) -> Unit)?
    ): AppResult<YouTubeMusicCatalogProvider.ResolvedAudioStream?> {
        val bridge = streamCipherBridge ?: return AppResult.Success(null)
        val timeoutMs = if (bridge.isSessionWarm()) 4_500L else 8_000L
        val res = withTimeoutOrNull(timeoutMs) {
            resolveWebClientWithPoToken(
                spec = spec,
                originBase = originBase,
                videoId = videoId,
                preferVideo = preferVideo,
                requireVideoOnly = requireVideoOnly,
                onAudioFallback = onAudioFallback
            )
        }
        if (res == null && timeoutMs == 8_000L) {
            CoroutineScope(SupervisorJob() + dispatchers.io).launch {
                runCatching { bridge.warmUp() }
            }
            return AppResult.Success(null)
        }
        return res ?: AppResult.Success(null)
    }

    private suspend fun requestPlayerStream(
        spec: InnerTubeClientManager.ClientSpec,
        videoId: String,
        preferVideo: Boolean = false,
        requireVideoOnly: Boolean = false,
        onAudioFallback: ((YouTubeMusicCatalogProvider.ResolvedAudioStream) -> Unit)? = null,
        webOriginBase: String? = null
    ): AppResult<YouTubeMusicCatalogProvider.ResolvedAudioStream?> {
        // Non-web mobile clients (ANDROID_VR, IOS, ANDROID) must never attach WEB_REMIX serviceIntegrityDimensions,
        // web PoT tokens, or web-session signatureTimestamp.
        val payload = buildJsonObject {
            put("context", buildJsonObject {
                put("client", buildJsonObject {
                    put("clientName", spec.clientName)
                    put("clientVersion", spec.clientVersion)
                    put("hl", "en")
                    put("gl", "US")
                    spec.extraClientFields.forEach { (k, v) ->
                        when (v) {
                            is Number -> put(k, v)
                            is Boolean -> put(k, v)
                            else -> put(k, v.toString())
                        }
                    }
                })
            })
            put("videoId", videoId)
            put("contentCheckOk", true)
            put("racyCheckOk", true)
        }.toString()

        val webBase = webOriginBase?.let { clientManager.normalizedBase(it) }
        val webBaseNoSlash = webBase?.trimEnd('/')
        val extraClientHeaders = if (webBase != null && webBaseNoSlash != null) {
            mapOf("Origin" to webBaseNoSlash, "Referer" to webBase)
        } else emptyMap()
        val headers = buildMap {
            put("User-Agent", spec.userAgent)
            put("Content-Type", "application/json; charset=UTF-8")
            put("Accept", "application/json")
            put("X-YouTube-Client-Name", spec.clientHeaderId)
            put("X-YouTube-Client-Version", spec.clientVersion)
            putAll(extraClientHeaders)
        }
        val requestBase = webBase ?: clientManager.normalizedBase(playerBaseUrl)
        val url = "${requestBase}youtubei/v1/player?prettyPrint=false"
        val root = when (val res = clientManager.executePostJson(url, payload, headers, client = clientManager.playerApiClient)) {
            is AppResult.Success -> res.data
            is AppResult.Error -> {
                clientManager.reportClientFailure(spec, "player_resolve", res.error, res.throwable)
                return res
            }
            AppResult.Loading -> return AppResult.Loading
        }

        return extractStreamFromPlayerRoot(
            root = root,
            spec = spec,
            videoId = videoId,
            activeUserAgent = spec.userAgent,
            extraHeaders = extraClientHeaders,
            clientLabelPrefix = spec.clientName,
            preferVideo = preferVideo,
            requireVideoOnly = requireVideoOnly,
            onAudioFallback = onAudioFallback,
            potToken = null,
            forceCipherIfNeeded = false
        )
    }

    private suspend fun resolveWebClientWithPoToken(
        spec: InnerTubeClientManager.ClientSpec,
        originBase: String,
        videoId: String,
        preferVideo: Boolean = false,
        requireVideoOnly: Boolean = false,
        onAudioFallback: ((YouTubeMusicCatalogProvider.ResolvedAudioStream) -> Unit)? = null
    ): AppResult<YouTubeMusicCatalogProvider.ResolvedAudioStream?> {
        val bridge = streamCipherBridge ?: return AppResult.Success(null)
        val session = bridge.getSession() ?: return AppResult.Success(null)
        // Bind visitorData, poToken, and signatureTimestamp strictly to the client that minted them.
        if (!spec.requiresWebPo || session.clientName != spec.clientName) {
            return AppResult.Success(null)
        }
        val sessionPoToken = session.sessionPoToken
        val contentPoToken = bridge.mintContentToken(videoId)?.takeIf { it.isNotBlank() } ?: sessionPoToken
        val activeUserAgent = session.userAgent

        val payload = buildJsonObject {
            put("context", buildJsonObject {
                put("client", buildJsonObject {
                    put("clientName", spec.clientName)
                    put("clientVersion", spec.clientVersion)
                    put("hl", "en")
                    put("gl", "US")
                    if (session.visitorData.isNotBlank()) {
                        put("visitorData", session.visitorData)
                    }
                })
            })
            put("videoId", videoId)
            put("contentCheckOk", true)
            put("racyCheckOk", true)
            put("serviceIntegrityDimensions", buildJsonObject {
                put("poToken", sessionPoToken)
            })
            put("playbackContext", buildJsonObject {
                put("contentPlaybackContext", buildJsonObject {
                    put("html5Preference", "HTML5_PREF_WANTS")
                    put("signatureTimestamp", session.signatureTimestamp)
                })
            })
        }.toString()

        val base = clientManager.normalizedBase(originBase)
        val baseNoSlash = base.trimEnd('/')
        val headers = buildMap {
            put("User-Agent", activeUserAgent)
            put("Content-Type", "application/json; charset=UTF-8")
            put("Accept", "application/json")
            put("Origin", baseNoSlash)
            put("Referer", base)
            if (session.visitorData.isNotBlank()) {
                put("X-Goog-Visitor-Id", session.visitorData)
            }
            put("X-YouTube-Client-Name", spec.clientHeaderId)
            put("X-YouTube-Client-Version", spec.clientVersion)
        }
        val url = "${base}youtubei/v1/player?prettyPrint=false"
        val root = when (val res = clientManager.executePostJson(url, payload, headers, client = clientManager.playerApiClient)) {
            is AppResult.Success -> res.data
            is AppResult.Error -> {
                clientManager.reportClientFailure(spec, "player_resolve", res.error, res.throwable)
                return res
            }
            AppResult.Loading -> return AppResult.Loading
        }

        return extractStreamFromPlayerRoot(
            root = root,
            spec = spec,
            videoId = videoId,
            activeUserAgent = activeUserAgent,
            extraHeaders = mapOf("Origin" to baseNoSlash, "Referer" to base),
            clientLabelPrefix = "${spec.clientName}+PoT",
            preferVideo = preferVideo,
            requireVideoOnly = requireVideoOnly,
            onAudioFallback = onAudioFallback,
            potToken = contentPoToken,
            forceCipherIfNeeded = true
        )
    }

    private suspend fun extractStreamFromPlayerRoot(
        root: JsonObject,
        spec: InnerTubeClientManager.ClientSpec,
        videoId: String,
        activeUserAgent: String,
        extraHeaders: Map<String, String>,
        clientLabelPrefix: String,
        preferVideo: Boolean,
        requireVideoOnly: Boolean,
        onAudioFallback: ((YouTubeMusicCatalogProvider.ResolvedAudioStream) -> Unit)?,
        potToken: String?,
        forceCipherIfNeeded: Boolean
    ): AppResult<YouTubeMusicCatalogProvider.ResolvedAudioStream?> {
        val playabilityObj = root.obj("playabilityStatus")
        val status = playabilityObj?.str("status").orEmpty()
        val reason = playabilityObj?.str("reason").orEmpty()
        if (status.isNotEmpty() && status != "OK") {
            logVideoWarn("Player status=$status reason=$reason client=${spec.clientName} videoId=$videoId")
            val errCat = when {
                status.equals("LOGIN_REQUIRED", ignoreCase = true) -> ProviderErrorCategory.Http401
                status.equals("UNPLAYABLE", ignoreCase = true) || status.equals("ERROR", ignoreCase = true) ->
                    ProviderErrorCategory.Http403
                else -> ProviderErrorCategory.StreamResolutionFailure
            }
            if (status.equals("LOGIN_REQUIRED", ignoreCase = true) || status.equals("UNPLAYABLE", ignoreCase = true)) {
                markClientFailed(videoId, spec.clientName)
            }
            clientManager.reportClientFailure(
                spec = spec,
                operation = "player_resolve",
                error = null,
                explicitCategory = errCat,
                explicitMessage = "playabilityStatus=$status ${reason.take(80)}".trim()
            )
            return AppResult.Success(null)
        }

        val returnedVideoId = root.obj("videoDetails")?.str("videoId")?.trim()
        if (!returnedVideoId.isNullOrEmpty() && returnedVideoId != videoId) {
            clientManager.reportClientFailure(
                spec = spec,
                operation = "player_resolve",
                error = null,
                explicitCategory = ProviderErrorCategory.ApiFormatMismatch,
                explicitMessage = "Mismatched videoId in /player response"
            )
            return AppResult.Success(null)
        }

        val streamingData = root.obj("streamingData")
        val progCount = streamingData?.arr("formats")?.size ?: 0
        val adaptCount = streamingData?.arr("adaptiveFormats")?.size ?: 0
        if (streamingData == null || (progCount == 0 && adaptCount == 0)) {
            clientManager.reportClientFailure(
                spec = spec,
                operation = "player_resolve",
                error = null,
                explicitCategory = ProviderErrorCategory.MissingRequiredFields,
                explicitMessage = "Empty streamingData (formats=$progCount, adaptive=$adaptCount)"
            )
            return AppResult.Success(null)
        }

        val excludedItags = failedItagsByTrack[videoId].orEmpty()
        val excludedClientItags = failedClientItagsByTrack[videoId].orEmpty()
        fun isFormatExcluded(itag: Int): Boolean =
            itag > 0 && (itag in excludedItags || (spec.clientName to itag) in excludedClientItags)

        suspend fun resolveCandidateUrl(obj: JsonObject): String {
            val rawDirect = obj.str("url")?.trim().orEmpty()
            val hasCipher = !obj.str("signatureCipher").isNullOrBlank() || !obj.str("cipher").isNullOrBlank()
            val needsCipher = rawDirect.isEmpty() || (forceCipherIfNeeded && (hasCipher || rawDirect.contains("&n=")))
            val baseResolved = if (needsCipher) {
                runCatching { streamCipherBridge?.decipherFormat(obj)?.trim().orEmpty() }
                    .getOrDefault("")
                    .ifEmpty { rawDirect }
            } else {
                rawDirect
            }
            if (baseResolved.isEmpty()) return ""
            return if (!potToken.isNullOrBlank() && !baseResolved.contains("pot=")) {
                val sep = if (baseResolved.contains('?')) '&' else '?'
                "${baseResolved}${sep}potc=1&pot=${URLEncoder.encode(potToken, "UTF-8")}"
            } else {
                baseResolved
            }
        }

        if (preferVideo) {
            val muxedCandidates = streamingData.arr("formats")?.mapNotNull { el ->
                val obj = el as? JsonObject ?: return@mapNotNull null
                if (obj.arr("drmFamilies")?.isNotEmpty() == true) return@mapNotNull null
                val mime = obj.str("mimeType")?.lowercase().orEmpty()
                val itag = obj["itag"]?.jsonPrimitive?.intOrNull ?: 0
                if (isFormatExcluded(itag)) return@mapNotNull null
                val hasAudioTrack = !obj.str("audioQuality").isNullOrBlank() ||
                    (obj["audioChannels"]?.jsonPrimitive?.intOrNull ?: 0) > 0 ||
                    itag == 18 || itag == 22
                val isSupportedVideo = mime.startsWith("video/mp4") || mime.startsWith("video/x-matroska")
                if (!isSupportedVideo || !hasAudioTrack) return@mapNotNull null
                obj
            }?.sortedWith(
                compareByDescending<JsonObject> {
                    val mime = it.str("mimeType").orEmpty().lowercase()
                    val itag = it["itag"]?.jsonPrimitive?.intOrNull ?: 0
                    when {
                        mime.contains("video/mp4") && itag == 22 -> 50
                        mime.contains("video/mp4") && itag == 18 -> 40
                        mime.contains("video/x-matroska") -> 30
                        mime.contains("video/mp4") -> 20
                        else -> 5
                    }
                }.thenByDescending { it.contentLenOrMinusOne() }
            ).orEmpty()

            for (obj in muxedCandidates.take(4)) {
                val u = resolveCandidateUrl(obj)
                if (u.startsWith("http://") || u.startsWith("https://")) {
                    return AppResult.Success(
                        YouTubeMusicCatalogProvider.ResolvedAudioStream(
                            url = u,
                            userAgent = activeUserAgent,
                            mimeType = obj.str("mimeType").orEmpty().lowercase(),
                            itag = obj["itag"]?.jsonPrimitive?.intOrNull ?: 0,
                            contentLength = obj.contentLenOrMinusOne(),
                            extraHeaders = extraHeaders,
                            clientLabel = "$clientLabelPrefix+video",
                            videoId = videoId
                        )
                    )
                }
            }

            val adaptiveAll = streamingData.arr("adaptiveFormats")?.mapNotNull { it as? JsonObject }.orEmpty()
            val adaptiveVideos = adaptiveAll.filter { obj ->
                if (obj.arr("drmFamilies")?.isNotEmpty() == true) return@filter false
                val itag = obj["itag"]?.jsonPrimitive?.intOrNull ?: 0
                if (isFormatExcluded(itag)) return@filter false
                val mime = obj.str("mimeType")?.lowercase().orEmpty()
                mime.startsWith("video/mp4") || mime.startsWith("video/webm")
            }.sortedByDescending { obj ->
                val mime = obj.str("mimeType").orEmpty().lowercase()
                val itag = obj["itag"]?.jsonPrimitive?.intOrNull ?: 0
                val height = obj["height"]?.jsonPrimitive?.intOrNull ?: 0
                val fps = obj["fps"]?.jsonPrimitive?.intOrNull ?: 30
                val isAvc = mime.contains("avc1")
                val highFpsPenalty = if (fps > 30 || itag == 298 || itag == 299) -250 else 0
                val resScore = if (height in 360..720) 300 else -kotlin.math.abs(height - 720)
                (if (mime.startsWith("video/mp4")) 1000 else 0) + (if (isAvc) 500 else 0) + resScore + highFpsPenalty
            }

            val adaptiveAudios = adaptiveAll.filter { obj ->
                if (obj.arr("drmFamilies")?.isNotEmpty() == true) return@filter false
                val itag = obj["itag"]?.jsonPrimitive?.intOrNull ?: 0
                if (isFormatExcluded(itag)) return@filter false
                obj.str("mimeType").orEmpty().lowercase().startsWith("audio/")
            }.sortedByDescending { obj ->
                val itag = obj["itag"]?.jsonPrimitive?.intOrNull ?: 0
                val mime = obj.str("mimeType").orEmpty().lowercase()
                if (itag == 140) 50 else if (mime.contains("audio/mp4")) 40 else 20
            }

            var chosenVideoUrl = ""
            var chosenVideoObj: JsonObject? = null
            for (vObj in adaptiveVideos.take(4)) {
                val u = resolveCandidateUrl(vObj)
                if (u.startsWith("http://") || u.startsWith("https://")) {
                    chosenVideoUrl = u
                    chosenVideoObj = vObj
                    break
                }
            }

            if (chosenVideoObj != null && adaptiveAudios.isNotEmpty()) {
                val vMime = chosenVideoObj.str("mimeType").orEmpty().lowercase()
                val matchedAudioOrder = if (vMime.startsWith("video/webm")) {
                    adaptiveAudios.sortedByDescending { if (it.str("mimeType").orEmpty().contains("audio/webm", true)) 1 else 0 }
                } else {
                    adaptiveAudios.sortedByDescending { if (it.str("mimeType").orEmpty().contains("audio/mp4", true)) 1 else 0 }
                }
                for (aObj in matchedAudioOrder.take(4)) {
                    val aUrl = resolveCandidateUrl(aObj)
                    if (aUrl.startsWith("http://") || aUrl.startsWith("https://")) {
                        return AppResult.Success(
                            YouTubeMusicCatalogProvider.ResolvedAudioStream(
                                url = chosenVideoUrl,
                                userAgent = activeUserAgent,
                                mimeType = vMime,
                                itag = chosenVideoObj["itag"]?.jsonPrimitive?.intOrNull ?: 0,
                                contentLength = chosenVideoObj.contentLenOrMinusOne(),
                                extraHeaders = extraHeaders,
                                clientLabel = "$clientLabelPrefix+adaptive-merged",
                                videoId = videoId,
                                companionAudioUrl = aUrl,
                                companionAudioMimeType = aObj.str("mimeType").orEmpty().lowercase(),
                                companionAudioUserAgent = activeUserAgent,
                                companionAudioHeaders = extraHeaders
                            )
                        )
                    }
                }
            }

            if (requireVideoOnly && onAudioFallback == null) {
                return AppResult.Success(null)
            }
        }

        val isLossless = com.echo.musicplayer.settings.EchoPreferencesManager.instance.losslessAudioEnabled.value
        val itagPriority = if (isLossless) {
            mapOf(774 to 120, 251 to 110, 141 to 105, 140 to 90, 250 to 50, 139 to 30)
        } else {
            mapOf(140 to 100, 251 to 85, 141 to 70, 139 to 45, 250 to 30)
        }

        val audioCandidates = streamingData.arr("adaptiveFormats")?.mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            if (obj.arr("drmFamilies")?.isNotEmpty() == true) return@mapNotNull null
            val itag = obj["itag"]?.jsonPrimitive?.intOrNull ?: 0
            if (isFormatExcluded(itag)) return@mapNotNull null
            val mime = obj.str("mimeType")?.lowercase().orEmpty()
            if (!mime.startsWith("audio/")) return@mapNotNull null
            obj
        }?.sortedWith(
            compareByDescending<JsonObject> {
                val mime = it.str("mimeType").orEmpty().lowercase()
                if (mime.contains("audio/flac") || mime.contains("audio/wav")) 140
                else if (mime.contains("audio/mpeg")) 100
                else (itagPriority[it["itag"]?.jsonPrimitive?.intOrNull ?: 0] ?: 0)
            }
                .thenByDescending { it.str("mimeType").orEmpty().contains("audio/mpeg", ignoreCase = true) }
                .thenByDescending { it.str("mimeType").orEmpty().contains("audio/mp4", ignoreCase = true) }
                .thenByDescending { it.contentLenOrMinusOne() }
        ).orEmpty()

        var selectedAudio: YouTubeMusicCatalogProvider.ResolvedAudioStream? = null
        for (obj in audioCandidates.take(4)) {
            val u = resolveCandidateUrl(obj)
            if (u.startsWith("http://") || u.startsWith("https://")) {
                selectedAudio = YouTubeMusicCatalogProvider.ResolvedAudioStream(
                    url = u,
                    userAgent = activeUserAgent,
                    mimeType = obj.str("mimeType").orEmpty().lowercase(),
                    itag = obj["itag"]?.jsonPrimitive?.intOrNull ?: 0,
                    contentLength = obj.contentLenOrMinusOne(),
                    extraHeaders = extraHeaders,
                    clientLabel = clientLabelPrefix,
                    videoId = videoId
                )
                break
            }
        }

        if (selectedAudio == null) {
            val muxedAudioCandidates = streamingData.arr("formats")?.mapNotNull { el ->
                val obj = el as? JsonObject ?: return@mapNotNull null
                if (obj.arr("drmFamilies")?.isNotEmpty() == true) return@mapNotNull null
                val mime = obj.str("mimeType").orEmpty().lowercase()
                val itag = obj["itag"]?.jsonPrimitive?.intOrNull ?: 0
                if (isFormatExcluded(itag) || !mime.startsWith("video/mp4")) return@mapNotNull null
                if (itag != 18 && itag != 22 && obj.str("audioQuality").isNullOrBlank()) return@mapNotNull null
                obj
            }?.sortedByDescending { if ((it["itag"]?.jsonPrimitive?.intOrNull ?: 0) == 18) 100 else 50 }.orEmpty()

            for (obj in muxedAudioCandidates.take(3)) {
                val u = resolveCandidateUrl(obj)
                if (u.startsWith("http://") || u.startsWith("https://")) {
                    selectedAudio = YouTubeMusicCatalogProvider.ResolvedAudioStream(
                        url = u,
                        userAgent = activeUserAgent,
                        mimeType = obj.str("mimeType").orEmpty().lowercase(),
                        itag = obj["itag"]?.jsonPrimitive?.intOrNull ?: 0,
                        contentLength = obj.contentLenOrMinusOne(),
                        extraHeaders = extraHeaders,
                        clientLabel = "$clientLabelPrefix+muxed18-audio",
                        videoId = videoId,
                        forceAudioOnly = true
                    )
                    break
                }
            }
        }

        if (preferVideo && requireVideoOnly) {
            if (selectedAudio != null) {
                onAudioFallback?.invoke(selectedAudio)
            }
            return AppResult.Success(null)
        }

        if (selectedAudio == null) {
            clientManager.reportClientFailure(
                spec = spec,
                operation = "player_resolve",
                error = null,
                explicitCategory = ProviderErrorCategory.StreamResolutionFailure,
                explicitMessage = "No decipherable non-DRM stream URL found (formats=$progCount, adaptive=$adaptCount)"
            )
        }
        return AppResult.Success(selectedAudio)
    }

    private suspend fun tryResolveFromRemoteBackend(
        videoId: String,
        preferVideo: Boolean
    ): YouTubeMusicCatalogProvider.ResolvedAudioStream? = withTimeoutOrNull(2_500L) {
        val configuredBase = com.echo.musicplayer.settings.EchoPreferencesManager.instance.streamResolverBaseUrl.value
            .trim()
            .ifBlank { com.echo.musicplayer.BuildConfig.STREAM_RESOLVER_BASE_URL.trim() }
            .ifBlank { com.echo.musicplayer.network.NetworkConfig.STREAM_RESOLVER_BASE_URL.trim() }
        if (configuredBase.isBlank() ||
            (!configuredBase.startsWith("https://") && !configuredBase.startsWith("http://"))
        ) {
            return@withTimeoutOrNull null
        }
        val resolveUrl = "${configuredBase.trimEnd('/')}/resolve?videoId=${URLEncoder.encode(videoId, "UTF-8")}&video=${if (preferVideo) 1 else 0}"
        runCatching {
            val req = Request.Builder()
                .url(resolveUrl)
                .header("User-Agent", com.echo.musicplayer.network.NetworkConfig.USER_AGENT)
                .header("Accept", "application/json")
                .build()
            remoteResolverClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val body = resp.body?.string().orEmpty()
                if (body.isBlank()) return@use null
                val root = (clientManager.json.parseToJsonElement(body) as? JsonObject) ?: return@use null
                val expiresAtMs = root["expiresAtMs"]?.jsonPrimitive?.longOrNull ?: 0L
                if (expiresAtMs > 0L && expiresAtMs <= System.currentTimeMillis() + 5_000L) {
                    return@use null
                }
                val audioUrl = root.str("audioUrl")?.trim().orEmpty()
                val videoUrl = root.str("videoUrl")?.trim().orEmpty()
                val isMuxed = root["isMuxed"]?.jsonPrimitive?.contentOrNull?.toBooleanStrictOrNull() ?: true
                val useVideo = preferVideo && videoUrl.startsWith("http")
                val chosenUrl = if (useVideo) videoUrl else audioUrl.ifBlank { videoUrl }
                if (!chosenUrl.startsWith("http")) return@use null
                val extraHeaders = buildMap<String, String> {
                    root.obj("headers")?.forEach { (k, v) ->
                        val strVal = (v as? JsonPrimitive)?.contentOrNull?.trim()
                        if (!strVal.isNullOrBlank() &&
                            !k.equals("Cookie", ignoreCase = true) &&
                            !k.equals("Set-Cookie", ignoreCase = true) &&
                            !k.equals("Authorization", ignoreCase = true)
                        ) {
                            put(k, strVal)
                        }
                    }
                }
                val ua = extraHeaders.entries.firstOrNull { it.key.equals("User-Agent", ignoreCase = true) }?.value
                    ?: com.echo.musicplayer.network.NetworkConfig.USER_AGENT
                val needCompanionAudio = useVideo &&
                    !isMuxed &&
                    audioUrl.startsWith("http") &&
                    audioUrl != videoUrl
                YouTubeMusicCatalogProvider.ResolvedAudioStream(
                    url = chosenUrl,
                    userAgent = ua,
                    mimeType = if (useVideo) "video/mp4" else "audio/mp4",
                    itag = 0,
                    extraHeaders = extraHeaders,
                    clientLabel = "remote-resolver",
                    videoId = videoId,
                    companionAudioUrl = if (needCompanionAudio) audioUrl else null,
                    companionAudioMimeType = if (needCompanionAudio) "audio/mp4" else null,
                    companionAudioUserAgent = if (needCompanionAudio) ua else null,
                    companionAudioHeaders = if (needCompanionAudio) extraHeaders else emptyMap(),
                    forceAudioOnly = !useVideo
                )
            }
        }.getOrNull()
    }

    private suspend fun resolveViaPipedAndInvidious(
        videoId: String,
        preferVideo: Boolean
    ): YouTubeMusicCatalogProvider.ResolvedAudioStream? = withTimeoutOrNull(3_000L) {
        val tasks = PIPED_INSTANCES.map { true to it } + INVIDIOUS_INSTANCES.map { false to it }
        val channel = Channel<YouTubeMusicCatalogProvider.ResolvedAudioStream>(Channel.CONFLATED)
        val remaining = java.util.concurrent.atomic.AtomicInteger(tasks.size)
        coroutineScope {
            val jobs = tasks.map { (isPiped, instanceBase) ->
                launch(dispatchers.io) {
                    try {
                        val stream = withTimeoutOrNull(3_000L) {
                            if (isPiped) fetchPipedStream(instanceBase, videoId, preferVideo)
                            else fetchInvidiousStream(instanceBase, videoId, preferVideo)
                        }
                        if (stream != null) channel.trySend(stream)
                    } finally {
                        if (remaining.decrementAndGet() == 0) channel.close()
                    }
                }
            }
            val winner = runCatching { channel.receiveCatching().getOrNull() }.getOrNull()
            jobs.forEach { it.cancel() }
            winner
        }
    }

    private fun fetchPipedStream(
        instanceBase: String,
        videoId: String,
        preferVideo: Boolean
    ): YouTubeMusicCatalogProvider.ResolvedAudioStream? = runCatching {
        val req = Request.Builder()
            .url("${instanceBase.trimEnd('/')}/streams/$videoId")
            .header("User-Agent", InnerTubeClientManager.WEB_USER_AGENT)
            .header("Accept", "application/json")
            .build()
        val root = fastPreflightClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@use null
            val body = resp.body?.string().orEmpty()
            if (body.isBlank()) return@use null
            clientManager.json.parseToJsonElement(body) as? JsonObject
        } ?: return@runCatching null

        val audioStreams = root.arr("audioStreams")
            ?.mapNotNull { it as? JsonObject }
            ?.filter { !it.str("url").isNullOrBlank() }
            ?.sortedByDescending { it["bitrate"]?.jsonPrimitive?.intOrNull ?: 0 }
            .orEmpty()

        if (preferVideo) {
            val muxedVideos = root.arr("videoStreams")
                ?.mapNotNull { it as? JsonObject }
                ?.filter { obj ->
                    val isVideoOnly = obj["videoOnly"]?.jsonPrimitive?.contentOrNull == "true"
                    val mime = obj.str("mimeType").orEmpty().lowercase()
                    !isVideoOnly && mime.contains("mp4") && !obj.str("url").isNullOrBlank()
                }
                ?.sortedWith(
                    compareByDescending<JsonObject> { it["height"]?.jsonPrimitive?.intOrNull ?: 0 }
                        .thenByDescending { it["bitrate"]?.jsonPrimitive?.intOrNull ?: 0 }
                ).orEmpty()
            for (cand in muxedVideos.take(2)) {
                val u = cand.str("url")?.trim().orEmpty()
                if (u.startsWith("http")) {
                    return@runCatching YouTubeMusicCatalogProvider.ResolvedAudioStream(
                        url = u,
                        userAgent = InnerTubeClientManager.WEB_USER_AGENT,
                        mimeType = cand.str("mimeType").orEmpty().lowercase().ifBlank { "video/mp4" },
                        itag = cand["itag"]?.jsonPrimitive?.intOrNull ?: 18,
                        contentLength = cand["contentLength"]?.jsonPrimitive?.longOrNull ?: -1L,
                        clientLabel = "Piped+video",
                        videoId = videoId
                    )
                }
            }
            val adaptiveV = root.arr("videoStreams")
                ?.mapNotNull { it as? JsonObject }
                ?.filter { !it.str("url").isNullOrBlank() && it.str("mimeType").orEmpty().contains("mp4", true) }
                ?.sortedByDescending { it["height"]?.jsonPrimitive?.intOrNull ?: 0 }
                ?.firstOrNull { it.str("url")?.trim().orEmpty().startsWith("http") }
            val bestA = audioStreams.firstOrNull { it.str("url")?.trim().orEmpty().startsWith("http") }
            if (adaptiveV != null && bestA != null) {
                return@runCatching YouTubeMusicCatalogProvider.ResolvedAudioStream(
                    url = adaptiveV.str("url")!!.trim(),
                    userAgent = InnerTubeClientManager.WEB_USER_AGENT,
                    mimeType = adaptiveV.str("mimeType").orEmpty().lowercase().ifBlank { "video/mp4" },
                    itag = adaptiveV["itag"]?.jsonPrimitive?.intOrNull ?: 136,
                    clientLabel = "Piped+adaptive-merged",
                    videoId = videoId,
                    companionAudioUrl = bestA.str("url")!!.trim(),
                    companionAudioMimeType = bestA.str("mimeType").orEmpty().lowercase().ifBlank { "audio/mp4" },
                    companionAudioUserAgent = InnerTubeClientManager.WEB_USER_AGENT
                )
            }
        } else {
            for (cand in audioStreams.take(2)) {
                val u = cand.str("url")?.trim().orEmpty()
                if (u.startsWith("http")) {
                    return@runCatching YouTubeMusicCatalogProvider.ResolvedAudioStream(
                        url = u,
                        userAgent = InnerTubeClientManager.WEB_USER_AGENT,
                        mimeType = cand.str("mimeType").orEmpty().lowercase().ifBlank { "audio/mp4" },
                        itag = cand["itag"]?.jsonPrimitive?.intOrNull ?: 140,
                        contentLength = cand["contentLength"]?.jsonPrimitive?.longOrNull ?: -1L,
                        clientLabel = "Piped",
                        videoId = videoId
                    )
                }
            }
        }
        null
    }.getOrNull()

    private fun fetchInvidiousStream(
        instanceBase: String,
        videoId: String,
        preferVideo: Boolean
    ): YouTubeMusicCatalogProvider.ResolvedAudioStream? = runCatching {
        val req = Request.Builder()
            .url("${instanceBase.trimEnd('/')}/api/v1/videos/$videoId?local=true")
            .header("User-Agent", InnerTubeClientManager.WEB_USER_AGENT)
            .header("Accept", "application/json")
            .build()
        val root = fastPreflightClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@use null
            val body = resp.body?.string().orEmpty()
            if (body.isBlank()) return@use null
            clientManager.json.parseToJsonElement(body) as? JsonObject
        } ?: return@runCatching null

        if (preferVideo) {
            val formatStreams = root.arr("formatStreams")
                ?.mapNotNull { it as? JsonObject }
                ?.filter { !it.str("url").isNullOrBlank() }
                ?.sortedByDescending { it["itag"]?.jsonPrimitive?.intOrNull ?: 0 }
                .orEmpty()
            for (cand in formatStreams.take(2)) {
                val u = cand.str("url")?.trim().orEmpty()
                if (u.startsWith("http")) {
                    return@runCatching YouTubeMusicCatalogProvider.ResolvedAudioStream(
                        url = u,
                        userAgent = InnerTubeClientManager.WEB_USER_AGENT,
                        mimeType = cand.str("type").orEmpty().substringBefore(";").lowercase().ifBlank { "video/mp4" },
                        itag = cand["itag"]?.jsonPrimitive?.intOrNull ?: 18,
                        clientLabel = "Invidious+video",
                        videoId = videoId
                    )
                }
            }
        } else {
            val adaptive = root.arr("adaptiveFormats")
                ?.mapNotNull { it as? JsonObject }
                ?.filter { obj ->
                    val type = obj.str("type").orEmpty().lowercase()
                    type.startsWith("audio/") && !obj.str("url").isNullOrBlank()
                }
                ?.sortedByDescending { it.str("bitrate")?.toIntOrNull() ?: 0 }
                .orEmpty()
            for (cand in adaptive.take(2)) {
                val u = cand.str("url")?.trim().orEmpty()
                if (u.startsWith("http")) {
                    return@runCatching YouTubeMusicCatalogProvider.ResolvedAudioStream(
                        url = u,
                        userAgent = InnerTubeClientManager.WEB_USER_AGENT,
                        mimeType = cand.str("type").orEmpty().lowercase().ifBlank { "audio/mp4" },
                        itag = cand.str("itag")?.toIntOrNull() ?: 140,
                        contentLength = cand.str("clen")?.toLongOrNull() ?: -1L,
                        clientLabel = "Invidious",
                        videoId = videoId
                    )
                }
            }
        }
        null
    }.getOrNull()

    private fun parseStreamExpiryMs(stream: YouTubeMusicCatalogProvider.ResolvedAudioStream, nowMs: Long): Long {
        fun extractExpireSec(url: String): Long? {
            val match = STREAM_EXPIRE_PARAM_REGEX.find(url) ?: return null
            return match.groupValues.getOrNull(1)?.toLongOrNull()
        }
        val primaryExpireMs = extractExpireSec(stream.url)?.let { it * 1000L }
        val companionExpireMs = stream.companionAudioUrl
            ?.takeIf { it.isNotBlank() }
            ?.let(::extractExpireSec)
            ?.let { it * 1000L }
        val minExpireMs = listOfNotNull(primaryExpireMs, companionExpireMs).minOrNull()
        return minExpireMs ?: (nowMs + STREAM_CACHE_TTL_MS)
    }

    private fun cacheResolvedStream(
        key: StreamCacheKey,
        stream: YouTubeMusicCatalogProvider.ResolvedAudioStream
    ): YouTubeMusicCatalogProvider.ResolvedAudioStream {
        val now = System.currentTimeMillis()
        val tagged = stream.copy(videoId = key.videoId)
        val expiresAtMs = parseStreamExpiryMs(tagged, now)
        resolvedStreamCache[key] = CachedStreamEntry(
            key = key,
            stream = tagged,
            cachedAtMs = now,
            expiresAtMs = expiresAtMs
        )
        return tagged
    }

    private fun logVideoDebug(msg: String) {
        runCatching { android.util.Log.d(VIDEO_LOG_TAG, msg) }
    }

    private fun logVideoWarn(msg: String) {
        runCatching { android.util.Log.w(VIDEO_LOG_TAG, msg) }
    }

    private fun JsonObject.obj(key: String): JsonObject? = this[key] as? JsonObject
    private fun JsonObject.arr(key: String): JsonArray? = this[key] as? JsonArray
    private fun JsonObject.str(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull
    private fun JsonObject.contentLenOrMinusOne(): Long =
        str("contentLength")?.toLongOrNull() ?: this["contentLength"]?.jsonPrimitive?.longOrNull ?: -1L
}
