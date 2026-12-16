package com.echo.musicplayer.ai.provider

import com.echo.musicplayer.ai.model.ArtistBioInfo
import com.echo.musicplayer.ai.model.CandidateMetadata
import com.echo.musicplayer.ai.network.PlatformHttpClient
import com.echo.musicplayer.ai.util.MiniJson

/**
 * Pure Kotlin Multiplatform URL encoder for query strings.
 */
fun urlEncodeParam(value: String): String {
    val allowed = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789-_.~"
    val sb = StringBuilder()
    for (ch in value) {
        if (ch in allowed) {
            sb.append(ch)
        } else if (ch == ' ') {
            sb.append("%20")
        } else {
            val bytes = ch.toString().encodeToByteArray()
            for (b in bytes) {
                sb.append('%')
                val hex = (b.toInt() and 0xFF).toString(16).uppercase()
                if (hex.length == 1) sb.append('0')
                sb.append(hex)
            }
        }
    }
    return sb.toString()
}

/**
 * Live MusicBrainz & Cover Art Archive Provider.
 * Connects to open MusicBrainz Web Service v2 and Cover Art Archive APIs.
 * Supports recording lookups, release MBID matching, and front cover art retrieval.
 */
class MusicBrainzProvider(
    private val lrclibProvider: LrclibLyricsProvider = LrclibLyricsProvider()
) : MusicMetadataProvider {
    override val id: String = "musicbrainz_open"
    override val displayName: String = "MusicBrainz & Cover Art Archive"
    override val isOfflineCapable: Boolean = false
    override val requiresApiKey: Boolean = false
    override val apiCost: String = "Free Open Database (CC0 / ODbL)"
    override val documentationUrl: String = "https://musicbrainz.org/doc/MusicBrainz_API"

    private val headers = mapOf(
        "User-Agent" to "EchoMusicPlayer/1.0.0 ( contact@echo-player.org )",
        "Accept" to "application/json"
    )

    override suspend fun searchTrack(
        title: String,
        artist: String?,
        album: String?,
        durationSeconds: Int
    ): List<CandidateMetadata> {
        val cleanTitle = cleanTrackQuery(title)
        val cleanArtist = artist?.trim()?.takeIf { it.isNotBlank() && !it.equals("Unknown Artist", ignoreCase = true) }

        // Construct MusicBrainz query string
        val queryBuilder = StringBuilder("recording:\"").append(cleanTitle).append("\"")
        if (cleanArtist != null) {
            queryBuilder.append(" AND artist:\"").append(cleanArtist).append("\"")
        }
        val encodedQuery = urlEncodeParam(queryBuilder.toString())
        val url = "https://musicbrainz.org/ws/2/recording/?query=$encodedQuery&fmt=json&limit=5"

        val jsonStr = PlatformHttpClient.get(url, headers) ?: return emptyList()
        val root = MiniJson.parseObject(jsonStr) ?: return emptyList()
        val recordings = root.getArray("recordings")?.mapObjects() ?: return emptyList()

        val candidates = mutableListOf<CandidateMetadata>()

        for (rec in recordings) {
            val recTitle = rec.getString("title") ?: continue
            val recDurationMs = rec.getLong("length") ?: 0L
            val recDurationSec = (recDurationMs / 1000).toInt()

            // Extract artist credit
            val artistCreditArr = rec.getArray("artist-credit")?.mapObjects()
            val recArtist = artistCreditArr?.firstOrNull()?.getString("name") ?: cleanArtist ?: "Unknown Artist"

            // Extract releases
            val releases = rec.getArray("releases")?.mapObjects() ?: emptyList()
            val firstRelease = releases.firstOrNull()
            val releaseTitle = firstRelease?.getString("title") ?: album ?: "Unknown Album"
            val releaseMbid = firstRelease?.getString("id") ?: ""
            val releaseDate = firstRelease?.getString("date") ?: ""
            val year = releaseDate.take(4).toIntOrNull() ?: 2024

            // Extract tags / genre
            val tags = rec.getArray("tags")?.mapObjects()
            val genre = tags?.firstOrNull()?.getString("name")?.replaceFirstChar { it.uppercase() } ?: "Electronic"

            // Cover Art Archive lookup if release MBID exists
            var artworkUrl = ""
            if (releaseMbid.isNotBlank()) {
                artworkUrl = getArtworkUrlByMbid(releaseMbid) ?: ""
            }

            // Also check LRCLIB for synchronized lyrics
            val lyricsResult = lrclibProvider.fetchLyrics(recTitle, recArtist, releaseTitle, recDurationSec)

            candidates.add(
                CandidateMetadata(
                    title = recTitle,
                    artist = recArtist,
                    album = releaseTitle,
                    year = year,
                    genre = genre,
                    trackNumber = 1,
                    artworkUrl = artworkUrl,
                    durationSeconds = if (recDurationSec > 0) recDurationSec else durationSeconds,
                    confidence = 0.94f,
                    providerSource = displayName,
                    releaseMbid = releaseMbid,
                    syncedLyrics = lyricsResult?.syncedLyrics,
                    plainLyrics = lyricsResult?.plainLyrics
                )
            )
        }

        return candidates
    }

    override suspend fun getArtworkUrl(album: String, artist: String): String? {
        val encodedQuery = urlEncodeParam("release:\"$album\" AND artist:\"$artist\"")
        val url = "https://musicbrainz.org/ws/2/release/?query=$encodedQuery&fmt=json&limit=1"
        val jsonStr = PlatformHttpClient.get(url, headers) ?: return null
        val root = MiniJson.parseObject(jsonStr) ?: return null
        val releases = root.getArray("releases")?.mapObjects() ?: return null
        val mbid = releases.firstOrNull()?.getString("id") ?: return null
        return getArtworkUrlByMbid(mbid)
    }

    suspend fun getArtworkUrlByMbid(mbid: String): String? {
        val caaUrl = "https://coverartarchive.org/release/$mbid"
        val caaJson = PlatformHttpClient.get(caaUrl, headers) ?: return null
        val root = MiniJson.parseObject(caaJson) ?: return null
        val images = root.getArray("images")?.mapObjects() ?: return null
        return images.firstOrNull()?.getString("image")
    }

    override suspend fun getArtistInfo(artistName: String): ArtistBioInfo? = null

    private fun cleanTrackQuery(raw: String): String {
        return raw.replace(".mp3", "", ignoreCase = true)
            .replace(".flac", "", ignoreCase = true)
            .replace(".wav", "", ignoreCase = true)
            .replace(".m4a", "", ignoreCase = true)
            .replace(Regex("^\\d{1,3}[\\s.-]+"), "")
            .replace("_", " ")
            .trim()
    }
}
