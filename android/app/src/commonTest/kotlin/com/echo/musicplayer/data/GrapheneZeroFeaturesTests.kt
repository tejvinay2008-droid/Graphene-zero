package com.echo.musicplayer.data

import com.echo.musicplayer.model.HistoryItem
import com.echo.musicplayer.model.Track
import com.echo.musicplayer.music.domain.OnlineArtist
import com.echo.musicplayer.music.domain.ProviderSource
import com.echo.musicplayer.music.download.AudioFormat
import com.echo.musicplayer.music.download.DownloadStatus
import com.echo.musicplayer.music.download.DownloadedTrackRecord
import com.echo.musicplayer.music.download.PLAYLIST_DOWNLOAD_ID
import com.echo.musicplayer.music.download.findMatchingDownloadRecord
import com.echo.musicplayer.music.download.isTrackDownloaded
import com.echo.musicplayer.platform.PlatformStorage
import com.echo.musicplayer.ui.components.GRAPHENE_BASELINE_ASPECT_RATIO
import com.echo.musicplayer.ui.components.computeEchoAdaptiveMetrics
import com.echo.musicplayer.ui.components.computeProportionalScale
import androidx.compose.ui.unit.dp
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class GrapheneZeroFeaturesTests {

    @BeforeTest
    @AfterTest
    fun resetTestStorage() {
        PlatformStorage.setString("echo_songs_order_v1", "")
        PlatformStorage.setString("echo_download_order_v1", "")
        PlatformStorage.setString("echo_listening_history_ids", "")
        PlatformStorage.setString("echo_online_played_tracks_v1", "")
        PlatformStorage.setString("echo_followed_artists_v1", "")
        PlatformStorage.setString("echo_download_playlist_cover_v1", "")
    }

    private fun sampleTrack(
        id: String,
        title: String = "Track $id",
        artist: String = "Artist $id",
        artworkType: String = "downloaded",
        contentUri: String = ""
    ): Track = Track(
        id = id,
        title = title,
        artist = artist,
        album = "Graphene Zero",
        durationSeconds = 180,
        audioFormat = "MP3",
        artworkType = artworkType,
        contentUri = contentUri
    )

    @Test
    fun customOrderAppliesPinnedPositionsAndAppendsNewTracks() {
        val repo = MusicRepository(enableAutoRestore = false)
        val t1 = sampleTrack("dl_1", "Alpha")
        val t2 = sampleTrack("dl_2", "Beta")
        val t3 = sampleTrack("dl_3", "Gamma")
        val t4 = sampleTrack("dl_4", "Delta")

        val reordered = repo.applyCustomOrder(listOf(t1, t2, t3, t4), listOf("dl_3", "dl_1"))
        assertEquals(listOf("dl_3", "dl_1", "dl_2", "dl_4"), reordered.map { it.id })
    }

    @Test
    fun followedOnlineArtistsManageFollowUnfollowAndStayEmptyWithoutFollows() {
        val repo = MusicRepository(enableAutoRestore = false)
        assertTrue(repo.followedArtists.value.isEmpty())
        assertTrue(repo.artists.value.isEmpty())

        val onlineArtist = OnlineArtist(
            id = "UC12345",
            provider = ProviderSource.YOUTUBE_MUSIC,
            name = "Linkin Park",
            artworkUrl = "https://example.com/lp.jpg",
            trackCount = 12
        )

        val added = repo.followOnlineArtist(onlineArtist)
        assertTrue(repo.isArtistFollowed(added.id, onlineArtist.name))
        assertTrue(repo.isArtistFollowed(artistName = "  linkin park "))
        assertEquals(1, repo.followedArtists.value.size)
        assertEquals(repo.followedArtists.value, repo.artists.value)

        // Toggling an already-followed online artist unfollows it cleanly
        val stillFollowed = repo.toggleFollowOnlineArtist(onlineArtist)
        assertFalse(stillFollowed)
        assertFalse(repo.isArtistFollowed(onlineArtist.stableCompositeId, onlineArtist.name))
        assertTrue(repo.followedArtists.value.isEmpty())
    }

    @Test
    fun reorderSongsDownloadPlaylistAndHistoryUpdateStateFlowsCleanly() {
        val repo = MusicRepository(enableAutoRestore = false)
        val t1 = sampleTrack("dl_a", "One")
        val t2 = sampleTrack("dl_b", "Two")
        val t3 = sampleTrack("dl_c", "Three")

        repo.reorderSongs(listOf(t3, t1, t2))
        assertEquals(listOf("dl_c", "dl_a", "dl_b"), repo.songsOrderIds.value)

        repo.reorderPlaylistTracks(PLAYLIST_DOWNLOAD_ID, listOf(t2, t3, t1))
        assertEquals(listOf("dl_b", "dl_c", "dl_a"), repo.downloadOrderIds.value)

        val h1 = HistoryItem("h1", t1, "Now", "Today", 1)
        val h2 = HistoryItem("h2", t2, "1m ago", "Today", 2)
        repo.reorderHistory(listOf(h2, h1))
        assertEquals(listOf("dl_b", "dl_a"), repo.history.value.map { it.track.id })
    }

    @Test
    fun downloadTrackMatcherAndDeletionStateUpdateWorkAcrossUriAndIds() {
        val rec = DownloadedTrackRecord(
            downloadId = "youtube_music:abc123",
            provider = ProviderSource.YOUTUBE_MUSIC,
            remoteTrackId = "abc123",
            originalTitle = "Nights",
            artist = "Frank Ocean",
            album = "Blonde",
            artworkUri = "",
            fileUri = "content://media/external/audio/media/4455",
            fileName = "Frank Ocean - Nights.mp3",
            mimeType = "audio/mpeg",
            audioFormat = AudioFormat.MP3,
            status = DownloadStatus.COMPLETED
        )

        val localMapped = sampleTrack(
            id = "local_4455",
            title = "Nights",
            artist = "Frank Ocean",
            contentUri = "content://media/external/audio/media/4455"
        )
        assertTrue(isTrackDownloaded(localMapped, listOf(rec)))
        assertNotNull(findMatchingDownloadRecord(localMapped, listOf(rec)))

        val dlMapped = sampleTrack(
            id = "dl_youtube_music:abc123",
            title = "Nights",
            artist = "Frank Ocean"
        )
        assertNotNull(findMatchingDownloadRecord(dlMapped, listOf(rec)))

        val repo = MusicRepository(enableAutoRestore = false)
        repo.reorderSongs(listOf(dlMapped))
        repo.reorderDownloadTracks(listOf(dlMapped))
        repo.removeDownloadedTrack(downloadId = rec.downloadId, trackId = dlMapped.id, contentUri = rec.fileUri)
        assertTrue(repo.songsOrderIds.value.isEmpty())
        assertTrue(repo.downloadOrderIds.value.isEmpty())
    }

    @Test
    fun adaptiveWindowMetricsScaleColumnsAndPaddingAcrossScreenSizes() {
        val nothingBaseline = computeProportionalScale(widthDp = 412.dp, heightDp = 915.dp)
        assertFalse(nothingBaseline.isWideViewport)
        assertEquals(1.0f, nothingBaseline.widthScale, 0.001f)
        assertEquals(1.0f, nothingBaseline.heightScale, 0.001f)
        assertEquals(1.0f, nothingBaseline.uiScale, 0.001f)

        val galaxyJ7 = computeProportionalScale(widthDp = 360.dp, heightDp = 640.dp)
        assertFalse(galaxyJ7.isWideViewport)
        assertEquals(640f / 915f, galaxyJ7.uiScale, 0.001f)

        val galaxyS9 = computeProportionalScale(widthDp = 360.dp, heightDp = 740.dp)
        assertEquals(740f / 915f, galaxyS9.uiScale, 0.001f)

        val galaxyS10 = computeProportionalScale(widthDp = 412.dp, heightDp = 869.dp)
        assertEquals(869f / 915f, galaxyS10.uiScale, 0.001f)

        val tablet = computeProportionalScale(widthDp = 800.dp, heightDp = 1280.dp)
        assertTrue(tablet.isWideViewport)
        assertEquals(1280f * GRAPHENE_BASELINE_ASPECT_RATIO, tablet.viewportWidthDp.value, 0.1f)
        assertEquals(1280f / 915f, tablet.uiScale, 0.001f)

        val phone20x9Metrics = computeEchoAdaptiveMetrics(widthDp = 412.dp, heightDp = 915.dp)
        assertEquals(2, phone20x9Metrics.gridColumns)
        assertEquals(14.dp, phone20x9Metrics.horizontalPadding)

        val tabletMetrics = computeEchoAdaptiveMetrics(widthDp = 800.dp, heightDp = 1280.dp)
        assertEquals(2, tabletMetrics.gridColumns)
    }
}
