package com.echo.musicplayer.core

import com.echo.musicplayer.domain.model.DownloadState
import com.echo.musicplayer.domain.model.PlaybackSource
import com.echo.musicplayer.domain.model.TrackItem
import com.echo.musicplayer.domain.model.toTrackItem
import com.echo.musicplayer.model.Track
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class IndependentArchitectureTests {

    @Test
    fun appResultMappingAndCallbacksBehaveCleanly() {
        val success: AppResult<Int> = AppResult.Success(21)
        val mapped = success.map { it * 2 }.mapResult { "val=$it" }
        assertEquals("val=42", mapped.getOrNull())

        var callbackHit = false
        mapped.onSuccess { callbackHit = it == "val=42" }
        assertTrue(callbackHit)

        val err: AppResult<Int> = AppResult.Error(NetworkError.Offline)
        assertTrue(err.isError)
        assertFalse(err.isSuccess)
        assertEquals(null, err.map { it + 1 }.getOrNull())
    }

    @Test
    fun apiRateLimiterEnforcesMinimumIntervalBetweenSequentialCalls() = runTest {
        val limiter = ApiRateLimiter(
            minIntervalMs = 150L,
            nowMs = { testScheduler.currentTime }
        )
        val timestamps = mutableListOf<Long>()
        limiter.throttle { timestamps.add(testScheduler.currentTime) }
        limiter.throttle { timestamps.add(testScheduler.currentTime) }
        assertEquals(2, timestamps.size)
        val gapMs = timestamps[1] - timestamps[0]
        assertTrue(gapMs >= 150L, "Expected rate-limiter gap >= 150ms, got ${gapMs}ms")
    }

    @Test
    fun trackItemAndLegacyTrackRoundTripPreservesSourceAndFields() {
        val authorizedOnline = TrackItem(
            id = "mb_rec_123",
            title = "Midnight Horizon",
            artist = "Graphene Artist",
            album = "Zero Signals",
            durationMs = 215_000L,
            releaseYear = 2025,
            genre = "Electronic",
            artworkUrl = "https://coverartarchive.org/release/abc/500.jpg",
            streamUrl = "https://cdn.example.org/stream/123.m4a",
            mimeType = "audio/mp4",
            bitrateKbps = 256,
            playbackSource = PlaybackSource.AUTHORIZED_ONLINE,
            isFavorite = true
        )

        val legacy = authorizedOnline.toLegacyTrack()
        assertEquals("Midnight Horizon", legacy.title)
        assertEquals("https://cdn.example.org/stream/123.m4a", legacy.contentUri)
        assertEquals("https://coverartarchive.org/release/abc/500.jpg", legacy.artworkUri)
        assertTrue(legacy.isFavorite)

        val backToDomain = legacy.toTrackItem()
        assertEquals(PlaybackSource.AUTHORIZED_ONLINE, backToDomain.playbackSource)
        assertEquals(215_000L, backToDomain.durationMs)
    }

    @Test
    fun downloadProgressPercentClampsBetweenZeroAndHundred() {
        assertEquals(0, DownloadState.Downloading(0L, 100L, -0.2f).progressPercent)
        assertEquals(57, DownloadState.Downloading(57L, 100L, 0.574f).progressPercent)
        assertEquals(100, DownloadState.Downloading(120L, 100L, 1.3f).progressPercent)
    }

    @Test
    fun legacyTrackIdentifiesLocalVsDownloadedSources() {
        val localTrack = Track(
            id = "ms_42",
            title = "Local Track",
            artist = "Artist",
            album = "Album",
            durationSeconds = 180,
            filePath = "/storage/emulated/0/Music/song.flac",
            contentUri = "content://media/external/audio/media/42"
        )
        assertEquals(PlaybackSource.LOCAL, localTrack.toTrackItem().playbackSource)

        val downloadedTrack = localTrack.copy(
            id = "dl_99",
            filePath = "/data/user/0/com.echo.musicplayer.zero/files/saved_songs/dl_99.m4a"
        )
        assertEquals(PlaybackSource.DOWNLOADED, downloadedTrack.toTrackItem().playbackSource)
    }
}
