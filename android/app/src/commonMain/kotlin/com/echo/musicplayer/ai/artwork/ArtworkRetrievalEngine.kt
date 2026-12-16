package com.echo.musicplayer.ai.artwork

import com.echo.musicplayer.ai.model.ProviderAttempt
import com.echo.musicplayer.ai.network.PlatformHttpClient
import com.echo.musicplayer.ai.provider.urlEncodeParam
import com.echo.musicplayer.ai.util.JsonElement
import com.echo.musicplayer.ai.util.MiniJson
import com.echo.musicplayer.model.Track

data class ArtworkCandidate(
    val artworkUrl: String,
    val provider: String,
    val albumTitle: String,
    val artistName: String,
    val confidence: Float,
    val isOriginalRelease: Boolean,
    val attemptedProviders: List<ProviderAttempt> = emptyList()
)

/**
 * Cover Art Search & Verification Engine (Stage B).
 *
 * Strictly downloads REAL, existing artwork & thumbnails from free public sources ONLY:
 * 1) Apple iTunes Search API (`https://itunes.apple.com/search?entity=song&media=music`,
 *    scaling `artworkUrl100` to `1000x1000bb.jpg` / `600x600bb.jpg`)
 * 2) Cover Art Archive (`https://coverartarchive.org` via MusicBrainz open catalog)
 * 3) YouTube Video Thumbnail fallback (`https://i.ytimg.com/vi/<VIDEO_ID>/maxresdefault.jpg`
 *    with `hqdefault.jpg` / `sddefault.jpg` fallback)
 *
 * NEVER uses AI image generation anywhere.
 */
object ArtworkRetrievalEngine {

    fun getKnownArtworkUri(title: String, artist: String): String = ""

    enum class CoverState {
        VALID_KEEP,
        MISSING,
        WRONG_OR_GENERIC
    }

    /**
     * Evaluates whether a track currently has a valid, matching cover vs no cover / wrong cover.
     * - Returns VALID_KEEP when an embedded/local/cached cover is readable and not generic/mismatched.
     * - Returns MISSING when artworkUri is blank, placeholder, monogram, or unreadable from storage/MediaStore.
     * - Returns WRONG_OR_GENERIC when artworkUri uses generic/default art, folder-lumped MediaStore albumId
     *   shared across unrelated artists, or when the track's title/artist was just corrected in Stage A.
     */
    fun evaluateCurrentCoverState(
        track: Track,
        allTracks: List<Track>,
        trackWasRenamedInStageA: Boolean = false,
        allowMonogramRetry: Boolean = false
    ): CoverState {
        val currentUri = track.artworkUri.trim()

        if (currentUri.isBlank() ||
            track.artworkType == "monogram" ||
            track.artworkType == "placeholder" ||
            currentUri.startsWith("placeholder") ||
            currentUri.startsWith("monogram")
        ) {
            return CoverState.MISSING
        }

        val isPersistedMonogram = track.artworkType == "monogram_file" || currentUri.contains("_mono")
        if (isPersistedMonogram) {
            if (!com.echo.musicplayer.platform.PlatformStorage.isLocalCoverReadable(currentUri)) {
                return CoverState.MISSING
            }
            return if (allowMonogramRetry) CoverState.MISSING else CoverState.VALID_KEEP
        }

        if (currentUri.contains("generic", ignoreCase = true) ||
            currentUri.contains("default", ignoreCase = true) ||
            currentUri.contains("flower", ignoreCase = true)
        ) {
            return CoverState.WRONG_OR_GENERIC
        }

        // Tracks whose name/artist was just corrected in Stage A should re-verify external/unembedded covers
        if (trackWasRenamedInStageA && (currentUri.startsWith("http://") || currentUri.startsWith("https://") || currentUri.contains("song_covers"))) {
            return CoverState.WRONG_OR_GENERIC
        }

        // Treat legacy synthetic "artwork/..." pointers as missing so real covers download cleanly
        if (currentUri.startsWith("artwork/")) {
            return CoverState.MISSING
        }

        // Verify local/internal files or MediaStore albumart content URIs actually resolve to image bytes
        val isLocalPathOrContent = currentUri.startsWith("content://") ||
            currentUri.startsWith("/") ||
            currentUri.startsWith("file://") ||
            currentUri.startsWith("song_covers/") ||
            currentUri.startsWith("custom_cover_")

        if (isLocalPathOrContent) {
            if (!com.echo.musicplayer.platform.PlatformStorage.isLocalCoverReadable(currentUri)) {
                return CoverState.MISSING
            }

            // Detect Android MediaStore folder-grouped generic albumId shared by unrelated tracks/artists
            if (currentUri.startsWith("content://media/external/audio/albumart/")) {
                val peers = allTracks.filter { it.artworkUri == currentUri }
                val distinctArtists = peers
                    .map { cleanArtistName(it.artist).lowercase() }
                    .filter { it.isNotBlank() && it != "<unknown>" && it != "unknown artist" }
                    .distinct()
                    .size
                val albumLower = track.album.trim().lowercase()
                val isFolderAlbum = albumLower.isBlank() ||
                    albumLower in setOf("unknown album", "<unknown>", "quick share", "music", "download", "downloads", "whatsapp audio", "audio", "seal")
                if ((distinctArtists >= 2 && isFolderAlbum) || distinctArtists >= 3) {
                    return CoverState.WRONG_OR_GENERIC
                }
            }
            return CoverState.VALID_KEEP
        }

        // Legacy remote URLs stored before persistent song_covers/ localization: keep if accurate or localize cleanly
        if (currentUri.startsWith("http://") || currentUri.startsWith("https://")) {
            return if (trackWasRenamedInStageA) CoverState.WRONG_OR_GENERIC else CoverState.VALID_KEEP
        }

        return CoverState.VALID_KEEP
    }

    /**
     * Checks if the track's existing cover is already accurate.
     * Returns true if accurate (keep unchanged), false if missing or inaccurate (replace).
     */
    fun isSongCoverAccurate(track: Track, candidate: ArtworkCandidate?): Boolean {
        val currentUri = track.artworkUri.trim()

        if (currentUri.isBlank() ||
            track.artworkType == "monogram" ||
            track.artworkType == "placeholder" ||
            currentUri.startsWith("placeholder") ||
            currentUri.startsWith("monogram")
        ) {
            return false
        }

        if (currentUri.contains("generic", ignoreCase = true) ||
            currentUri.contains("default", ignoreCase = true) ||
            currentUri.contains("flower", ignoreCase = true)
        ) {
            return false
        }

        if (candidate == null || candidate.artworkUrl.isBlank()) {
            return com.echo.musicplayer.platform.PlatformStorage.isLocalCoverReadable(currentUri) ||
                currentUri.startsWith("http")
        }

        if (currentUri == candidate.artworkUrl) {
            return true
        }

        // Never overwrite valid existing local/cached/embedded covers unless caller flagged MISSING / WRONG_OR_GENERIC
        return com.echo.musicplayer.platform.PlatformStorage.isLocalCoverReadable(currentUri)
    }

    /**
     * Downloads cover bytes from a candidate URL, trying 1000x1000 high-res first and
     * falling back seamlessly to 600x600 if 1000x1000 returns 404/empty.
     */
    suspend fun downloadCoverBytesWithFallback(artworkUrl: String): ByteArray? {
        if (artworkUrl.isBlank()) return null

        // YouTube thumbnail chain: maxresdefault.jpg -> hqdefault.jpg -> sddefault.jpg
        val ytMatch = Regex("""^https?://i\.ytimg\.com/vi/([A-Za-z0-9_-]{11})/""", RegexOption.IGNORE_CASE)
            .find(artworkUrl)
        if (ytMatch != null) {
            val videoId = ytMatch.groupValues[1]
            val candidates = listOf(
                "https://i.ytimg.com/vi/$videoId/maxresdefault.jpg",
                "https://i.ytimg.com/vi/$videoId/hqdefault.jpg",
                "https://i.ytimg.com/vi/$videoId/sddefault.jpg"
            )
            for (url in candidates) {
                val bytes = PlatformHttpClient.getBytes(url) ?: continue
                if (bytes.size >= 2000 && com.echo.musicplayer.ui.image.ArtworkCache.isValidImageBytes(bytes)) {
                    // Reject YouTube's tiny 120x90 "no thumbnail" grey stub image
                    val decoded = com.echo.musicplayer.ui.image.ArtworkImageDecoder.decode(bytes)
                    if (decoded != null && decoded.width >= 200 && decoded.height >= 150) {
                        return bytes
                    }
                }
            }
            return null
        }

        val primary = PlatformHttpClient.getBytes(artworkUrl)
        if (primary != null && primary.size >= 64) return primary

        val sizeRegex = Regex("""/(\d+x\d+bb)\.(jpg|png|webp)$""", RegexOption.IGNORE_CASE)
        if (sizeRegex.containsMatchIn(artworkUrl)) {
            val medUrl = sizeRegex.replace(artworkUrl, "/600x600bb.$2")
            if (medUrl != artworkUrl) {
                val medBytes = PlatformHttpClient.getBytes(medUrl)
                if (medBytes != null && medBytes.size >= 64) return medBytes
            }
            val baseUrl = sizeRegex.replace(artworkUrl, "/100x100bb.$2")
            if (baseUrl != artworkUrl && baseUrl != medUrl) {
                val baseBytes = PlatformHttpClient.getBytes(baseUrl)
                if (baseBytes != null && baseBytes.size >= 64) return baseBytes
            }
        }
        return null
    }

    /**
     * Searches cover art using free public sources ONLY:
     * 1) Apple iTunes Search API (Primary)
     * 2) Cover Art Archive via MusicBrainz (Secondary Fallback)
     * 3) YouTube Video Thumbnail Search (Tertiary Fallback when cover APIs miss)
     */
    suspend fun searchOriginalArtwork(
        title: String,
        artist: String,
        album: String? = null
    ): ArtworkCandidate? {
        val cleanArtist = cleanArtistName(artist)
        val variants = extractTitleVariants(title)
        val attempts = mutableListOf<ProviderAttempt>()

        // ==========================================
        // 1. Apple iTunes Search API (PRIMARY)
        // ==========================================
        for (v in variants) {
            val itunesCandidate = queryItunesSearch(v, cleanArtist, album)
            if (itunesCandidate != null && itunesCandidate.confidence >= 0.70f) {
                attempts.add(
                    ProviderAttempt(
                        providerId = "apple_itunes",
                        providerName = "Apple iTunes",
                        attemptType = "ARTWORK",
                        timestamp = 0L,
                        success = true
                    )
                )
                return itunesCandidate.copy(attemptedProviders = attempts)
            }
        }
        attempts.add(
            ProviderAttempt(
                providerId = "apple_itunes",
                providerName = "Apple iTunes",
                attemptType = "ARTWORK",
                timestamp = 0L,
                success = false,
                failureReason = "No matching track or confidence < 0.70"
            )
        )

        // ==========================================
        // 2. Cover Art Archive via MusicBrainz (SECONDARY FALLBACK)
        // ==========================================
        for (v in variants) {
            val caaCandidate = queryCoverArtArchive(v, cleanArtist, album)
            if (caaCandidate != null && caaCandidate.confidence >= 0.70f) {
                attempts.add(
                    ProviderAttempt(
                        providerId = "cover_art_archive",
                        providerName = "Cover Art Archive",
                        attemptType = "ARTWORK",
                        timestamp = 0L,
                        success = true
                    )
                )
                return caaCandidate.copy(attemptedProviders = attempts)
            }
        }
        attempts.add(
            ProviderAttempt(
                providerId = "cover_art_archive",
                providerName = "Cover Art Archive",
                attemptType = "ARTWORK",
                timestamp = 0L,
                success = false,
                failureReason = "No release MBID or front archive image available"
            )
        )

        // ==========================================
        // 3. YouTube Thumbnail Search Fallback (TERTIARY FALLBACK)
        // ==========================================
        for (v in variants.take(2)) {
            val ytCandidate = queryYouTubeThumbnail(v, cleanArtist)
            if (ytCandidate != null) {
                attempts.add(
                    ProviderAttempt(
                        providerId = "youtube_thumb",
                        providerName = "YouTube Thumbnail",
                        attemptType = "ARTWORK",
                        timestamp = 0L,
                        success = true
                    )
                )
                return ytCandidate.copy(attemptedProviders = attempts)
            }
        }
        attempts.add(
            ProviderAttempt(
                providerId = "youtube_thumb",
                providerName = "YouTube Thumbnail",
                attemptType = "ARTWORK",
                timestamp = 0L,
                success = false,
                failureReason = "No matching YouTube video found"
            )
        )

        return null
    }

    /**
     * Direct YouTube video search & thumbnail lookup for explicit user double-tap requests.
     * Searches by cleaned song title and artist and returns maxresdefault.jpg candidate URL
     * (paired with downloadCoverBytesWithFallback -> hqdefault.jpg / sddefault.jpg).
     */
    suspend fun searchYouTubeArtwork(
        title: String,
        artist: String
    ): ArtworkCandidate? {
        val cleanArtist = cleanArtistName(artist)
        val variants = extractTitleVariants(title)
        for (v in variants.take(2)) {
            val ytCandidate = queryYouTubeThumbnail(v, cleanArtist)
            if (ytCandidate != null) {
                return ytCandidate.copy(
                    attemptedProviders = listOf(
                        ProviderAttempt(
                            providerId = "youtube_thumb",
                            providerName = "YouTube Thumbnail",
                            attemptType = "ARTWORK",
                            timestamp = 0L,
                            success = true
                        )
                    )
                )
            }
        }
        return null
    }

    // ==========================================
    // Provider 1: Apple iTunes Implementation
    // ==========================================
    private suspend fun queryItunesSearch(
        title: String,
        artist: String,
        album: String?
    ): ArtworkCandidate? {
        return try {
            val queryText = if (artist.isNotBlank() &&
                !artist.equals("Unknown Artist", ignoreCase = true) &&
                !artist.equals("<unknown>", ignoreCase = true)
            ) {
                "$title $artist"
            } else {
                title
            }
            val encodedTerm = urlEncodeParam(queryText)
            val url = "https://itunes.apple.com/search?term=$encodedTerm&entity=song&media=music&limit=5"
            val response = PlatformHttpClient.get(url) ?: return null
            val root = MiniJson.parseObject(response) ?: return null
            val results = root.getArray("results")?.mapObjects() ?: return null

            var bestCandidate: ArtworkCandidate? = null
            var bestScore = 0f

            for (item in results) {
                val trackName = item.getString("trackName") ?: ""
                val artistName = item.getString("artistName") ?: ""
                val collectionName = item.getString("collectionName") ?: ""
                val rawArtworkUrl = item.getString("artworkUrl100") ?: continue

                val score = calculateMatchConfidence(
                    candidateTitle = trackName,
                    candidateArtist = artistName,
                    candidateAlbum = collectionName,
                    targetTitle = title,
                    targetArtist = artist,
                    targetAlbum = album
                )

                if (score > bestScore && score >= 0.70f) {
                    bestScore = score
                    val sizeRegex = Regex("""/(\d+x\d+bb)\.(jpg|png|webp)$""", RegexOption.IGNORE_CASE)
                    val highResArtwork = if (sizeRegex.containsMatchIn(rawArtworkUrl)) {
                        sizeRegex.replace(rawArtworkUrl, "/1000x1000bb.$2")
                    } else {
                        rawArtworkUrl
                            .replace("/100x100bb.jpg", "/1000x1000bb.jpg")
                            .replace("/100x100bb.png", "/1000x1000bb.png")
                    }

                    bestCandidate = ArtworkCandidate(
                        artworkUrl = highResArtwork,
                        provider = "Apple iTunes ($collectionName)",
                        albumTitle = collectionName,
                        artistName = artistName,
                        confidence = score,
                        isOriginalRelease = true
                    )
                }
            }
            bestCandidate
        } catch (_: Throwable) {
            null
        }
    }

    // ==========================================
    // Provider 2: Cover Art Archive Implementation
    // ==========================================
    private suspend fun queryCoverArtArchive(
        title: String,
        artist: String,
        album: String?
    ): ArtworkCandidate? {
        return try {
            val queryBuilder = StringBuilder("recording:\"").append(title).append("\"")
            if (artist.isNotBlank() && !artist.equals("Unknown Artist", ignoreCase = true) && !artist.equals("<unknown>", ignoreCase = true)) {
                queryBuilder.append(" AND artist:\"").append(artist).append("\"")
            }
            val encodedQuery = urlEncodeParam(queryBuilder.toString())
            val mbUrl = "https://musicbrainz.org/ws/2/recording/?query=$encodedQuery&fmt=json&limit=3"
            val mbHeaders = mapOf(
                "User-Agent" to "EchoMusicPlayer/1.0.0 ( contact@echo-player.org )",
                "Accept" to "application/json"
            )
            val jsonStr = PlatformHttpClient.get(mbUrl, mbHeaders) ?: return null
            val root = MiniJson.parseObject(jsonStr) ?: return null
            val recordings = root.getArray("recordings")?.mapObjects() ?: return null

            for (rec in recordings) {
                val recTitle = rec.getString("title") ?: continue
                val artistCredits = rec.getArray("artist-credit")?.mapObjects()
                val recArtist = artistCredits?.firstOrNull()?.getString("name") ?: artist
                val releases = rec.getArray("releases")?.mapObjects() ?: emptyList()
                val firstRelease = releases.firstOrNull() ?: continue
                val releaseTitle = firstRelease.getString("title") ?: album ?: "Unknown Album"
                val releaseMbid = firstRelease.getString("id") ?: continue

                val score = calculateMatchConfidence(
                    candidateTitle = recTitle,
                    candidateArtist = recArtist,
                    candidateAlbum = releaseTitle,
                    targetTitle = title,
                    targetArtist = artist,
                    targetAlbum = album
                )

                if (score >= 0.70f) {
                    val caaUrl = "https://coverartarchive.org/release/$releaseMbid"
                    val caaJson = PlatformHttpClient.get(caaUrl, mbHeaders)
                    if (caaJson != null) {
                        val caaRoot = MiniJson.parseObject(caaJson)
                        val images = caaRoot?.getArray("images")?.mapObjects()
                        val frontImage = images?.firstOrNull { it.getBoolean("front") == true } ?: images?.firstOrNull()
                        val imageUrl = frontImage?.getString("image")
                        if (!imageUrl.isNullOrBlank()) {
                            return ArtworkCandidate(
                                artworkUrl = imageUrl,
                                provider = "Cover Art Archive ($releaseTitle)",
                                albumTitle = releaseTitle,
                                artistName = recArtist,
                                confidence = score,
                                isOriginalRelease = true
                            )
                        }
                    }
                }
            }
            null
        } catch (_: Throwable) {
            null
        }
    }

    // ==========================================
    // Provider 3: YouTube Search Thumbnail Fallback
    // ==========================================
    private suspend fun queryYouTubeThumbnail(
        title: String,
        artist: String
    ): ArtworkCandidate? {
        return try {
            val cleanedTitle = cleanTrackTitle(title)
            if (cleanedTitle.isBlank() ||
                cleanedTitle.equals("<unknown>", ignoreCase = true) ||
                cleanedTitle.equals("Unknown Track", ignoreCase = true)
            ) {
                return null
            }

            val isArtistKnown = artist.isNotBlank() &&
                !artist.equals("Unknown Artist", ignoreCase = true) &&
                !artist.equals("<unknown>", ignoreCase = true)
            val queryText = if (isArtistKnown) {
                "$cleanedTitle $artist"
            } else {
                "$cleanedTitle audio"
            }

            val encodedQuery = encodeQuery(queryText)
            val searchUrl = "https://www.youtube.com/results?search_query=$encodedQuery&sp=EgIQAQ%3D%3D"
            val headers = mapOf(
                "User-Agent" to "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36",
                "Accept" to "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8",
                "Accept-Language" to "en-US,en;q=0.9"
            )
            val html = PlatformHttpClient.get(searchUrl, headers) ?: return null
            if (html.isBlank()) return null

            val blocks = html.split("\"videoRenderer\":{").drop(1).take(12)
            if (blocks.isEmpty()) return null

            val idRegex = Regex("""^"videoId":"([A-Za-z0-9_-]{11})"""")
            val titleRegex = Regex(""""title":\{"runs":\[\{"text":"((?:[^"\\]|\\.)*)"\}""")
            val channelRegex = Regex(""""(?:ownerText|longBylineText|shortBylineText)":\{"runs":\[\{"text":"((?:[^"\\]|\\.)*)"\}""")

            var bestScore = 0f
            var bestVideoId = ""
            var bestVideoTitle = ""
            var bestChannel = ""

            for (rawBlock in blocks) {
                val block = rawBlock.take(4500)
                val idMatch = idRegex.find(block) ?: continue
                val videoId = idMatch.groupValues[1]
                val videoTitle = unescapeJsonString(titleRegex.find(block)?.groupValues?.get(1).orEmpty())
                if (videoTitle.isBlank()) continue
                val channelName = unescapeJsonString(channelRegex.find(block)?.groupValues?.get(1).orEmpty())

                val score = calculateYouTubeMatchConfidence(
                    videoTitle = videoTitle,
                    channelName = channelName,
                    targetTitle = cleanedTitle,
                    targetArtist = if (isArtistKnown) artist else ""
                )
                if (score > bestScore && score >= 0.65f) {
                    bestScore = score
                    bestVideoId = videoId
                    bestVideoTitle = videoTitle
                    bestChannel = channelName
                }
            }

            if (bestVideoId.isBlank()) return null
            ArtworkCandidate(
                artworkUrl = "https://i.ytimg.com/vi/$bestVideoId/maxresdefault.jpg",
                provider = if (bestChannel.isNotBlank()) "YouTube ($bestChannel)" else "YouTube",
                albumTitle = bestVideoTitle,
                artistName = bestChannel.ifBlank { artist },
                confidence = bestScore,
                isOriginalRelease = false
            )
        } catch (_: Throwable) {
            null
        }
    }

    private fun calculateYouTubeMatchConfidence(
        videoTitle: String,
        channelName: String,
        targetTitle: String,
        targetArtist: String
    ): Float {
        val normVideoTitle = videoTitle.lowercase()
        val normChannel = channelName.lowercase()
        val combinedMeta = "$normVideoTitle $normChannel"

        val titleTokens = tokenizeNormalized(targetTitle)
        if (titleTokens.isEmpty()) return 0f

        val compactedVideo = normVideoTitle.replace(Regex("[^a-z0-9]"), "")
        val compactedTarget = targetTitle.lowercase().replace(Regex("[^a-z0-9]"), "")

        val matchedTitleTokens = titleTokens.count { tok ->
            normVideoTitle.contains(tok) || (tok.length >= 3 && compactedVideo.contains(tok))
        }
        val titleCoverage = matchedTitleTokens.toFloat() / titleTokens.size.toFloat()
        val isExactCompactedMatch = compactedTarget.length >= 4 && compactedVideo.contains(compactedTarget)

        val titleScore = when {
            isExactCompactedMatch || titleCoverage >= 0.99f -> 0.60f
            titleCoverage >= 0.66f && titleTokens.size >= 2 -> 0.48f
            else -> 0f
        }
        if (titleScore == 0f) return 0f

        var artistScore = 0f
        val artistTokens = tokenizeNormalized(targetArtist)
        if (artistTokens.isNotEmpty()) {
            val matchedArtistTokens = artistTokens.count { tok ->
                combinedMeta.contains(tok)
            }
            val artistCoverage = matchedArtistTokens.toFloat() / artistTokens.size.toFloat()
            artistScore = when {
                combinedMeta.contains(targetArtist.lowercase()) -> 0.30f
                artistCoverage >= 0.5f -> 0.22f
                else -> 0f
            }
            // Prevent false matches on short 1-word titles if artist doesn't match at all
            if (titleTokens.size == 1 && artistScore == 0f) return 0f
        } else {
            artistScore = 0.12f
        }

        val bonus = if (normChannel.contains("topic") ||
            normChannel.contains("vevo") ||
            normVideoTitle.contains("official") ||
            normVideoTitle.contains("audio") ||
            normVideoTitle.contains("lyric")
        ) 0.06f else 0f

        val coverPenalty = if ((normVideoTitle.contains("reaction") ||
                normVideoTitle.contains("tutorial") ||
                normVideoTitle.contains("piano cover") ||
                normVideoTitle.contains("karaoke")) &&
            !targetTitle.lowercase().contains("karaoke")
        ) -0.25f else 0f

        return (titleScore + artistScore + bonus + coverPenalty).coerceIn(0f, 1f)
    }

    private fun tokenizeNormalized(text: String): List<String> {
        val raw = text.lowercase()
            .replace(Regex("[^a-z0-9\\s]"), " ")
            .split(Regex("\\s+"))
            .filter { it.isNotBlank() }
        val filtered = raw.filter { it.length >= 2 }
        return filtered.ifEmpty { raw }
    }

    private fun unescapeJsonString(raw: String): String {
        if (raw.isEmpty()) return ""
        return raw
            .replace("\\\"", "\"")
            .replace("\\\\", "\\")
            .replace("\\/", "/")
            .replace("\\u0026", "&")
            .replace("\\u003c", "<")
            .replace("\\u003e", ">")
            .replace("\\u0027", "'")
    }

    /**
     * Strict multi-field verification formula.
     * Both song title AND artist must match!
     */
    fun calculateMatchConfidence(
        candidateTitle: String,
        candidateArtist: String,
        candidateAlbum: String,
        targetTitle: String,
        targetArtist: String,
        targetAlbum: String?
    ): Float {
        val cTitle = cleanTrackTitle(candidateTitle).lowercase()
        val tTitle = cleanTrackTitle(targetTitle).lowercase()
        val cArtist = cleanArtistName(candidateArtist).lowercase()
        val tArtist = cleanArtistName(targetArtist).lowercase()

        // 1. Title verification (Max 0.40) with length-ratio guard
        val minTitleLen = minOf(cTitle.length, tTitle.length)
        val maxTitleLen = maxOf(cTitle.length, tTitle.length).coerceAtLeast(1)
        val titleMatch = when {
            cTitle.isBlank() || tTitle.isBlank() -> 0f
            cTitle == tTitle -> 0.40f
            (cTitle.contains(tTitle) || tTitle.contains(cTitle)) && minTitleLen.toFloat() / maxTitleLen.toFloat() >= 0.65f -> 0.32f
            else -> 0f
        }
        if (titleMatch == 0f) return 0f

        // 2. Artist verification (Max 0.35)
        val isTargetArtistUnknown = tArtist.isBlank() || tArtist == "<unknown>" || tArtist == "unknown artist"
        val artistMatch = when {
            isTargetArtistUnknown -> 0.30f
            cArtist == tArtist -> 0.35f
            cArtist.contains(tArtist) || tArtist.contains(cArtist) -> 0.28f
            else -> 0f
        }
        if (artistMatch == 0f && !isTargetArtistUnknown) return 0f

        // 3. Album verification (Max 0.20)
        var albumMatch = 0.10f
        if (targetAlbum != null && targetAlbum.isNotEmpty() && !targetAlbum.equals("Unknown Album", ignoreCase = true)) {
            val cAlb = candidateAlbum.trim().lowercase()
            val tAlb = targetAlbum.trim().lowercase()
            albumMatch = when {
                cAlb == tAlb -> 0.20f
                cAlb.contains(tAlb) || tAlb.contains(cAlb) -> 0.16f
                else -> 0.05f
            }
        }

        // 4. Original release bonus (Max 0.05)
        val releaseBonus = if (!candidateAlbum.contains("compilation", ignoreCase = true) &&
            !candidateAlbum.contains("karaoke", ignoreCase = true)) 0.05f else 0f

        return titleMatch + artistMatch + albumMatch + releaseBonus
    }

    fun extractTitleVariants(raw: String): List<String> {
        val list = mutableListOf<String>()
        val trimmed = cleanTrackTitle(raw)
        if (trimmed.isNotEmpty()) list.add(trimmed)

        val withoutParen = raw.replace(Regex("""\s*[\(\[].*?[\)\]]"""), "").trim()
        if (withoutParen.isNotEmpty() && !list.contains(withoutParen)) {
            list.add(cleanTrackTitle(withoutParen))
        }

        val parenMatch = Regex("""[\(\[](.*?)[\)\]]""").find(raw)
        if (parenMatch != null) {
            val inside = parenMatch.groupValues[1].trim()
            if (inside.isNotEmpty() && !list.contains(inside)) {
                list.add(cleanTrackTitle(inside))
            }
        }

        if (raw.trim().isNotEmpty() && !list.contains(raw.trim())) {
            list.add(raw.trim())
        }
        return list.filter { it.isNotBlank() }
    }

    private fun cleanTrackTitle(title: String): String {
        return title
            .replace(Regex("""\s*\(feat\..*?\)""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\s*\[feat\..*?\]""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\s*\(with.*?\)""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\s*\(from\s+".*?"\)""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\s*\(remastered.*?\)""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\s*[\(\[](?:official\s+)?(?:audio|video|music\s+video|lyric(?:s)?(?:\s+video)?|visualizer)[\)\]]""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\s*-\s*(?:ultra\s+|super\s+|over\s+)?slowed(?:\s*\+\s*reverb)?""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\s*-\s*reverb""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\s*-\s*sped up""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\s*[\(\[](?:ultra\s+|super\s+|over\s+)?slowed(?:\s*\+\s*reverb)?[\)\]]""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\s*[\(\[]sped up[\)\]]""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\.(?:mp3|flac|wav|m4a|ogg)""", RegexOption.IGNORE_CASE), "")
            .replace("_", " ")
            .replace(Regex("""\s{2,}"""), " ")
            .trim()
    }

    fun cleanArtistName(artist: String): String {
        return artist
            .replace(Regex("""\s*[\(\[].*?[\)\]]"""), "")
            .replace(Regex("""\bft\..*$""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\bfeat\..*$""", RegexOption.IGNORE_CASE), "")
            .trim()
    }

    private fun makeKey(title: String, artist: String): String {
        val t = cleanTrackTitle(title).lowercase().trim()
        val a = cleanArtistName(artist).lowercase().trim()
        return "${t}_$a"
    }

    private fun encodeQuery(s: String): String {
        return urlEncodeParam(s.trim())
    }
}
