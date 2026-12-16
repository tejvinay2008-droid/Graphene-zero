package com.echo.musicplayer.music.playback

import com.echo.musicplayer.di.FallbackGraphenePlaybackController
import com.echo.musicplayer.music.domain.OnlineTrack
import com.echo.musicplayer.music.domain.ProviderSource
import com.echo.musicplayer.playback.EchoPlaybackManager
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PlayableTrackPlaybackTests {

    private fun sampleOnlineTrack(
        id: String = "trk-100",
        isFullTrackStreamAllowed: Boolean = true,
        streamUrl: String = "https://cdn.example.org/tracks/100.mp3"
    ) = OnlineTrack(
        id = id,
        provider = ProviderSource.AUDIUS,
        title = "Signal Horizon",
        artistName = "Graphene Ensemble",
        albumName = "Phase Three",
        artworkUrl = "https://cdn.example.org/art/100.jpg",
        durationMs = 200_000L,
        isFullTrackStreamAllowed = isFullTrackStreamAllowed,
        streamUrl = streamUrl,
        isDownloadAuthorized = true,
        downloadUrl = streamUrl,
        licenseLabel = "CC BY 4.0"
    )

    @Test
    fun onlineTrackConvertsToPlayableTrackOnlyWhenFullTrackStreamAllowed() {
        val allowed = sampleOnlineTrack(isFullTrackStreamAllowed = true).toPlayableTrack()
        assertEquals(PlayableSourceType.AUTHORIZED_ONLINE, allowed.sourceType)
        assertTrue(allowed.isFullTrackStreamAllowed)
        assertEquals("https://cdn.example.org/tracks/100.mp3", allowed.resolvedMediaUri)

        val previewOnly = sampleOnlineTrack(
            id = "preview-1",
            isFullTrackStreamAllowed = false,
            streamUrl = "https://cdn.example.org/previews/30s.mp3"
        ).toPlayableTrack()
        assertFalse(previewOnly.isFullTrackStreamAllowed)
        assertEquals("", previewOnly.streamUrl)
        assertEquals("", previewOnly.resolvedMediaUri)
    }

    @Test
    fun playbackUiStateComputesBoundedBufferedPercent() {
        val state = PlaybackUiState(
            bufferedPositionMs = 150_000L,
            durationMs = 200_000L
        )
        assertEquals(75, state.bufferedPercent)

        val overBuffered = PlaybackUiState(
            bufferedPositionMs = 250_000L,
            durationMs = 200_000L
        )
        assertEquals(100, overBuffered.bufferedPercent)

        val unknownDuration = PlaybackUiState(
            bufferedPositionMs = 10_000L,
            durationMs = 0L
        )
        assertEquals(0, unknownDuration.bufferedPercent)
    }

    @Test
    fun playbackControllerRefusesPreviewOnlyTrackAndSupportsQueueMutations() {
        val controller = FallbackGraphenePlaybackController(EchoPlaybackManager.instance)

        val previewTrack = sampleOnlineTrack(id = "preview-only", isFullTrackStreamAllowed = false)
        controller.playOnlineTrack(previewTrack)
        assertNull(controller.currentTrack.value)
        assertNotNull(controller.playbackError.value)
        assertNotNull(controller.playbackUiState.value.errorMessage)

        val fullTrack1 = sampleOnlineTrack(id = "full-1", isFullTrackStreamAllowed = true)
        val fullTrack2 = sampleOnlineTrack(id = "full-2", isFullTrackStreamAllowed = true)
        controller.playOnlineTrack(fullTrack1)
        assertNull(controller.playbackError.value)
        assertEquals(fullTrack1.stableCompositeId, controller.currentTrack.value?.id)
        assertEquals(1, controller.queue.value.size)

        controller.addToQueue(fullTrack2.toPlayableTrack())
        assertEquals(2, controller.queue.value.size)
        assertTrue(controller.queue.value.any { it.id == fullTrack2.stableCompositeId })

        controller.removeFromQueue(fullTrack2.stableCompositeId)
        assertEquals(1, controller.queue.value.size)
        assertFalse(controller.queue.value.any { it.id == fullTrack2.stableCompositeId })
        controller.stop()
    }
}
