package com.echo.musicplayer.music.library

import com.echo.musicplayer.domain.model.PlaybackSource
import com.echo.musicplayer.domain.model.TrackItem
import com.echo.musicplayer.model.Track
import com.echo.musicplayer.music.domain.ProviderSource
import com.echo.musicplayer.music.download.DownloadHelpers
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class UnifiedLibraryDeduplicatorTests {

    private fun sampleDownloadProjection(
        downloadId: String = "jamendo:101",
        fileUri: String = "content://media/external/audio/media/901",
        localFilePath: String = "",
        fileName: String = "Artist One - Signal Horizon.mp3",
        localCoverPath: String = "/files/downloaded_covers/jamendo_101.jpg"
    ) = DownloadedTrackProjection(
        downloadId = downloadId,
        provider = ProviderSource.JAMENDO,
        remoteTrackId = "101",
        originalTitle = "Signal Horizon",
        artist = "Artist One",
        album = "CC Album",
        artworkUri = "https://img.jamendo.com/400/101.jpg",
        localCoverPath = localCoverPath,
        durationMs = 200_000L,
        fileUri = fileUri,
        localFilePath = localFilePath,
        relativePath = DownloadHelpers.RELATIVE_MUSIC_PATH,
        fileName = fileName,
        mimeType = "audio/mpeg",
        audioFormat = "MP3"
    )

    @Test
    fun deduplicatesMediaStoreAndDownloadDaoByMediaIdAndContentUri() {
        val localScanned = Track(
            id = "local_901",
            title = "Signal Horizon",
            artist = "Unknown Artist",
            album = "Unknown Album",
            durationSeconds = 200,
            filePath = "/storage/emulated/0/Music/Graphene Zero/Artist One - Signal Horizon.mp3",
            isFavorite = true,
            artworkType = "local",
            contentUri = "content://media/external/audio/media/901",
            artworkUri = "content://media/external/audio/albumart/0"
        )
        val dl = sampleDownloadProjection()

        val merged = UnifiedLibraryDeduplicator.mergeAndDeduplicate(
            localTracks = listOf(localScanned),
            downloads = listOf(dl)
        )

        assertEquals(1, merged.size)
        val entry = merged.single()
        assertEquals("local_901", entry.id)
        assertEquals(LibrarySourceType.DOWNLOADED, entry.sourceType)
        assertEquals("/files/downloaded_covers/jamendo_101.jpg", entry.coverUri)
        assertEquals("Artist One", entry.legacyTrack.artist)
        assertEquals("CC Album", entry.legacyTrack.album)
        assertEquals("content://media/external/audio/media/901", entry.fileUri)
        assertTrue(entry.legacyTrack.isFavorite)
    }

    @Test
    fun deduplicatesByRelativePathAndDisplayNameWhenContentUrisDiffer() {
        val localScanned = Track(
            id = "local_555",
            title = "Signal Horizon",
            artist = "Artist One",
            album = "Graphene Zero",
            durationSeconds = 200,
            filePath = "/storage/emulated/0/Music/Graphene Zero/Artist One - Signal Horizon.mp3",
            contentUri = "content://media/external_primary/audio/media/555"
        )
        val dl = sampleDownloadProjection(
            downloadId = "audius:trk555",
            fileUri = "file:///storage/emulated/0/Music/Graphene%20Zero/Artist%20One%20-%20Signal%20Horizon.mp3",
            localFilePath = "/storage/emulated/0/Music/Graphene Zero/Artist One - Signal Horizon.mp3"
        )

        val merged = UnifiedLibraryDeduplicator.mergeAndDeduplicate(
            localTracks = listOf(localScanned),
            downloads = listOf(dl)
        )

        assertEquals(1, merged.size)
        assertEquals(LibrarySourceType.DOWNLOADED, merged.single().sourceType)
    }

    @Test
    fun deduplicatesByNormalizedTitleArtistDurationFallbackAndFiltersOnlineOverlap() {
        val localOtherPath = Track(
            id = "local_77",
            title = "Signal Horizon!",
            artist = "Artist One",
            album = "Unknown",
            durationSeconds = 201,
            filePath = "/storage/emulated/0/Music/OtherFolder/track77.mp3",
            contentUri = "content://media/external/audio/media/77"
        )
        val dl = sampleDownloadProjection(
            downloadId = "jamendo:77",
            fileUri = "content://media/external/audio/media/88",
            fileName = "Different Name.mp3"
        )
        val notYetScannedDl = sampleDownloadProjection(
            downloadId = "audius:999",
            fileUri = "content://media/external/audio/media/999",
            fileName = "Fresh Download.mp3"
        ).copy(originalTitle = "Fresh Download", artist = "Indie Producer", durationMs = 150_000L)

        val onlineDuplicate = TrackItem(
            id = "jamendo_101",
            title = "Signal Horizon",
            artist = "Artist One",
            durationMs = 200_000L,
            streamUrl = "https://cdn.example.org/stream/101.mp3",
            playbackSource = PlaybackSource.AUTHORIZED_ONLINE
        )
        val onlineDistinct = TrackItem(
            id = "audius_online_2",
            title = "Live Stream Only",
            artist = "Remote Band",
            durationMs = 180_000L,
            streamUrl = "https://cdn.example.org/stream/2.mp3",
            playbackSource = PlaybackSource.AUTHORIZED_ONLINE
        )

        val merged = UnifiedLibraryDeduplicator.mergeAndDeduplicate(
            localTracks = listOf(localOtherPath),
            downloads = listOf(dl, notYetScannedDl),
            activeOnlineTracks = listOf(onlineDuplicate, onlineDistinct)
        )

        assertEquals(3, merged.size)
        assertEquals(LibrarySourceType.DOWNLOADED, merged[0].sourceType)
        assertEquals(LibrarySourceType.DOWNLOADED, merged[1].sourceType)
        assertEquals("local_999", merged[1].id)
        assertEquals("content://media/external/audio/media/999", merged[1].fileUri)
        assertEquals(LibrarySourceType.ONLINE_ONLY, merged[2].sourceType)
    }
}
