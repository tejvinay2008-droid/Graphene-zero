package com.echo.musicplayer.data.repository

import com.echo.musicplayer.core.DispatcherProvider
import com.echo.musicplayer.data.MusicRepository
import com.echo.musicplayer.data.local.dao.TrackSourceDao
import com.echo.musicplayer.data.local.entity.TrackSourceEntity
import com.echo.musicplayer.domain.model.PlaybackSource
import com.echo.musicplayer.domain.model.PlaylistItem
import com.echo.musicplayer.domain.model.TrackItem
import com.echo.musicplayer.domain.model.toTrackItem
import com.echo.musicplayer.domain.repository.UnifiedLibraryRepository
import com.echo.musicplayer.model.Playlist
import com.echo.musicplayer.model.Track
import com.echo.musicplayer.platform.currentTimeMillis
import com.echo.musicplayer.scanner.ScannerRegistry
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlin.math.abs

/**
 * Non-destructive unified library repository bridging ECHO's existing offline MusicRepository
 * (local MediaStore tracks, playlists, favorites, history) with Room TrackSourceEntity provenance.
 * Enforces duplicate song prevention (by MBID, MediaStore URI/path, and normalized title+artist+duration).
 */
class RoomUnifiedLibraryRepository(
    private val legacyMusicRepository: MusicRepository,
    private val trackSourceDao: TrackSourceDao,
    private val dispatchers: DispatcherProvider
) : UnifiedLibraryRepository {

    override fun observeAllTracks(): Flow<List<TrackItem>> =
        combine(
            legacyMusicRepository.tracks,
            trackSourceDao.observeAll()
        ) { legacyTracks, roomSources ->
            val roomById = roomSources.associateBy { it.legacyTrackId ?: it.trackId }
            val merged = mutableListOf<TrackItem>()

            legacyTracks.forEach { track ->
                val provenance = roomById[track.id]
                val domain = track.toTrackItem(
                    overrideSource = provenance?.let {
                        runCatching { PlaybackSource.valueOf(it.playbackSource) }.getOrNull()
                    }
                ).copy(
                    artworkUrl = track.artworkUri.ifBlank { provenance?.artworkUrl.orEmpty() },
                    musicBrainzRecordingId = provenance?.musicBrainzRecordingId.orEmpty(),
                    musicBrainzReleaseId = provenance?.musicBrainzReleaseId.orEmpty()
                )
                merged.add(domain)
            }

            roomSources.forEach { entity ->
                val candidate = entity.toDomain()
                if (merged.none { existing -> isSameTrack(existing, candidate) }) {
                    merged.add(candidate)
                }
            }
            merged
        }

    override fun observeTracksBySource(source: PlaybackSource): Flow<List<TrackItem>> =
        observeAllTracks().map { all -> all.filter { it.playbackSource == source } }

    override fun observePlaylists(): Flow<List<PlaylistItem>> =
        legacyMusicRepository.playlists.map { playlists ->
            playlists.map { pl ->
                PlaylistItem(
                    id = pl.id,
                    title = pl.title,
                    description = pl.description,
                    trackIds = pl.tracks.map { it.id },
                    isFavoritesList = pl.isLikedSongs,
                    isUserCreated = pl.isUserCreated
                )
            }
        }

    override suspend fun getTrackById(trackId: String): TrackItem? = withContext(dispatchers.io) {
        legacyMusicRepository.tracks.value.firstOrNull { it.id == trackId }?.toTrackItem()
            ?: trackSourceDao.getByTrackOrLegacyId(trackId)?.toDomain()
    }

    override suspend fun upsertTrackSource(track: TrackItem, playlistIds: List<String>) =
        withContext(dispatchers.io) {
            val existing = trackSourceDao.getByTrackOrLegacyId(track.id)
            val combinedRefs = (
                (existing?.playlistRefsCsv?.split(",")?.filter { it.isNotBlank() }.orEmpty()) +
                    playlistIds
                )
                .distinct()
                .joinToString(",")

            trackSourceDao.upsert(
                TrackSourceEntity(
                    trackId = track.id,
                    title = track.title,
                    artist = track.artist,
                    album = track.album,
                    durationMs = track.durationMs,
                    trackNumber = track.trackNumber,
                    releaseYear = track.releaseYear,
                    genre = track.genre,
                    artworkUrl = track.artworkUrl.ifBlank { existing?.artworkUrl.orEmpty() },
                    localPath = track.localPath.ifBlank { existing?.localPath.orEmpty() },
                    contentUri = track.contentUri.ifBlank { existing?.contentUri.orEmpty() },
                    streamUrl = track.streamUrl.ifBlank { existing?.streamUrl.orEmpty() },
                    mimeType = track.mimeType,
                    bitrateKbps = if (track.bitrateKbps > 0) track.bitrateKbps else (existing?.bitrateKbps ?: 0),
                    playbackSource = track.playbackSource.name,
                    legacyTrackId = track.legacyTrackId ?: track.id,
                    playlistRefsCsv = combinedRefs,
                    isFavoriteSnapshot = track.isFavorite || (existing?.isFavoriteSnapshot == true),
                    isExplicit = track.isExplicit,
                    musicBrainzRecordingId = track.musicBrainzRecordingId.ifBlank {
                        existing?.musicBrainzRecordingId.orEmpty()
                    },
                    musicBrainzReleaseId = track.musicBrainzReleaseId.ifBlank {
                        existing?.musicBrainzReleaseId.orEmpty()
                    },
                    updatedAtMs = currentTimeMillis()
                )
            )
        }

    /**
     * Non-destructively mirrors ECHO's existing local tracks, favorites, and playlist memberships
     * into Room [TrackSourceDao] while preserving DOWNLOADED provenance, MBIDs, and custom covers.
     */
    suspend fun syncLegacySnapshot(tracks: List<Track>, playlists: List<Playlist>) =
        withContext(dispatchers.io) {
            if (tracks.isEmpty()) return@withContext
            val now = currentTimeMillis()
            val playlistRefsByTrack = HashMap<String, MutableList<String>>()
            playlists.forEach { pl ->
                pl.tracks.forEach { tr ->
                    playlistRefsByTrack.getOrPut(tr.id) { mutableListOf() }.add(pl.id)
                }
            }

            val entities = tracks.map { legacyTrack ->
                val existing = trackSourceDao.getByTrackOrLegacyId(legacyTrack.id)
                val base = legacyTrack.toTrackItem()
                val preservedSource = if (existing?.playbackSource == PlaybackSource.DOWNLOADED.name) {
                    PlaybackSource.DOWNLOADED
                } else {
                    base.playbackSource
                }
                val refsCsv = (
                    (existing?.playlistRefsCsv?.split(",")?.filter { it.isNotBlank() }.orEmpty()) +
                        playlistRefsByTrack[legacyTrack.id].orEmpty()
                    ).distinct().joinToString(",")

                TrackSourceEntity(
                    trackId = existing?.trackId ?: base.id,
                    title = legacyTrack.title,
                    artist = legacyTrack.artist,
                    album = legacyTrack.album,
                    durationMs = base.durationMs,
                    trackNumber = legacyTrack.trackNumber,
                    releaseYear = legacyTrack.year,
                    genre = legacyTrack.genre,
                    artworkUrl = legacyTrack.artworkUri.ifBlank { existing?.artworkUrl.orEmpty() },
                    localPath = legacyTrack.filePath.ifBlank { existing?.localPath.orEmpty() },
                    contentUri = legacyTrack.contentUri.ifBlank { existing?.contentUri.orEmpty() },
                    streamUrl = existing?.streamUrl.orEmpty(),
                    mimeType = legacyTrack.mimeType,
                    bitrateKbps = existing?.bitrateKbps ?: 0,
                    playbackSource = preservedSource.name,
                    legacyTrackId = legacyTrack.id,
                    playlistRefsCsv = refsCsv,
                    isFavoriteSnapshot = legacyTrack.isFavorite,
                    isExplicit = legacyTrack.isExplicit,
                    musicBrainzRecordingId = existing?.musicBrainzRecordingId.orEmpty(),
                    musicBrainzReleaseId = existing?.musicBrainzReleaseId.orEmpty(),
                    updatedAtMs = now
                )
            }
            trackSourceDao.upsertAll(entities)
        }

    override suspend fun triggerNonDestructiveRescan() {
        withContext(dispatchers.io) {
            ScannerRegistry.platformScanner?.scanMusic(isManualRescan = false)
        }
    }

    private fun isSameTrack(first: TrackItem, second: TrackItem): Boolean {
        if (first.id == second.id) return true
        if (first.musicBrainzRecordingId.isNotBlank() &&
            first.musicBrainzRecordingId.equals(second.musicBrainzRecordingId, ignoreCase = true)
        ) {
            return true
        }
        if (first.contentUri.isNotBlank() && first.contentUri == second.contentUri) return true
        if (first.localPath.isNotBlank() && first.localPath == second.localPath) return true

        val sameArtist = first.artist.trim().equals(second.artist.trim(), ignoreCase = true)
        val sameTitle = first.title.trim().equals(second.title.trim(), ignoreCase = true)
        if (!sameArtist || !sameTitle) return false

        return first.durationMs <= 0L || second.durationMs <= 0L ||
            abs(first.durationMs - second.durationMs) <= 3_500L
    }
}
