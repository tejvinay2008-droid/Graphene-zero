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
    val seenPlayableUris = HashSet<String>()
    val seenSignatures = HashSet<String>()

    fun stripIdPrefixes(raw: String): String = raw.trim()
        .removePrefix("dl_youtube_music:")
        .removePrefix("dl_youtube_music_")
        .removePrefix("dl_jamendo:")
        .removePrefix("dl_audius:")
        .removePrefix("dl_internet_archive:")
        .removePrefix("dl_")
        .removePrefix("youtube_music:")
        .removePrefix("youtube_music_")
        .removePrefix("yt_")
        .trim()

    fun isVideoTrack(track: Track): Boolean =
        track.mimeType.startsWith("video/", ignoreCase = true) ||
            track.audioFormat.equals("MP4", ignoreCase = true) ||
            track.audioFormat.equals("MKV", ignoreCase = true) ||
            track.contentUri.endsWith(".mp4", ignoreCase = true) ||
            track.contentUri.endsWith(".mkv", ignoreCase = true) ||
            track.filePath.endsWith(".mp4", ignoreCase = true) ||
            track.filePath.endsWith(".mkv", ignoreCase = true)

    fun signatureFor(track: Track): String {
        val normTitle = track.title.lowercase().replace(Regex("\\s+"), " ").trim()
        val normArtist = track.artist.lowercase().replace(Regex("\\s+"), " ").trim()
        return "$normTitle|$normArtist|${if (isVideoTrack(track)) "v" else "a"}"
    }

    fun matchesFavorite(vararg ids: String): Boolean = ids.any { candidate ->
        val clean = candidate.trim()
        if (clean.isEmpty()) return@any false
        val bare = stripIdPrefixes(clean)
        clean in favoriteIds ||
            (bare.isNotEmpty() && (
                bare in favoriteIds ||
                    "yt_$bare" in favoriteIds ||
                    "youtube_music_$bare" in favoriteIds ||
                    "youtube_music:$bare" in favoriteIds ||
                    "dl_youtube_music:$bare" in favoriteIds ||
                    "dl_$bare" in favoriteIds
                ))
    }

    completedRecords
        .filter {
            (it.status == DownloadStatus.COMPLETED || it.progressPercent >= 100) &&
                (it.fileUri.isNotBlank() || it.localFilePath.isNotBlank())
        }
        .sortedByDescending { it.downloadDate }
        .forEach { rec ->
            val resolvedId = if (rec.downloadId.startsWith("dl_")) rec.downloadId else "dl_${rec.downloadId}"
            val playableUri = rec.fileUri.ifBlank { rec.localFilePath }.trim()
            val resolvedPath = rec.localFilePath.ifBlank { rec.relativePath + rec.fileName }.trim()
            val isFav = matchesFavorite(resolvedId, rec.downloadId, rec.remoteTrackId)
            val mapped = Track(
                id = resolvedId,
                title = rec.originalTitle,
                artist = rec.artist.ifBlank { "Unknown Artist" },
                album = rec.album.ifBlank { "Graphene Zero" },
                durationSeconds = (rec.durationMs / 1000L).toInt().coerceAtLeast(0),
                audioFormat = rec.audioFormat.name,
                filePath = resolvedPath,
                artworkType = "downloaded",
                contentUri = playableUri,
                mimeType = rec.mimeType,
                artworkUri = rec.localCoverPath.ifBlank { rec.artworkUri },
                isFavorite = isFav
            )
            byId[mapped.id] = mapped
            if (playableUri.isNotBlank()) seenPlayableUris.add(playableUri)
            if (resolvedPath.isNotBlank()) seenPlayableUris.add(resolvedPath)
            seenSignatures.add(signatureFor(mapped))
        }

    // Also include verified downloaded tracks persisted in MusicRepository (e.g., earlier builds,
    // legacy DownloadEntity rows, or saved_songs/) without importing unrelated local_* drive music.
    repoTracks.forEach { track ->
        if (track.id.startsWith("local_") || track.id.startsWith("dl_saf:")) return@forEach
        val playableUri = track.contentUri.ifBlank { track.filePath }.trim()
        if (playableUri.isBlank()) return@forEach
        val isLocalMediaUri = playableUri.startsWith("content://") ||
            playableUri.startsWith("file://") ||
            playableUri.startsWith("/")
        if (!isLocalMediaUri) return@forEach

        val isDownloadedOrigin = track.artworkType == "downloaded" ||
            track.id.startsWith("dl_") ||
            track.filePath.contains("Graphene Zero", ignoreCase = true) ||
            track.filePath.contains("saved_songs", ignoreCase = true)
        if (!isDownloadedOrigin) return@forEach

        if (track.id in byId) return@forEach
        if (playableUri in seenPlayableUris) return@forEach
        if (track.filePath.isNotBlank() && track.filePath in seenPlayableUris) return@forEach
        val sig = signatureFor(track)
        if (sig in seenSignatures) return@forEach

        val hydratedFav = track.isFavorite || matchesFavorite(track.id)
        val entry = track.copy(
            artworkType = "downloaded",
            isFavorite = hydratedFav
        )
        byId[entry.id] = entry
        seenPlayableUris.add(playableUri)
        if (entry.filePath.isNotBlank()) seenPlayableUris.add(entry.filePath)
        seenSignatures.add(sig)
    }

    return byId.values.toList()
}

@Composable
fun rememberDownloadedTracks(
    repository: MusicRepository = MusicRepository.instance
): List<Track> {
    val servicesReady by GrapheneServices.servicesReady.collectAsState()
    val downloadManager = remember(servicesReady) { GrapheneServices.musicDownloadManager }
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
