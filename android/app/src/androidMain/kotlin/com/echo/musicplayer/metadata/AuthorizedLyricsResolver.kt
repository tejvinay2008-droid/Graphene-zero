package com.echo.musicplayer.metadata

import com.echo.musicplayer.core.AppResult
import com.echo.musicplayer.domain.model.LyricsMatch
import com.echo.musicplayer.lyrics.model.LyricsCompleteness
import com.echo.musicplayer.network.api.LrclibApi
import com.echo.musicplayer.network.executeSafeApiCall
import kotlin.math.abs

/**
 * Authorized open lyrics resolver backed by LRCLIB API.
 * Strictly validates track/duration alignment and reports COMPLETE vs PARTIAL lyrics.
 */
class AuthorizedLyricsResolver(
    private val lrclibApi: LrclibApi
) {
    suspend fun resolveLyrics(
        title: String,
        artist: String,
        album: String? = null,
        durationSeconds: Int = 0
    ): AppResult<LyricsMatch?> {
        val cleanTitle = title.trim()
        val cleanArtist = artist.trim()
        if (cleanTitle.isEmpty() || cleanArtist.isEmpty()) {
            return AppResult.Success(null)
        }

        val directResult = executeSafeApiCall {
            lrclibApi.getTrackLyrics(
                trackName = cleanTitle,
                artistName = cleanArtist,
                albumName = album?.trim()?.takeIf { it.isNotEmpty() },
                durationSeconds = durationSeconds.takeIf { it > 0 }
            )
        }

        val candidate = when (directResult) {
            is AppResult.Success -> directResult.data
            is AppResult.Error -> {
                val searchRes = executeSafeApiCall {
                    lrclibApi.searchLyrics("$cleanTitle $cleanArtist")
                }
                if (searchRes is AppResult.Error) {
                    return searchRes
                }
                searchRes.getOrNull()?.firstOrNull { dto ->
                    val dtoDuration = dto.duration?.toInt() ?: 0
                    val durationOk = durationSeconds <= 0 || dtoDuration <= 0 || abs(dtoDuration - durationSeconds) <= 12
                    durationOk && (!dto.syncedLyrics.isNullOrBlank() || !dto.plainLyrics.isNullOrBlank())
                }
            }
            AppResult.Loading -> null
        } ?: return AppResult.Success(null)

        val synced = candidate.syncedLyrics?.trim()?.takeIf { it.isNotEmpty() }
        val plain = candidate.plainLyrics?.trim()?.takeIf { it.isNotEmpty() }
        if (synced == null && plain == null) {
            return AppResult.Success(null)
        }

        val completeness = if (synced != null && plain != null) {
            LyricsCompleteness.COMPLETE
        } else {
            LyricsCompleteness.PARTIAL
        }

        return AppResult.Success(
            LyricsMatch(
                trackTitle = candidate.trackName.ifBlank { cleanTitle },
                artistName = candidate.artistName.ifBlank { cleanArtist },
                albumName = candidate.albumName,
                durationSeconds = candidate.duration?.toInt() ?: durationSeconds,
                syncedLrc = synced,
                plainText = plain,
                sourceProvider = "LRCLIB",
                completeness = completeness
            )
        )
    }
}
