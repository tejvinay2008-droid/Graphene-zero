package com.echo.musicplayer.music.library

import android.content.Context
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import com.echo.musicplayer.core.DispatcherProvider
import com.echo.musicplayer.data.MusicRepository
import com.echo.musicplayer.data.local.dao.TrackSourceDao
import com.echo.musicplayer.data.local.entity.TrackSourceEntity
import com.echo.musicplayer.domain.model.PlaybackSource
import com.echo.musicplayer.domain.model.PlaylistItem
import com.echo.musicplayer.domain.model.TrackItem
import com.echo.musicplayer.domain.model.toTrackItem
import com.echo.musicplayer.model.Playlist
import com.echo.musicplayer.model.Track
import com.echo.musicplayer.music.data.DownloadDao
import com.echo.musicplayer.music.data.DownloadedTrackEntity
import com.echo.musicplayer.music.domain.ProviderSource
import com.echo.musicplayer.platform.currentTimeMillis
import com.echo.musicplayer.scanner.ScannerRegistry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Phase 5 unified library engine combining:
 * - Local MediaStore songs (`LibrarySourceType.LOCAL`)
 * - Completed downloads saved to `Music/Graphene Zero/` (`LibrarySourceType.DOWNLOADED`)
 * - Active streaming tracks (`LibrarySourceType.ONLINE_ONLY`)
 *
 * Strictly deduplicates overlapping `MediaStore` + `DownloadDao` rows by URI, MediaStore `_ID`,
 * `RELATIVE_PATH + DISPLAY_NAME`, and normalized `title + artist + duration` fallback, while syncing
 * non-destructively into ECHO's `MusicRepository` so Songs, Artists, Albums, Playlists, Favorites,
 * History, and Home update automatically with 100% offline playable URIs.
 */
class UnifiedLibraryRepositoryImpl(
    private val context: Context,
    private val legacyMusicRepository: MusicRepository,
    private val musicDownloadDao: DownloadDao,
    private val trackSourceDao: TrackSourceDao,
    private val dispatchers: DispatcherProvider
) : GrapheneUnifiedLibraryRepository {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + dispatchers.io)
    private val _activeOnlineTracks = MutableStateFlow<List<TrackItem>>(emptyList())

    private var observationJob: Job? = null
    private var mediaObserver: ContentObserver? = null
    private var mediaDebounceJob: Job? = null

    @Volatile
    private var completedProjectionsCache: List<DownloadedTrackProjection> = emptyList()

    private val completedProjectionsFlow: Flow<List<DownloadedTrackProjection>> = combine(
        musicDownloadDao.observeCompleted(),
        trackSourceDao.observeBySource(PlaybackSource.DOWNLOADED.name)
    ) { entities, downloadedSources ->
        val base = entities.map { it.toProjection() }
        val knownIds = HashSet<String>(base.size * 2).apply {
            base.forEach {
                add(it.downloadId)
                add("dl_${it.downloadId}")
                if (it.remoteTrackId.isNotBlank()) add(it.remoteTrackId)
            }
        }
        val knownUris = HashSet<String>(base.size * 2).apply {
            base.forEach {
                if (it.fileUri.isNotBlank()) add(it.fileUri)
                if (it.localFilePath.isNotBlank()) add(it.localFilePath)
            }
        }
        val bridgedFromSources = downloadedSources.mapNotNull { src ->
            val playableUri = src.contentUri.ifBlank { src.localPath }.trim()
            if (playableUri.isBlank()) return@mapNotNull null
            if (src.trackId.startsWith("local_") || src.trackId.startsWith("dl_saf:")) return@mapNotNull null
            val rawId = src.legacyTrackId?.takeIf { it.isNotBlank() } ?: src.trackId
            if (src.trackId in knownIds || rawId in knownIds || playableUri in knownUris) return@mapNotNull null
            val isVid = src.mimeType.startsWith("video/", ignoreCase = true) ||
                playableUri.endsWith(".mp4", ignoreCase = true) ||
                playableUri.endsWith(".mkv", ignoreCase = true)
            DownloadedTrackProjection(
                downloadId = src.trackId.removePrefix("dl_"),
                provider = ProviderSource.YOUTUBE_MUSIC,
                remoteTrackId = rawId.removePrefix("dl_").removePrefix("youtube_music:").removePrefix("youtube_music_").removePrefix("yt_"),
                originalTitle = src.title,
                artist = src.artist,
                album = src.album,
                artworkUri = src.artworkUrl,
                localCoverPath = "",
                durationMs = src.durationMs,
                fileUri = src.contentUri.ifBlank { src.localPath },
                localFilePath = src.localPath,
                relativePath = if (isVid) com.echo.musicplayer.music.download.DownloadHelpers.RELATIVE_MOVIES_PATH else com.echo.musicplayer.music.download.DownloadHelpers.RELATIVE_MUSIC_PATH,
                fileName = src.localPath.substringAfterLast('/').ifBlank { "${src.title}.mp3" },
                mimeType = src.mimeType.ifBlank { if (isVid) "video/mp4" else "audio/mpeg" },
                audioFormat = if (isVid) "MP4" else "MP3"
            )
        }
        base + bridgedFromSources
    }

    override val unifiedTracks: StateFlow<List<UnifiedLibraryTrack>> = combine(
        legacyMusicRepository.tracks,
        completedProjectionsFlow,
        _activeOnlineTracks
    ) { localTracks, completedDownloads, onlineSession ->
        UnifiedLibraryDeduplicator.mergeAndDeduplicate(
            localTracks = localTracks,
            downloads = completedDownloads,
            activeOnlineTracks = onlineSession
        )
    }.stateIn(scope, SharingStarted.Eagerly, emptyList())

    override val downloadedTracks: StateFlow<List<UnifiedLibraryTrack>> =
        unifiedTracks
            .map { list -> list.filter { it.sourceType == LibrarySourceType.DOWNLOADED } }
            .stateIn(scope, SharingStarted.Eagerly, emptyList())

    override fun observeAllTracks(): Flow<List<TrackItem>> =
        unifiedTracks.map { list -> list.map { it.toTrackItem() } }

    override fun observeTracksBySource(source: PlaybackSource): Flow<List<TrackItem>> =
        observeAllTracks().map { list -> list.filter { it.playbackSource == source } }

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
        unifiedTracks.value.firstOrNull { it.id == trackId }?.toTrackItem()
            ?: legacyMusicRepository.tracks.value.firstOrNull { it.id == trackId }?.toTrackItem()
            ?: trackSourceDao.getByTrackOrLegacyId(trackId)?.toDomain()
    }

    override suspend fun upsertTrackSource(track: TrackItem, playlistIds: List<String>) =
        withContext(dispatchers.io) {
            val existing = trackSourceDao.getByTrackOrLegacyId(track.id)
            val combinedRefs = (
                (existing?.playlistRefsCsv?.split(",")?.filter { it.isNotBlank() }.orEmpty()) +
                    playlistIds
                ).distinct().joinToString(",")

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

    override suspend fun triggerNonDestructiveRescan() {
        withContext(dispatchers.io) {
            val completed = musicDownloadDao.observeCompleted().first().map { it.toProjection() }
            syncCompletedProjectionsToOfflineStore(completed)
        }
    }

    override fun setActiveOnlineSessionTracks(tracks: List<TrackItem>) {
        _activeOnlineTracks.value = tracks
            .filter { it.playbackSource == PlaybackSource.AUTHORIZED_ONLINE }
            .distinctBy { it.id }
    }

    override suspend fun refreshLibrary(triggerMediaStoreScan: Boolean) {
        withContext(dispatchers.io) {
            val completed = musicDownloadDao.observeCompleted().first().map { it.toProjection() }
            syncCompletedProjectionsToOfflineStore(completed)
        }
    }

    /**
     * Post-download completion hook invoked right after `TrackDownloadWorker` commits a verified
     * file into `Music/Graphene Zero/` so Downloads, Artists, Albums, and Home update immediately.
     */
    suspend fun onDownloadCompleted(downloadId: String) {
        withContext(dispatchers.io) {
            val entity = musicDownloadDao.getByDownloadId(downloadId)
            val completed = musicDownloadDao.observeCompleted().first().map { it.toProjection() }
            syncCompletedProjectionsToOfflineStore(completed)

            if (entity != null) {
                val projection = entity.toProjection()
                val legacy = projection.toLegacyTrack()
                trackSourceDao.upsert(
                    TrackSourceEntity(
                        trackId = entity.downloadId,
                        title = entity.originalTitle,
                        artist = entity.artist,
                        album = entity.album,
                        durationMs = entity.durationMs,
                        artworkUrl = projection.resolvedCoverUri,
                        localPath = entity.localFilePath,
                        contentUri = projection.resolvedLocalPlayableUri,
                        streamUrl = "",
                        mimeType = entity.mimeType,
                        playbackSource = PlaybackSource.DOWNLOADED.name,
                        legacyTrackId = legacy.id,
                        updatedAtMs = currentTimeMillis()
                    )
                )
            }
        }
    }

    /**
     * Starts reactive observation of completed Room downloads (`Music/Graphene Zero/`).
     * Local device MediaStore folder scanning is intentionally disabled in online-only mode.
     */
    @OptIn(FlowPreview::class)
    fun startObserving() {
        if (observationJob?.isActive == true) return
        observationJob = scope.launch {
            musicDownloadDao.observeCompleted()
                .map { rows -> rows.map { it.toProjection() } }
                .distinctUntilChanged()
                .debounce(200L)
                .collect { completed ->
                    syncCompletedProjectionsToOfflineStore(completed)
                }
        }
    }

    fun stopObserving() {
        observationJob?.cancel()
        observationJob = null
        mediaDebounceJob?.cancel()
        mediaDebounceJob = null
        mediaObserver?.let { obs ->
            runCatching { appContext.contentResolver.unregisterContentObserver(obs) }
        }
        mediaObserver = null
    }

    /**
     * Mirrors ECHO's preserved offline songs, Favorites banner, and playlists into `TrackSourceDao`
     * while preserving DOWNLOADED source tags and cached artwork paths.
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
                val preservedSource = when {
                    legacyTrack.artworkType == "downloaded" ||
                        existing?.playbackSource == PlaybackSource.DOWNLOADED.name -> PlaybackSource.DOWNLOADED
                    else -> base.playbackSource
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
                    localPath = legacyTrack.filePath,
                    contentUri = legacyTrack.contentUri,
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

    private fun registerMediaStoreObserver() {
        // Local device MediaStore audio scanning is permanently disabled in Graphene Zero.
    }

    private fun scheduleMediaStoreRefresh() {
        // No-op: Downloads only sync via Room DownloadDao and user-selected SAF folder verification.
    }

    private fun syncCompletedProjectionsToOfflineStore(completed: List<DownloadedTrackProjection>) {
        completedProjectionsCache = completed
        val verifiedOnly = completed.filter { it.resolvedLocalPlayableUri.isNotBlank() }
        if (verifiedOnly.isEmpty()) {
            legacyMusicRepository.syncDownloadedTracks(emptyList())
            return
        }
        val existingTracks = legacyMusicRepository.tracks.value
        val legacyDownloads = verifiedOnly.map { dl ->
            val dlId = if (dl.downloadId.startsWith("dl_")) dl.downloadId else "dl_${dl.downloadId}"
            val matchedExisting = existingTracks.firstOrNull { cur ->
                cur.id == dlId ||
                    cur.id == dl.downloadId ||
                    (dl.resolvedLocalPlayableUri.isNotBlank() &&
                        (cur.contentUri == dl.resolvedLocalPlayableUri || cur.filePath == dl.resolvedLocalPlayableUri))
            }
            dl.toLegacyTrack(
                preferredId = matchedExisting?.id ?: dlId,
                isFavorite = matchedExisting?.isFavorite == true ||
                    legacyMusicRepository.isFavoriteId(dlId) ||
                    legacyMusicRepository.isFavoriteId(dl.downloadId) ||
                    legacyMusicRepository.isFavoriteId(dl.remoteTrackId) ||
                    legacyMusicRepository.isFavoriteId("yt_${dl.remoteTrackId}") ||
                    legacyMusicRepository.isFavoriteId("youtube_music_${dl.remoteTrackId}") ||
                    legacyMusicRepository.isFavoriteId("youtube_music:${dl.remoteTrackId}") ||
                    legacyMusicRepository.isFavoriteId("dl_youtube_music:${dl.remoteTrackId}")
            )
        }
        legacyMusicRepository.syncDownloadedTracks(legacyDownloads)
    }

    fun hydrateIfDownloaded(track: TrackItem, alternateVideoId: String? = null): TrackItem {
        val currentUri = track.contentUri.ifBlank { track.localPath }
        if (track.playbackSource == PlaybackSource.DOWNLOADED && currentUri.isNotBlank() &&
            !currentUri.startsWith("http") && !currentUri.startsWith("graphene-stream://")
        ) {
            return track
        }
        val pool = completedProjectionsCache
        if (pool.isEmpty()) return track

        val candidates = buildSet {
            fun addRaw(raw: String?) {
                val clean = raw?.trim().orEmpty()
                if (clean.isEmpty()) return
                val extracted = if (clean.startsWith("graphene-stream://")) {
                    clean.removePrefix("graphene-stream://").substringAfter('/', "").substringBefore('?')
                } else {
                    clean
                }
                val stripped = extracted
                    .removePrefix("dl_youtube_music:")
                    .removePrefix("dl_jamendo:")
                    .removePrefix("dl_")
                    .removePrefix("youtube_music:")
                    .removePrefix("youtube_music_")
                    .removePrefix("yt_")
                    .trim()
                if (clean.isNotBlank()) add(clean.lowercase())
                if (stripped.isNotBlank()) add(stripped.lowercase())
            }
            addRaw(track.id)
            addRaw(track.legacyTrackId)
            addRaw(track.streamUrl)
            addRaw(track.contentUri)
            addRaw(alternateVideoId)
        }

        val normTitle = track.title.lowercase().replace(Regex("\\s+"), " ").trim()
        val normArtist = track.artist.lowercase().replace(Regex("\\s+"), " ").trim()

        fun hasUsableLocalTarget(dl: DownloadedTrackProjection): String? {
            val u = dl.fileUri.trim()
            if (u.startsWith("content://") || u.startsWith("file://")) return u
            val p = dl.localFilePath.trim()
            if (p.startsWith("/") && java.io.File(p).exists()) return p
            return null
        }

        val matched = pool.firstOrNull { dl ->
            hasUsableLocalTarget(dl) != null && (
                dl.remoteTrackId.trim().lowercase() in candidates ||
                    dl.downloadId.trim().lowercase() in candidates ||
                    "dl_${dl.downloadId}".lowercase() in candidates
                )
        } ?: if (normTitle.isNotBlank() && normArtist.isNotBlank()) {
            pool.firstOrNull { dl ->
                hasUsableLocalTarget(dl) != null &&
                    dl.originalTitle.lowercase().replace(Regex("\\s+"), " ").trim() == normTitle &&
                    dl.artist.lowercase().replace(Regex("\\s+"), " ").trim() == normArtist
            }
        } else null

        val usableUri = matched?.let(::hasUsableLocalTarget) ?: return track
        return track.copy(
            playbackSource = PlaybackSource.DOWNLOADED,
            localPath = matched.localFilePath.ifBlank { track.localPath },
            contentUri = usableUri,
            streamUrl = usableUri,
            mimeType = matched.mimeType.ifBlank { track.mimeType },
            artworkUrl = matched.localCoverPath.ifBlank { track.artworkUrl }
        )
    }

    private fun DownloadedTrackEntity.toProjection(): DownloadedTrackProjection =
        DownloadedTrackProjection(
            downloadId = downloadId,
            provider = runCatching { ProviderSource.valueOf(provider) }.getOrDefault(ProviderSource.AUDIUS),
            remoteTrackId = remoteTrackId,
            originalTitle = originalTitle,
            artist = artist,
            album = album,
            artworkUri = artworkUri,
            localCoverPath = localCoverPath,
            durationMs = durationMs,
            fileUri = fileUri,
            localFilePath = localFilePath,
            relativePath = relativePath,
            fileName = fileName,
            mimeType = mimeType,
            audioFormat = audioFormat
        )
}
