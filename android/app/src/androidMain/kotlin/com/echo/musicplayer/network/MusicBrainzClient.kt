package com.echo.musicplayer.network

import com.echo.musicplayer.core.ApiRateLimiter
import com.echo.musicplayer.core.AppResult
import com.echo.musicplayer.core.NetworkError
import com.echo.musicplayer.network.api.MusicBrainzApi
import com.echo.musicplayer.network.dto.MusicBrainzArtistDto
import com.echo.musicplayer.network.dto.MusicBrainzArtistSearchResponse
import com.echo.musicplayer.network.dto.MusicBrainzRecordingDto
import com.echo.musicplayer.network.dto.MusicBrainzRecordingSearchResponse
import com.echo.musicplayer.network.dto.MusicBrainzReleaseSearchDto
import com.echo.musicplayer.network.dto.MusicBrainzReleaseSearchResponse
import kotlinx.coroutines.delay

/**
 * Compliant MusicBrainz WS/2 search and lookup client enforcing:
 * - Strict 1 request/second rate-limiter queue via [ApiRateLimiter]
 * - Custom contactable User-Agent (GrapheneZero/1.0)
 * - fmt=json on all requests
 * - Exponential backoff retry on HTTP 503 / 429 throttling responses
 */
class MusicBrainzClient(
    private val api: MusicBrainzApi,
    private val rateLimiter: ApiRateLimiter
) {
    companion object {
        private const val MAX_THROTTLE_RETRIES = 3
        private const val BASE_BACKOFF_MS = 1_200L
    }

    suspend fun searchRecordings(
        query: String,
        limit: Int = 20,
        offset: Int = 0
    ): AppResult<MusicBrainzRecordingSearchResponse> = executeWithRateLimitAndBackoff {
        api.searchRecordings(
            query = query,
            format = "json",
            limit = limit.coerceIn(1, 50),
            offset = offset.coerceAtLeast(0)
        )
    }

    suspend fun lookupRecording(mbid: String): AppResult<MusicBrainzRecordingDto> =
        executeWithRateLimitAndBackoff {
            api.lookupRecording(mbid = mbid.trim(), format = "json")
        }

    suspend fun searchArtists(
        query: String,
        limit: Int = 20,
        offset: Int = 0
    ): AppResult<MusicBrainzArtistSearchResponse> = executeWithRateLimitAndBackoff {
        api.searchArtists(
            query = query,
            format = "json",
            limit = limit.coerceIn(1, 50),
            offset = offset.coerceAtLeast(0)
        )
    }

    suspend fun lookupArtist(mbid: String): AppResult<MusicBrainzArtistDto> =
        executeWithRateLimitAndBackoff {
            api.lookupArtist(mbid = mbid.trim(), format = "json")
        }

    suspend fun searchReleases(
        query: String,
        limit: Int = 20,
        offset: Int = 0
    ): AppResult<MusicBrainzReleaseSearchResponse> = executeWithRateLimitAndBackoff {
        api.searchReleases(
            query = query,
            format = "json",
            limit = limit.coerceIn(1, 50),
            offset = offset.coerceAtLeast(0)
        )
    }

    suspend fun lookupRelease(mbid: String): AppResult<MusicBrainzReleaseSearchDto> =
        executeWithRateLimitAndBackoff {
            api.lookupRelease(mbid = mbid.trim(), format = "json")
        }

    private suspend fun <T> executeWithRateLimitAndBackoff(block: suspend () -> T): AppResult<T> {
        var attempt = 0
        var backoffMs = BASE_BACKOFF_MS
        while (true) {
            val result = executeSafeApiCall {
                rateLimiter.throttle { block() }
            }
            if (result is AppResult.Error && result.error is NetworkError.RateLimited && attempt < MAX_THROTTLE_RETRIES) {
                val retryAfterMs = result.error.retryAfterSeconds?.times(1_000L)
                val waitMs = (retryAfterMs ?: backoffMs).coerceIn(1_000L, 12_000L)
                delay(waitMs)
                backoffMs *= 2
                attempt++
                continue
            }
            return result
        }
    }
}
