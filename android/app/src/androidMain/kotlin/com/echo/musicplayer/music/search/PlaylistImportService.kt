package com.echo.musicplayer.music.search

import com.echo.musicplayer.core.AppResult
import com.echo.musicplayer.core.DispatcherProvider
import com.echo.musicplayer.data.MusicRepository
import com.echo.musicplayer.model.Track
import com.echo.musicplayer.music.domain.OnlineTrack
import com.echo.musicplayer.music.domain.PlaylistImportProgress
import com.echo.musicplayer.music.domain.PlaylistImportResult
import com.echo.musicplayer.music.domain.PlaylistImportSource
import com.echo.musicplayer.music.domain.PlaylistImporter
import com.echo.musicplayer.music.playback.toPlayableTrack
import com.echo.musicplayer.music.providers.ytm.YouTubeMusicCatalogProvider
import com.echo.musicplayer.platform.PlatformStorage
import com.echo.musicplayer.ui.image.ArtworkCache
import com.echo.musicplayer.ui.image.ArtworkImageDecoder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.URLEncoder
import java.util.concurrent.atomic.AtomicInteger

class PlaylistImportService(
    private val httpClient: OkHttpClient,
    private val ytmProvider: YouTubeMusicCatalogProvider,
    private val dispatchers: DispatcherProvider,
    private val repository: MusicRepository = MusicRepository.instance
) : PlaylistImporter {

    companion object {
        private const val MAX_IMPORTED_TRACKS = 150
        private const val WEB_REMIX_CLIENT_NAME = "WEB_REMIX"
        private const val WEB_REMIX_CLIENT_VERSION = "1.20260201.01.00"
        private const val WEB_USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

        private val YTM_LIST_REGEX = Regex("""[?&]list=([A-Za-z0-9_-]+)""")
        private val SPOTIFY_URL_REGEX = Regex("""open\.spotify\.com/(?:intl-[a-z-]+/)?playlist/([A-Za-z0-9]+)""", RegexOption.IGNORE_CASE)
        private val SPOTIFY_URI_REGEX = Regex("""spotify:playlist:([A-Za-z0-9]+)""", RegexOption.IGNORE_CASE)
        private val SPOTIFY_RAW_ID_REGEX = Regex("""^[A-Za-z0-9]{20,26}$""")
        private val NEXT_DATA_REGEX = Regex("""<script[^>]*id="__NEXT_DATA__"[^>]*>(.*?)</script>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
        private val DURATION_REGEX = Regex("""^(?:\d+:)?\d{1,2}:\d{2}$""")
        private val VISITOR_REGEX = Regex("""\"(Cg[A-Za-z0-9%_-]{12,})\"|'(Cg[A-Za-z0-9%_-]{12,})'""")
    }

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private data class SpotifyTrackSeed(
        val title: String,
        val artist: String,
        val durationMs: Long = 0L
    )

    private data class ParsedPlaylistPayload(
        val title: String,
        val coverUrl: String?,
        val source: PlaylistImportSource,
        val tracks: List<Track>,
        val skippedCount: Int = 0
    )

    override suspend fun importFromUrl(
        urlOrId: String,
        sourceHint: PlaylistImportSource,
        onProgress: (PlaylistImportProgress) -> Unit
    ): PlaylistImportResult = withContext(dispatchers.io) {
        val raw = urlOrId.trim()
        if (raw.isEmpty()) {
            return@withContext PlaylistImportResult.Failure("Paste a YouTube Music or Spotify playlist link first.")
        }

        val resolvedSource = detectSource(raw, sourceHint)
            ?: return@withContext PlaylistImportResult.Failure(
                "Could not recognize a valid YouTube Music or Spotify playlist link."
            )

        try {
            val payload = when (resolvedSource) {
                PlaylistImportSource.YOUTUBE_MUSIC -> importYouTubeMusicPlaylist(raw, onProgress)
                PlaylistImportSource.SPOTIFY -> importSpotifyPlaylist(raw, onProgress)
                PlaylistImportSource.AUTO -> null
            } ?: return@withContext PlaylistImportResult.Failure(
                "No public playable tracks were found. Make sure the playlist is public and try again."
            )

            if (payload.tracks.isEmpty()) {
                return@withContext PlaylistImportResult.Failure(
                    "Playlist \"${payload.title}\" contains no importable playable tracks or may be private."
                )
            }

            reportProgress(onProgress, "Saving playlist...", payload.tracks.size, payload.tracks.size)
            val savedCoverPath = downloadCoverIfAvailable(payload.coverUrl, "pl_import_${System.currentTimeMillis()}")
            val created = withContext(dispatchers.main) {
                repository.importPlaylistWithTracks(
                    title = payload.title,
                    tracks = payload.tracks,
                    coverPath = savedCoverPath ?: "user"
                )
            }
            PlaylistImportResult.Success(
                playlistTitle = created.title,
                source = payload.source,
                importedCount = payload.tracks.size,
                skippedCount = payload.skippedCount,
                playlistId = created.id
            )
        } catch (c: CancellationException) {
            throw c
        } catch (t: Throwable) {
            PlaylistImportResult.Failure(
                t.message?.takeIf { it.isNotBlank() }
                    ?: "Unable to import playlist. Check your internet connection and verify the link is public."
            )
        }
    }

    private suspend fun reportProgress(
        onProgress: (PlaylistImportProgress) -> Unit,
        message: String,
        completed: Int = 0,
        total: Int = 0
    ) {
        withContext(dispatchers.main) {
            onProgress(PlaylistImportProgress(message, completed, total))
        }
    }

    private fun detectSource(raw: String, hint: PlaylistImportSource): PlaylistImportSource? {
        if (SPOTIFY_URL_REGEX.containsMatchIn(raw) || SPOTIFY_URI_REGEX.containsMatchIn(raw)) {
            return PlaylistImportSource.SPOTIFY
        }
        if (YTM_LIST_REGEX.containsMatchIn(raw) || raw.contains("youtube.com", ignoreCase = true) || raw.contains("youtu.be", ignoreCase = true)) {
            return PlaylistImportSource.YOUTUBE_MUSIC
        }
        return when (hint) {
            PlaylistImportSource.SPOTIFY -> PlaylistImportSource.SPOTIFY
            PlaylistImportSource.YOUTUBE_MUSIC -> PlaylistImportSource.YOUTUBE_MUSIC
            PlaylistImportSource.AUTO -> {
                if (raw.startsWith("PL") || raw.startsWith("VL") || raw.startsWith("RDCLAK") || raw.startsWith("OLAK")) {
                    PlaylistImportSource.YOUTUBE_MUSIC
                } else if (SPOTIFY_RAW_ID_REGEX.matches(raw)) {
                    PlaylistImportSource.SPOTIFY
                } else {
                    null
                }
            }
        }
    }

    private fun extractYtmPlaylistId(raw: String): String? {
        val fromQuery = YTM_LIST_REGEX.find(raw)?.groupValues?.getOrNull(1)?.trim()
        if (!fromQuery.isNullOrBlank()) return fromQuery
        val token = raw.substringAfterLast('/').substringBefore('?').trim()
        return token.takeIf { it.isNotBlank() && !it.contains("youtube.com", ignoreCase = true) }
    }

    private fun extractSpotifyPlaylistId(raw: String): String? {
        SPOTIFY_URL_REGEX.find(raw)?.groupValues?.getOrNull(1)?.takeIf { it.isNotBlank() }?.let { return it }
        SPOTIFY_URI_REGEX.find(raw)?.groupValues?.getOrNull(1)?.takeIf { it.isNotBlank() }?.let { return it }
        val clean = raw.substringBefore('?').substringAfterLast('/').trim()
        return clean.takeIf { SPOTIFY_RAW_ID_REGEX.matches(it) }
    }

    private suspend fun importYouTubeMusicPlaylist(
        raw: String,
        onProgress: (PlaylistImportProgress) -> Unit
    ): ParsedPlaylistPayload? {
        val listId = extractYtmPlaylistId(raw) ?: return null
        val browseId = if (listId.startsWith("VL") || listId.startsWith("MPRE") || listId.startsWith("OLAK")) {
            listId
        } else {
            "VL$listId"
        }

        reportProgress(onProgress, "Fetching YouTube Music playlist...")
        val visitorData = fetchVisitorDataQuick()

        var playlistTitle = "YouTube Music Playlist"
        var coverUrl: String? = null
        val collectedOnline = mutableListOf<OnlineTrack>()
        var continuation: String? = null
        var page = 0

        do {
            val url = if (continuation.isNullOrBlank()) {
                "https://music.youtube.com/youtubei/v1/browse?prettyPrint=false"
            } else {
                val enc = URLEncoder.encode(continuation, "UTF-8")
                "https://music.youtube.com/youtubei/v1/browse?continuation=$enc&type=next&prettyPrint=false"
            }
            val payload = buildJsonObject {
                put("context", buildJsonObject {
                    put("client", buildJsonObject {
                        put("clientName", WEB_REMIX_CLIENT_NAME)
                        put("clientVersion", WEB_REMIX_CLIENT_VERSION)
                        put("hl", "en")
                        put("gl", "US")
                        if (!visitorData.isNullOrBlank()) put("visitorData", visitorData)
                    })
                })
                if (continuation.isNullOrBlank()) {
                    put("browseId", browseId)
                }
            }.toString()

            val root = postJson(url, payload, visitorData) ?: break
            if (page == 0) {
                extractBrowsePlaylistMeta(root)?.let { (title, thumb) ->
                    if (title.isNotBlank()) playlistTitle = title
                    if (!thumb.isNullOrBlank()) coverUrl = thumb
                }
            }

            val renderers = collectNodesByKey(root, "musicResponsiveListItemRenderer")
            for (renderer in renderers) {
                val parsed = parseBrowseTrackRenderer(renderer) ?: continue
                collectedOnline.add(parsed)
            }
            continuation = extractContinuationTokenFromBrowse(root)
            page++
            onProgress(PlaylistImportProgress("Loaded ${collectedOnline.size} tracks...", collectedOnline.size, 0))
        } while (!continuation.isNullOrBlank() && page < 3 && collectedOnline.size < MAX_IMPORTED_TRACKS)

        if (collectedOnline.isEmpty()) {
            val fallback = (ytmProvider.fetchPlaylistTracks(listId, MAX_IMPORTED_TRACKS) as? AppResult.Success)?.data.orEmpty()
            collectedOnline.addAll(fallback)
        }

        val domainTracks = collectedOnline
            .distinctBy { it.id }
            .take(MAX_IMPORTED_TRACKS)
            .map { it.toPlayableTrack().toLegacyTrack() }

        if (coverUrl.isNullOrBlank()) {
            coverUrl = domainTracks.firstOrNull { it.artworkUri.isNotBlank() }?.artworkUri
        }

        return ParsedPlaylistPayload(
            title = playlistTitle,
            coverUrl = coverUrl,
            source = PlaylistImportSource.YOUTUBE_MUSIC,
            tracks = domainTracks
        )
    }

    private suspend fun importSpotifyPlaylist(
        raw: String,
        onProgress: (PlaylistImportProgress) -> Unit
    ): ParsedPlaylistPayload? {
        val spotifyId = extractSpotifyPlaylistId(raw) ?: return null
        reportProgress(onProgress, "Reading public Spotify playlist...")

        var playlistTitle = "Spotify Playlist"
        var coverUrl: String? = null
        val seeds = mutableListOf<SpotifyTrackSeed>()

        // 1. Primary public metadata source: Spotify's embed endpoint (__NEXT_DATA__)
        val embedHtml = getText("https://open.spotify.com/embed/playlist/$spotifyId")
        if (!embedHtml.isNullOrBlank()) {
            val nextJsonRaw = NEXT_DATA_REGEX.find(embedHtml)?.groupValues?.getOrNull(1)?.trim()
            if (!nextJsonRaw.isNullOrBlank()) {
                val root = runCatching { json.parseToJsonElement(nextJsonRaw).jsonObject }.getOrNull()
                val entity = root?.obj("props")?.obj("pageProps")?.obj("state")?.obj("data")?.obj("entity")
                val name = entity?.str("name")?.trim().orEmpty().ifEmpty { entity?.str("title")?.trim().orEmpty() }
                if (name.isNotBlank()) playlistTitle = name
                val sources = entity?.obj("coverArt")?.arr("sources")
                val bestCover = sources?.mapNotNull { el ->
                    val o = el as? JsonObject ?: return@mapNotNull null
                    val url = o.str("url")?.takeIf { it.startsWith("http") } ?: return@mapNotNull null
                    val w = o["width"]?.let { (it as? JsonPrimitive)?.intOrNull } ?: 0
                    url to w
                }?.maxByOrNull { it.second }?.first
                if (!bestCover.isNullOrBlank()) coverUrl = bestCover

                val trackList = entity?.arr("trackList")
                trackList?.forEach { el ->
                    val o = el as? JsonObject ?: return@forEach
                    val title = o.str("title")?.trim().orEmpty().ifEmpty { o.str("name")?.trim().orEmpty() }
                    val subtitle = o.str("subtitle")?.trim().orEmpty()
                    val durationMs = o["duration"]?.let { (it as? JsonPrimitive)?.longOrNull } ?: 0L
                    if (title.isNotEmpty()) {
                        seeds.add(SpotifyTrackSeed(title = title, artist = subtitle, durationMs = durationMs))
                    }
                }
            }
        }

        // 2. Fallback oEmbed metadata if title or cover is still missing
        if (playlistTitle == "Spotify Playlist" || coverUrl.isNullOrBlank()) {
            val oembedRaw = getText("https://open.spotify.com/oembed?url=${URLEncoder.encode("https://open.spotify.com/playlist/$spotifyId", "UTF-8")}")
            if (!oembedRaw.isNullOrBlank()) {
                val obj = runCatching { json.parseToJsonElement(oembedRaw).jsonObject }.getOrNull()
                val title = obj?.str("title")?.trim()
                if (!title.isNullOrBlank()) playlistTitle = title
                if (coverUrl.isNullOrBlank()) {
                    coverUrl = obj?.str("thumbnail_url")?.trim()?.takeIf { it.startsWith("http") }
                }
            }
        }

        if (seeds.isEmpty()) {
            return ParsedPlaylistPayload(
                title = playlistTitle,
                coverUrl = coverUrl,
                source = PlaylistImportSource.SPOTIFY,
                tracks = emptyList()
            )
        }

        val cappedSeeds = seeds.take(MAX_IMPORTED_TRACKS)
        val total = cappedSeeds.size
        val semaphore = Semaphore(4)
        val doneCounter = AtomicInteger(0)

        val resolvedTracks = withTimeoutOrNull(50_000L) {
            coroutineScope {
                cappedSeeds.map { seed ->
                    async {
                        semaphore.withPermit {
                            val query = if (seed.artist.isNotBlank()) "${seed.title} ${seed.artist}" else seed.title
                            val match = when (val res = ytmProvider.searchTracks(query, limit = 3, offset = 0)) {
                                is AppResult.Success -> pickBestTrackMatch(res.data.items, seed)
                                else -> null
                            }
                            val finished = doneCounter.incrementAndGet()
                            withContext(dispatchers.main) {
                                onProgress(
                                    PlaylistImportProgress(
                                        message = "Matching $finished/$total: ${seed.title}",
                                        completed = finished,
                                        total = total
                                    )
                                )
                            }
                            match
                        }
                    }
                }.awaitAll()
            }
        } ?: emptyList()

        val matchedTracks = resolvedTracks.filterNotNull()
            .distinctBy { it.id }
            .map { it.toPlayableTrack().toLegacyTrack() }
        val skipped = (total - matchedTracks.size).coerceAtLeast(0)

        return ParsedPlaylistPayload(
            title = playlistTitle,
            coverUrl = coverUrl ?: matchedTracks.firstOrNull { it.artworkUri.isNotBlank() }?.artworkUri,
            source = PlaylistImportSource.SPOTIFY,
            tracks = matchedTracks,
            skippedCount = skipped
        )
    }

    private fun pickBestTrackMatch(candidates: List<OnlineTrack>, seed: SpotifyTrackSeed): OnlineTrack? {
        if (candidates.isEmpty()) return null
        val normTitle = seed.title.lowercase().replace(Regex("[^a-z0-9\\s]"), "").trim()
        return candidates.maxByOrNull { cand ->
            val candTitle = cand.title.lowercase().replace(Regex("[^a-z0-9\\s]"), "").trim()
            var score = 0
            if (candTitle == normTitle) score += 100
            else if (candTitle.contains(normTitle) || normTitle.contains(candTitle)) score += 50
            if (seed.artist.isNotBlank() && cand.artistName.contains(seed.artist.substringBefore(',').trim(), ignoreCase = true)) {
                score += 40
            }
            if (seed.durationMs > 0L && cand.durationMs > 0L) {
                val diffSec = kotlin.math.abs(seed.durationMs - cand.durationMs) / 1000L
                if (diffSec <= 5L) score += 20
            }
            score
        }
    }

    private fun extractBrowsePlaylistMeta(root: JsonObject): Pair<String, String?>? {
        val header = root.obj("header") ?: return null
        val detail = header.obj("musicDetailHeaderRenderer")
            ?: header.obj("musicResponsiveHeaderRenderer")
            ?: return null
        val title = detail.obj("title")?.runsText()?.trim().orEmpty()
        val thumb = detail.obj("thumbnail")
            ?.let { it.obj("croppedSquareThumbnailRenderer") ?: it.obj("musicThumbnailRenderer") }
            ?.obj("thumbnail")
            ?.arr("thumbnails")
            ?.lastOrNull()
            ?.let { (it as? JsonObject)?.str("url") }
            ?.replace(Regex("""=w\d+-h\d+[^/\s]*$"""), "=w544-h544-l90-rj")
        return title to thumb
    }

    private fun parseBrowseTrackRenderer(renderer: JsonObject): OnlineTrack? {
        val watch = renderer.obj("overlay")
            ?.obj("musicItemThumbnailOverlayRenderer")
            ?.obj("content")
            ?.obj("musicPlayButtonRenderer")
            ?.obj("playNavigationEndpoint")
            ?.obj("watchEndpoint")
            ?: (renderer.arr("flexColumns")?.getOrNull(0) as? JsonObject)
                ?.obj("musicResponsiveListItemFlexColumnRenderer")
                ?.obj("text")
                ?.arr("runs")
                ?.firstNotNullOfOrNull { (it as? JsonObject)?.obj("navigationEndpoint")?.obj("watchEndpoint") }
        val videoId = watch?.str("videoId")?.trim()
            ?: renderer.obj("playlistItemData")?.str("videoId")?.trim()
            ?: return null
        if (videoId.isEmpty()) return null

        val flexColumns = renderer.arr("flexColumns") ?: return null
        val title = flexColumnText(flexColumns.getOrNull(0)).trim()
        if (title.isEmpty()) return null

        val col1Runs = flexColumnRuns(flexColumns.getOrNull(1))
        val col2Runs = flexColumnRuns(flexColumns.getOrNull(2))
        var artistName: String? = null
        var artistId: String? = null
        var albumName: String? = null
        var durationMs = 0L

        for (run in col1Runs + col2Runs) {
            val t = run.first.trim()
            if (t.isEmpty() || t == "•" || t == "·") continue
            if (DURATION_REGEX.matches(t)) {
                if (durationMs == 0L) durationMs = parseDurationMs(t)
                continue
            }
            val pageType = run.second
            val browseId = run.third
            when {
                pageType == "MUSIC_PAGE_TYPE_ARTIST" || browseId?.startsWith("UC") == true -> {
                    artistName = if (artistName == null) t else "$artistName, $t"
                    if (artistId == null) artistId = browseId
                }
                pageType == "MUSIC_PAGE_TYPE_ALBUM" || browseId?.startsWith("MPRE") == true -> {
                    if (albumName == null) albumName = t
                }
                else -> {
                    if (artistName == null) artistName = t
                }
            }
        }

        val thumb = renderer.obj("thumbnail")
            ?.obj("musicThumbnailRenderer")
            ?.obj("thumbnail")
            ?.arr("thumbnails")
            ?.lastOrNull()
            ?.let { (it as? JsonObject)?.str("url") }
            ?.replace(Regex("""=w\d+-h\d+[^/\s]*$"""), "=w544-h544-l90-rj")
            ?: "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"

        return OnlineTrack(
            id = videoId,
            provider = com.echo.musicplayer.music.domain.ProviderSource.YOUTUBE_MUSIC,
            title = title,
            artistName = artistName?.ifBlank { "YouTube Music" } ?: "YouTube Music",
            artistId = artistId,
            albumName = albumName,
            artworkUrl = thumb,
            durationMs = durationMs,
            isFullTrackStreamAllowed = true,
            streamUrl = "",
            isDownloadAuthorized = true,
            licenseLabel = "Full Track"
        )
    }

    private fun extractContinuationTokenFromBrowse(root: JsonObject): String? {
        val contNodes = collectNodesByKey(root, "nextContinuationData")
        return contNodes.firstOrNull()?.str("continuation")?.takeIf { it.isNotBlank() }
    }

    private fun collectNodesByKey(node: JsonElement?, targetKey: String, depth: Int = 0): List<JsonObject> {
        if (node == null || depth > 20) return emptyList()
        val out = mutableListOf<JsonObject>()
        when (node) {
            is JsonObject -> {
                (node[targetKey] as? JsonObject)?.let { out.add(it) }
                node.values.forEach { child -> out.addAll(collectNodesByKey(child, targetKey, depth + 1)) }
            }
            is JsonArray -> {
                node.forEach { child -> out.addAll(collectNodesByKey(child, targetKey, depth + 1)) }
            }
            else -> Unit
        }
        return out
    }

    private fun downloadCoverIfAvailable(coverUrl: String?, tempEntityId: String): String? {
        val url = coverUrl?.trim()?.takeIf { it.startsWith("http://") || it.startsWith("https://") } ?: return null
        return runCatching {
            val req = Request.Builder().url(url).header("User-Agent", WEB_USER_AGENT).build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val bytes = resp.body?.bytes()?.takeIf { it.size in 64..(6 * 1024 * 1024) } ?: return@use null
                val saved = PlatformStorage.savePlaylistCoverFile(tempEntityId, bytes) ?: return@use null
                ArtworkImageDecoder.decode(bytes)?.let { ArtworkCache.putBitmap(saved, it) }
                saved
            }
        }.getOrNull()
    }

    private fun fetchVisitorDataQuick(): String? = runCatching {
        val req = Request.Builder()
            .url("https://music.youtube.com/sw.js_data")
            .header("User-Agent", WEB_USER_AGENT)
            .build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@use null
            val m = VISITOR_REGEX.find(resp.body?.string().orEmpty()) ?: return@use null
            m.groupValues.getOrNull(1)?.takeIf { it.isNotBlank() }
                ?: m.groupValues.getOrNull(2)?.takeIf { it.isNotBlank() }
        }
    }.getOrNull()

    private fun postJson(url: String, payload: String, visitorData: String?): JsonObject? = runCatching {
        val req = Request.Builder()
            .url(url)
            .post(payload.toRequestBody("application/json; charset=UTF-8".toMediaType()))
            .header("User-Agent", WEB_USER_AGENT)
            .header("Origin", "https://music.youtube.com")
            .header("Referer", "https://music.youtube.com/")
            .header("X-YouTube-Client-Name", "67")
            .header("X-YouTube-Client-Version", WEB_REMIX_CLIENT_VERSION)
            .apply { if (!visitorData.isNullOrBlank()) header("X-Goog-Visitor-Id", visitorData) }
            .build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@use null
            json.parseToJsonElement(resp.body?.string().orEmpty()).jsonObject
        }
    }.getOrNull()

    private fun getText(url: String): String? = runCatching {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", WEB_USER_AGENT)
            .header("Accept-Language", "en-US,en;q=0.9")
            .build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@use null
            resp.body?.string()
        }
    }.getOrNull()

    private fun parseDurationMs(raw: String): Long {
        val parts = raw.split(":").mapNotNull { it.toLongOrNull() }
        return when (parts.size) {
            2 -> (parts[0] * 60L + parts[1]) * 1000L
            3 -> (parts[0] * 3600L + parts[1] * 60L + parts[2]) * 1000L
            else -> 0L
        }
    }

    private fun flexColumnText(el: JsonElement?): String =
        (el as? JsonObject)?.obj("musicResponsiveListItemFlexColumnRenderer")?.obj("text")?.runsText().orEmpty()

    private fun flexColumnRuns(el: JsonElement?): List<Triple<String, String?, String?>> =
        (el as? JsonObject)
            ?.obj("musicResponsiveListItemFlexColumnRenderer")
            ?.obj("text")
            ?.arr("runs")
            ?.mapNotNull { r ->
                val obj = r as? JsonObject ?: return@mapNotNull null
                val text = obj.str("text") ?: return@mapNotNull null
                val browse = obj.obj("navigationEndpoint")?.obj("browseEndpoint")
                val browseId = browse?.str("browseId")
                val pageType = browse?.obj("browseEndpointContextSupportedConfigs")?.obj("browseEndpointContextMusicConfig")?.str("pageType")
                Triple(text, pageType, browseId)
            }
            .orEmpty()

    private fun JsonObject.obj(key: String): JsonObject? = this[key] as? JsonObject
    private fun JsonObject.arr(key: String): JsonArray? = this[key] as? JsonArray
    private fun JsonObject.str(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull
    private fun JsonObject.runsText(): String =
        arr("runs")?.mapNotNull { (it as? JsonObject)?.str("text") }?.joinToString("").orEmpty()
}
