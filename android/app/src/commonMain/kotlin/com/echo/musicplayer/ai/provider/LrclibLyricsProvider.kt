package com.echo.musicplayer.ai.provider

import com.echo.musicplayer.ai.model.ArtistBioInfo
import com.echo.musicplayer.ai.model.CandidateMetadata
import com.echo.musicplayer.ai.model.ProviderAttempt
import com.echo.musicplayer.ai.network.PlatformHttpClient
import com.echo.musicplayer.ai.util.JsonElement
import com.echo.musicplayer.ai.util.MiniJson
import com.echo.musicplayer.lyrics.model.LyricsCompleteness
import kotlin.math.abs

data class LrclibResult(
    val trackName: String,
    val artistName: String,
    val albumName: String?,
    val duration: Int,
    val syncedLyrics: String?,
    val plainLyrics: String?,
    val providerSource: String = "LRCLIB",
    val completeness: LyricsCompleteness = LyricsCompleteness.COMPLETE,
    val statusDescription: String = "Verified lyrics retrieved",
    val attemptedProviders: List<ProviderAttempt> = emptyList()
)

/**
 * Multi-Provider Lyrics Retrieval & Fallback Engine.
 * Prioritizes:
 * 1. LRCLIB Open Lyrics API (Timestamped Synced Lyrics)
 * 2. OpenLyrics / LyricsOVH API (Clean Plain Lyrics Fallback)
 * 3. Verified Multi-field validation
 *
 * Strict Rules:
 * - Never assume the first API response contains complete lyrics.
 * - Never silently mark partial lyrics as complete.
 * - Never invent missing verses or fabricate lyrics.
 * - Clearly distinguish Complete, Partial, and Unavailable lyrics.
 */
class LrclibLyricsProvider : MusicMetadataProvider {
    override val id: String = "lrclib_open"
    override val displayName: String = "LRCLIB Lyrics Database"
    override val isOfflineCapable: Boolean = false
    override val requiresApiKey: Boolean = false
    override val apiCost: String = "Free Open Lyrics API"
    override val documentationUrl: String = "https://lrclib.net/docs"

    private val headers = mapOf(
        "User-Agent" to "EchoMusicPlayer/1.0.0 ( contact@echo-player.org )",
        "Accept" to "application/json"
    )

    suspend fun fetchLyrics(
        title: String,
        artist: String,
        album: String? = null,
        durationSeconds: Int = 0
    ): LrclibResult? {
        val attempts = mutableListOf<ProviderAttempt>()
        val isSpeedVariant = hasSpeedModifier(title)
        val titleQueries = buildNormalizedTitleQueries(title)
        val artistCandidates = buildNormalizedArtistCandidates(artist)

        if (titleQueries.isEmpty() || artistCandidates.isEmpty()) {
            return null
        }

        // 1. Collect & score candidates from LRCLIB across clean title/artist combinations
        var bestCandidate: JsonElement.JsonObject? = null
        var bestScore = Float.NEGATIVE_INFINITY

        for (queryTitle in titleQueries) {
            for (queryArtist in artistCandidates) {
                val found = queryLrclibBestMatch(
                    title = queryTitle,
                    artist = queryArtist,
                    album = album,
                    durationSeconds = durationSeconds,
                    allowSpeedDurationShift = isSpeedVariant
                )
                if (found != null) {
                    val sc = scoreLrclibCandidate(
                        item = found,
                        targetTitle = queryTitle,
                        targetArtist = artistCandidates.joinToString(", "),
                        targetDurationSec = durationSeconds,
                        allowSpeedDurationShift = isSpeedVariant
                    )
                    if (sc > bestScore) {
                        bestScore = sc
                        bestCandidate = found
                    }
                    // Early exit only when we already found an exact, synced, complete match
                    val synced = found.getString("syncedLyrics")
                    val plain = found.getString("plainLyrics")
                    val lineCount = maxOf(countLines(synced ?: ""), countLines(plain ?: ""))
                    if (sc >= 1.85f && lineCount >= 12) {
                        break
                    }
                }
            }
            if (bestCandidate != null && bestScore >= 1.85f) break
        }

        if (bestCandidate != null) {
            val rawSynced = bestCandidate.getString("syncedLyrics")?.takeIf { it.isNotBlank() }
            val rawPlain = bestCandidate.getString("plainLyrics")?.takeIf { it.isNotBlank() }
            val candTitle = bestCandidate.getString("trackName") ?: titleQueries.first()
            val candArtist = bestCandidate.getString("artistName") ?: artistCandidates.first()
            val candAlbum = bestCandidate.getString("albumName") ?: album
            val candDur = bestCandidate.getInt("duration") ?: durationSeconds

            val syncedLineCount = countLines(rawSynced ?: "")
            val plainLineCount = countLines(rawPlain ?: "")
            val effectiveLineCount = maxOf(syncedLineCount, plainLineCount)
            val useSyncedAsPrimary = !rawSynced.isNullOrBlank() && (plainLineCount <= syncedLineCount + 5 || syncedLineCount >= 8)

            val completeness = evaluateCompleteness(effectiveLineCount, candDur)
            val statusText = when (completeness) {
                LyricsCompleteness.COMPLETE -> "Complete ${if (useSyncedAsPrimary) "synchronized" else "plain"} lyrics ($effectiveLineCount lines)"
                LyricsCompleteness.PARTIAL -> "Partial lyrics retrieved ($effectiveLineCount lines). Full lyrics incomplete in provider."
                LyricsCompleteness.UNAVAILABLE -> "Lyrics unavailable in provider database"
            }

            // If LRCLIB only returned a tiny partial (< 5 lines), still try OpenLyrics plain lyrics before giving up
            if (completeness != LyricsCompleteness.COMPLETE && effectiveLineCount < 5) {
                val ovhFull = queryOpenLyricsOvh(titleQueries.first(), artistCandidates.first())
                if (!ovhFull.isNullOrBlank() && countLines(ovhFull) > effectiveLineCount + 3) {
                    val ovhLines = countLines(ovhFull)
                    val ovhComp = evaluateCompleteness(ovhLines, durationSeconds)
                    attempts.add(
                        ProviderAttempt(
                            providerId = "openlyrics_ovh",
                            providerName = "OpenLyrics / LyricsOVH",
                            attemptType = "LYRICS",
                            timestamp = 0L,
                            success = true
                        )
                    )
                    return LrclibResult(
                        trackName = candTitle,
                        artistName = candArtist,
                        albumName = candAlbum,
                        duration = candDur,
                        syncedLyrics = null,
                        plainLyrics = ovhFull,
                        providerSource = "OpenLyrics / LyricsOVH (Full Plain Text)",
                        completeness = ovhComp,
                        statusDescription = "Complete plain lyrics ($ovhLines lines via OpenLyrics)",
                        attemptedProviders = attempts
                    )
                }
            }

            attempts.add(
                ProviderAttempt(
                    providerId = "lrclib",
                    providerName = "LRCLIB Database",
                    attemptType = "LYRICS",
                    timestamp = 0L,
                    success = true
                )
            )

            return LrclibResult(
                trackName = candTitle,
                artistName = candArtist,
                albumName = candAlbum,
                duration = candDur,
                syncedLyrics = rawSynced,
                plainLyrics = rawPlain,
                providerSource = if (useSyncedAsPrimary) "LRCLIB (Synced)" else "LRCLIB (Plain Text)",
                completeness = completeness,
                statusDescription = statusText,
                attemptedProviders = attempts
            )
        }

        attempts.add(
            ProviderAttempt(
                providerId = "lrclib",
                providerName = "LRCLIB Database",
                attemptType = "LYRICS",
                timestamp = 0L,
                success = false,
                failureReason = "No matching track or lyrics in LRCLIB database"
            )
        )

        // 2. Fallback to OpenLyrics / LyricsOVH public API using normalized title & artist
        for (qt in titleQueries) {
            for (qa in artistCandidates) {
                val ovhCandidate = queryOpenLyricsOvh(qt, qa)
                if (!ovhCandidate.isNullOrBlank()) {
                    val lineCount = countLines(ovhCandidate)
                    val completeness = evaluateCompleteness(lineCount, durationSeconds)
                    val statusText = when (completeness) {
                        LyricsCompleteness.COMPLETE -> "Complete plain lyrics ($lineCount lines via OpenLyrics)"
                        LyricsCompleteness.PARTIAL -> "Partial plain lyrics ($lineCount lines via OpenLyrics)"
                        LyricsCompleteness.UNAVAILABLE -> "Lyrics unavailable"
                    }

                    attempts.add(
                        ProviderAttempt(
                            providerId = "openlyrics_ovh",
                            providerName = "OpenLyrics / LyricsOVH",
                            attemptType = "LYRICS",
                            timestamp = 0L,
                            success = true
                        )
                    )

                    return LrclibResult(
                        trackName = qt,
                        artistName = qa,
                        albumName = album,
                        duration = durationSeconds,
                        syncedLyrics = null,
                        plainLyrics = ovhCandidate,
                        providerSource = "OpenLyrics / LyricsOVH (Plain Text)",
                        completeness = completeness,
                        statusDescription = statusText,
                        attemptedProviders = attempts
                    )
                }
            }
        }

        attempts.add(
            ProviderAttempt(
                providerId = "openlyrics_ovh",
                providerName = "OpenLyrics / LyricsOVH",
                attemptType = "LYRICS",
                timestamp = 0L,
                success = false,
                failureReason = "LyricsOVH returned 404 or empty"
            )
        )

        return null
    }

    private suspend fun queryLrclibBestMatch(
        title: String,
        artist: String,
        album: String?,
        durationSeconds: Int,
        allowSpeedDurationShift: Boolean
    ): JsonElement.JsonObject? {
        return try {
            val allCandidates = mutableListOf<JsonElement.JsonObject>()

            // A. Exact /api/get lookup
            val queryParams = StringBuilder("track_name=").append(urlEncodeParam(title))
                .append("&artist_name=").append(urlEncodeParam(artist))
            val normalizedAlbum = normalizeAlbumTag(album)
            if (normalizedAlbum.isNotBlank()) {
                queryParams.append("&album_name=").append(urlEncodeParam(normalizedAlbum))
            }
            if (durationSeconds > 0 && !allowSpeedDurationShift) {
                queryParams.append("&duration=").append(durationSeconds)
            }

            val exactUrl = "https://lrclib.net/api/get?$queryParams"
            val exactJson = PlatformHttpClient.get(exactUrl, headers)
            if (exactJson != null) {
                val parsed = MiniJson.parse(exactJson)
                if (parsed is JsonElement.JsonObject) {
                    val hasText = !parsed.getString("syncedLyrics").isNullOrBlank() ||
                        !parsed.getString("plainLyrics").isNullOrBlank()
                    val isInst = parsed.getBoolean("instrumental") == true
                    if (hasText && !isInst) {
                        allCandidates.add(parsed)
                    }
                }
            }

            // B. Search by track_name + artist_name (gives full candidate pool to avoid partial stubs)
            val searchUrl = "https://lrclib.net/api/search?track_name=${urlEncodeParam(title)}&artist_name=${urlEncodeParam(artist)}"
            val searchJson = PlatformHttpClient.get(searchUrl, headers)
            if (searchJson != null) {
                val parsed = MiniJson.parse(searchJson)
                when (parsed) {
                    is JsonElement.JsonArray -> allCandidates.addAll(parsed.mapObjects())
                    is JsonElement.JsonObject -> allCandidates.add(parsed)
                    else -> Unit
                }
            }

            // C. Fallback general q query only if structured search returned nothing
            if (allCandidates.isEmpty()) {
                val qUrl = "https://lrclib.net/api/search?q=${urlEncodeParam("$title $artist")}"
                val qJson = PlatformHttpClient.get(qUrl, headers)
                if (qJson != null) {
                    val parsed = MiniJson.parse(qJson)
                    when (parsed) {
                        is JsonElement.JsonArray -> allCandidates.addAll(parsed.mapObjects())
                        is JsonElement.JsonObject -> allCandidates.add(parsed)
                        else -> Unit
                    }
                }
            }

            allCandidates
                .filter { cand ->
                    val hasLyrics = !cand.getString("syncedLyrics").isNullOrBlank() ||
                        !cand.getString("plainLyrics").isNullOrBlank()
                    val isInst = cand.getBoolean("instrumental") == true
                    hasLyrics && !isInst && isStrictIdentityMatch(
                        targetTitle = title,
                        targetArtist = artist,
                        candidateTitle = cand.getString("trackName") ?: "",
                        candidateArtist = cand.getString("artistName") ?: "",
                        targetDurationSec = durationSeconds,
                        candidateDurationSec = cand.getInt("duration") ?: 0,
                        allowSpeedDurationShift = allowSpeedDurationShift
                    )
                }
                .maxByOrNull { cand ->
                    scoreLrclibCandidate(
                        item = cand,
                        targetTitle = title,
                        targetArtist = artist,
                        targetDurationSec = durationSeconds,
                        allowSpeedDurationShift = allowSpeedDurationShift
                    )
                }
        } catch (_: Throwable) {
            null
        }
    }

    private fun scoreLrclibCandidate(
        item: JsonElement.JsonObject,
        targetTitle: String,
        targetArtist: String,
        targetDurationSec: Int,
        allowSpeedDurationShift: Boolean
    ): Float {
        val synced = item.getString("syncedLyrics") ?: ""
        val plain = item.getString("plainLyrics") ?: ""
        val syncedLines = countLines(synced)
        val plainLines = countLines(plain)
        val totalBestLines = maxOf(syncedLines, plainLines)

        var score = 0f
        val cTitle = normalizeText(item.getString("trackName") ?: "")
        val tTitle = normalizeText(targetTitle)
        if (cTitle == tTitle) score += 0.8f else if (cTitle.contains(tTitle) || tTitle.contains(cTitle)) score += 0.45f

        val cArtist = normalizeText(item.getString("artistName") ?: "")
        val tArtist = normalizeText(targetArtist)
        if (cArtist == tArtist) score += 0.6f else if (cArtist.contains(tArtist) || tArtist.contains(cArtist)) score += 0.4f

        // Strongly prefer synced complete lyrics over partial 1-4 line stubs
        if (syncedLines >= 8) score += 0.5f else if (syncedLines >= 4) score += 0.25f
        if (plainLines >= 8) score += 0.2f
        if (totalBestLines in 1..4) score -= 0.9f

        val candDur = item.getInt("duration") ?: 0
        if (targetDurationSec > 0 && candDur > 0 && !allowSpeedDurationShift) {
            val diff = abs(targetDurationSec - candDur)
            score += when {
                diff <= 3 -> 0.4f
                diff <= 10 -> 0.25f
                diff <= 25 -> 0.1f
                else -> -0.3f
            }
        }
        return score
    }

    private suspend fun queryOpenLyricsOvh(title: String, artist: String): String? {
        return try {
            val url = "https://api.lyrics.ovh/v1/${urlEncodeParam(artist)}/${urlEncodeParam(title)}"
            val jsonStr = PlatformHttpClient.get(url, headers) ?: return null
            val root = MiniJson.parse(jsonStr) as? JsonElement.JsonObject ?: return null
            val lyrics = root.getString("lyrics")
            if (!lyrics.isNullOrBlank()) lyrics.trim() else null
        } catch (_: Throwable) {
            null
        }
    }

    private fun evaluateCompleteness(lineCount: Int, durationSeconds: Int): LyricsCompleteness {
        return when {
            lineCount <= 0 -> LyricsCompleteness.UNAVAILABLE
            lineCount <= 4 && (durationSeconds == 0 || durationSeconds > 45) -> LyricsCompleteness.PARTIAL
            else -> LyricsCompleteness.COMPLETE
        }
    }

    private fun countLines(text: String): Int {
        return text.lines().map { it.trim() }.count { it.isNotBlank() }
    }

    private fun hasSpeedModifier(rawTitle: String): Boolean {
        return Regex("""(?i)\b(?:slowed|super\s+slowed|ultra\s+slowed|over\s+slowed|sped\s*up|speed\s*up|nightcore)\b""").containsMatchIn(rawTitle)
    }

    private fun normalizeAlbumTag(album: String?): String {
        val a = album?.trim().orEmpty()
        if (a.isBlank()) return ""
        val lower = a.lowercase()
        if (lower in setOf("unknown album", "<unknown>", "quick share", "music", "download", "downloads", "whatsapp audio", "audio", "seal")) {
            return ""
        }
        return a
    }

    private fun buildNormalizedTitleQueries(raw: String): List<String> {
        val queries = mutableListOf<String>()
        val core = normalizeTitleForQuery(raw)
        if (core.isNotBlank()) queries.add(core)

        // Variant without ANY parentheses/brackets (e.g. "Hana (花)" -> "Hana", "Track (1)" -> "Track")
        val noParens = core.replace(Regex("""\s*[\(\[].*?[\)\]]"""), "").replace(Regex("""\s+"""), " ").trim()
        if (noParens.isNotBlank() && noParens !in queries) queries.add(noParens)

        // Exact cleaned title without only bitrate/extension clutter if different
        val softClean = raw.trim()
            .replace(Regex("""\.(?:mp3|flac|wav|m4a|ogg|aac|opus)\b""", RegexOption.IGNORE_CASE), "")
            .replace("_", " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
        if (softClean.isNotBlank() && softClean !in queries && !softClean.equals(raw.trim()) || queries.isEmpty()) {
            if (softClean.isNotBlank() && softClean !in queries) queries.add(softClean)
        }
        return queries
    }

    private fun buildNormalizedArtistCandidates(rawArtist: String): List<String> {
        val cleaned = rawArtist.trim()
            .replace(Regex("""[\(\[]\s*\d{2,3}k(?:bps)?\b[^()\[\]]*[\)\]]""", RegexOption.IGNORE_CASE), "")
            .replace("_", " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
        if (cleaned.isBlank() || cleaned.equals("<unknown>", true) || cleaned.equals("unknown artist", true)) {
            return emptyList()
        }
        val list = mutableListOf<String>()
        val primary = cleaned
            .split(Regex("""\s*(?:ft\.?|feat\.?|&|,|/|•|\bwith\b|\bx\b)\s*""", RegexOption.IGNORE_CASE))
            .firstOrNull()
            ?.trim()
            .orEmpty()
        if (primary.isNotBlank()) list.add(primary)
        if (cleaned !in list) list.add(cleaned)
        return list
    }

    private fun isStrictIdentityMatch(
        targetTitle: String,
        targetArtist: String,
        candidateTitle: String,
        candidateArtist: String,
        targetDurationSec: Int,
        candidateDurationSec: Int,
        allowSpeedDurationShift: Boolean
    ): Boolean {
        if (candidateTitle.isBlank() || candidateArtist.isBlank()) return false

        // Duration guard when both durations are valid (wider allowance for slowed/sped-up versions)
        if (targetDurationSec > 0 && candidateDurationSec > 0) {
            val diff = abs(targetDurationSec - candidateDurationSec)
            val maxAllowedDiff = if (allowSpeedDurationShift) (targetDurationSec * 0.45f).toInt().coerceAtLeast(35) else 28
            if (diff > maxAllowedDiff) return false
        }

        val tT = normalizeText(normalizeTitleForQuery(targetTitle).ifBlank { targetTitle })
        val cT = normalizeText(normalizeTitleForQuery(candidateTitle).ifBlank { candidateTitle })
        if (tT.length < 2 || cT.length < 2) return false

        val titleRatio = minOf(tT.length, cT.length).toFloat() / maxOf(tT.length, cT.length).toFloat()
        val titleMatch = tT == cT ||
            ((tT.contains(cT) || cT.contains(tT)) && titleRatio >= 0.65f) ||
            tokenOverlapRatio(targetTitle, candidateTitle) >= 0.70f

        if (!titleMatch) return false

        val tArtists = buildNormalizedArtistCandidates(targetArtist).map { normalizeText(it) }.filter { it.length >= 2 }
        val cArtists = buildNormalizedArtistCandidates(candidateArtist).map { normalizeText(it) }.filter { it.length >= 2 }
        val fullTA = normalizeText(targetArtist)
        val fullCA = normalizeText(candidateArtist)

        val artistMatch = (fullTA == fullCA && fullTA.isNotBlank()) ||
            tArtists.any { ta ->
                cArtists.any { ca ->
                    val r = minOf(ta.length, ca.length).toFloat() / maxOf(ta.length, ca.length).toFloat()
                    ta == ca || ((ta.contains(ca) || ca.contains(ta)) && r >= 0.65f)
                }
            }

        return artistMatch
    }

    private fun tokenOverlapRatio(s1: String, s2: String): Float {
        val w1 = s1.lowercase().split(Regex("""[^\p{L}\p{N}]+""")).filter { it.length >= 2 }.toSet()
        val w2 = s2.lowercase().split(Regex("""[^\p{L}\p{N}]+""")).filter { it.length >= 2 }.toSet()
        if (w1.isEmpty() || w2.isEmpty()) return 0f
        return w1.intersect(w2).size.toFloat() / w1.union(w2).size.toFloat()
    }

    private fun normalizeText(text: String): String {
        return text.lowercase()
            .replace(Regex("""\s*[\(\[].*?[\)\]]"""), "")
            .filter { it.isLetterOrDigit() }
    }

    override suspend fun searchTrack(
        title: String,
        artist: String?,
        album: String?,
        durationSeconds: Int
    ): List<CandidateMetadata> {
        if (artist.isNullOrBlank()) return emptyList()
        val lyrics = fetchLyrics(title, artist, album, durationSeconds) ?: return emptyList()

        return listOf(
            CandidateMetadata(
                title = lyrics.trackName,
                artist = lyrics.artistName,
                album = lyrics.albumName ?: album ?: "Single",
                year = 2024,
                genre = "Music",
                trackNumber = 1,
                durationSeconds = lyrics.duration,
                confidence = 0.90f,
                providerSource = lyrics.providerSource,
                syncedLyrics = lyrics.syncedLyrics,
                plainLyrics = lyrics.plainLyrics,
                lyricsCompleteness = lyrics.completeness,
                lyricsStatusText = lyrics.statusDescription,
                attemptedProviders = lyrics.attemptedProviders
            )
        )
    }

    override suspend fun getArtworkUrl(album: String, artist: String): String? = null

    override suspend fun getArtistInfo(artistName: String): ArtistBioInfo? = null

    companion object {
        /**
         * Normalizes song title before lyrics lookup, stripping noise tags like (Slowed),
         * (Sped Up), (Official Audio), (From "..."), bitrates, and extra punctuation
         * without ever querying modifier words by themselves.
         */
        fun normalizeTitleForQuery(raw: String): String {
            var s = raw.trim()
            s = s.replace(Regex("""\.(?:mp3|flac|wav|m4a|ogg|aac|opus)\b""", RegexOption.IGNORE_CASE), "")
            s = s.replace(Regex("""\[[A-Za-z0-9_-]{11}\]\s*$"""), "")
            s = s.replace(Regex("""[\(\[]\s*\d{2,3}k(?:bps)?\b[^()\[\]]*[\)\]]""", RegexOption.IGNORE_CASE), "")
            s = s.replace(Regex("""[\(\[]\s*from\s+["'“”]?.*?["'“”]?\s*[\)\]]""", RegexOption.IGNORE_CASE), "")
            s = s.replace(Regex("""\s*-\s*from\s+["'“”]?.*?["'“”]?$""", RegexOption.IGNORE_CASE), "")
            s = s.replace(
                Regex("""[\(\[]\s*[^()\[\]]*?\b(?:ultra\s+slowed|super\s+slowed|over\s+slowed|slowed\s*(?:\+|and|&)?\s*reverb(?:ed)?|slowed\s+down|slowed|slow\s*\+\s*reverb|reverb(?:ed)?|sped\s*up|speed\s*up|nightcore|official\s+(?:audio|video|music\s+video|lyric\s+video)|lyrics?|visualizer|audio|video|hd|hq|4k|feat\.?[^()\[\]]*|ft\.?[^()\[\]]*|remaster(?:ed)?[^()\[\]]*)\b[^()\[\]]*[\)\]]""", RegexOption.IGNORE_CASE),
                ""
            )
            s = s.replace(Regex("""\s*[-–—]?\s*\b(?:ultra\s+slowed|super\s+slowed|over\s+slowed|slowed(?:\s*(?:\+|and|&)\s*reverb(?:ed)?)?|sped\s*up|speed\s*up|nightcore)\b\s*$""", RegexOption.IGNORE_CASE), "")
            s = s.replace(Regex("""[\p{So}\p{Cn}]"""), "")
            s = s.replace("_", " ").replace(Regex("""\s+"""), " ").trim().trim('-', '–', '—', ',')
            return s
        }
    }
}
