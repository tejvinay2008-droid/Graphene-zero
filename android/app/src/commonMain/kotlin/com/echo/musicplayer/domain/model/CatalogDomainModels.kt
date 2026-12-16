package com.echo.musicplayer.domain.model

import com.echo.musicplayer.lyrics.model.LyricsCompleteness
import com.echo.musicplayer.model.Track
import com.echo.musicplayer.model.formatSeconds

/**
 * Distinguishes the origin and resolution policy for any playable audio item.
 */
enum class PlaybackSource {
    LOCAL,
    DOWNLOADED,
    AUTHORIZED_ONLINE
}

/**
 * Clean domain track representation independent of Android MediaStore or UI models.
 */
data class TrackItem(
    val id: String,
    val title: String,
    val artist: String,
    val album: String = "",
    val durationMs: Long = 0L,
    val trackNumber: Int = 0,
    val releaseYear: Int = 0,
    val genre: String = "",
    val artworkUrl: String = "",
    val localPath: String = "",
    val contentUri: String = "",
    val streamUrl: String = "",
    val mimeType: String = "audio/*",
    val bitrateKbps: Int = 0,
    val musicBrainzRecordingId: String = "",
    val musicBrainzReleaseId: String = "",
    val playbackSource: PlaybackSource = PlaybackSource.LOCAL,
    val isExplicit: Boolean = false,
    val isFavorite: Boolean = false,
    val legacyTrackId: String? = null,
    val artistBrowseId: String = ""
) {
    val durationSeconds: Int
        get() = (durationMs / 1000L).toInt().coerceAtLeast(0)

    val durationFormatted: String
        get() = if (durationSeconds > 0) formatSeconds(durationSeconds) else "--:--"

    val playableUri: String
        get() = when {
            contentUri.isNotBlank() -> contentUri
            localPath.isNotBlank() -> localPath
            else -> streamUrl
        }

    fun toLegacyTrack(): Track {
        val resolvedFormat = when {
            bitrateKbps > 0 && mimeType.contains("flac", ignoreCase = true) -> "FLAC"
            bitrateKbps > 0 -> "${mimeType.substringAfter('/').uppercase()} ${bitrateKbps}kbps"
            mimeType.isNotBlank() && mimeType != "audio/*" -> mimeType.substringAfter('/').uppercase()
            else -> "Audio"
        }
        return Track(
            id = legacyTrackId ?: id,
            title = title,
            artist = artist.ifBlank { "Unknown Artist" },
            album = album,
            durationSeconds = durationSeconds.coerceAtLeast(1),
            audioFormat = resolvedFormat,
            filePath = localPath,
            isFavorite = isFavorite,
            isExplicit = isExplicit,
            artworkType = when (playbackSource) {
                PlaybackSource.AUTHORIZED_ONLINE -> "online"
                PlaybackSource.DOWNLOADED -> "downloaded"
                PlaybackSource.LOCAL -> ""
            },
            contentUri = playableUri,
            trackNumber = trackNumber,
            year = releaseYear,
            mimeType = mimeType,
            artworkUri = artworkUrl,
            genre = genre,
            artistBrowseId = artistBrowseId
        )
    }
}

fun Track.toTrackItem(overrideSource: PlaybackSource? = null): TrackItem {
    val inferredSource = overrideSource ?: when {
        contentUri.startsWith("http://") ||
            contentUri.startsWith("https://") ||
            contentUri.startsWith("graphene-stream://") ||
            artworkType == "online" -> PlaybackSource.AUTHORIZED_ONLINE
        artworkType == "downloaded" || id.startsWith("dl_") || filePath.contains("/saved_songs/") || filePath.contains("/Graphene") -> PlaybackSource.DOWNLOADED
        else -> PlaybackSource.LOCAL
    }
    return TrackItem(
        id = id,
        title = title,
        artist = artist,
        album = album,
        durationMs = durationSeconds.toLong() * 1000L,
        trackNumber = trackNumber,
        releaseYear = year,
        genre = genre,
        artworkUrl = artworkUri,
        localPath = filePath,
        contentUri = contentUri,
        streamUrl = if (inferredSource == PlaybackSource.AUTHORIZED_ONLINE) contentUri else "",
        mimeType = mimeType,
        playbackSource = inferredSource,
        isExplicit = isExplicit,
        isFavorite = isFavorite,
        legacyTrackId = id,
        artistBrowseId = artistBrowseId
    )
}

data class ArtistItem(
    val id: String,
    val name: String,
    val genre: String = "",
    val bio: String = "",
    val artworkUrl: String = "",
    val musicBrainzArtistId: String = "",
    val trackCount: Int = 0
)

data class AlbumItem(
    val id: String,
    val title: String,
    val artist: String,
    val releaseYear: Int = 0,
    val trackCount: Int = 0,
    val artworkUrl: String = "",
    val musicBrainzReleaseId: String = "",
    val trackIds: List<String> = emptyList()
)

data class PlaylistItem(
    val id: String,
    val title: String,
    val description: String = "",
    val trackIds: List<String> = emptyList(),
    val isFavoritesList: Boolean = false,
    val isUserCreated: Boolean = true,
    val createdAtMs: Long = 0L,
    val updatedAtMs: Long = 0L
)

/**
 * Download lifecycle state for queued, resumable, completed, paused, or failed track downloads.
 */
sealed interface DownloadState {
    data object Idle : DownloadState
    data object Queued : DownloadState
    data class Downloading(
        val downloadedBytes: Long,
        val totalBytes: Long,
        val progress: Float
    ) : DownloadState {
        val progressPercent: Int
            get() = (progress * 100f).toInt().coerceIn(0, 100)
    }
    data class Paused(
        val downloadedBytes: Long,
        val totalBytes: Long
    ) : DownloadState
    data class Completed(
        val localPath: String,
        val contentUri: String
    ) : DownloadState
    data class Failed(
        val message: String,
        val retryable: Boolean = true
    ) : DownloadState
    data object Cancelled : DownloadState
}

enum class DownloadStorageMode {
    PUBLIC_MUSIC_DIRECTORY,
    APP_PRIVATE_ONLY
}

data class DownloadTask(
    val trackId: String,
    val title: String,
    val artist: String,
    val album: String = "",
    val sourceUrl: String,
    val destinationFileName: String,
    val mimeType: String = "audio/mpeg",
    val artworkUrl: String = "",
    val durationMs: Long = 0L,
    val releaseYear: Int = 0,
    val genre: String = "",
    val state: DownloadState = DownloadState.Idle,
    val localPath: String = "",
    val contentUri: String = "",
    val storageMode: DownloadStorageMode = DownloadStorageMode.PUBLIC_MUSIC_DIRECTORY,
    val metadataTagged: Boolean = false,
    val createdAtMs: Long = 0L,
    val updatedAtMs: Long = 0L,
    val attemptCount: Int = 0,
    val supportsRangeResume: Boolean = false
)

data class MetadataResolveRequest(
    val title: String,
    val artist: String? = null,
    val album: String? = null,
    val durationSeconds: Int = 0,
    val existingArtworkUrl: String? = null
)

data class LyricsMatch(
    val trackTitle: String,
    val artistName: String,
    val albumName: String? = null,
    val durationSeconds: Int = 0,
    val syncedLrc: String? = null,
    val plainText: String? = null,
    val sourceProvider: String = "LRCLIB",
    val completeness: LyricsCompleteness = LyricsCompleteness.UNAVAILABLE
)

enum class SearchScope {
    LOCAL,
    ONLINE
}

data class SearchHistoryRecord(
    val id: Long = 0L,
    val query: String,
    val scope: SearchScope = SearchScope.ONLINE,
    val resultCount: Int = 0,
    val searchedAtMs: Long = 0L
)
