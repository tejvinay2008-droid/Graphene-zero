package com.echo.musicplayer.music.download

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import com.echo.musicplayer.data.MusicRepository
import com.echo.musicplayer.di.GrapheneServices
import com.echo.musicplayer.model.Track
import com.echo.musicplayer.music.domain.ProviderSource
import com.echo.musicplayer.music.library.UnifiedLibraryDeduplicator
import com.echo.musicplayer.settings.EchoPreferencesManager
import kotlinx.coroutines.flow.flowOf

const val PLAYLIST_DOWNLOAD_ID = "pl_download"

/**
 * Resolves exclusively offline songs & videos downloaded by Graphene Zero (`DownloadEntity` in Room),
 * strictly excluding unrelated phone MediaStore/local drive audio files.
 * Shared across the restored Songs page and the built-in Download sub-playlist.
 */
fun resolveDownloadedTracks(
    completedRecords: List<DownloadedTrackRecord>,
    repoTracks: List<Track>,
    favoriteIds: Set<String>
): List<Track> {
    val byId = LinkedHashMap<String, Track>()

    completedRecords
        .filter {
            it.status == DownloadStatus.COMPLETED &&
                !it.downloadId.startsWith("saf:") &&
                it.fileUri.isNotBlank()
        }
        .sortedByDescending { it.downloadDate }
        .forEach { rec ->
            val resolvedId = "dl_${rec.downloadId}"
            val isFav = resolvedId in favoriteIds ||
                "yt_${rec.remoteTrackId}" in favoriteIds ||
                "youtube_music_${rec.remoteTrackId}" in favoriteIds
            val mapped = Track(
                id = resolvedId,
                title = rec.originalTitle,
                artist = rec.artist.ifBlank { "Unknown Artist" },
                album = rec.album.ifBlank { "Graphene Zero" },
                durationSeconds = (rec.durationMs / 1000L).toInt().coerceAtLeast(0),
                audioFormat = rec.audioFormat.name,
                filePath = rec.relativePath + rec.fileName,
                artworkType = "downloaded",
                contentUri = rec.fileUri,
                mimeType = rec.mimeType,
                artworkUri = rec.localCoverPath.ifBlank { rec.artworkUri },
                isFavorite = isFav
            )
            byId[mapped.id] = mapped
        }

    return byId.values.toList()
}

@Composable
fun rememberDownloadedTracks(
    repository: MusicRepository = MusicRepository.instance
): List<Track> {
    val downloadManager = remember { GrapheneServices.musicDownloadManager }
    val completedRecords by (downloadManager?.completedDownloads ?: remember { flowOf(emptyList()) })
        .collectAsState(initial = emptyList())
    val repoTracks by repository.tracks.collectAsState()
    val favoriteIds by repository.favoriteIds.collectAsState()
    return remember(completedRecords, repoTracks, favoriteIds) {
        resolveDownloadedTracks(
            completedRecords = completedRecords,
            repoTracks = repoTracks,
            favoriteIds = favoriteIds
        )
    }
}

fun findMatchingDownloadRecord(
    track: Track,
    completedRecords: List<DownloadedTrackRecord>
): DownloadedTrackRecord? {
    val trackMediaId = UnifiedLibraryDeduplicator.extractMediaStoreNumericId(track.id)
        ?: UnifiedLibraryDeduplicator.extractMediaStoreNumericId(track.contentUri)
    return completedRecords.firstOrNull { rec ->
        "dl_${rec.downloadId}" == track.id ||
            (trackMediaId != null && UnifiedLibraryDeduplicator.extractMediaStoreNumericId(rec.fileUri) == trackMediaId) ||
            (track.contentUri.isNotBlank() && rec.fileUri == track.contentUri) ||
            (rec.originalTitle.equals(track.title, ignoreCase = true) &&
                rec.artist.equals(track.artist, ignoreCase = true))
    }
}

fun isTrackDownloaded(
    track: Track,
    completedRecords: List<DownloadedTrackRecord> = emptyList()
): Boolean {
    return track.artworkType == "downloaded" ||
        track.id.startsWith("dl_") ||
        track.id.startsWith("local_") ||
        track.filePath.contains("Graphene Zero", ignoreCase = true) ||
        findMatchingDownloadRecord(track, completedRecords) != null
}

suspend fun deleteDownloadedTrack(
    track: Track,
    completedRecords: List<DownloadedTrackRecord>,
    downloadManager: MusicDownloadManager? = GrapheneServices.musicDownloadManager,
    repository: MusicRepository = MusicRepository.instance
) {
    val matched = findMatchingDownloadRecord(track, completedRecords)
    val preferVideo = EchoPreferencesManager.instance.videoInPlayer.value
    val fallbackProvider = matched?.provider
        ?: when {
            track.id.contains("youtube_music", ignoreCase = true) -> ProviderSource.YOUTUBE_MUSIC
            track.contentUri.contains("YOUTUBE_MUSIC", ignoreCase = true) -> ProviderSource.YOUTUBE_MUSIC
            else -> null
        }
    val fallbackRemoteId = matched?.remoteTrackId?.takeIf { it.isNotBlank() }
        ?: track.contentUri.substringAfter("YOUTUBE_MUSIC/", "").substringBefore("?").takeIf { it.isNotBlank() }
        ?: track.id.removePrefix("dl_youtube_music:").removePrefix("dl_youtube_music_").takeIf {
            it != track.id && it.isNotBlank()
        }
    GrapheneServices.activePlaybackController().fallbackDeletedDownloadToOnline(
        deletedTrackId = track.id,
        title = track.title,
        artist = track.artist,
        remoteTrackId = fallbackRemoteId,
        provider = fallbackProvider,
        preferVideo = preferVideo
    )
    if (matched != null && downloadManager != null) {
        downloadManager.deleteDownloadRecord(matched.downloadId)
    } else if (track.id.startsWith("dl_") && downloadManager != null) {
        downloadManager.deleteDownloadRecord(track.id.removePrefix("dl_"))
    } else if (downloadManager != null && (track.contentUri.isNotBlank() || track.filePath.isNotBlank())) {
        downloadManager.deleteDownloadedMediaUri(track.contentUri, track.filePath)
    }
    repository.removeDownloadedTrack(
        downloadId = matched?.downloadId ?: track.id.removePrefix("dl_").takeIf { track.id.startsWith("dl_") }.orEmpty(),
        trackId = track.id,
        contentUri = matched?.fileUri?.ifBlank { track.contentUri } ?: track.contentUri
    )
}
