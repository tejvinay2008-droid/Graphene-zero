package com.echo.musicplayer.music.library

import com.echo.musicplayer.domain.model.PlaybackSource
import com.echo.musicplayer.domain.model.TrackItem
import com.echo.musicplayer.domain.model.toTrackItem
import com.echo.musicplayer.domain.repository.UnifiedLibraryRepository
import com.echo.musicplayer.model.Track
import com.echo.musicplayer.music.domain.ProviderSource
import com.echo.musicplayer.music.download.DownloadHelpers
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.abs

/**
 * Source provenance category in Graphene Zero's unified library.
 */
enum class LibrarySourceType {
    LOCAL,
    DOWNLOADED,
    ONLINE_ONLY
}

/**
 * Read-only projection of a completed download stored in `Music/Graphene Zero/` from Room `DownloadDao`.
 */
data class DownloadedTrackProjection(
    val downloadId: String,
    val provider: ProviderSource,
    val remoteTrackId: String,
    val originalTitle: String,
    val artist: String,
    val album: String,
    val artworkUri: String,
    val localCoverPath: String,
    val durationMs: Long,
    val fileUri: String,
    val localFilePath: String,
    val relativePath: String,
    val fileName: String,
    val mimeType: String,
    val audioFormat: String
) {
    val resolvedLocalPlayableUri: String
        get() = when {
            fileUri.startsWith("content://") || fileUri.startsWith("file://") -> fileUri
            localFilePath.isNotBlank() -> localFilePath
            else -> fileUri
        }

    val resolvedCoverUri: String
        get() = localCoverPath.takeIf { it.isNotBlank() } ?: artworkUri

    fun toLegacyTrack(preferredId: String? = null, isFavorite: Boolean = false): Track {
        val stableId = preferredId ?: "dl_$downloadId"
        return Track(
            id = stableId,
            title = originalTitle,
            artist = artist.ifBlank { "Unknown Artist" },
            album = album.ifBlank { "Graphene Zero" },
            durationSeconds = (durationMs / 1000L).toInt().coerceAtLeast(1),
            audioFormat = audioFormat,
            filePath = localFilePath,
            isFavorite = isFavorite,
            artworkType = "downloaded",
            contentUri = resolvedLocalPlayableUri,
            mimeType = mimeType,
            artworkUri = resolvedCoverUri
        )
    }
}

/**
 * Single deduplicated track entry exposed by [GrapheneUnifiedLibraryRepository].
 */
data class UnifiedLibraryTrack(
    val id: String,
    val sourceType: LibrarySourceType,
    val legacyTrack: Track,
    val downloadId: String? = null,
    val provider: ProviderSource? = null,
    val remoteTrackId: String? = null,
    val fileUri: String = "",
    val localFilePath: String = "",
    val relativePath: String = "",
    val displayFileName: String = "",
    val coverUri: String = "",
    val mediaStoreId: String? = null
) {
    fun toTrackItem(): TrackItem {
        val mappedSource = when (sourceType) {
            LibrarySourceType.LOCAL -> PlaybackSource.LOCAL
            LibrarySourceType.DOWNLOADED -> PlaybackSource.DOWNLOADED
            LibrarySourceType.ONLINE_ONLY -> PlaybackSource.AUTHORIZED_ONLINE
        }
        return legacyTrack.toTrackItem(overrideSource = mappedSource).copy(
            artworkUrl = coverUri.ifBlank { legacyTrack.artworkUri },
            localPath = if (sourceType == LibrarySourceType.ONLINE_ONLY) "" else localFilePath.ifBlank { legacyTrack.filePath },
            contentUri = if (sourceType == LibrarySourceType.ONLINE_ONLY) legacyTrack.contentUri else fileUri.ifBlank { legacyTrack.contentUri }
        )
    }
}

/**
 * Extended multiplatform library repository exposing strict source typing and offline/downloaded deduplication.
 */
interface GrapheneUnifiedLibraryRepository : UnifiedLibraryRepository {
    val unifiedTracks: StateFlow<List<UnifiedLibraryTrack>>
    val downloadedTracks: StateFlow<List<UnifiedLibraryTrack>>

    fun setActiveOnlineSessionTracks(tracks: List<TrackItem>)
    suspend fun refreshLibrary(triggerMediaStoreScan: Boolean = false)
}

/**
 * Pure multiplatform deduplication engine preventing tracks written to `Music/Graphene Zero/`
 * from appearing twice when both `MediaStore.Audio.Media` and `DownloadDao` report the same song.
 */
object UnifiedLibraryDeduplicator {

    fun extractMediaStoreNumericId(uriOrId: String?): String? {
        val raw = uriOrId?.trim().orEmpty()
        if (raw.isEmpty()) return null
        if (raw.startsWith("local_")) {
            val idPart = raw.removePrefix("local_")
            if (idPart.isNotEmpty() && idPart.all { it.isDigit() }) return idPart
        }
        if (raw.startsWith("content://")) {
            val lastSeg = raw.substringAfterLast('/').substringBefore('?').substringBefore('#')
            if (lastSeg.isNotEmpty() && lastSeg.all { it.isDigit() }) return lastSeg
        }
        return null
    }

    fun normalizeRelativePathAndFileName(
        relativePath: String?,
        fileName: String?,
        filePath: String?
    ): String? {
        val cleanRel = relativePath?.trim()?.replace('\\', '/')?.trim('/')?.lowercase().orEmpty()
        val cleanName = fileName?.trim()?.lowercase().orEmpty()
        if (cleanRel.isNotEmpty() && cleanName.isNotEmpty()) {
            return "$cleanRel/$cleanName"
        }
        val path = filePath?.trim()?.replace('\\', '/')?.lowercase().orEmpty()
        if (path.isNotEmpty()) {
            val idx = path.indexOf("/music/")
            if (idx >= 0) {
                return path.substring(idx + 1)
            }
            val lastSlash = path.lastIndexOf('/')
            if (lastSlash >= 0 && lastSlash < path.lastIndex) {
                val parent = path.substring(0, lastSlash).substringAfterLast('/')
                val name = path.substring(lastSlash + 1)
                if (parent.isNotEmpty() && name.isNotEmpty()) return "$parent/$name"
            }
        }
        return null
    }

    fun normalizedMetadataKey(title: String, artist: String): String =
        "${normalizeText(artist)}|${normalizeText(title)}"

    fun isSameAudioMetadata(
        titleA: String,
        artistA: String,
        durationMsA: Long,
        titleB: String,
        artistB: String,
        durationMsB: Long
    ): Boolean {
        if (normalizeText(titleA).isEmpty()) return false
        if (normalizeText(titleA) != normalizeText(titleB)) return false
        val normArtistA = normalizeText(artistA)
        val normArtistB = normalizeText(artistB)
        if (normArtistA != normArtistB &&
            !normArtistA.contains(normArtistB) &&
            !normArtistB.contains(normArtistA)
        ) {
            return false
        }
        return durationMsA <= 0L || durationMsB <= 0L || abs(durationMsA - durationMsB) <= 2_500L
    }

    fun mergeAndDeduplicate(
        localTracks: List<Track>,
        downloads: List<DownloadedTrackProjection>,
        activeOnlineTracks: List<TrackItem> = emptyList()
    ): List<UnifiedLibraryTrack> {
        val byUri = HashMap<String, DownloadedTrackProjection>()
        val byMediaId = HashMap<String, DownloadedTrackProjection>()
        val byRelAndName = HashMap<String, DownloadedTrackProjection>()
        val matchedDownloadIds = HashSet<String>()

        downloads.forEach { dl ->
            val resolvedUri = dl.resolvedLocalPlayableUri.trim()
            if (resolvedUri.startsWith("content://") || resolvedUri.startsWith("file://")) {
                byUri[resolvedUri.lowercase()] = dl
            }
            extractMediaStoreNumericId(dl.fileUri)?.let { byMediaId[it] = dl }
            normalizeRelativePathAndFileName(
                relativePath = dl.relativePath.ifBlank { DownloadHelpers.RELATIVE_MUSIC_PATH },
                fileName = dl.fileName,
                filePath = dl.localFilePath
            )?.let { byRelAndName[it] = dl }
        }

        val result = ArrayList<UnifiedLibraryTrack>(localTracks.size + downloads.size + activeOnlineTracks.size)

        for (local in localTracks) {
            val localMediaId = extractMediaStoreNumericId(local.id)
                ?: extractMediaStoreNumericId(local.contentUri)
            val localRelKey = normalizeRelativePathAndFileName(
                relativePath = null,
                fileName = null,
                filePath = local.filePath
            )
            val localUriKey = local.contentUri.trim().lowercase()
            val localDurationMs = local.durationSeconds.toLong() * 1000L

            val matchedDownload = byUri[localUriKey]
                ?: localMediaId?.let { byMediaId[it] }
                ?: localRelKey?.let { byRelAndName[it] }
                ?: downloads.firstOrNull { dl ->
                    isSameAudioMetadata(
                        titleA = local.title,
                        artistA = local.artist,
                        durationMsA = localDurationMs,
                        titleB = dl.originalTitle,
                        artistB = dl.artist,
                        durationMsB = dl.durationMs
                    )
                }

            if (matchedDownload != null) {
                matchedDownloadIds.add(matchedDownload.downloadId)
                val preferredCover = matchedDownload.localCoverPath.takeIf { it.isNotBlank() }
                    ?: local.artworkUri.takeIf { it.isNotBlank() }
                    ?: matchedDownload.artworkUri
                val localResolvedUri = local.contentUri.ifBlank {
                    matchedDownload.resolvedLocalPlayableUri
                }
                val enrichedLegacy = local.copy(
                    title = local.title.ifBlank { matchedDownload.originalTitle },
                    artist = if (local.artist.isBlank() || local.artist == "Unknown Artist") {
                        matchedDownload.artist.ifBlank { local.artist }
                    } else local.artist,
                    album = if (local.album.isBlank() || local.album == "Unknown Album") {
                        matchedDownload.album.ifBlank { local.album }
                    } else local.album,
                    artworkType = "downloaded",
                    artworkUri = preferredCover,
                    contentUri = localResolvedUri,
                    filePath = local.filePath.ifBlank { matchedDownload.localFilePath }
                )
                result.add(
                    UnifiedLibraryTrack(
                        id = enrichedLegacy.id,
                        sourceType = LibrarySourceType.DOWNLOADED,
                        legacyTrack = enrichedLegacy,
                        downloadId = matchedDownload.downloadId,
                        provider = matchedDownload.provider,
                        remoteTrackId = matchedDownload.remoteTrackId,
                        fileUri = localResolvedUri,
                        localFilePath = enrichedLegacy.filePath,
                        relativePath = matchedDownload.relativePath,
                        displayFileName = matchedDownload.fileName,
                        coverUri = preferredCover,
                        mediaStoreId = localMediaId ?: extractMediaStoreNumericId(matchedDownload.fileUri)
                    )
                )
            } else {
                val isAppSavedDownload = local.id.startsWith("dl_") ||
                    local.artworkType == "downloaded" ||
                    local.filePath.contains("Graphene Zero", ignoreCase = true)
                result.add(
                    UnifiedLibraryTrack(
                        id = local.id,
                        sourceType = if (isAppSavedDownload) LibrarySourceType.DOWNLOADED else LibrarySourceType.LOCAL,
                        legacyTrack = local,
                        fileUri = local.contentUri.ifBlank { local.filePath },
                        localFilePath = local.filePath,
                        relativePath = normalizeRelativePathAndFileName(null, null, local.filePath).orEmpty(),
                        displayFileName = local.filePath.substringAfterLast('/', "").substringAfterLast('\\', ""),
                        coverUri = local.artworkUri,
                        mediaStoreId = localMediaId
                    )
                )
            }
        }

        // Include newly completed downloads not yet returned by MediaStore cursor
        for (dl in downloads) {
            if (dl.downloadId in matchedDownloadIds) continue
            val dlMediaId = extractMediaStoreNumericId(dl.fileUri)
            val legacy = dl.toLegacyTrack()
            if (result.any { existing ->
                    existing.id == legacy.id ||
                        (dlMediaId != null && existing.mediaStoreId == dlMediaId) ||
                        isSameAudioMetadata(
                            titleA = existing.legacyTrack.title,
                            artistA = existing.legacyTrack.artist,
                            durationMsA = existing.legacyTrack.durationSeconds.toLong() * 1000L,
                            titleB = dl.originalTitle,
                            artistB = dl.artist,
                            durationMsB = dl.durationMs
                        )
                }
            ) {
                continue
            }
            result.add(
                UnifiedLibraryTrack(
                    id = legacy.id,
                    sourceType = LibrarySourceType.DOWNLOADED,
                    legacyTrack = legacy,
                    downloadId = dl.downloadId,
                    provider = dl.provider,
                    remoteTrackId = dl.remoteTrackId,
                    fileUri = dl.resolvedLocalPlayableUri,
                    localFilePath = dl.localFilePath,
                    relativePath = dl.relativePath,
                    displayFileName = dl.fileName,
                    coverUri = dl.resolvedCoverUri,
                    mediaStoreId = dlMediaId
                )
            )
        }

        // Active streaming tracks (ONLINE_ONLY) included strictly if not already present offline
        for (online in activeOnlineTracks) {
            val alreadyOffline = result.any { existing ->
                existing.id == online.id ||
                    isSameAudioMetadata(
                        titleA = existing.legacyTrack.title,
                        artistA = existing.legacyTrack.artist,
                        durationMsA = existing.legacyTrack.durationSeconds.toLong() * 1000L,
                        titleB = online.title,
                        artistB = online.artist,
                        durationMsB = online.durationMs
                    )
            }
            if (alreadyOffline) continue
            result.add(
                UnifiedLibraryTrack(
                    id = online.id,
                    sourceType = LibrarySourceType.ONLINE_ONLY,
                    legacyTrack = online.toLegacyTrack(),
                    fileUri = online.streamUrl.ifBlank { online.contentUri },
                    coverUri = online.artworkUrl
                )
            )
        }

        return result
    }

    private fun normalizeText(raw: String): String =
        raw.lowercase()
            .replace(Regex("[^a-z0-9\\s]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
}
