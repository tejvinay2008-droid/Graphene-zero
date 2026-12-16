package com.echo.musicplayer.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.echo.musicplayer.domain.model.DownloadState
import com.echo.musicplayer.domain.model.DownloadStorageMode
import com.echo.musicplayer.domain.model.DownloadTask
import com.echo.musicplayer.domain.model.PlaybackSource
import com.echo.musicplayer.domain.model.SearchHistoryRecord
import com.echo.musicplayer.domain.model.SearchScope
import com.echo.musicplayer.domain.model.TrackItem

@Entity(
    tableName = "downloads",
    indices = [
        Index(value = ["status"]),
        Index(value = ["updated_at_ms"])
    ]
)
data class DownloadEntity(
    @PrimaryKey
    @ColumnInfo(name = "track_id")
    val trackId: String,
    @ColumnInfo(name = "title")
    val title: String,
    @ColumnInfo(name = "artist")
    val artist: String,
    @ColumnInfo(name = "album")
    val album: String = "",
    @ColumnInfo(name = "source_url")
    val sourceUrl: String,
    @ColumnInfo(name = "destination_file_name")
    val destinationFileName: String,
    @ColumnInfo(name = "mime_type")
    val mimeType: String = "audio/mpeg",
    @ColumnInfo(name = "artwork_url")
    val artworkUrl: String = "",
    @ColumnInfo(name = "duration_ms")
    val durationMs: Long = 0L,
    @ColumnInfo(name = "release_year")
    val releaseYear: Int = 0,
    @ColumnInfo(name = "genre")
    val genre: String = "",
    @ColumnInfo(name = "storage_mode")
    val storageMode: String = DownloadStorageMode.PUBLIC_MUSIC_DIRECTORY.name,
    @ColumnInfo(name = "metadata_tagged")
    val metadataTagged: Boolean = false,
    @ColumnInfo(name = "status")
    val status: String = STATUS_IDLE,
    @ColumnInfo(name = "downloaded_bytes")
    val downloadedBytes: Long = 0L,
    @ColumnInfo(name = "total_bytes")
    val totalBytes: Long = -1L,
    @ColumnInfo(name = "progress")
    val progress: Float = 0f,
    @ColumnInfo(name = "local_path")
    val localPath: String = "",
    @ColumnInfo(name = "content_uri")
    val contentUri: String = "",
    @ColumnInfo(name = "error_message")
    val errorMessage: String? = null,
    @ColumnInfo(name = "attempt_count")
    val attemptCount: Int = 0,
    @ColumnInfo(name = "supports_range_resume")
    val supportsRangeResume: Boolean = false,
    @ColumnInfo(name = "created_at_ms")
    val createdAtMs: Long = 0L,
    @ColumnInfo(name = "updated_at_ms")
    val updatedAtMs: Long = 0L
) {
    fun toDomain(): DownloadTask {
        val state = when (status) {
            STATUS_QUEUED -> DownloadState.Queued
            STATUS_DOWNLOADING -> DownloadState.Downloading(
                downloadedBytes = downloadedBytes,
                totalBytes = totalBytes,
                progress = progress.coerceIn(0f, 1f)
            )
            STATUS_PAUSED -> DownloadState.Paused(
                downloadedBytes = downloadedBytes,
                totalBytes = totalBytes
            )
            STATUS_COMPLETED -> DownloadState.Completed(
                localPath = localPath,
                contentUri = contentUri
            )
            STATUS_FAILED -> DownloadState.Failed(
                message = errorMessage ?: "Download failed",
                retryable = true
            )
            STATUS_CANCELLED -> DownloadState.Cancelled
            else -> DownloadState.Idle
        }
        return DownloadTask(
            trackId = trackId,
            title = title,
            artist = artist,
            album = album,
            sourceUrl = sourceUrl,
            destinationFileName = destinationFileName,
            mimeType = mimeType,
            artworkUrl = artworkUrl,
            durationMs = durationMs,
            releaseYear = releaseYear,
            genre = genre,
            state = state,
            localPath = localPath,
            contentUri = contentUri,
            storageMode = runCatching { DownloadStorageMode.valueOf(storageMode) }
                .getOrDefault(DownloadStorageMode.PUBLIC_MUSIC_DIRECTORY),
            metadataTagged = metadataTagged,
            createdAtMs = createdAtMs,
            updatedAtMs = updatedAtMs,
            attemptCount = attemptCount,
            supportsRangeResume = supportsRangeResume
        )
    }

    companion object {
        const val STATUS_IDLE = "IDLE"
        const val STATUS_QUEUED = "QUEUED"
        const val STATUS_DOWNLOADING = "DOWNLOADING"
        const val STATUS_PAUSED = "PAUSED"
        const val STATUS_COMPLETED = "COMPLETED"
        const val STATUS_FAILED = "FAILED"
        const val STATUS_CANCELLED = "CANCELLED"
    }
}

@Entity(
    tableName = "search_history",
    indices = [
        Index(value = ["normalized_query", "scope"], unique = true),
        Index(value = ["searched_at_ms"])
    ]
)
data class SearchHistoryEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "id")
    val id: Long = 0L,
    @ColumnInfo(name = "query")
    val query: String,
    @ColumnInfo(name = "normalized_query")
    val normalizedQuery: String,
    @ColumnInfo(name = "scope")
    val scope: String = SearchScope.ONLINE.name,
    @ColumnInfo(name = "result_count")
    val resultCount: Int = 0,
    @ColumnInfo(name = "searched_at_ms")
    val searchedAtMs: Long = 0L
) {
    fun toDomain(): SearchHistoryRecord = SearchHistoryRecord(
        id = id,
        query = query,
        scope = runCatching { SearchScope.valueOf(scope) }.getOrDefault(SearchScope.ONLINE),
        resultCount = resultCount,
        searchedAtMs = searchedAtMs
    )
}

@Entity(
    tableName = "cached_metadata",
    indices = [
        Index(value = ["cached_at_ms"])
    ]
)
data class CachedMetadataEntity(
    @PrimaryKey
    @ColumnInfo(name = "cache_key")
    val cacheKey: String,
    @ColumnInfo(name = "title")
    val title: String,
    @ColumnInfo(name = "artist")
    val artist: String,
    @ColumnInfo(name = "album")
    val album: String = "",
    @ColumnInfo(name = "release_year")
    val releaseYear: Int = 0,
    @ColumnInfo(name = "genre")
    val genre: String = "",
    @ColumnInfo(name = "duration_ms")
    val durationMs: Long = 0L,
    @ColumnInfo(name = "artwork_url")
    val artworkUrl: String = "",
    @ColumnInfo(name = "musicbrainz_recording_id")
    val musicBrainzRecordingId: String = "",
    @ColumnInfo(name = "musicbrainz_release_id")
    val musicBrainzReleaseId: String = "",
    @ColumnInfo(name = "synced_lrc")
    val syncedLrc: String? = null,
    @ColumnInfo(name = "plain_lyrics")
    val plainLyrics: String? = null,
    @ColumnInfo(name = "lyrics_completeness")
    val lyricsCompleteness: String = "UNAVAILABLE",
    @ColumnInfo(name = "source_provider")
    val sourceProvider: String = "",
    @ColumnInfo(name = "cached_at_ms")
    val cachedAtMs: Long = 0L
)

/**
 * Tracks source provenance (LOCAL / DOWNLOADED / AUTHORIZED_ONLINE) and preserves
 * non-destructive link references to existing ECHO tracks, playlists, and favorites.
 */
@Entity(
    tableName = "track_sources",
    indices = [
        Index(value = ["playback_source"]),
        Index(value = ["legacy_track_id"]),
        Index(value = ["updated_at_ms"])
    ]
)
data class TrackSourceEntity(
    @PrimaryKey
    @ColumnInfo(name = "track_id")
    val trackId: String,
    @ColumnInfo(name = "title")
    val title: String,
    @ColumnInfo(name = "artist")
    val artist: String,
    @ColumnInfo(name = "album")
    val album: String = "",
    @ColumnInfo(name = "duration_ms")
    val durationMs: Long = 0L,
    @ColumnInfo(name = "track_number")
    val trackNumber: Int = 0,
    @ColumnInfo(name = "release_year")
    val releaseYear: Int = 0,
    @ColumnInfo(name = "genre")
    val genre: String = "",
    @ColumnInfo(name = "artwork_url")
    val artworkUrl: String = "",
    @ColumnInfo(name = "local_path")
    val localPath: String = "",
    @ColumnInfo(name = "content_uri")
    val contentUri: String = "",
    @ColumnInfo(name = "stream_url")
    val streamUrl: String = "",
    @ColumnInfo(name = "mime_type")
    val mimeType: String = "audio/*",
    @ColumnInfo(name = "bitrate_kbps")
    val bitrateKbps: Int = 0,
    @ColumnInfo(name = "playback_source")
    val playbackSource: String = PlaybackSource.LOCAL.name,
    @ColumnInfo(name = "legacy_track_id")
    val legacyTrackId: String? = null,
    @ColumnInfo(name = "playlist_refs_csv")
    val playlistRefsCsv: String = "",
    @ColumnInfo(name = "is_favorite_snapshot")
    val isFavoriteSnapshot: Boolean = false,
    @ColumnInfo(name = "is_explicit")
    val isExplicit: Boolean = false,
    @ColumnInfo(name = "musicbrainz_recording_id")
    val musicBrainzRecordingId: String = "",
    @ColumnInfo(name = "musicbrainz_release_id")
    val musicBrainzReleaseId: String = "",
    @ColumnInfo(name = "updated_at_ms")
    val updatedAtMs: Long = 0L
) {
    fun toDomain(): TrackItem = TrackItem(
        id = trackId,
        title = title,
        artist = artist,
        album = album,
        durationMs = durationMs,
        trackNumber = trackNumber,
        releaseYear = releaseYear,
        genre = genre,
        artworkUrl = artworkUrl,
        localPath = localPath,
        contentUri = contentUri,
        streamUrl = streamUrl,
        mimeType = mimeType,
        bitrateKbps = bitrateKbps,
        musicBrainzRecordingId = musicBrainzRecordingId,
        musicBrainzReleaseId = musicBrainzReleaseId,
        playbackSource = runCatching { PlaybackSource.valueOf(playbackSource) }
            .getOrDefault(PlaybackSource.LOCAL),
        isExplicit = isExplicit,
        isFavorite = isFavoriteSnapshot,
        legacyTrackId = legacyTrackId
    )
}
