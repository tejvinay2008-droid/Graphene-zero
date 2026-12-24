package com.echo.musicplayer.data

import com.echo.musicplayer.model.Album
import com.echo.musicplayer.model.Artist
import com.echo.musicplayer.model.DirectoryFolder
import com.echo.musicplayer.model.HistoryItem
import com.echo.musicplayer.model.Playlist
import com.echo.musicplayer.model.Track
import com.echo.musicplayer.music.domain.OnlineArtist
import com.echo.musicplayer.music.download.PLAYLIST_DOWNLOAD_ID
import com.echo.musicplayer.music.library.UnifiedLibraryDeduplicator
import com.echo.musicplayer.platform.echoIoDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

sealed class ScanningStatus {
    object Idle : ScanningStatus()
    data class Scanning(val progress: Float = 0f, val foundCount: Int = 0) : ScanningStatus()
    data class Success(val totalScanned: Int) : ScanningStatus()
    data class Error(val message: String) : ScanningStatus()
}

data class RecommendationSeed(
    val videoId: String,
    val trackId: String,
    val title: String,
    val artistName: String,
    val artistBrowseId: String = ""
)

enum class HomeRecommendationShelf(val label: String) {
    FOR_YOU("For You"),
    SIMILAR("More Like Recent"),
    ARTIST_MIXES("Artist Mixes")
}

data class RecentExclusionSnapshot(
    val rawIds: Set<String>,
    val videoIds: Set<String>,
    val signatures: Set<String>,
    val genericTitleKeys: Set<String>
)

/**
 * Single source of truth repository for ECHO music content.
 * Follows approved Compose Multiplatform architecture.
 * Driven strictly by real scanned audio files, actual user listening stats, and user playlists.
 */
class MusicRepository(
    private val enableAutoRestore: Boolean = true
) {

    private val _tracks = MutableStateFlow<List<Track>>(emptyList())
    val tracks: StateFlow<List<Track>> = _tracks.asStateFlow()

    private val _albums = MutableStateFlow<List<Album>>(emptyList())
    val albums: StateFlow<List<Album>> = _albums.asStateFlow()

    private val _artists = MutableStateFlow<List<Artist>>(emptyList())
    val artists: StateFlow<List<Artist>> = _artists.asStateFlow()

    private val _followedArtists = MutableStateFlow<List<Artist>>(emptyList())
    val followedArtists: StateFlow<List<Artist>> = _followedArtists.asStateFlow()

    private val _downloadPlaylistCover = MutableStateFlow("")
    val downloadPlaylistCover: StateFlow<String> = _downloadPlaylistCover.asStateFlow()

    private val _mostListenedCover = MutableStateFlow("")
    val mostListenedCover: StateFlow<String> = _mostListenedCover.asStateFlow()

    private val _songsOrderIds = MutableStateFlow<List<String>>(emptyList())
    val songsOrderIds: StateFlow<List<String>> = _songsOrderIds.asStateFlow()

    private val _downloadOrderIds = MutableStateFlow<List<String>>(emptyList())
    val downloadOrderIds: StateFlow<List<String>> = _downloadOrderIds.asStateFlow()

    private val _playlists = MutableStateFlow<List<Playlist>>(
        listOf(
            Playlist(
                id = "pl_liked",
                title = "Favorite",
                trackCount = 0,
                coverArtworkType = "liked",
                tracks = emptyList(),
                isLikedSongs = true,
                isUserCreated = false
            )
        )
    )
    val playlists: StateFlow<List<Playlist>> = _playlists.asStateFlow()

    private val _history = MutableStateFlow<List<HistoryItem>>(emptyList())
    val history: StateFlow<List<HistoryItem>> = _history.asStateFlow()

    private val _folders = MutableStateFlow<List<DirectoryFolder>>(emptyList())
    val folders: StateFlow<List<DirectoryFolder>> = _folders.asStateFlow()

    private val _activePlaylistDetailId = MutableStateFlow<String?>(null)
    val activePlaylistDetailId: StateFlow<String?> = _activePlaylistDetailId.asStateFlow()

    fun setActivePlaylistDetailId(id: String?) {
        _activePlaylistDetailId.value = id
    }

    private val _activeArtistDetailId = MutableStateFlow<String?>(null)
    val activeArtistDetailId: StateFlow<String?> = _activeArtistDetailId.asStateFlow()

    private val _previewArtist = MutableStateFlow<Artist?>(null)
    val previewArtist: StateFlow<Artist?> = _previewArtist.asStateFlow()

    fun setActiveArtistDetailId(id: String?) {
        _activeArtistDetailId.value = id
        if (id != null) {
            _previewArtist.value = null
        }
    }

    fun setPreviewArtist(artist: Artist?) {
        _previewArtist.value = artist
        if (artist != null) {
            _activeArtistDetailId.value = null
        }
    }

    fun openArtistForTrack(track: Track) {
        val rawArtist = track.artist.trim()
        if (rawArtist.isEmpty()) {
            setActiveArtistDetailId(null)
            setPreviewArtist(null)
            return
        }
        val cleanName = rawArtist
            .split(",", "&", " feat. ", " ft. ", " feat ", " ft ", ignoreCase = true)
            .firstOrNull()
            ?.trim()
            .orEmpty()
            .ifEmpty { rawArtist }
        val normName = normalizeArtistKey(cleanName)
        val browseId = track.artistBrowseId.trim()
        val existingFollowed = _followedArtists.value.firstOrNull { existing ->
            (browseId.isNotBlank() && existing.id.contains(browseId)) ||
                normalizeArtistKey(existing.name) == normName
        }
        if (existingFollowed != null) {
            setPreviewArtist(null)
            setActiveArtistDetailId(existingFollowed.id)
        } else {
            val targetId = if (browseId.isNotBlank()) "youtube_music_artist_$browseId"
            else "preview_artist_${normName.hashCode()}"
            setPreviewArtist(
                Artist(
                    id = targetId,
                    name = cleanName,
                    genre = "Online Artist",
                    monthlyListeners = "Online",
                    followers = "Online",
                    bio = "",
                    photoUri = track.artworkUri
                )
            )
        }
    }

    private val _activeAlbumDetailId = MutableStateFlow<String?>(null)
    val activeAlbumDetailId: StateFlow<String?> = _activeAlbumDetailId.asStateFlow()

    fun setActiveAlbumDetailId(id: String?) {
        _activeAlbumDetailId.value = id
    }

    private val _isScannedLibrary = MutableStateFlow(false)
    val isScannedLibrary: StateFlow<Boolean> = _isScannedLibrary.asStateFlow()

    private val _scanningStatus = MutableStateFlow<ScanningStatus>(ScanningStatus.Idle)
    val scanningStatus: StateFlow<ScanningStatus> = _scanningStatus.asStateFlow()

    // Testing state for empty library verification
    private val _isEmptyTestMode = MutableStateFlow(false)
    val isEmptyTestMode: StateFlow<Boolean> = _isEmptyTestMode.asStateFlow()

    private var nextEntityId = 1000L

    private val KEY_FAVORITES = "echo_favorite_track_ids"
    private val KEY_HISTORY = "echo_listening_history_ids"
    private val KEY_USER_PLAYLISTS = "echo_user_playlists_v2"
    private val KEY_LIKED_PLAYLIST_META = "echo_liked_playlist_meta_v1"
    private val KEY_PLAY_STATS = "echo_listening_play_stats"
    private val KEY_HOME_REC_ORDER = "echo_home_rec_order_v1"
    private val KEY_METADATA_OVERRIDES = "echo_metadata_overrides_v2"
    private val KEY_ORIGINAL_TRACK_META = "echo_original_track_meta_v1"
    private val KEY_CACHED_LIBRARY_V1 = "echo_cached_library_v1"
    private val KEY_SAVED_SONGS_V1 = "echo_saved_songs_v1"
    private val KEY_ONLINE_PLAYED_TRACKS_V1 = "echo_online_played_tracks_v1"
    private val KEY_LAST_PLAYED_ID = "echo_last_played_track_id"
    private val KEY_USER_ALBUMS = "echo_user_albums_v1"
    private val KEY_HIDDEN_ALBUMS = "echo_hidden_albums_v1"
    private val KEY_FAVORITE_TRACKS_V1 = "echo_favorite_tracks_v1"
    private val KEY_PLAYLIST_TRACKS_V1 = "echo_playlist_tracks_v1"
    private val KEY_DOWNLOAD_PLAYLIST_COVER = "echo_download_playlist_cover_v1"
    private val KEY_MOST_LISTENED_COVER = "echo_most_listened_cover_v1"
    private val KEY_SONGS_ORDER = "echo_songs_order_v1"
    private val KEY_DOWNLOAD_ORDER = "echo_download_order_v1"
    private val KEY_FOLLOWED_ARTISTS_V1 = "echo_followed_artists_v1"
    private val KEY_LISTENED_SONG_COUNTER_V1 = "echo_listened_song_counter_v1"
    private val KEY_ROLLING_SEEDS_V1 = "echo_rolling_rec_seeds_v1"
    private val KEY_LAST_QUALIFIED_LISTEN_ID = "echo_last_qualified_listen_id_v1"
    private val KEY_REC_CACHE_EPOCH_V1 = "echo_rec_cache_epoch_v1"
    private val KEY_REC_CACHE_TRACKS_V1 = "echo_rec_cache_tracks_v1"
    private val KEY_RECAP_EVENTS = "echo_recap_play_events_v1"

    private val _recapEvents = MutableStateFlow<List<com.echo.musicplayer.recap.RecapPlayEvent>>(emptyList())
    val recapEvents: StateFlow<List<com.echo.musicplayer.recap.RecapPlayEvent>> = _recapEvents.asStateFlow()

    private val _userAlbums = mutableListOf<Album>()
    private val _hiddenAlbumKeys = mutableSetOf<String>()

    private val ioScope = CoroutineScope(echoIoDispatcher + SupervisorJob())
    private val restoreMutex = Mutex()
    private val _isInitialLoadComplete = MutableStateFlow(false)
    val isInitialLoadComplete: StateFlow<Boolean> = _isInitialLoadComplete.asStateFlow()
    private val _hasResolvedNameOverrides = MutableStateFlow(false)
    val hasResolvedNameOverrides: StateFlow<Boolean> = _hasResolvedNameOverrides.asStateFlow()
    private var _hasLoadedPersistedMeta = false

    private val _savedSongs = mutableMapOf<String, Track>()
    private val _onlinePlayedTracks = linkedMapOf<String, Track>()
    private val _onlineRecommendedTracks = MutableStateFlow<List<Track>>(emptyList())
    private val _onboardingSimilarShelfLabel = MutableStateFlow<String?>(null)
    val onboardingSimilarShelfLabel: StateFlow<String?> = _onboardingSimilarShelfLabel.asStateFlow()
    private val _onboardingArtistMixShelfLabel = MutableStateFlow<String?>(null)
    val onboardingArtistMixShelfLabel: StateFlow<String?> = _onboardingArtistMixShelfLabel.asStateFlow()

    data class TrackOverride(
        val trackId: String,
        val filePath: String,
        val title: String,
        val artist: String,
        val artworkUri: String
    )

    data class OriginalTrackMeta(
        val trackId: String,
        val filePath: String,
        val originalTitle: String,
        val originalArtist: String
    )

    private val _trackOverrides = mutableMapOf<String, TrackOverride>()
    private val _originalTrackMeta = mutableMapOf<String, OriginalTrackMeta>()

    private fun refreshResolvedNameOverrideFlag() {
        val anyNameChange = _originalTrackMeta.values.any { orig ->
            val ov = _trackOverrides[orig.trackId] ?: _trackOverrides[orig.filePath]
            ov != null && ((ov.title.isNotBlank() && ov.title != orig.originalTitle) ||
                    (ov.artist.isNotBlank() && ov.artist != orig.originalArtist))
        }
        _hasResolvedNameOverrides.value = anyNameChange
    }

    private fun persistOriginalTrackMeta() {
        val snapshot = _originalTrackMeta.values.distinctBy { it.trackId }
        ioScope.launch {
            try {
                val lines = snapshot.map { orig ->
                    val t = orig.originalTitle.replace("\t", " ").replace("\n", " ")
                    val a = orig.originalArtist.replace("\t", " ").replace("\n", " ")
                    val p = orig.filePath.replace("\t", " ").replace("\n", " ")
                    "${orig.trackId}\t$p\t$t\t$a"
                }
                com.echo.musicplayer.platform.PlatformStorage.setString(KEY_ORIGINAL_TRACK_META, lines.joinToString("\n"))
            } catch (_: Throwable) {}
        }
    }

    private fun loadPersistedOriginalTrackMeta() {
        try {
            val raw = com.echo.musicplayer.platform.PlatformStorage.getString(KEY_ORIGINAL_TRACK_META, "")
            if (raw.isNotBlank()) {
                for (line in raw.split("\n")) {
                    val parts = line.split("\t")
                    if (parts.size >= 4) {
                        val orig = OriginalTrackMeta(
                            trackId = parts[0],
                            filePath = parts[1],
                            originalTitle = parts[2],
                            originalArtist = parts[3]
                        )
                        if (orig.trackId.isNotBlank()) {
                            _originalTrackMeta[orig.trackId] = orig
                        }
                    }
                }
            }
        } catch (_: Throwable) {}
    }

    fun getOriginalTrackMeta(trackId: String): OriginalTrackMeta? = _originalTrackMeta[trackId]

    private fun persistOverrides() {
        val snapshot = _trackOverrides.values.distinctBy { it.trackId.ifBlank { it.filePath } }
        ioScope.launch {
            try {
                val lines = snapshot.map { ov ->
                    val t = ov.title.replace("\t", " ").replace("\n", " ")
                    val a = ov.artist.replace("\t", " ").replace("\n", " ")
                    val p = ov.filePath.replace("\t", " ").replace("\n", " ")
                    val art = ov.artworkUri.replace("\t", " ").replace("\n", " ")
                    "${ov.trackId}\t$p\t$t\t$a\t$art"
                }
                com.echo.musicplayer.platform.PlatformStorage.setString(KEY_METADATA_OVERRIDES, lines.joinToString("\n"))
            } catch (_: Throwable) {}
        }
        refreshResolvedNameOverrideFlag()
    }

    private fun loadPersistedOverrides() {
        try {
            val raw = com.echo.musicplayer.platform.PlatformStorage.getString(KEY_METADATA_OVERRIDES, "")
            if (raw.isNotBlank()) {
                var sanitizedAny = false
                val lines = raw.split("\n")
                for (line in lines) {
                    val parts = line.split("\t")
                    if (parts.size >= 5) {
                        var loadedTitle = parts[2]
                        if (com.echo.musicplayer.ai.engine.MetadataResolutionEngine.isPureModifierOrInvalidTitle(loadedTitle) ||
                            loadedTitle.contains("Down)", ignoreCase = true)
                        ) {
                            // Heal corrupted legacy "slowed" override titles on load
                            loadedTitle = _originalTrackMeta[parts[0]]?.originalTitle ?: ""
                            sanitizedAny = true
                        }
                        val ov = TrackOverride(
                            trackId = parts[0],
                            filePath = parts[1],
                            title = loadedTitle,
                            artist = parts[3],
                            artworkUri = parts[4]
                        )
                        if (ov.filePath.isNotBlank()) {
                            _trackOverrides[ov.filePath] = ov
                        }
                        if (ov.trackId.isNotBlank()) {
                            _trackOverrides[ov.trackId] = ov
                        }
                    }
                }
                if (sanitizedAny) persistOverrides()
            }
            refreshResolvedNameOverrideFlag()
        } catch (_: Throwable) {}
    }

    // Real listening play counts: trackId -> total plays
    private val _trackPlayCounts = mutableMapOf<String, Int>()
    // Monthly listening play counts: trackId -> monthly plays
    private val _monthlyPlayCounts = mutableMapOf<String, Int>()
    // Last played epoch timestamp per trackId for ORDER BY playCount DESC, lastPlayedAt DESC tie-breaking
    private val _trackLastPlayedAtMs = mutableMapOf<String, Long>()
    private var _currentMonthKeyRecorded: String = ""

    data class MostListenedTrackEntry(
        val track: Track,
        val playCount: Int,
        val lastPlayedAtMs: Long
    )

    // Reactive StateFlows for top played tracks
    private val _topPlayedTrack = MutableStateFlow<Track?>(null)
    val topPlayedTrack: StateFlow<Track?> = _topPlayedTrack.asStateFlow()

    private val _topPlayedCount = MutableStateFlow(0)
    val topPlayedCount: StateFlow<Int> = _topPlayedCount.asStateFlow()

    private val _totalPlayCount = MutableStateFlow(0)
    val totalPlayCount: StateFlow<Int> = _totalPlayCount.asStateFlow()

    private val _mostListenedTracks = MutableStateFlow<List<MostListenedTrackEntry>>(emptyList())
    val mostListenedTracks: StateFlow<List<MostListenedTrackEntry>> = _mostListenedTracks.asStateFlow()

    private val _monthlyTopTrack = MutableStateFlow<Track?>(null)
    val monthlyTopTrack: StateFlow<Track?> = _monthlyTopTrack.asStateFlow()

    private val _recommendedTracks = MutableStateFlow<List<Track>>(emptyList())
    val recommendedTracks: StateFlow<List<Track>> = _recommendedTracks.asStateFlow()

    private val _similarPlayTracks = MutableStateFlow<List<Track>>(emptyList())
    val similarPlayTracks: StateFlow<List<Track>> = _similarPlayTracks.asStateFlow()

    private val _artistMixTracks = MutableStateFlow<List<Track>>(emptyList())
    val artistMixTracks: StateFlow<List<Track>> = _artistMixTracks.asStateFlow()

    private val _listenedSongCounter = MutableStateFlow(0)
    val listenedSongCounter: StateFlow<Int> = _listenedSongCounter.asStateFlow()

    private val _recommendationBatchEpoch = MutableStateFlow(0)
    val recommendationBatchEpoch: StateFlow<Int> = _recommendationBatchEpoch.asStateFlow()

    private val _rollingSeeds = MutableStateFlow<List<RecommendationSeed>>(emptyList())
    val rollingSeeds: StateFlow<List<RecommendationSeed>> = _rollingSeeds.asStateFlow()

    private var _cachedRecommendationEpoch: Int = -1
    private var _lastQualifiedListenTrackId: String = ""

    private val _customRecommendedOrder = mutableListOf<String>()
    private val _favoriteOrderIds = mutableListOf<String>()
    private val _favoriteTrackSnapshots = linkedMapOf<String, Track>()
    private val _playlistTrackSnapshots = linkedMapOf<String, Track>()
    private val _favoriteIds = MutableStateFlow<Set<String>>(emptySet())
    val favoriteIds: StateFlow<Set<String>> = _favoriteIds.asStateFlow()

    // No heavy blocking disk reads in init; preload asynchronously via restorePersistedStateAsync()
    init {
        if (enableAutoRestore) {
            ioScope.launch {
                restorePersistedStateAsync()
            }
        }
    }

    fun setLastPlayedTrackId(trackId: String) {
        if (trackId.isBlank() || trackId == "none") return
        ioScope.launch {
            try {
                com.echo.musicplayer.platform.PlatformStorage.setString(KEY_LAST_PLAYED_ID, trackId)
            } catch (_: Throwable) {}
        }
    }

    fun markInitialLoadComplete() {
        _isInitialLoadComplete.value = true
    }

    /**
     * Restores saved songs, persisted library tracks, playlists, Liked Songs cover, overrides,
     * and preloads initial visible artwork bitmaps off the Main thread during the launch animation.
     */
    suspend fun restorePersistedStateAsync() = withContext(echoIoDispatcher) {
        restoreMutex.withLock {
            if (_hasLoadedPersistedMeta && _isInitialLoadComplete.value) {
                return@withLock
            }

            // Warm SharedPreferences song cover cache & migrate legacy filesDir/song_covers off Main thread
            com.echo.musicplayer.platform.PlatformStorage.warmCachesSync()
            com.echo.musicplayer.settings.EchoPreferencesManager.instance.ensureLoadedSync()

            if (!_hasLoadedPersistedMeta) {
                loadPersistedOriginalTrackMeta()
                loadPersistedOverrides()
                loadPersistedPlayStats()
                loadPersistedRecapEvents()
                loadPersistedHomeRecOrder()
                loadPersistedSavedSongs()
                loadPersistedOnlinePlayedTracks()
                loadPersistedDownloadPlaylistCover()
                loadPersistedMostListenedCover()
                loadPersistedSongsOrder()
                loadPersistedDownloadOrder()
                loadPersistedFollowedArtists()
                loadPersistedRecommendationState()
                _hasLoadedPersistedMeta = true
            }

            val cachedTracks = loadCachedLibraryTracks()
            val mergedInitial = mergeTracksWithSavedSongs(cachedTracks)

            if (mergedInitial.isNotEmpty() && _tracks.value.isEmpty()) {
                applyLibrarySnapshot(mergedInitial, emptyList(), isManualRescan = false, persistCache = false)
                // Map & pre-warm all local song covers (cacheDir/song_covers/), artist covers (filesDir/artist_covers/),
                // and playlist covers (filesDir/playlist_covers/) in parallel during the launch animation.
                preloadAllCoversDuringLaunch()
                autoMarkTasteOnboardingIfExistingUserData()
                _isInitialLoadComplete.value = true
            } else if (_tracks.value.isNotEmpty()) {
                preloadAllCoversDuringLaunch()
                autoMarkTasteOnboardingIfExistingUserData()
                _isInitialLoadComplete.value = true
            } else {
                _isScannedLibrary.value = true
                loadPersistedFavorites(syncPlayback = false)
                loadPersistedHistory()
                ensureRollingSeedsFromHistoryIfEmpty()
                loadPersistedPlaylists()
                loadPersistedAlbumsState()
                updateTopTracksState()
                try {
                    val lastPlayedId = com.echo.musicplayer.platform.PlatformStorage.getString(KEY_LAST_PLAYED_ID, "")
                    val pool = recommendationTrackPool()
                    val restoredTrack = pool.firstOrNull { it.id == lastPlayedId }
                        ?: _history.value.firstOrNull()?.track
                        ?: pool.firstOrNull()
                    com.echo.musicplayer.playback.EchoPlaybackManager.instance.restoreInitialTrackIfUnset(
                        restoredTrack,
                        pool
                    )
                } catch (_: Throwable) {}
                preloadPlaylistCoversOnly()
                autoMarkTasteOnboardingIfExistingUserData()
                _isInitialLoadComplete.value = true
            }
        }
    }

    private suspend fun preloadPlaylistCoversOnly() {
        prefetchKeyLibraryShelves()
        val uris = _playlists.value
            .map { it.coverArtworkType.trim() }
            .filter { it.isFastLocalArtworkUri() }
            .distinct()
        if (uris.isEmpty()) return
        withTimeoutOrNull(300L) {
            com.echo.musicplayer.ui.image.ArtworkCache.preloadBatch(uris.take(12), maxConcurrent = 4)
        }
    }

    /**
     * Proactively triggers non-blocking cover prefetch across Home recommendations,
     * Most Listened, Featured track, History, Playlists, Artists, and top Songs so covers
     * decode from SHA-256 disk cache in <5ms or fetch deduplicated off the Main thread.
     */
    private fun prefetchKeyLibraryShelves() {
        val heroTracks = buildList {
            com.echo.musicplayer.playback.EchoPlaybackManager.instance.currentTrack.value?.let { add(it) }
            _topPlayedTrack.value?.let { add(it) }
            _monthlyTopTrack.value?.let { add(it) }
        }
        if (heroTracks.isNotEmpty()) {
            com.echo.musicplayer.ui.image.ArtworkCache.prefetch(
                tracks = heroTracks,
                targetSizePx = com.echo.musicplayer.ui.image.ArtworkCache.HERO_ARTWORK_SIZE_PX,
                maxItems = heroTracks.size
            )
        }
        val mostListenedUri = _mostListenedCover.value.trim()
        if (mostListenedUri.isNotBlank()) {
            com.echo.musicplayer.ui.image.ArtworkCache.prefetchUris(
                uris = listOf(mostListenedUri),
                targetSizePx = com.echo.musicplayer.ui.image.ArtworkCache.HERO_ARTWORK_SIZE_PX,
                maxItems = 1
            )
        }
        val listTracks = (_onlineRecommendedTracks.value.take(18) +
            _similarPlayTracks.value.take(10) +
            _artistMixTracks.value.take(10) +
            _tracks.value.take(24) +
            _history.value.take(24).map { it.track })
        if (listTracks.isNotEmpty()) {
            com.echo.musicplayer.ui.image.ArtworkCache.prefetch(
                tracks = listTracks,
                targetSizePx = com.echo.musicplayer.ui.image.ArtworkCache.DEFAULT_THUMBNAIL_SIZE_PX,
                maxItems = 48
            )
        }
        val playlistAndArtistUris = (_playlists.value.take(12).map { it.coverArtworkType.trim() } +
            _artists.value.take(16).mapNotNull { artist ->
                artist.photoUri.trim().ifBlank {
                    com.echo.musicplayer.platform.PlatformStorage.getCachedArtistCoverPath(artist.name)
                }?.takeIf { it.isNotBlank() }
            }).distinct()
        if (playlistAndArtistUris.isNotEmpty()) {
            com.echo.musicplayer.ui.image.ArtworkCache.prefetchUris(
                uris = playlistAndArtistUris,
                targetSizePx = com.echo.musicplayer.ui.image.ArtworkCache.HERO_ARTWORK_SIZE_PX,
                maxItems = 24
            )
        }
    }

    /**
     * Bounded-concurrency Dispatchers.IO startup cover preloader.
     * Pre-warms custom UI icons, all playlists, all artists (filesDir/artist_covers/), and all local songs
     * (cacheDir/song_covers/ + local URIs) while the launch animation is displayed, with a clean timeout cap
     * so large libraries transition immediately and continue warming any remaining covers silently in background.
     */
    private suspend fun preloadAllCoversDuringLaunch() {
        prefetchKeyLibraryShelves()
        val priorityUris = linkedSetOf<String>()
        val secondaryUris = linkedSetOf<String>()

        // 1. Active track, top tracks, and playlists first
        com.echo.musicplayer.playback.EchoPlaybackManager.instance.currentTrack.value?.artworkUri?.let {
            if (it.isFastLocalArtworkUri()) priorityUris.add(it.trim())
        }
        _topPlayedTrack.value?.artworkUri?.let {
            if (it.isFastLocalArtworkUri()) priorityUris.add(it.trim())
        }
        _monthlyTopTrack.value?.artworkUri?.let {
            if (it.isFastLocalArtworkUri()) priorityUris.add(it.trim())
        }
        _playlists.value.forEach { pl ->
            val cov = pl.coverArtworkType.trim()
            if (cov.isFastLocalArtworkUri()) priorityUris.add(cov)
        }
        _albums.value.forEach { alb ->
            val cov = alb.coverUri.trim()
            if (cov.isFastLocalArtworkUri()) priorityUris.add(cov)
        }

        // 2. All Artist covers (filesDir/artist_covers/ + known/local URIs)
        _artists.value.forEach { artist ->
            val art = artist.photoUri.trim().ifBlank {
                com.echo.musicplayer.platform.PlatformStorage.getCachedArtistCoverPath(artist.name)
                    ?: com.echo.musicplayer.ai.artist.ArtistImageRetrievalEngine.getKnownArtistPhoto(artist.name)
            }.trim()
            if (art.isFastLocalArtworkUri()) {
                priorityUris.add(art)
            }
        }

        // 3. All Song covers (prioritize initial 24 visible tracks, then all remaining local song_covers/)
        val allTracksSnapshot = _tracks.value
        allTracksSnapshot.forEachIndexed { idx, trk ->
            val art = trk.artworkUri.trim().ifBlank {
                com.echo.musicplayer.platform.PlatformStorage.getCachedSongCoverPath(trk.id, trk.filePath) ?: ""
            }.trim()
            if (art.isFastLocalArtworkUri()) {
                if (idx < 24) priorityUris.add(art) else secondaryUris.add(art)
            }
        }

        // Pre-warm custom player icons off Main thread too
        val iconsWarmJob = ioScope.async {
            runCatching {
                com.echo.musicplayer.ui.components.EchoPlayerIcons.addToPlaylistBitmap
                com.echo.musicplayer.ui.components.EchoPlayerIcons.lyricsBitmap
                com.echo.musicplayer.ui.components.EchoPlayerIcons.playerQueueBitmap
                com.echo.musicplayer.ui.components.EchoPlayerIcons.repeatShuffleBitmap
                com.echo.musicplayer.ui.components.EchoPlayerIcons.lyricsNoteSparkleBitmap
            }
        }

        val remainingUris = (secondaryUris - priorityUris).toList()
        if (priorityUris.isNotEmpty() || remainingUris.isNotEmpty()) {
            val orderedAll = priorityUris.toList() + remainingUris
            // Warm all covers within a bounded 1400ms launch cap using 6 concurrent IO workers
            withTimeoutOrNull(1400L) {
                com.echo.musicplayer.ui.image.ArtworkCache.preloadBatch(orderedAll, maxConcurrent = 6)
            }
            // Any overflow (only for very large libraries > ~400 covers) finishes warming in background
            val stillUnwarmed = orderedAll.filter { com.echo.musicplayer.ui.image.ArtworkCache.getBitmap(it) == null }
            if (stillUnwarmed.isNotEmpty()) {
                ioScope.launch {
                    com.echo.musicplayer.ui.image.ArtworkCache.preloadBatch(stillUnwarmed, maxConcurrent = 4)
                }
            }
        }
        withTimeoutOrNull(150L) { iconsWarmJob.await() }
    }

    private fun String.isFastLocalArtworkUri(): Boolean {
        val t = trim()
        if (t.isBlank()) return false
        return !(t.startsWith("http://") || t.startsWith("https://"))
    }

    private fun loadPersistedSavedSongs() {
        try {
            val raw = com.echo.musicplayer.platform.PlatformStorage.getString(KEY_SAVED_SONGS_V1, "")
            if (raw.isBlank()) return
            raw.split("\n").forEach { line ->
                val p = line.split("\t")
                if (p.size >= 13) {
                    val id = p[0]
                    val filePath = p[6]
                    val contentUri = p[10]
                    val isReadable = com.echo.musicplayer.platform.PlatformSongStorage.isSavedAudioReadable(filePath) ||
                        com.echo.musicplayer.platform.PlatformSongStorage.isSavedAudioReadable(contentUri)
                    if (id.isNotBlank() && isReadable) {
                        val cachedCover = com.echo.musicplayer.platform.PlatformStorage.getCachedSongCoverPath(id, filePath)
                        val persistedArt = cachedCover ?: p[12]
                        val candidate = Track(
                            id = id,
                            title = p[1],
                            artist = p[2],
                            album = p[3],
                            durationSeconds = p[4].toIntOrNull() ?: 0,
                            audioFormat = p[5],
                            filePath = filePath,
                            primaryColor = androidx.compose.ui.graphics.Color(0xFF2D2328),
                            secondaryColor = androidx.compose.ui.graphics.Color(0xFF4C4B4D),
                            isFavorite = p[7] == "1",
                            isExplicit = p[8] == "1",
                            artworkType = when {
                                persistedArt.contains("_mono") -> "monogram_file"
                                persistedArt.isNotBlank() -> p[9].ifBlank { "online" }
                                else -> p[9]
                            },
                            contentUri = contentUri,
                            albumId = p[11].toLongOrNull() ?: 0L,
                            artworkUri = persistedArt
                        )
                        if (isOnlineOrDownloadedTrack(candidate) && !id.startsWith("local_") && !id.startsWith("dl_saf:")) {
                            _savedSongs[id] = candidate
                        }
                    }
                }
            }
        } catch (_: Throwable) {}
    }

    private fun persistSavedSongsAsync() {
        val snapshot = _savedSongs.values.toList()
        ioScope.launch {
            try {
                fun clean(s: String) = s.replace("\t", " ").replace("\n", " ")
                val lines = snapshot.map { t ->
                    listOf(
                        clean(t.id),
                        clean(t.title),
                        clean(t.artist),
                        clean(t.album),
                        t.durationSeconds.toString(),
                        clean(t.audioFormat),
                        clean(t.filePath),
                        if (t.isFavorite) "1" else "0",
                        if (t.isExplicit) "1" else "0",
                        clean(t.artworkType),
                        clean(t.contentUri),
                        t.albumId.toString(),
                        clean(t.artworkUri)
                    ).joinToString("\t")
                }
                com.echo.musicplayer.platform.PlatformStorage.setString(KEY_SAVED_SONGS_V1, lines.joinToString("\n"))
            } catch (_: Throwable) {}
        }
    }

    private fun mergeTracksWithSavedSongs(baseTracks: List<Track>): List<Track> {
        if (_savedSongs.isEmpty()) return baseTracks
        val seenIds = HashSet<String>(baseTracks.size + _savedSongs.size)
        val seenPaths = HashSet<String>(baseTracks.size + _savedSongs.size)
        val seenMediaIds = HashSet<String>(baseTracks.size + _savedSongs.size)
        val seenRelKeys = HashSet<String>(baseTracks.size + _savedSongs.size)

        fun savedMatchFor(track: Track): Track? {
            _savedSongs[track.id]?.let { return it }
            val mediaId = UnifiedLibraryDeduplicator.extractMediaStoreNumericId(track.id)
                ?: UnifiedLibraryDeduplicator.extractMediaStoreNumericId(track.contentUri)
            val relKey = UnifiedLibraryDeduplicator.normalizeRelativePathAndFileName(
                relativePath = null,
                fileName = null,
                filePath = track.filePath
            )
            val durationMs = track.durationSeconds.toLong() * 1000L
            return _savedSongs.values.firstOrNull { saved ->
                val savedMediaId = UnifiedLibraryDeduplicator.extractMediaStoreNumericId(saved.id)
                    ?: UnifiedLibraryDeduplicator.extractMediaStoreNumericId(saved.contentUri)
                val savedRelKey = UnifiedLibraryDeduplicator.normalizeRelativePathAndFileName(
                    relativePath = null,
                    fileName = null,
                    filePath = saved.filePath
                )
                (track.filePath.isNotBlank() && saved.filePath == track.filePath) ||
                    (track.contentUri.isNotBlank() && saved.contentUri == track.contentUri) ||
                    (mediaId != null && savedMediaId == mediaId) ||
                    (relKey != null && savedRelKey == relKey) ||
                    UnifiedLibraryDeduplicator.isSameAudioMetadata(
                        titleA = track.title,
                        artistA = track.artist,
                        durationMsA = durationMs,
                        titleB = saved.title,
                        artistB = saved.artist,
                        durationMsB = saved.durationSeconds.toLong() * 1000L
                    )
            }
        }

        val merged = ArrayList<Track>(baseTracks.size + _savedSongs.size)
        for (trk in baseTracks) {
            val matchedSaved = savedMatchFor(trk)
            val effective = if (matchedSaved != null) {
                val preferSavedCover = matchedSaved.artworkType == "downloaded" &&
                    matchedSaved.artworkUri.isNotBlank()
                trk.copy(
                    artworkType = if (matchedSaved.artworkType == "downloaded") "downloaded" else trk.artworkType,
                    artworkUri = if (preferSavedCover) matchedSaved.artworkUri else trk.artworkUri.ifBlank { matchedSaved.artworkUri },
                    isFavorite = trk.isFavorite || matchedSaved.isFavorite
                )
            } else trk

            seenIds.add(effective.id)
            if (matchedSaved != null) seenIds.add(matchedSaved.id)
            if (effective.filePath.isNotBlank()) seenPaths.add(effective.filePath)
            (UnifiedLibraryDeduplicator.extractMediaStoreNumericId(effective.id)
                ?: UnifiedLibraryDeduplicator.extractMediaStoreNumericId(effective.contentUri))
                ?.let { seenMediaIds.add(it) }
            UnifiedLibraryDeduplicator.normalizeRelativePathAndFileName(null, null, effective.filePath)
                ?.let { seenRelKeys.add(it) }
            merged.add(effective)
        }

        for (saved in _savedSongs.values) {
            if (saved.id in seenIds) continue
            if (saved.filePath.isNotBlank() && saved.filePath in seenPaths) continue
            val savedMediaId = UnifiedLibraryDeduplicator.extractMediaStoreNumericId(saved.id)
                ?: UnifiedLibraryDeduplicator.extractMediaStoreNumericId(saved.contentUri)
            if (savedMediaId != null && savedMediaId in seenMediaIds) continue
            val savedRelKey = UnifiedLibraryDeduplicator.normalizeRelativePathAndFileName(null, null, saved.filePath)
            if (savedRelKey != null && savedRelKey in seenRelKeys) continue
            val savedDurationMs = saved.durationSeconds.toLong() * 1000L
            if (merged.any { existing ->
                    UnifiedLibraryDeduplicator.isSameAudioMetadata(
                        titleA = existing.title,
                        artistA = existing.artist,
                        durationMsA = existing.durationSeconds.toLong() * 1000L,
                        titleB = saved.title,
                        artistB = saved.artist,
                        durationMsB = savedDurationMs
                    )
                }
            ) {
                continue
            }

            seenIds.add(saved.id)
            if (saved.filePath.isNotBlank()) seenPaths.add(saved.filePath)
            if (savedMediaId != null) seenMediaIds.add(savedMediaId)
            if (savedRelKey != null) seenRelKeys.add(savedRelKey)
            merged.add(saved)
        }
        return merged
    }

    /**
     * Non-destructively merges completed Phase 4 downloaded tracks into ECHO's offline library
     * so Songs, Artists, Albums, Favorites, Playlists, and History stay synchronized with zero duplicates.
     */
    fun syncDownloadedTracks(downloadedLegacyTracks: List<Track>) {
        val verifiedDownloads = downloadedLegacyTracks.filter {
            !it.id.startsWith("local_") && !it.id.startsWith("dl_saf:")
        }
        val existingIds = _savedSongs.keys.toSet()
        val newlyAddedIds = verifiedDownloads.map { it.id }.filter { it !in existingIds }
        val verifiedById = LinkedHashMap<String, Track>(verifiedDownloads.size + _savedSongs.size)
        verifiedDownloads.forEach { dl -> verifiedById[dl.id] = dl }
        // Preserve previously persisted readable downloads from earlier builds or saved_songs/
        // unless explicitly removed via removeDownloadedTrack(...).
        _savedSongs.values.forEach { prev ->
            if (prev.id !in verifiedById && !prev.id.startsWith("local_") && !prev.id.startsWith("dl_saf:")) {
                val readable = com.echo.musicplayer.platform.PlatformSongStorage.isSavedAudioReadable(prev.filePath) ||
                    com.echo.musicplayer.platform.PlatformSongStorage.isSavedAudioReadable(prev.contentUri)
                if (readable) {
                    verifiedById[prev.id] = prev
                }
            }
        }
        _savedSongs.clear()
        _savedSongs.putAll(verifiedById)
        persistSavedSongsAsync()
        if (newlyAddedIds.isNotEmpty()) {
            prependDownloadedOrderIds(newlyAddedIds)
        }
        applyLibrarySnapshot(_savedSongs.values.toList(), emptyList(), isManualRescan = false, persistCache = true)
    }

    private fun normalizeOfflineMetaKey(raw: String): String =
        raw.lowercase().replace(Regex("\\s+"), " ").trim()

    private fun extractComparableOfflineId(raw: String): String {
        val clean = raw.trim()
        if (clean.isEmpty()) return ""
        val withoutScheme = if (clean.startsWith("graphene-stream://")) {
            clean.removePrefix("graphene-stream://").substringAfter('/', "").substringBefore('?')
        } else {
            clean
        }
        return withoutScheme
            .removePrefix("dl_youtube_music:")
            .removePrefix("dl_jamendo:")
            .removePrefix("dl_")
            .removePrefix("youtube_music:")
            .removePrefix("youtube_music_")
            .removePrefix("yt_")
            .trim()
    }

    private fun isVerifiedLocalMediaTrack(track: Track): Boolean {
        if (track.id.startsWith("local_") || track.id.startsWith("dl_saf:")) return false
        val uri = track.contentUri.ifBlank { track.filePath }
        return uri.startsWith("content://") || uri.startsWith("file://") || uri.startsWith("/")
    }

    fun findDownloadedTrack(
        videoIdOrTrackId: String,
        title: String = "",
        artist: String = ""
    ): Track? {
        val rawTarget = extractComparableOfflineId(videoIdOrTrackId)
        val candidateIds = buildSet {
            val trimmed = videoIdOrTrackId.trim()
            if (trimmed.isNotBlank()) add(trimmed)
            if (rawTarget.isNotBlank()) {
                add(rawTarget)
                add("dl_youtube_music:$rawTarget")
                add("youtube_music:$rawTarget")
                add("youtube_music_$rawTarget")
                add("yt_$rawTarget")
            }
        }
        val normTitle = normalizeOfflineMetaKey(title)
        val normArtist = normalizeOfflineMetaKey(artist)
        val searchPool = (_savedSongs.values.asSequence() + _tracks.value.asSequence())
            .filter { isVerifiedLocalMediaTrack(it) }
            .toList()

        // 1. Exact or raw ID match
        if (candidateIds.isNotEmpty()) {
            searchPool.firstOrNull { candidate ->
                candidate.id in candidateIds ||
                    extractComparableOfflineId(candidate.id).let { it.isNotBlank() && it == rawTarget }
            }?.let { return it }
        }

        // 2. Normalized title + artist fallback
        if (normTitle.isNotBlank() && normArtist.isNotBlank()) {
            searchPool.firstOrNull { candidate ->
                normalizeOfflineMetaKey(candidate.title) == normTitle &&
                    normalizeOfflineMetaKey(candidate.artist) == normArtist
            }?.let { return it }
        }
        return null
    }

    fun hydrateDownloadedTrack(track: Track): Track {
        if (isVerifiedLocalMediaTrack(track)) return track
        val matched = findDownloadedTrack(track.id, track.title, track.artist)
            ?: track.contentUri.takeIf { it.isNotBlank() }?.let { uri ->
                findDownloadedTrack(uri, track.title, track.artist)
            }
            ?: return track
        val localUri = matched.contentUri.ifBlank { matched.filePath }
        if (localUri.isBlank()) return track
        return track.copy(
            contentUri = localUri,
            filePath = matched.filePath.ifBlank { track.filePath },
            mimeType = matched.mimeType.ifBlank { track.mimeType },
            audioFormat = matched.audioFormat.ifBlank { track.audioFormat },
            artworkUri = matched.artworkUri.ifBlank { track.artworkUri },
            artworkType = "downloaded"
        )
    }

    /**
     * Saves a downloaded audio track completely to MediaStore (IS_PENDING=0) and filesDir/saved_songs/,
     * registers it persistently, updates the local library immediately, and preserves its cover mapping.
     */
    suspend fun saveDownloadedSong(
        track: Track,
        audioBytes: ByteArray,
        fileExtension: String = "mp3",
        coverBytes: ByteArray? = null
    ): Track? {
        val persistedTrack = com.echo.musicplayer.platform.PlatformSongStorage.saveDownloadedSong(
            track = track,
            audioBytes = audioBytes,
            fileExtension = fileExtension,
            coverBytes = coverBytes
        ) ?: return null
        registerSavedTrack(persistedTrack)
        return persistedTrack
    }

    fun registerSavedTrack(track: Track) {
        // Re-insert so newly saved/downloaded tracks stay newest-first in library & custom orders
        val reordered = linkedMapOf<String, Track>()
        reordered[track.id] = track
        _savedSongs.forEach { (k, v) -> if (k != track.id) reordered[k] = v }
        _savedSongs.clear()
        _savedSongs.putAll(reordered)
        persistSavedSongsAsync()
        prependDownloadedOrderIds(listOf(track.id))
        val updated = mergeTracksWithSavedSongs(_tracks.value)
        applyLibrarySnapshot(updated, emptyList(), isManualRescan = false, persistCache = true)
    }

    fun prependDownloadedOrderIds(newTrackIds: List<String>) {
        val cleanIds = newTrackIds.map { it.trim() }.filter { it.isNotBlank() }.distinct()
        if (cleanIds.isEmpty()) return
        if (_songsOrderIds.value.isNotEmpty()) {
            val nextSongs = (cleanIds + _songsOrderIds.value.filter { it !in cleanIds }).distinct()
            if (nextSongs != _songsOrderIds.value) {
                _songsOrderIds.value = nextSongs
                persistIdListAsync(KEY_SONGS_ORDER, nextSongs)
            }
        }
        if (_downloadOrderIds.value.isNotEmpty()) {
            val nextDl = (cleanIds + _downloadOrderIds.value.filter { it !in cleanIds }).distinct()
            if (nextDl != _downloadOrderIds.value) {
                _downloadOrderIds.value = nextDl
                persistIdListAsync(KEY_DOWNLOAD_ORDER, nextDl)
            }
        }
    }

    private fun isOnlineOrDownloadedTrack(track: Track): Boolean {
        if (track.id.startsWith("local_") || track.id.startsWith("dl_saf:")) return false
        return track.artworkType == "online" ||
            track.artworkType == "downloaded" ||
            track.contentUri.startsWith("graphene-stream://") ||
            track.contentUri.startsWith("http") ||
            track.contentUri.startsWith("content://") ||
            track.contentUri.startsWith("file://") ||
            track.filePath.contains("Graphene Zero", ignoreCase = true) ||
            track.filePath.contains("saved_songs", ignoreCase = true) ||
            track.id.startsWith("dl_")
    }

    private fun loadPersistedOnlinePlayedTracks() {
        try {
            val raw = com.echo.musicplayer.platform.PlatformStorage.getString(KEY_ONLINE_PLAYED_TRACKS_V1, "")
            if (raw.isBlank()) return
            raw.split("\n").forEach { line ->
                val p = line.split("\t")
                if (p.size >= 13) {
                    val id = p[0]
                    if (id.isNotBlank()) {
                        _onlinePlayedTracks[id] = Track(
                            id = id,
                            title = p[1],
                            artist = p[2],
                            album = p[3],
                            durationSeconds = p[4].toIntOrNull() ?: 0,
                            audioFormat = p[5],
                            filePath = p[6],
                            primaryColor = androidx.compose.ui.graphics.Color(0xFF2D2328),
                            secondaryColor = androidx.compose.ui.graphics.Color(0xFF4C4B4D),
                            isFavorite = p[7] == "1",
                            isExplicit = p[8] == "1",
                            artworkType = p[9].ifBlank { "online" },
                            contentUri = p[10],
                            albumId = p[11].toLongOrNull() ?: 0L,
                            artworkUri = p[12]
                        )
                    }
                }
            }
        } catch (_: Throwable) {}
    }

    private fun persistOnlinePlayedTracksAsync() {
        val snapshot = _onlinePlayedTracks.values.toList().takeLast(60)
        ioScope.launch {
            try {
                fun clean(s: String) = s.replace("\t", " ").replace("\n", " ")
                val lines = snapshot.map { t ->
                    listOf(
                        clean(t.id),
                        clean(t.title),
                        clean(t.artist),
                        clean(t.album),
                        t.durationSeconds.toString(),
                        clean(t.audioFormat),
                        clean(t.filePath),
                        if (t.isFavorite) "1" else "0",
                        if (t.isExplicit) "1" else "0",
                        clean(t.artworkType),
                        clean(t.contentUri),
                        t.albumId.toString(),
                        clean(t.artworkUri)
                    ).joinToString("\t")
                }
                com.echo.musicplayer.platform.PlatformStorage.setString(
                    KEY_ONLINE_PLAYED_TRACKS_V1,
                    lines.joinToString("\n")
                )
            } catch (_: Throwable) {}
        }
    }

    fun isStrictOnlineRecommendationTrack(track: Track): Boolean {
        if (track.id.startsWith("local_") || track.id.startsWith("dl_")) return false
        if (track.artworkType.equals("downloaded", ignoreCase = true)) return false
        val uri = track.contentUri.trim()
        val path = track.filePath.trim()
        if (uri.startsWith("content://", ignoreCase = true) ||
            uri.startsWith("file://", ignoreCase = true) ||
            uri.contains("/storage/", ignoreCase = true) ||
            path.startsWith("/storage/", ignoreCase = true) ||
            path.startsWith("content://", ignoreCase = true) ||
            path.startsWith("file://", ignoreCase = true)
        ) {
            return false
        }
        val vid = extractTrackVideoId(track)
        return vid.isNotBlank() &&
            (track.artworkType.equals("online", ignoreCase = true) || uri.startsWith("graphene-stream://"))
    }

    fun updateOnlineRecommendations(tracks: List<Track>) {
        if (tracks.isEmpty()) return
        val exclusion = buildRecentExclusionSnapshot()
        _onlineRecommendedTracks.value = tracks
            .distinctBy { it.id }
            .filter { isStrictOnlineRecommendationTrack(it) && !isRecentlyListenedTrack(it, exclusion) }
        updateTopTracksState()
    }

    fun hasCachedRecommendationsForEpoch(epoch: Int): Boolean =
        _cachedRecommendationEpoch == epoch &&
            _onlineRecommendedTracks.value.any { isStrictOnlineRecommendationTrack(it) }

    fun getCurrentRecommendationSeeds(maxSeeds: Int = 5): List<RecommendationSeed> {
        val currentSeeds = _rollingSeeds.value.filter { it.videoId.isNotBlank() }
        if (currentSeeds.isNotEmpty()) return currentSeeds.take(maxSeeds)
        return _history.value
            .map { it.track }
            .filter { isStrictOnlineRecommendationTrack(it) }
            .distinctBy { it.id }
            .take(maxSeeds)
            .map(::toRecommendationSeed)
    }

    fun updateBatchRecommendations(
        epoch: Int,
        forYouTracks: List<Track>,
        similarTracks: List<Track>,
        artistMixTracks: List<Track>
    ) {
        val exclusion = buildRecentExclusionSnapshot()
        val filteredForYou = forYouTracks
            .distinctBy { it.id }
            .filter { isStrictOnlineRecommendationTrack(it) && !isRecentlyListenedTrack(it, exclusion) }
        val filteredSimilar = similarTracks
            .distinctBy { it.id }
            .filter { isStrictOnlineRecommendationTrack(it) && !isRecentlyListenedTrack(it, exclusion) }
        val filteredArtistMix = artistMixTracks
            .distinctBy { it.id }
            .filter { isStrictOnlineRecommendationTrack(it) && !isRecentlyListenedTrack(it, exclusion) }

        if (_cachedRecommendationEpoch != epoch) {
            _customRecommendedOrder.clear()
        }
        _cachedRecommendationEpoch = epoch
        _onlineRecommendedTracks.value = filteredForYou
        _similarPlayTracks.value = filteredSimilar
        _artistMixTracks.value = filteredArtistMix
        persistRecommendationCacheAsync(epoch, filteredForYou, filteredSimilar, filteredArtistMix)
        updateTopTracksState()
        com.echo.musicplayer.ui.image.ArtworkCache.prefetch(
            tracks = filteredForYou + filteredSimilar + filteredArtistMix,
            targetSizePx = com.echo.musicplayer.ui.image.ArtworkCache.DEFAULT_THUMBNAIL_SIZE_PX,
            maxItems = 32
        )
    }

    /**
     * Records a qualified song listen (past 15s threshold or completed playback),
     * deduplicated against immediate consecutive repeats of the same track.
     * Only online tracks with valid online `videoId` seed rolling Home recommendations;
     * every 5th qualified online listen advances [recommendationBatchEpoch].
     */
    fun recordQualifiedListen(track: Track): Boolean {
        if (!isStrictOnlineRecommendationTrack(track)) {
            updateTopTracksState()
            return false
        }
        val videoId = extractTrackVideoId(track)
        val stableId = videoId.ifBlank { track.id }
        if (stableId.isBlank()) return false
        if (stableId == _lastQualifiedListenTrackId || track.id == _lastQualifiedListenTrackId) {
            return false
        }

        _lastQualifiedListenTrackId = stableId
        val seed = toRecommendationSeed(track)
        val updatedSeeds = buildList {
            add(seed)
            for (existing in _rollingSeeds.value) {
                val existingKey = existing.videoId.ifBlank { existing.trackId }
                if (existing.videoId.isNotBlank() && existingKey != stableId && existing.trackId != track.id) {
                    add(existing)
                }
                if (size >= 5) break
            }
        }
        _rollingSeeds.value = updatedSeeds

        val newCount = _listenedSongCounter.value + 1
        _listenedSongCounter.value = newCount
        val previousEpoch = _recommendationBatchEpoch.value
        val newEpoch = newCount / 5
        val epochChanged = newEpoch != previousEpoch
        if (epochChanged) {
            _recommendationBatchEpoch.value = newEpoch
        }

        persistCounterAndSeedsAsync(newCount, stableId, updatedSeeds)
        // Re-apply recent-history exclusion immediately even on songs 1-4
        updateTopTracksState()
        return epochChanged
    }

    fun extractTrackVideoId(track: Track): String {
        val fromUri = track.contentUri
            .removePrefix("graphene-stream://YOUTUBE_MUSIC/")
            .substringBefore("?")
            .trim()
        if (fromUri.isNotEmpty() && !fromUri.contains("://") && !fromUri.contains("/")) {
            return fromUri.removePrefix("youtube_music_")
        }
        val rawId = track.id.trim()
        if (rawId.startsWith("youtube_music_")) {
            return rawId.removePrefix("youtube_music_")
        }
        if (track.artworkType == "online" && rawId.length in 8..16 && !rawId.contains(" ")) {
            return rawId
        }
        return ""
    }

    fun buildRecentExclusionSnapshot(limit: Int = 30): RecentExclusionSnapshot {
        val recentTracks = buildList {
            _history.value.take(limit).forEach { add(it.track) }
            _onlinePlayedTracks.values.toList().takeLast(limit).reversed().forEach { add(it) }
        }
        val rawIds = mutableSetOf<String>()
        val videoIds = mutableSetOf<String>()
        val signatures = mutableSetOf<String>()
        val genericTitles = mutableSetOf<String>()

        if (_lastQualifiedListenTrackId.isNotBlank()) {
            rawIds.add(_lastQualifiedListenTrackId)
            videoIds.add(_lastQualifiedListenTrackId.removePrefix("youtube_music_"))
        }
        for (seed in _rollingSeeds.value) {
            if (seed.trackId.isNotBlank()) rawIds.add(seed.trackId)
            if (seed.videoId.isNotBlank()) {
                videoIds.add(seed.videoId)
                rawIds.add("youtube_music_${seed.videoId}")
            }
            val sig = normalizedTitleArtistKey(seed.title, seed.artistName)
            if (sig.isNotBlank()) signatures.add(sig)
        }
        for (t in recentTracks.take(limit * 2)) {
            if (t.id.isNotBlank()) rawIds.add(t.id)
            val vid = extractTrackVideoId(t)
            if (vid.isNotBlank()) {
                videoIds.add(vid)
                rawIds.add("youtube_music_$vid")
            }
            val sig = normalizedTitleArtistKey(t.title, t.artist)
            if (sig.isNotBlank()) signatures.add(sig)
            if (t.artist.isBlank() || t.artist.equals("Unknown Artist", ignoreCase = true)) {
                val nt = normalizeRecText(t.title)
                if (nt.isNotBlank()) genericTitles.add(nt)
            }
        }
        return RecentExclusionSnapshot(
            rawIds = rawIds,
            videoIds = videoIds,
            signatures = signatures,
            genericTitleKeys = genericTitles
        )
    }

    fun isRecentlyListenedTrack(
        track: Track,
        snapshot: RecentExclusionSnapshot = buildRecentExclusionSnapshot()
    ): Boolean {
        if (track.id in snapshot.rawIds) return true
        val vid = extractTrackVideoId(track)
        if (vid.isNotBlank() && vid in snapshot.videoIds) return true
        return isRecentlyListenedCandidate(vid, track.title, track.artist, snapshot)
    }

    fun isRecentlyListenedCandidate(
        videoId: String,
        title: String,
        artistName: String,
        snapshot: RecentExclusionSnapshot = buildRecentExclusionSnapshot()
    ): Boolean {
        val cleanVid = videoId.trim().removePrefix("youtube_music_")
        if (cleanVid.isNotBlank() && (cleanVid in snapshot.videoIds || "youtube_music_$cleanVid" in snapshot.rawIds)) {
            return true
        }
        val sig = normalizedTitleArtistKey(title, artistName)
        if (sig.isNotBlank() && sig in snapshot.signatures) return true
        val normTitle = normalizeRecText(title)
        if (normTitle.isNotBlank() && normTitle in snapshot.genericTitleKeys) return true
        return false
    }

    private fun toRecommendationSeed(track: Track): RecommendationSeed = RecommendationSeed(
        videoId = extractTrackVideoId(track),
        trackId = track.id,
        title = track.title,
        artistName = track.artist,
        artistBrowseId = track.artistBrowseId
    )

    private fun ensureRollingSeedsFromHistoryIfEmpty() {
        if (_rollingSeeds.value.isNotEmpty()) return
        val histSeeds = _history.value
            .map { it.track }
            .filter { isStrictOnlineRecommendationTrack(it) }
            .distinctBy { it.id }
            .take(5)
            .map(::toRecommendationSeed)
        if (histSeeds.isNotEmpty()) {
            _rollingSeeds.value = histSeeds
        }
    }

    private fun normalizeRecText(raw: String): String =
        raw.lowercase()
            .replace(Regex("""\([^)]*\)|\[[^\]]*]"""), " ")
            .replace(Regex("""\b(feat|ft|prod)\b\.?"""), " ")
            .replace(Regex("""[^a-z0-9\s]"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()

    private fun normalizedTitleArtistKey(title: String, artist: String): String {
        val nt = normalizeRecText(title)
        if (nt.isEmpty()) return ""
        val primaryArtist = artist.split(",", "&", "•", "·").firstOrNull().orEmpty()
        val na = normalizeRecText(primaryArtist)
        return if (na.isEmpty() || na == "unknown artist" || na == "youtube music") {
            "t:$nt"
        } else {
            "$nt||$na"
        }
    }

    private fun loadCachedLibraryTracks(): List<Track> {
        return try {
            val raw = com.echo.musicplayer.platform.PlatformStorage.getString(KEY_CACHED_LIBRARY_V1, "")
            if (raw.isBlank()) return emptyList()
            val result = mutableListOf<Track>()
            raw.split("\n").forEach { line ->
                val p = line.split("\t")
                if (p.size >= 13) {
                    val id = p[0]
                    if (id.isNotBlank()) {
                        val candidate = Track(
                            id = id,
                            title = p[1],
                            artist = p[2],
                            album = p[3],
                            durationSeconds = p[4].toIntOrNull() ?: 0,
                            audioFormat = p[5],
                            filePath = p[6],
                            primaryColor = androidx.compose.ui.graphics.Color(0xFF2D2328),
                            secondaryColor = androidx.compose.ui.graphics.Color(0xFF4C4B4D),
                            isFavorite = p[7] == "1",
                            isExplicit = p[8] == "1",
                            artworkType = p[9],
                            contentUri = p[10],
                            albumId = p[11].toLongOrNull() ?: 0L,
                            artworkUri = p[12]
                        )
                        if (isOnlineOrDownloadedTrack(candidate)) {
                            result.add(candidate)
                        }
                    }
                }
            }
            result
        } catch (_: Throwable) {
            emptyList()
        }
    }

    private fun persistCachedLibraryAsync(tracksToSave: List<Track>) {
        ioScope.launch {
            try {
                val lines = tracksToSave.map { t ->
                    fun clean(s: String) = s.replace("\t", " ").replace("\n", " ")
                    listOf(
                        clean(t.id),
                        clean(t.title),
                        clean(t.artist),
                        clean(t.album),
                        t.durationSeconds.toString(),
                        clean(t.audioFormat),
                        clean(t.filePath),
                        if (t.isFavorite) "1" else "0",
                        if (t.isExplicit) "1" else "0",
                        clean(t.artworkType),
                        clean(t.contentUri),
                        t.albumId.toString(),
                        clean(t.artworkUri)
                    ).joinToString("\t")
                }
                com.echo.musicplayer.platform.PlatformStorage.setString(KEY_CACHED_LIBRARY_V1, lines.joinToString("\n"))
            } catch (_: Throwable) {}
        }
    }

    fun toggleEmptyTestMode() {
        _isEmptyTestMode.value = !_isEmptyTestMode.value
    }

    fun setScanningStatus(status: ScanningStatus) {
        _scanningStatus.value = status
    }

    fun updateScannedLibrary(
        scannedTracks: List<Track>,
        scannedAlbums: List<Album>,
        scannedArtists: List<Artist>,
        scannedFolders: List<DirectoryFolder> = emptyList(),
        isManualRescan: Boolean = false
    ) {
        if (!_hasLoadedPersistedMeta) {
            com.echo.musicplayer.platform.PlatformStorage.warmCachesSync()
            loadPersistedOriginalTrackMeta()
            loadPersistedOverrides()
            loadPersistedPlayStats()
            loadPersistedSavedSongs()
            loadPersistedDownloadPlaylistCover()
            loadPersistedSongsOrder()
            loadPersistedDownloadOrder()
            loadPersistedFollowedArtists()
            _hasLoadedPersistedMeta = true
        }

        val combined = mergeTracksWithSavedSongs(scannedTracks)
        if (combined.isNotEmpty()) {
            // Incremental MediaStore delta check: if silent background sync found exact same track IDs & paths,
            // keep existing preloaded library & cached covers untouched to avoid redundant recomposition.
            val currentTracks = _tracks.value
            if (!isManualRescan && currentTracks.size == combined.size && currentTracks.isNotEmpty()) {
                val sameIdsAndPaths = currentTracks.indices.all { i ->
                    val cur = currentTracks[i]
                    val next = combined[i]
                    cur.id == next.id && cur.filePath == next.filePath && cur.contentUri == next.contentUri
                }
                if (sameIdsAndPaths) {
                    if (scannedFolders.isNotEmpty() && _folders.value.isEmpty()) {
                        _folders.value = scannedFolders
                    }
                    _isScannedLibrary.value = true
                    _isInitialLoadComplete.value = true
                    return
                }
            }

            applyLibrarySnapshot(combined, scannedFolders, isManualRescan = isManualRescan, persistCache = true)
            _isInitialLoadComplete.value = true
        } else {
            _isScannedLibrary.value = false
            if (isManualRescan) {
                _scanningStatus.value = ScanningStatus.Success(0)
            } else {
                _scanningStatus.value = ScanningStatus.Idle
            }
            _isInitialLoadComplete.value = true
        }
    }

    private fun applyLibrarySnapshot(
        sourceTracks: List<Track>,
        scannedFolders: List<DirectoryFolder>,
        isManualRescan: Boolean,
        persistCache: Boolean
    ) {
        val mergedSource = mergeTracksWithSavedSongs(sourceTracks)
        // Capture true MediaStore originals once before overrides alter titles/artists
        if (persistCache && mergedSource.isNotEmpty()) {
            var addedOrig = false
            for (track in mergedSource) {
                if (!_originalTrackMeta.containsKey(track.id)) {
                    _originalTrackMeta[track.id] = OriginalTrackMeta(
                        trackId = track.id,
                        filePath = track.filePath,
                        originalTitle = track.title,
                        originalArtist = track.artist
                    )
                    addedOrig = true
                }
            }
            if (addedOrig) persistOriginalTrackMeta()
        }

        // Apply persistent overrides & verified cacheDir/song_covers/ mapping so renamed titles,
        // resolved artists, and cached covers survive app restarts, upgrades, and MediaStore rescans.
        var healedAnyOverride = false
        val effectiveTracks = mergedSource.map { track ->
            val ov = _trackOverrides[track.filePath] ?: _trackOverrides[track.id]
            val cachedSongCover = com.echo.musicplayer.platform.PlatformStorage.getCachedSongCoverPath(
                trackId = track.id,
                filePath = track.filePath
            )
            val overrideArt = ov?.artworkUri?.trim().orEmpty()
            val validOverrideArt = overrideArt.takeIf { uri ->
                uri.isNotBlank() && (
                    uri.startsWith("http://") ||
                        uri.startsWith("https://") ||
                        com.echo.musicplayer.platform.PlatformStorage.isLocalCoverReadable(uri)
                    )
            }
            val resolvedArtUri = when {
                !cachedSongCover.isNullOrBlank() -> cachedSongCover
                !validOverrideArt.isNullOrBlank() -> validOverrideArt
                else -> track.artworkUri
            }
            if (!cachedSongCover.isNullOrBlank() && ov != null && ov.artworkUri != cachedSongCover) {
                val healed = ov.copy(artworkUri = cachedSongCover)
                if (track.filePath.isNotBlank()) _trackOverrides[track.filePath] = healed
                _trackOverrides[track.id] = healed
                healedAnyOverride = true
            }
            val resolvedArtType = when {
                resolvedArtUri.contains("_mono") -> "monogram_file"
                resolvedArtUri != track.artworkUri && resolvedArtUri.isNotBlank() -> "online"
                !cachedSongCover.isNullOrBlank() -> if (cachedSongCover.contains("_mono")) "monogram_file" else "online"
                else -> track.artworkType
            }

            if (ov != null) {
                val validTitle = ov.title.takeIf {
                    it.isNotBlank() &&
                        !com.echo.musicplayer.ai.engine.MetadataResolutionEngine.isPureModifierOrInvalidTitle(it)
                }
                track.copy(
                    title = validTitle ?: track.title,
                    artist = if (ov.artist.isNotBlank()) ov.artist else track.artist,
                    artworkUri = resolvedArtUri,
                    artworkType = resolvedArtType
                )
            } else if (!cachedSongCover.isNullOrBlank()) {
                track.copy(
                    artworkUri = resolvedArtUri,
                    artworkType = resolvedArtType
                )
            } else {
                track
            }
        }
        if (healedAnyOverride) {
            persistOverrides()
        }
        refreshResolvedNameOverrideFlag()

        // Load custom/hidden album filters before constructing effectiveAlbums
        loadPersistedAlbumsMetaOnly()
        // Reconstruct Albums using effective resolved titles, artists, user albums & hidden exclusions
        val effectiveAlbums = reconstructAlbumsList(effectiveTracks)

        // Artist screen shows strictly user-followed online artists (never local scanned artists)
        _tracks.value = effectiveTracks
        _albums.value = effectiveAlbums
        _artists.value = _followedArtists.value
        if (scannedFolders.isNotEmpty()) {
            _folders.value = scannedFolders
        }
        _isScannedLibrary.value = true
        if (isManualRescan) {
            _scanningStatus.value = ScanningStatus.Success(effectiveTracks.size)
        } else {
            _scanningStatus.value = ScanningStatus.Idle
        }

        // Re-apply persisted favorites, history, and playlists
        loadPersistedFavorites(syncPlayback = false)
        loadPersistedHistory()
        loadPersistedPlaylists()
        updateTopTracksState()

        // Restore last-played track into PlaybackManager immediately if unset
        try {
            val lastPlayedId = com.echo.musicplayer.platform.PlatformStorage.getString(KEY_LAST_PLAYED_ID, "")
            val currentList = _tracks.value
            val restoredTrack = currentList.firstOrNull { it.id == lastPlayedId }
                ?: _history.value.firstOrNull()?.track
                ?: currentList.firstOrNull()
            com.echo.musicplayer.playback.EchoPlaybackManager.instance.restoreInitialTrackIfUnset(
                restoredTrack,
                currentList
            )
        } catch (_: Throwable) {}

        if (persistCache) {
            persistCachedLibraryAsync(_tracks.value)
        }
    }

    fun recordHistory(track: Track) {
        // 1. Update real play counts
        val currentMonth = com.echo.musicplayer.platform.currentMonthKey()
        if (_currentMonthKeyRecorded != currentMonth) {
            _monthlyPlayCounts.clear()
            _currentMonthKeyRecorded = currentMonth
        }

        val newTotal = (_trackPlayCounts[track.id] ?: 0) + 1
        val newMonthly = (_monthlyPlayCounts[track.id] ?: 0) + 1
        val nowMs = com.echo.musicplayer.platform.currentTimeMillis()
        _trackPlayCounts[track.id] = newTotal
        _monthlyPlayCounts[track.id] = newMonthly
        _trackLastPlayedAtMs[track.id] = nowMs
        persistPlayStats()

        // Append timestamped recap event (capped at 2,500 most recent entries)
        val durationSec = track.durationSeconds.coerceAtLeast(30)
        val updatedEvents = (_recapEvents.value + com.echo.musicplayer.recap.RecapPlayEvent(
            trackId = track.id,
            playedAtMs = nowMs,
            durationSec = durationSec
        )).takeLast(2500)
        _recapEvents.value = updatedEvents
        persistRecapEvents(updatedEvents)

        // Retain online/played track metadata across sessions for Home Recommendations & History
        _onlinePlayedTracks.remove(track.id)
        _onlinePlayedTracks[track.id] = track
        persistOnlinePlayedTracksAsync()

        // 2. Update reactive listening history
        val current = _history.value.toMutableList()
        current.removeAll { it.track.id == track.id }
        val newItem = HistoryItem(
            id = "hist_${nextEntityId++}",
            track = track,
            timeLabel = "Just now",
            dateCategory = "Today",
            playCount = newTotal,
            playedAtMs = nowMs
        )
        current.add(0, newItem)
        if (current.size > 100) {
            current.removeAt(current.lastIndex)
        }
        _history.value = current
        persistHistory()

        // 3. Re-calculate top tracks reactively
        updateTopTracksState()
    }

    fun removeFromHistory(trackId: String) {
        if (trackId.isBlank()) return
        val current = _history.value
        val updated = current.filterNot { it.track.id == trackId }
        if (updated.size != current.size) {
            _history.value = updated
            persistHistory()
        }
    }

    fun classifyHistoryGroup(playedAtMs: Long, nowMs: Long = com.echo.musicplayer.platform.currentTimeMillis()): String {
        if (playedAtMs <= 0L) return "Earlier"
        val dayMs = 86_400_000L
        val nowDay = nowMs / dayMs
        val itemDay = playedAtMs / dayMs
        val diffDays = (nowDay - itemDay).coerceAtLeast(0L)
        return when {
            diffDays == 0L -> "Today"
            diffDays == 1L -> "Yesterday"
            diffDays in 2L..6L -> "This Week"
            else -> "Earlier"
        }
    }

    fun clearHistory() {
        _history.value = emptyList()
        persistHistory()
    }

    private fun recommendationTrackPool(): List<Track> {
        val onlineHistoryTracks = _history.value.map { it.track }
        val onlinePlayedReversed = _onlinePlayedTracks.values.toList().reversed()
        return (onlineHistoryTracks + onlinePlayedReversed + _onlineRecommendedTracks.value + _tracks.value)
            .distinctBy { it.id }
    }

    private fun updateTopTracksState() {
        val all = recommendationTrackPool()
        val computedTotalPlays = _trackPlayCounts.values.sum()
            .coerceAtLeast(_history.value.sumOf { it.playCount.coerceAtLeast(1) })
        _totalPlayCount.value = computedTotalPlays
        if (all.isEmpty()) {
            _topPlayedTrack.value = null
            _topPlayedCount.value = 0
            _mostListenedTracks.value = emptyList()
            _monthlyTopTrack.value = null
            _recommendedTracks.value = emptyList()
            _similarPlayTracks.value = emptyList()
            _artistMixTracks.value = emptyList()
            return
        }

        val validPool = all.filter { it.id.isNotBlank() && it.id != "none" }
        // #1 Top Listened Song overall (ORDER BY playCount DESC, lastPlayedAt DESC LIMIT 1),
        // aggregating counts across canonical title+artist/videoId keys and falling back to History frequency.
        val canonicalStats = mutableMapOf<String, Pair<Int, Long>>()
        validPool.forEach { t ->
            val canon = canonicalPlayStatsKey(t)
            val count = _trackPlayCounts[t.id] ?: 0
            val lastMs = _trackLastPlayedAtMs[t.id] ?: 0L
            if (count > 0 || lastMs > 0L) {
                val prev = canonicalStats[canon]
                canonicalStats[canon] = Pair(
                    (prev?.first ?: 0) + count,
                    maxOf(prev?.second ?: 0L, lastMs)
                )
            }
        }
        if (canonicalStats.isEmpty() && _history.value.isNotEmpty()) {
            _history.value.forEachIndexed { idx, h ->
                val canon = canonicalPlayStatsKey(h.track)
                val prev = canonicalStats[canon]
                val recencyFallback = (1000 - idx).toLong().coerceAtLeast(1L)
                canonicalStats[canon] = Pair(
                    (prev?.first ?: 0) + h.playCount.coerceAtLeast(1),
                    maxOf(prev?.second ?: 0L, recencyFallback)
                )
            }
        }

        val rankedByPlayStats = validPool.mapNotNull { candidate ->
            val stat = canonicalStats[canonicalPlayStatsKey(candidate)] ?: return@mapNotNull null
            if (stat.first <= 0) return@mapNotNull null
            Triple(candidate, stat.first, stat.second)
        }.sortedWith(
            compareByDescending<Triple<Track, Int, Long>> { it.second }
                .thenByDescending { it.third }
        )

        val dedupedMostListened = linkedMapOf<String, MostListenedTrackEntry>()
        rankedByPlayStats.forEach { (candidate, count, lastMs) ->
            val canon = canonicalPlayStatsKey(candidate)
            if (!dedupedMostListened.containsKey(canon)) {
                dedupedMostListened[canon] = MostListenedTrackEntry(
                    track = candidate,
                    playCount = count,
                    lastPlayedAtMs = lastMs
                )
            }
        }
        _mostListenedTracks.value = dedupedMostListened.values.toList()

        val topWinner = rankedByPlayStats.firstOrNull()
        val topTrack = topWinner?.first
            ?: _history.value.firstOrNull()?.track
            ?: validPool.firstOrNull()
        _topPlayedTrack.value = topTrack
        _topPlayedCount.value = topWinner?.second
            ?: _history.value.firstOrNull()?.playCount?.coerceAtLeast(1)
            ?: if (topTrack != null) (_trackPlayCounts[topTrack.id] ?: 0) else 0

        // #2 Monthly Top Song (strictly excluding #1 song to avoid duplicates)
        val monthlyEntry = _monthlyPlayCounts.entries
            .filter { it.value > 0 && it.key != topTrack?.id }
            .maxByOrNull { it.value }
        val monthlyTrack = if (monthlyEntry != null) {
            all.firstOrNull { it.id == monthlyEntry.key }
                ?: all.firstOrNull { it.id != topTrack?.id }
                ?: all.firstOrNull()
        } else {
            all.firstOrNull { it.id != topTrack?.id } ?: all.firstOrNull()
        }
        _monthlyTopTrack.value = monthlyTrack

        // Strictly online-only Home recommendations (zero local/SAF/downloaded tracks),
        // excluding recently listened songs (last 30 history items + rolling seeds).
        val exclusion = buildRecentExclusionSnapshot(limit = 30)
        val freshOnlineForYou = _onlineRecommendedTracks.value
            .distinctBy { it.id }
            .filter { isStrictOnlineRecommendationTrack(it) && !isRecentlyListenedTrack(it, exclusion) }
        val freshSimilar = _similarPlayTracks.value
            .distinctBy { it.id }
            .filter { isStrictOnlineRecommendationTrack(it) && !isRecentlyListenedTrack(it, exclusion) }
        val freshArtistMix = _artistMixTracks.value
            .distinctBy { it.id }
            .filter { isStrictOnlineRecommendationTrack(it) && !isRecentlyListenedTrack(it, exclusion) }

        if (freshOnlineForYou.size != _onlineRecommendedTracks.value.size) {
            _onlineRecommendedTracks.value = freshOnlineForYou
        }
        if (freshSimilar.size != _similarPlayTracks.value.size) {
            _similarPlayTracks.value = freshSimilar
        }
        if (freshArtistMix.size != _artistMixTracks.value.size) {
            _artistMixTracks.value = freshArtistMix
        }

        _recommendedTracks.value = if (_customRecommendedOrder.isNotEmpty()) {
            val byId = freshOnlineForYou.associateBy { it.id }
            val pinned = _customRecommendedOrder.mapNotNull { byId[it] }
            val pinnedIds = pinned.map { it.id }.toSet()
            pinned + freshOnlineForYou.filter { it.id !in pinnedIds }
        } else {
            freshOnlineForYou
        }
    }

    private fun loadPersistedHomeRecOrder() {
        try {
            val raw = com.echo.musicplayer.platform.PlatformStorage.getString(KEY_HOME_REC_ORDER, "")
            _customRecommendedOrder.clear()
            if (raw.isNotBlank()) {
                _customRecommendedOrder.addAll(
                    raw.split(",").map { it.trim() }.filter { it.isNotEmpty() }.distinct()
                )
            }
        } catch (_: Throwable) {}
    }

    /**
     * Resets persisted play counts and Home custom order, rebuilding Recommendations immediately.
     */
    fun resetPlayCounts() {
        _trackPlayCounts.clear()
        _monthlyPlayCounts.clear()
        _customRecommendedOrder.clear()
        _recapEvents.value = emptyList()
        try {
            com.echo.musicplayer.platform.PlatformStorage.setString(KEY_PLAY_STATS, "")
            com.echo.musicplayer.platform.PlatformStorage.setString(KEY_HOME_REC_ORDER, "")
            com.echo.musicplayer.platform.PlatformStorage.setString(KEY_RECAP_EVENTS, "")
        } catch (_: Throwable) {}
        updateTopTracksState()
    }

    private fun loadPersistedRecapEvents() {
        try {
            val raw = com.echo.musicplayer.platform.PlatformStorage.getString(KEY_RECAP_EVENTS, "")
            if (raw.isBlank()) return
            val parsed = raw.lineSequence()
                .mapNotNull { line ->
                    val parts = line.split("\t")
                    if (parts.size < 3) return@mapNotNull null
                    val trackId = parts[0].trim()
                    val ts = parts[1].toLongOrNull() ?: 0L
                    val dur = parts[2].toIntOrNull()?.coerceAtLeast(30) ?: 180
                    if (trackId.isNotEmpty() && ts > 0L) {
                        com.echo.musicplayer.recap.RecapPlayEvent(trackId, ts, dur)
                    } else null
                }
                .toList()
                .takeLast(2500)
            _recapEvents.value = parsed
        } catch (_: Throwable) {}
    }

    private fun persistRecapEvents(eventsSnapshot: List<com.echo.musicplayer.recap.RecapPlayEvent>) {
        val tail = eventsSnapshot.takeLast(2500)
        ioScope.launch {
            try {
                val encoded = tail.joinToString("\n") { ev ->
                    "${ev.trackId.replace("\t", " ")}\t${ev.playedAtMs}\t${ev.durationSec}"
                }
                com.echo.musicplayer.platform.PlatformStorage.setString(KEY_RECAP_EVENTS, encoded)
            } catch (_: Throwable) {}
        }
    }

    /**
     * Persists a user-reordered Home Recommendations list order across restarts and APK updates.
     */
    fun reorderHomeRecommendedTracks(reorderedTracks: List<Track>) {
        if (reorderedTracks.isEmpty()) return
        val distinct = reorderedTracks.distinctBy { it.id }
        _customRecommendedOrder.clear()
        _customRecommendedOrder.addAll(distinct.map { it.id })
        _recommendedTracks.value = distinct
        ioScope.launch {
            try {
                com.echo.musicplayer.platform.PlatformStorage.setString(
                    KEY_HOME_REC_ORDER,
                    distinct.joinToString(",") { it.id }
                )
            } catch (_: Throwable) {}
        }
    }

    fun getTopListenedTrack(): Track? {
        val current = _topPlayedTrack.value
        if (current != null) return current
        updateTopTracksState()
        return _topPlayedTrack.value ?: recommendationTrackPool().firstOrNull()
    }

    fun getMonthlyTopTrack(excludingId: String? = null): Track? {
        val all = recommendationTrackPool()
        if (all.isEmpty()) return null
        val top1Id = excludingId ?: _topPlayedTrack.value?.id

        val monthlyEntry = _monthlyPlayCounts.entries
            .filter { it.value > 0 && it.key != top1Id }
            .maxByOrNull { it.value }

        return if (monthlyEntry != null) {
            all.firstOrNull { it.id == monthlyEntry.key }
                ?: all.firstOrNull { it.id != top1Id }
                ?: all.firstOrNull()
        } else {
            all.firstOrNull { it.id != top1Id } ?: all.firstOrNull()
        }
    }

    fun getRecommendedTracks(excludeIds: Set<String> = emptySet()): List<Track> {
        val exclusion = buildRecentExclusionSnapshot(limit = 30)
        val available = _onlineRecommendedTracks.value
            .distinctBy { it.id }
            .filter {
                !excludeIds.contains(it.id) &&
                    isStrictOnlineRecommendationTrack(it) &&
                    !isRecentlyListenedTrack(it, exclusion)
            }
        return available.take(12)
    }

    private fun loadPersistedRecommendationState() {
        try {
            val savedCounter = com.echo.musicplayer.platform.PlatformStorage
                .getString(KEY_LISTENED_SONG_COUNTER_V1, "0")
                .toIntOrNull()
                ?.coerceAtLeast(0)
                ?: 0
            _listenedSongCounter.value = savedCounter
            _recommendationBatchEpoch.value = savedCounter / 5
            _lastQualifiedListenTrackId = com.echo.musicplayer.platform.PlatformStorage
                .getString(KEY_LAST_QUALIFIED_LISTEN_ID, "")

            val seedsRaw = com.echo.musicplayer.platform.PlatformStorage
                .getString(KEY_ROLLING_SEEDS_V1, "")
            if (seedsRaw.isNotBlank()) {
                val parsedSeeds = seedsRaw.split("\n").mapNotNull { line ->
                    val p = line.split("\t")
                    if (p.size >= 4 && (p[0].isNotBlank() || p[1].isNotBlank())) {
                        RecommendationSeed(
                            videoId = p[0],
                            trackId = p[1],
                            title = p[2],
                            artistName = p[3],
                            artistBrowseId = p.getOrNull(4).orEmpty()
                        )
                    } else null
                }.take(5)
                _rollingSeeds.value = parsedSeeds
            }

            _cachedRecommendationEpoch = com.echo.musicplayer.platform.PlatformStorage
                .getString(KEY_REC_CACHE_EPOCH_V1, "-1")
                .toIntOrNull()
                ?: -1

            val cachedRaw = com.echo.musicplayer.platform.PlatformStorage
                .getString(KEY_REC_CACHE_TRACKS_V1, "")
            if (cachedRaw.isNotBlank()) {
                val forYouList = mutableListOf<Track>()
                val similarList = mutableListOf<Track>()
                val artistMixList = mutableListOf<Track>()
                cachedRaw.split("\n").forEach { line ->
                    val p = line.split("\t")
                    if (p.size >= 14 && p[1].isNotBlank()) {
                        val track = Track(
                            id = p[1],
                            title = p[2],
                            artist = p[3],
                            album = p[4],
                            durationSeconds = p[5].toIntOrNull() ?: 0,
                            audioFormat = p[6],
                            filePath = p[7],
                            primaryColor = androidx.compose.ui.graphics.Color(0xFF2D2328),
                            secondaryColor = androidx.compose.ui.graphics.Color(0xFF4C4B4D),
                            isFavorite = p[8] == "1",
                            isExplicit = p[9] == "1",
                            artworkType = p[10].ifBlank { "online" },
                            contentUri = p[11],
                            albumId = p[12].toLongOrNull() ?: 0L,
                            artworkUri = p[13],
                            artistBrowseId = p.getOrNull(14).orEmpty()
                        )
                        when (p[0]) {
                            HomeRecommendationShelf.SIMILAR.name -> similarList.add(track)
                            HomeRecommendationShelf.ARTIST_MIXES.name -> artistMixList.add(track)
                            else -> forYouList.add(track)
                        }
                    }
                }
                _onlineRecommendedTracks.value = forYouList
                    .distinctBy { it.id }
                    .filter { isStrictOnlineRecommendationTrack(it) }
                _similarPlayTracks.value = similarList
                    .distinctBy { it.id }
                    .filter { isStrictOnlineRecommendationTrack(it) }
                _artistMixTracks.value = artistMixList
                    .distinctBy { it.id }
                    .filter { isStrictOnlineRecommendationTrack(it) }
                com.echo.musicplayer.ui.image.ArtworkCache.prefetch(
                    tracks = _onlineRecommendedTracks.value.take(15) +
                        _similarPlayTracks.value.take(8) +
                        _artistMixTracks.value.take(8),
                    targetSizePx = com.echo.musicplayer.ui.image.ArtworkCache.DEFAULT_THUMBNAIL_SIZE_PX,
                    maxItems = 30
                )
            }
        } catch (_: Throwable) {}
    }

    private fun persistCounterAndSeedsAsync(
        counter: Int,
        lastTrackId: String,
        seeds: List<RecommendationSeed>
    ) {
        val snapshot = seeds.take(5)
        ioScope.launch {
            try {
                fun clean(s: String) = s.replace("\t", " ").replace("\n", " ")
                com.echo.musicplayer.platform.PlatformStorage.setString(
                    KEY_LISTENED_SONG_COUNTER_V1,
                    counter.toString()
                )
                com.echo.musicplayer.platform.PlatformStorage.setString(
                    KEY_LAST_QUALIFIED_LISTEN_ID,
                    lastTrackId
                )
                val encodedSeeds = snapshot.joinToString("\n") { s ->
                    listOf(
                        clean(s.videoId),
                        clean(s.trackId),
                        clean(s.title),
                        clean(s.artistName),
                        clean(s.artistBrowseId)
                    ).joinToString("\t")
                }
                com.echo.musicplayer.platform.PlatformStorage.setString(
                    KEY_ROLLING_SEEDS_V1,
                    encodedSeeds
                )
            } catch (_: Throwable) {}
        }
    }

    private fun persistRecommendationCacheAsync(
        epoch: Int,
        forYouTracks: List<Track>,
        similarTracks: List<Track>,
        artistMixTracks: List<Track>
    ) {
        val pairs = buildList {
            forYouTracks.take(25).forEach { add(HomeRecommendationShelf.FOR_YOU.name to it) }
            similarTracks.take(20).forEach { add(HomeRecommendationShelf.SIMILAR.name to it) }
            artistMixTracks.take(20).forEach { add(HomeRecommendationShelf.ARTIST_MIXES.name to it) }
        }
        ioScope.launch {
            try {
                fun clean(s: String) = s.replace("\t", " ").replace("\n", " ")
                com.echo.musicplayer.platform.PlatformStorage.setString(
                    KEY_REC_CACHE_EPOCH_V1,
                    epoch.toString()
                )
                val encoded = pairs.joinToString("\n") { (shelf, t) ->
                    listOf(
                        shelf,
                        clean(t.id),
                        clean(t.title),
                        clean(t.artist),
                        clean(t.album),
                        t.durationSeconds.toString(),
                        clean(t.audioFormat),
                        clean(t.filePath),
                        if (t.isFavorite) "1" else "0",
                        if (t.isExplicit) "1" else "0",
                        clean(t.artworkType),
                        clean(t.contentUri),
                        t.albumId.toString(),
                        clean(t.artworkUri),
                        clean(t.artistBrowseId)
                    ).joinToString("\t")
                }
                com.echo.musicplayer.platform.PlatformStorage.setString(
                    KEY_REC_CACHE_TRACKS_V1,
                    encoded
                )
            } catch (_: Throwable) {}
        }
    }

    fun createPlaylist(name: String): Playlist {
        val trimmed = name.trim().ifEmpty { "New Playlist" }
        val newPlaylist = Playlist(
            id = "pl_${nextEntityId++}",
            title = trimmed,
            trackCount = 0,
            coverArtworkType = "user",
            tracks = emptyList(),
            isLikedSongs = false,
            isUserCreated = true
        )
        _playlists.value = _playlists.value + newPlaylist
        persistUserPlaylists()
        return newPlaylist
    }

    fun deletePlaylist(playlistId: String) {
        if (playlistId == "pl_liked") return
        val existing = _playlists.value.firstOrNull { it.id == playlistId }
        _playlists.value = _playlists.value.filter { it.id != playlistId }
        persistUserPlaylists()
        if (existing != null && existing.coverArtworkType.isNotBlank()) {
            ioScope.launch {
                com.echo.musicplayer.platform.PlatformStorage.deleteCoverFile(existing.coverArtworkType)
            }
        }
    }

    fun addTrackToPlaylist(playlistId: String, track: Track) {
        if (playlistId == "pl_liked") {
            addFavorite(track.id, track)
            return
        }
        _playlistTrackSnapshots[track.id] = track
        val updated = _playlists.value.map { pl ->
            if (pl.id == playlistId) {
                if (pl.tracks.none { it.id == track.id }) {
                    pl.copy(
                        tracks = pl.tracks + track,
                        trackCount = pl.trackCount + 1
                    )
                } else pl
            } else pl
        }
        _playlists.value = updated
        persistPlaylistTrackSnapshots()
        persistUserPlaylists()
    }

    fun importPlaylistWithTracks(
        title: String,
        tracks: List<Track>,
        coverPath: String = "user"
    ): Playlist {
        val cleanTitle = title.trim().ifEmpty { "Imported Playlist" }
        val dedupedTracks = tracks.distinctBy { it.id }
        dedupedTracks.forEach { _playlistTrackSnapshots[it.id] = it }
        val newPlaylist = Playlist(
            id = "pl_${nextEntityId++}",
            title = cleanTitle,
            trackCount = dedupedTracks.size,
            coverArtworkType = coverPath.ifBlank { "user" },
            tracks = dedupedTracks,
            isLikedSongs = false,
            isUserCreated = true
        )
        _playlists.value = _playlists.value + newPlaylist
        persistPlaylistTrackSnapshots()
        persistUserPlaylists()
        return newPlaylist
    }

    fun removeTrackFromPlaylist(playlistId: String, trackId: String) {
        if (playlistId == "pl_liked") {
            removeFavorite(trackId)
            return
        }
        val updated = _playlists.value.map { pl ->
            if (pl.id == playlistId) {
                val newTracks = pl.tracks.filter { it.id != trackId }
                pl.copy(
                    tracks = newTracks,
                    trackCount = newTracks.size
                )
            } else pl
        }
        _playlists.value = updated
        persistUserPlaylists()
    }

    private fun loadPersistedPlayStats() {
        try {
            val currentMonth = com.echo.musicplayer.platform.currentMonthKey()
            _currentMonthKeyRecorded = currentMonth
            val raw = com.echo.musicplayer.platform.PlatformStorage.getString(KEY_PLAY_STATS, "")
            if (raw.isNotBlank()) {
                val parts = raw.split("|||")
                val savedMonth = parts.getOrNull(0) ?: currentMonth
                val statsStr = parts.getOrNull(1) ?: ""
                val isSameMonth = savedMonth == currentMonth

                statsStr.split(",").forEach { entry ->
                    val kv = entry.split("=")
                    if (kv.size == 2) {
                        val trackId = kv[0].trim()
                        val counts = kv[1].split(":")
                        val total = counts.getOrNull(0)?.toIntOrNull() ?: 0
                        val month = if (isSameMonth) counts.getOrNull(1)?.toIntOrNull() ?: 0 else 0
                        val lastMs = counts.getOrNull(2)?.toLongOrNull() ?: 0L
                        if (trackId.isNotEmpty() && total > 0) {
                            _trackPlayCounts[trackId] = total
                            if (month > 0) _monthlyPlayCounts[trackId] = month
                            if (lastMs > 0L) _trackLastPlayedAtMs[trackId] = lastMs
                        }
                    }
                }
            }
        } catch (_: Throwable) {}
    }

    private fun canonicalPlayStatsKey(track: Track): String {
        val vid = extractTrackVideoId(track)
        if (vid.isNotBlank()) return "vid:$vid"
        val sig = normalizedTitleArtistKey(track.title, track.artist)
        return sig.ifBlank { track.id }
    }

    private fun persistPlayStats() {
        val currentMonth = com.echo.musicplayer.platform.currentMonthKey()
        val totalsSnapshot = _trackPlayCounts.toMap()
        val monthlySnapshot = _monthlyPlayCounts.toMap()
        val lastPlayedSnapshot = _trackLastPlayedAtMs.toMap()
        ioScope.launch {
            try {
                val entriesStr = totalsSnapshot.entries.joinToString(",") { (id, total) ->
                    val month = monthlySnapshot[id] ?: 0
                    val lastMs = lastPlayedSnapshot[id] ?: 0L
                    "$id=$total:$month:$lastMs"
                }
                com.echo.musicplayer.platform.PlatformStorage.setString(KEY_PLAY_STATS, "$currentMonth|||$entriesStr")
            } catch (_: Throwable) {}
        }
    }

    private fun loadPersistedHistory() {
        try {
            val raw = com.echo.musicplayer.platform.PlatformStorage.getString(KEY_HISTORY, "")
            if (raw.isNotBlank()) {
                val trackIds = raw.split(",").map { it.trim() }.filter { it.isNotEmpty() }
                val lookupPool = (
                    _tracks.value +
                        _onlinePlayedTracks.values +
                        _favoriteTrackSnapshots.values +
                        _onlineRecommendedTracks.value
                    ).associateBy { it.id }
                val nowMs = com.echo.musicplayer.platform.currentTimeMillis()
                val items = trackIds.mapNotNull { tid ->
                    val trk = lookupPool[tid]
                    trk?.let {
                        val lastMs = _trackLastPlayedAtMs[it.id] ?: 0L
                        val group = classifyHistoryGroup(lastMs, nowMs)
                        val formattedTime = if (lastMs > 0L) {
                            com.echo.musicplayer.platform.formatTimestamp(lastMs).ifBlank { "Recently played" }
                        } else {
                            "Recently played"
                        }
                        HistoryItem(
                            id = "hist_${nextEntityId++}",
                            track = it,
                            timeLabel = formattedTime,
                            dateCategory = group,
                            playCount = _trackPlayCounts[it.id] ?: 1,
                            playedAtMs = lastMs
                        )
                    }
                }
                _history.value = items
            }
        } catch (_: Throwable) {}
    }

    /**
     * Persists a drag-reordered History list across restarts.
     */
    fun reorderHistory(reorderedItems: List<HistoryItem>) {
        val distinct = reorderedItems.distinctBy { it.track.id }
        _history.value = distinct
        distinct.forEach { item ->
            if (item.track.id.isNotBlank() && item.track.id != "none") {
                _onlinePlayedTracks[item.track.id] = item.track
            }
        }
        persistOnlinePlayedTracksAsync()
        persistHistory()
    }

    private fun persistHistory() {
        val historySnapshot = _history.value.take(50)
        ioScope.launch {
            try {
                val ids = historySnapshot.joinToString(",") { it.track.id }
                com.echo.musicplayer.platform.PlatformStorage.setString(KEY_HISTORY, ids)
            } catch (_: Throwable) {}
        }
    }

    private fun isBuiltInCoverKey(key: String): Boolean {
        return key in setOf("liked", "user", "manu_chao", "chill", "metal", "phonk")
    }

    private fun resolveOrMigratePlaylistCover(playlistId: String, storedCover: String, fallback: String): Pair<String, Boolean> {
        val candidate = storedCover.trim()
        if (candidate.isBlank() || (candidate == fallback && playlistId == "pl_liked")) {
            val legacyBytes = com.echo.musicplayer.platform.PlatformStorage.getBytes("playlist_cover_$playlistId")
            if (legacyBytes != null && legacyBytes.isNotEmpty()) {
                val migratedPath = com.echo.musicplayer.platform.PlatformStorage.savePlaylistCoverFile(
                    playlistId = playlistId,
                    bytes = legacyBytes,
                    previousCoverPath = candidate
                )
                if (!migratedPath.isNullOrBlank()) {
                    return migratedPath to true
                }
            }
            return fallback to false
        }
        if (isBuiltInCoverKey(candidate)) {
            return candidate to false
        }
        if (candidate.startsWith("playlist_cover_")) {
            val legacyBytes = com.echo.musicplayer.platform.PlatformStorage.getBytes(candidate)
            if (legacyBytes != null && legacyBytes.isNotEmpty()) {
                val migratedPath = com.echo.musicplayer.platform.PlatformStorage.savePlaylistCoverFile(
                    playlistId = playlistId,
                    bytes = legacyBytes,
                    previousCoverPath = candidate
                )
                if (!migratedPath.isNullOrBlank()) {
                    return migratedPath to true
                }
            }
            return candidate to false
        }
        // Keep persistent file path if readable; only fall back if file is genuinely gone
        val existsOnDisk = com.echo.musicplayer.platform.PlatformStorage.isLocalCoverReadable(candidate)
        return if (existsOnDisk) candidate to false else fallback to false
    }

    private fun loadPersistedPlaylistTrackSnapshots() {
        try {
            val raw = com.echo.musicplayer.platform.PlatformStorage.getString(KEY_PLAYLIST_TRACKS_V1, "")
            if (raw.isBlank()) return
            raw.lines().forEach { line ->
                val p = line.split("\t")
                if (p.size >= 13) {
                    val id = p[0]
                    if (id.isNotBlank()) {
                        _playlistTrackSnapshots[id] = Track(
                            id = id,
                            title = p[1],
                            artist = p[2],
                            album = p[3],
                            durationSeconds = p[4].toIntOrNull() ?: 0,
                            audioFormat = p[5],
                            filePath = p[6],
                            primaryColor = androidx.compose.ui.graphics.Color(0xFF2D2328),
                            secondaryColor = androidx.compose.ui.graphics.Color(0xFF4C4B4D),
                            isFavorite = false,
                            isExplicit = p[8] == "1",
                            artworkType = p[9].ifBlank { "online" },
                            contentUri = p[10],
                            albumId = p[11].toLongOrNull() ?: 0L,
                            artworkUri = p[12]
                        )
                    }
                }
            }
        } catch (_: Throwable) {}
    }

    private fun persistPlaylistTrackSnapshots() {
        val snapshot = _playlistTrackSnapshots.values.toList()
        try {
            fun clean(s: String) = s.replace("\t", " ").replace("\n", " ")
            val lines = snapshot.map { t ->
                listOf(
                    clean(t.id),
                    clean(t.title),
                    clean(t.artist),
                    clean(t.album),
                    t.durationSeconds.toString(),
                    clean(t.audioFormat),
                    clean(t.filePath),
                    "0",
                    if (t.isExplicit) "1" else "0",
                    clean(t.artworkType),
                    clean(t.contentUri),
                    t.albumId.toString(),
                    clean(t.artworkUri)
                ).joinToString("\t")
            }
            com.echo.musicplayer.platform.PlatformStorage.setString(
                KEY_PLAYLIST_TRACKS_V1,
                lines.joinToString("\n")
            )
        } catch (_: Throwable) {}
    }

    private fun loadPersistedPlaylists() {
        try {
            loadPersistedPlaylistTrackSnapshots()
            val existingById = _playlists.value.associateBy { it.id }
            val raw = com.echo.musicplayer.platform.PlatformStorage.getString(KEY_USER_PLAYLISTS, "")
            val userPlaylists = mutableListOf<Playlist>()
            var shouldResaveUserPlaylists = false
            if (raw.isNotBlank()) {
                raw.split(";;;").forEach { plStr ->
                    val tokens = plStr.split(":::")
                    if (tokens.size >= 2) {
                        val id = tokens[0].trim()
                        val title = tokens[1].trim()
                        val trackIds = tokens.getOrNull(2)?.split(",")?.map { it.trim() }?.filter { it.isNotEmpty() } ?: emptyList()
                        val storedCover = tokens.getOrNull(3)?.trim()?.ifEmpty { "user" } ?: "user"
                        val (resolvedCover, migrated) = resolveOrMigratePlaylistCover(id, storedCover, "user")
                        if (migrated) shouldResaveUserPlaylists = true
                        val existingPl = existingById[id]
                        val finalCover = if (resolvedCover == "user" && existingPl != null && existingPl.coverArtworkType != "user" && existingPl.coverArtworkType.isNotBlank()) {
                            existingPl.coverArtworkType
                        } else {
                            resolvedCover
                        }
                        val plTracks = trackIds.mapNotNull { tid ->
                            _tracks.value.firstOrNull { it.id == tid }
                                ?: _playlistTrackSnapshots[tid]
                        }
                        userPlaylists.add(
                            Playlist(
                                id = id,
                                title = title,
                                trackCount = plTracks.size,
                                coverArtworkType = finalCover,
                                tracks = plTracks,
                                isLikedSongs = false,
                                isUserCreated = true
                            )
                        )
                    }
                }
            }

            val rawLikedMeta = com.echo.musicplayer.platform.PlatformStorage.getString(KEY_LIKED_PLAYLIST_META, "")
            val likedTokens = if (rawLikedMeta.isNotBlank()) rawLikedMeta.split(":::") else emptyList()
            val rawLikedTitle = likedTokens.getOrNull(0)?.trim().orEmpty()
            val storedLikedTitle = if (rawLikedTitle.isEmpty() || rawLikedTitle == "Liked Song List" || rawLikedTitle == "Liked Songs") "Favorite" else rawLikedTitle
            val storedLikedCover = likedTokens.getOrNull(1)?.trim() ?: ""
            val (resolvedLikedCover, migratedLiked) = resolveOrMigratePlaylistCover("pl_liked", storedLikedCover, "liked")
            val existingLiked = existingById["pl_liked"]
            val finalLikedTitle = if (rawLikedMeta.isBlank() && existingLiked != null && existingLiked.title.isNotBlank()) {
                existingLiked.title
            } else {
                storedLikedTitle
            }
            val finalLikedCover = if (resolvedLikedCover == "liked" && existingLiked != null && existingLiked.coverArtworkType.isNotBlank() && existingLiked.coverArtworkType != "liked") {
                existingLiked.coverArtworkType
            } else {
                resolvedLikedCover
            }

            val orderedLiked = buildLikedTracksFromState()
            val likedPlaylist = Playlist(
                id = "pl_liked",
                title = finalLikedTitle,
                trackCount = orderedLiked.size,
                coverArtworkType = finalLikedCover,
                tracks = orderedLiked,
                isLikedSongs = true,
                isUserCreated = false
            )
            _playlists.value = listOf(likedPlaylist) + userPlaylists

            if (migratedLiked || (rawLikedMeta.isBlank() && finalLikedCover != "liked")) {
                persistLikedPlaylistMeta(likedPlaylist)
            }
            if (shouldResaveUserPlaylists) {
                persistUserPlaylists()
            }
        } catch (_: Throwable) {}
    }

    private fun persistLikedPlaylistMeta(likedPlaylist: Playlist? = _playlists.value.firstOrNull { it.isLikedSongs || it.id == "pl_liked" }) {
        val target = likedPlaylist ?: return
        val cleanTitle = target.title.replace(":::", " ").ifBlank { "Favorite" }
        val cleanCover = target.coverArtworkType.ifBlank { "liked" }
        val raw = "$cleanTitle:::$cleanCover"
        com.echo.musicplayer.platform.PlatformStorage.setString(KEY_LIKED_PLAYLIST_META, raw)
    }

    private fun persistUserPlaylists() {
        val likedTarget = _playlists.value.firstOrNull { it.isLikedSongs || it.id == "pl_liked" }
        val userOnly = _playlists.value.filter { it.isUserCreated && !it.isLikedSongs }
        val raw = userOnly.joinToString(";;;") { pl ->
            val trackIdsStr = pl.tracks.joinToString(",") { it.id }
            "${pl.id}:::${pl.title}:::$trackIdsStr:::${pl.coverArtworkType}"
        }
        persistLikedPlaylistMeta(likedTarget)
        com.echo.musicplayer.platform.PlatformStorage.setString(KEY_USER_PLAYLISTS, raw)
    }

    fun updatePlaylistName(playlistId: String, newTitle: String) {
        val trimmed = newTitle.trim()
        if (trimmed.isEmpty()) return
        val current = _playlists.value.toMutableList()
        val index = current.indexOfFirst { it.id == playlistId }
        if (index != -1) {
            current[index] = current[index].copy(title = trimmed)
            _playlists.value = current
            if (current[index].isLikedSongs || playlistId == "pl_liked") {
                persistLikedPlaylistMeta(current[index])
            } else {
                persistUserPlaylists()
            }
        }
    }

    fun updateMostListenedCover(newCoverUriOrKey: String) {
        val cleanNew = newCoverUriOrKey.trim()
        val previous = _mostListenedCover.value
        if (previous.isNotBlank() &&
            previous != cleanNew &&
            previous.contains("custom_covers")
        ) {
            ioScope.launch {
                runCatching { com.echo.musicplayer.platform.PlatformStorage.deleteCoverFile(previous) }
            }
        }
        _mostListenedCover.value = cleanNew
        ioScope.launch {
            runCatching {
                com.echo.musicplayer.platform.PlatformStorage.setString(
                    KEY_MOST_LISTENED_COVER,
                    cleanNew
                )
            }
        }
    }

    fun updatePlaylistCover(playlistId: String, newCoverUriOrKey: String) {
        if (playlistId == PLAYLIST_DOWNLOAD_ID) {
            val previous = _downloadPlaylistCover.value
            if (previous.isNotBlank() &&
                previous != newCoverUriOrKey &&
                (previous.contains("playlist_covers") || previous.contains("custom_covers"))
            ) {
                ioScope.launch {
                    com.echo.musicplayer.platform.PlatformStorage.deleteCoverFile(previous)
                }
            }
            _downloadPlaylistCover.value = newCoverUriOrKey
            ioScope.launch {
                try {
                    com.echo.musicplayer.platform.PlatformStorage.setString(
                        KEY_DOWNLOAD_PLAYLIST_COVER,
                        newCoverUriOrKey
                    )
                } catch (_: Throwable) {}
            }
            return
        }
        val current = _playlists.value.toMutableList()
        val index = current.indexOfFirst { it.id == playlistId }
        if (index != -1) {
            current[index] = current[index].copy(coverArtworkType = newCoverUriOrKey)
            _playlists.value = current
            if (current[index].isLikedSongs || playlistId == "pl_liked") {
                persistLikedPlaylistMeta(current[index])
            } else {
                persistUserPlaylists()
            }
        }
    }

    private fun canonicalIdVariants(trackId: String, contentUri: String = ""): Set<String> {
        val ids = linkedSetOf<String>()
        if (trackId.isNotBlank()) ids.add(trackId)
        if (trackId.startsWith("yt_")) {
            val raw = trackId.removePrefix("yt_").trim()
            if (raw.isNotEmpty()) ids.add("youtube_music_$raw")
        } else if (trackId.startsWith("youtube_music_")) {
            val raw = trackId.removePrefix("youtube_music_").trim()
            if (raw.isNotEmpty()) ids.add("yt_$raw")
        } else if (trackId.startsWith("dl_youtube_music:")) {
            val raw = trackId.removePrefix("dl_youtube_music:").trim()
            if (raw.isNotEmpty()) {
                ids.add("youtube_music_$raw")
                ids.add("yt_$raw")
            }
        }
        if (contentUri.startsWith("graphene-stream://")) {
            val rest = contentUri.removePrefix("graphene-stream://")
            val slash = rest.indexOf('/')
            if (slash > 0 && slash < rest.lastIndex) {
                val prov = rest.substring(0, slash).lowercase()
                val raw = rest.substring(slash + 1).trim()
                if (raw.isNotEmpty()) {
                    ids.add("${prov}_$raw")
                    if (prov == "youtube_music") ids.add("yt_$raw")
                }
            }
        }
        return ids
    }

    private fun isIdMatchedInFavs(favIds: Set<String>, trackId: String, contentUri: String = ""): Boolean {
        return canonicalIdVariants(trackId, contentUri).any { it in favIds }
    }

    fun isFavorite(track: Track): Boolean = isIdMatchedInFavs(_favoriteIds.value, track.id, track.contentUri)

    fun isFavoriteId(trackId: String): Boolean = isIdMatchedInFavs(_favoriteIds.value, trackId)

    fun ensureKnownTrack(track: Track) {
        if (track.id.isBlank() || track.id == "none") return
        _onlinePlayedTracks.getOrPut(track.id) { track }
    }

    private fun resolveTrackForFavorite(trackId: String, fallbackTrack: Track? = null): Track? {
        val variants = canonicalIdVariants(trackId, fallbackTrack?.contentUri.orEmpty())
        val candidates = sequenceOf(
            fallbackTrack,
            _tracks.value.firstOrNull { it.id in variants || canonicalIdVariants(it.id, it.contentUri).any { v -> v in variants } },
            _favoriteTrackSnapshots.values.firstOrNull { it.id in variants || canonicalIdVariants(it.id, it.contentUri).any { v -> v in variants } },
            _onlinePlayedTracks.values.firstOrNull { it.id in variants || canonicalIdVariants(it.id, it.contentUri).any { v -> v in variants } },
            _onlineRecommendedTracks.value.firstOrNull { it.id in variants || canonicalIdVariants(it.id, it.contentUri).any { v -> v in variants } },
            _history.value.map { it.track }.firstOrNull { it.id in variants },
            com.echo.musicplayer.playback.EchoPlaybackManager.instance.currentTrack.value?.takeIf {
                it.id in variants || canonicalIdVariants(it.id, it.contentUri).any { v -> v in variants }
            },
            com.echo.musicplayer.playback.EchoPlaybackManager.instance.queue.value.firstOrNull {
                it.id in variants || canonicalIdVariants(it.id, it.contentUri).any { v -> v in variants }
            },
            _playlists.value.asSequence().flatMap { it.tracks.asSequence() }.firstOrNull { it.id in variants }
        )
        return candidates.filterNotNull().firstOrNull()
    }

    private fun loadPersistedFavoriteSnapshots() {
        try {
            val raw = com.echo.musicplayer.platform.PlatformStorage.getString(KEY_FAVORITE_TRACKS_V1, "")
            if (raw.isBlank()) return
            raw.split("\n").forEach { line ->
                val p = line.split("\t")
                if (p.size >= 13) {
                    val id = p[0]
                    if (id.isNotBlank()) {
                        _favoriteTrackSnapshots[id] = Track(
                            id = id,
                            title = p[1],
                            artist = p[2],
                            album = p[3],
                            durationSeconds = p[4].toIntOrNull() ?: 0,
                            audioFormat = p[5],
                            filePath = p[6],
                            primaryColor = androidx.compose.ui.graphics.Color(0xFF2D2328),
                            secondaryColor = androidx.compose.ui.graphics.Color(0xFF4C4B4D),
                            isFavorite = true,
                            isExplicit = p[8] == "1",
                            artworkType = p[9].ifBlank { "online" },
                            contentUri = p[10],
                            albumId = p[11].toLongOrNull() ?: 0L,
                            artworkUri = p[12]
                        )
                    }
                }
            }
        } catch (_: Throwable) {}
    }

    private fun persistFavoriteSnapshots() {
        val snapshot = _favoriteTrackSnapshots.values.toList()
        try {
            fun clean(s: String) = s.replace("\t", " ").replace("\n", " ")
            val lines = snapshot.map { t ->
                listOf(
                    clean(t.id),
                    clean(t.title),
                    clean(t.artist),
                    clean(t.album),
                    t.durationSeconds.toString(),
                    clean(t.audioFormat),
                    clean(t.filePath),
                    "1",
                    if (t.isExplicit) "1" else "0",
                    clean(t.artworkType),
                    clean(t.contentUri),
                    t.albumId.toString(),
                    clean(t.artworkUri)
                ).joinToString("\t")
            }
            com.echo.musicplayer.platform.PlatformStorage.setString(
                KEY_FAVORITE_TRACKS_V1,
                lines.joinToString("\n")
            )
        } catch (_: Throwable) {}
    }

    private fun buildLikedTracksFromState(): List<Track> {
        val currentPlaybackTrack = runCatching {
            com.echo.musicplayer.playback.EchoPlaybackManager.instance.currentTrack.value
        }.getOrNull()
        val lookupAll = (
            _tracks.value +
                _favoriteTrackSnapshots.values +
                _onlinePlayedTracks.values +
                _onlineRecommendedTracks.value +
                _history.value.map { it.track } +
                listOfNotNull(currentPlaybackTrack) +
                _playlists.value.flatMap { it.tracks }
            )
            .filter { it.id.isNotBlank() && it.id != "none" }
            .distinctBy { it.id }

        // Ensure any track flagged isFavorite = true is included even before _favoriteOrderIds migrates
        val missingFlaggedIds = (
            _tracks.value.filter { it.isFavorite }.map { it.id } +
                _favoriteTrackSnapshots.keys
            ).distinct().filter { id ->
            val vars = canonicalIdVariants(id)
            _favoriteOrderIds.none { existing ->
                existing == id || canonicalIdVariants(existing).any { it in vars }
            }
        }
        val effectiveOrder = (_favoriteOrderIds + missingFlaggedIds).distinct()

        return effectiveOrder.mapNotNull { orderedId ->
            val vars = canonicalIdVariants(orderedId)
            val matched = lookupAll.firstOrNull { cand ->
                cand.id == orderedId || canonicalIdVariants(cand.id, cand.contentUri).any { it in vars }
            }
            matched?.copy(isFavorite = true)
        }.distinctBy { it.id }
    }

    private fun loadPersistedFavorites(syncPlayback: Boolean = false) {
        try {
            loadPersistedFavoriteSnapshots()
            val saved = com.echo.musicplayer.platform.PlatformStorage.getString(KEY_FAVORITES, "")
            val parsedSaved = if (saved.isNotBlank()) {
                saved.split(",").map { it.trim() }.filter { it.isNotEmpty() }.distinct()
            } else {
                emptyList()
            }
            val extraLegacy = (
                _tracks.value.filter { it.isFavorite }.map { it.id } +
                    _favoriteTrackSnapshots.keys
                ).filter { id ->
                val vars = canonicalIdVariants(id)
                parsedSaved.none { sId -> sId == id || canonicalIdVariants(sId).any { it in vars } } &&
                    _favoriteOrderIds.none { fId -> fId == id || canonicalIdVariants(fId).any { it in vars } }
            }
            val favOrdered: List<String> = (_favoriteOrderIds + parsedSaved + extraLegacy)
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .distinct()
            if (extraLegacy.isNotEmpty() || (saved.isBlank() && favOrdered.isNotEmpty())) {
                com.echo.musicplayer.platform.PlatformStorage.setString(
                    KEY_FAVORITES,
                    favOrdered.joinToString(",")
                )
            }
            _favoriteOrderIds.clear()
            _favoriteOrderIds.addAll(favOrdered)
            applyFavoritesSet(favOrdered.toSet(), syncPlayback = syncPlayback)
        } catch (_: Throwable) {}
    }

    private fun applyFavoritesSet(favIds: Set<String>, syncPlayback: Boolean = true) {
        val expandedFavIds = linkedSetOf<String>().apply {
            favIds.forEach { fid ->
                add(fid)
                val snap = _favoriteTrackSnapshots[fid]
                    ?: _tracks.value.firstOrNull { it.id == fid }
                    ?: _onlinePlayedTracks[fid]
                    ?: _onlineRecommendedTracks.value.firstOrNull { it.id == fid }
                addAll(canonicalIdVariants(fid, snap?.contentUri.orEmpty()))
            }
        }
        _favoriteIds.value = expandedFavIds

        val updatedTracks = _tracks.value.map {
            it.copy(isFavorite = isIdMatchedInFavs(expandedFavIds, it.id, it.contentUri))
        }
        _tracks.value = updatedTracks

        val updatedOnlineRec = _onlineRecommendedTracks.value.map {
            it.copy(isFavorite = isIdMatchedInFavs(expandedFavIds, it.id, it.contentUri))
        }
        _onlineRecommendedTracks.value = updatedOnlineRec

        _onlinePlayedTracks.keys.toList().forEach { k ->
            _onlinePlayedTracks[k]?.let { tr ->
                _onlinePlayedTracks[k] = tr.copy(isFavorite = isIdMatchedInFavs(expandedFavIds, tr.id, tr.contentUri))
            }
        }

        val likedTracks = buildLikedTracksFromState()

        val updatedPlaylists = _playlists.value.map { pl ->
            if (pl.isLikedSongs || pl.id == "pl_liked") {
                pl.copy(
                    tracks = likedTracks,
                    trackCount = likedTracks.size
                )
            } else {
                pl.copy(
                    tracks = pl.tracks.map {
                        it.copy(isFavorite = isIdMatchedInFavs(expandedFavIds, it.id, it.contentUri))
                    }
                )
            }
        }
        _playlists.value = updatedPlaylists

        val updatedHistory = _history.value.map { hist ->
            hist.copy(
                track = hist.track.copy(
                    isFavorite = isIdMatchedInFavs(expandedFavIds, hist.track.id, hist.track.contentUri)
                )
            )
        }
        _history.value = updatedHistory

        // Sync to playback manager current track & active queue immediately
        if (syncPlayback) {
            try {
                com.echo.musicplayer.playback.EchoPlaybackManager.instance.syncFavoritesSet(
                    expandedFavIds,
                    ::canonicalIdVariants
                )
            } catch (_: Throwable) {}
        }
        updateTopTracksState()
    }

    fun toggleFavorite(trackId: String, fallbackTrack: Track? = null) {
        if (trackId.isBlank() || trackId == "none") return
        val resolvedTrack = resolveTrackForFavorite(trackId, fallbackTrack)
        val aliases = canonicalIdVariants(trackId, resolvedTrack?.contentUri.orEmpty())
        val isCurrentlyFav = aliases.any { it in _favoriteIds.value || it in _favoriteOrderIds } ||
            (resolvedTrack?.let { isFavorite(it) } == true)
        val newFav = !isCurrentlyFav

        val currentFavOrder = _favoriteOrderIds.toMutableList()
        if (newFav) {
            currentFavOrder.removeAll { it in aliases }
            val canonicalId = resolvedTrack?.id ?: trackId
            currentFavOrder.add(0, canonicalId)
            if (resolvedTrack != null) {
                _favoriteTrackSnapshots[canonicalId] = resolvedTrack.copy(isFavorite = true)
                _onlinePlayedTracks[canonicalId] = resolvedTrack.copy(isFavorite = true)
            }
        } else {
            currentFavOrder.removeAll { it in aliases }
            aliases.forEach { _favoriteTrackSnapshots.remove(it) }
        }
        _favoriteOrderIds.clear()
        _favoriteOrderIds.addAll(currentFavOrder.distinct())

        // Persist immediately to local storage preserving order & online track metadata
        try {
            com.echo.musicplayer.platform.PlatformStorage.setString(
                KEY_FAVORITES,
                _favoriteOrderIds.joinToString(",")
            )
            persistFavoriteSnapshots()
        } catch (_: Throwable) {}

        applyFavoritesSet(_favoriteOrderIds.toSet(), syncPlayback = true)
    }

    /**
     * Persists reordered tracks inside any Playlist (custom user playlist or Liked Songs).
     */
    fun reorderPlaylistTracks(playlistId: String, reorderedTracks: List<Track>) {
        val distinct = reorderedTracks.distinctBy { it.id }
        if (playlistId == PLAYLIST_DOWNLOAD_ID) {
            reorderDownloadTracks(distinct)
            return
        }
        val current = _playlists.value.toMutableList()
        val index = current.indexOfFirst { it.id == playlistId }
        if (index == -1) return

        val target = current[index]
        current[index] = target.copy(
            tracks = distinct,
            trackCount = distinct.size
        )
        _playlists.value = current

        if (target.isLikedSongs || playlistId == "pl_liked") {
            _favoriteOrderIds.clear()
            _favoriteOrderIds.addAll(distinct.map { it.id })
            try {
                com.echo.musicplayer.platform.PlatformStorage.setString(
                    KEY_FAVORITES,
                    _favoriteOrderIds.joinToString(",")
                )
            } catch (_: Throwable) {}
        } else {
            persistUserPlaylists()
        }
    }

    /**
     * Persists user-created Playlist card order in the Playlist grid (keeping Liked Song List pinned first).
     */
    fun reorderUserPlaylists(reorderedUserPlaylists: List<Playlist>) {
        val current = _playlists.value
        val liked = current.firstOrNull { it.isLikedSongs || it.id == "pl_liked" }
        val distinctUser = reorderedUserPlaylists
            .filter { !it.isLikedSongs && it.id != "pl_liked" }
            .distinctBy { it.id }
        _playlists.value = if (liked != null) listOf(liked) + distinctUser else distinctUser
        persistUserPlaylists()
    }

    /**
     * Resolves all tracks belonging to [album] using explicit custom trackIds, numeric albumId,
     * and normalized (trimmed, case-insensitive) album title matching.
     */
    fun resolveTracksForAlbum(album: Album, sourceTracks: List<Track> = _tracks.value): List<Track> {
        val rawNumericAlbumId = album.id.removePrefix("album_").toLongOrNull()
        val normalizedAlbumTitle = album.title.trim()
        val explicitIds = album.trackIds.toSet()

        val matched = if (album.isUserCreated) {
            val byId = if (explicitIds.isNotEmpty()) {
                val trackMap = sourceTracks.associateBy { it.id }
                album.trackIds.mapNotNull { trackMap[it] }
            } else {
                emptyList()
            }
            val byName = if (normalizedAlbumTitle.isNotBlank()) {
                sourceTracks.filter {
                    it.album.trim().equals(normalizedAlbumTitle, ignoreCase = true) &&
                        it.id !in explicitIds
                }
            } else {
                emptyList()
            }
            byId + byName
        } else {
            sourceTracks.filter { track ->
                val matchesAlbumId = rawNumericAlbumId != null && rawNumericAlbumId != 0L && track.albumId == rawNumericAlbumId
                val matchesNormalizedName = normalizedAlbumTitle.isNotBlank() &&
                    track.album.trim().equals(normalizedAlbumTitle, ignoreCase = true)
                matchesAlbumId || matchesNormalizedName
            }
        }
        return matched.distinctBy { it.id }
    }

    private fun albumTitleKey(title: String): String = "name:${title.trim().lowercase()}"

    private fun loadPersistedAlbumsMetaOnly() {
        try {
            val rawHidden = com.echo.musicplayer.platform.PlatformStorage.getString(KEY_HIDDEN_ALBUMS, "")
            _hiddenAlbumKeys.clear()
            if (rawHidden.isNotBlank()) {
                rawHidden.split(";;;").map { it.trim() }.filter { it.isNotEmpty() }.forEach {
                    _hiddenAlbumKeys.add(it)
                }
            }

            val rawUser = com.echo.musicplayer.platform.PlatformStorage.getString(KEY_USER_ALBUMS, "")
            _userAlbums.clear()
            if (rawUser.isNotBlank()) {
                rawUser.split(";;;").forEach { entry ->
                    val tokens = entry.split(":::")
                    if (tokens.size >= 2) {
                        val id = tokens[0].trim()
                        val title = tokens[1].trim()
                        if (id.isEmpty() || title.isEmpty()) return@forEach
                        val artist = tokens.getOrNull(2)?.trim()?.ifEmpty { "Custom Album" } ?: "Custom Album"
                        val year = tokens.getOrNull(3)?.trim()?.toIntOrNull() ?: 2025
                        val trackIds = tokens.getOrNull(4)?.split(",")?.map { it.trim() }?.filter { it.isNotEmpty() } ?: emptyList()
                        val storedCover = tokens.getOrNull(5)?.trim().orEmpty()
                        val validCover = if (
                            storedCover.isNotBlank() &&
                            com.echo.musicplayer.platform.PlatformStorage.isLocalCoverReadable(storedCover)
                        ) {
                            storedCover
                        } else {
                            ""
                        }
                        _userAlbums.add(
                            Album(
                                id = id,
                                title = title,
                                artist = artist,
                                releaseYear = year,
                                trackCount = trackIds.size,
                                primaryColor = androidx.compose.ui.graphics.Color(0xFF3B2835),
                                secondaryColor = androidx.compose.ui.graphics.Color(0xFF1E161C),
                                coverUri = validCover,
                                trackIds = trackIds,
                                isUserCreated = true
                            )
                        )
                    }
                }
            }
        } catch (_: Throwable) {}
    }

    private fun loadPersistedAlbumsState() {
        loadPersistedAlbumsMetaOnly()
        _albums.value = reconstructAlbumsList(_tracks.value)
    }

    private fun persistUserAlbums() {
        try {
            val raw = _userAlbums.joinToString(";;;") { alb ->
                val cleanTitle = alb.title.replace(":::", " ").replace(";;;", " ").trim()
                val cleanArtist = alb.artist.replace(":::", " ").replace(";;;", " ").trim()
                val idsCsv = alb.trackIds.joinToString(",")
                "${alb.id}:::$cleanTitle:::$cleanArtist:::${alb.releaseYear}:::$idsCsv:::${alb.coverUri}"
            }
            com.echo.musicplayer.platform.PlatformStorage.setString(KEY_USER_ALBUMS, raw)
        } catch (_: Throwable) {}
    }

    private fun persistHiddenAlbums() {
        try {
            val raw = _hiddenAlbumKeys.joinToString(";;;")
            com.echo.musicplayer.platform.PlatformStorage.setString(KEY_HIDDEN_ALBUMS, raw)
        } catch (_: Throwable) {}
    }

    private fun reconstructAlbumsList(sourceTracks: List<Track>): List<Album> {
        val mediaStoreAlbums = sourceTracks
            .groupBy { it.albumId }
            .mapNotNull { (albumId, albumTracks) ->
                val first = albumTracks.firstOrNull() ?: return@mapNotNull null
                val albId = "album_$albumId"
                val titleKey = albumTitleKey(first.album)
                if (albId in _hiddenAlbumKeys || (first.album.isNotBlank() && titleKey in _hiddenAlbumKeys)) {
                    return@mapNotNull null
                }
                val cover = albumTracks.firstOrNull { it.artworkUri.isNotBlank() }?.artworkUri ?: ""
                Album(
                    id = albId,
                    title = first.album,
                    artist = first.artist,
                    releaseYear = if (first.year > 0) first.year else 2024,
                    trackCount = albumTracks.size,
                    primaryColor = androidx.compose.ui.graphics.Color(0xFF3B2835),
                    secondaryColor = androidx.compose.ui.graphics.Color(0xFF1E161C),
                    coverUri = cover,
                    isUserCreated = false
                )
            }

        val userAlbumsResolved = _userAlbums.map { customAlb ->
            val resolvedTracks = resolveTracksForAlbum(customAlb, sourceTracks)
            val derivedArtist = customAlb.artist.ifBlank {
                resolvedTracks.firstOrNull()?.artist ?: "Custom Album"
            }
            customAlb.copy(
                artist = derivedArtist,
                trackCount = resolvedTracks.size
            )
        }

        return mediaStoreAlbums + userAlbumsResolved
    }

    /**
     * Creates a persistent user-created Album with optional cover image (saved in filesDir/album_covers/)
     * and selected local library songs.
     */
    fun createAlbum(title: String, selectedTrackIds: List<String>, coverPath: String = ""): Album {
        val trimmedTitle = title.trim().ifEmpty { "Untitled Album" }
        val distinctIds = selectedTrackIds.distinct()
        val trackMap = _tracks.value.associateBy { it.id }
        val selectedTracks = distinctIds.mapNotNull { trackMap[it] }
        val uniqueArtists = selectedTracks.map { it.artist.trim() }.filter { it.isNotEmpty() }.distinct()
        val artistLabel = when {
            uniqueArtists.size == 1 -> uniqueArtists.first()
            uniqueArtists.size > 1 -> "Various Artists"
            else -> "Custom Album"
        }
        val year = selectedTracks.firstOrNull { it.year > 0 }?.year ?: 2025

        _hiddenAlbumKeys.remove(albumTitleKey(trimmedTitle))
        persistHiddenAlbums()

        val newAlbum = Album(
            id = "custom_album_${com.echo.musicplayer.platform.currentTimeMillis()}_${nextEntityId++}",
            title = trimmedTitle,
            artist = artistLabel,
            releaseYear = year,
            trackCount = selectedTracks.size,
            primaryColor = androidx.compose.ui.graphics.Color(0xFF3B2835),
            secondaryColor = androidx.compose.ui.graphics.Color(0xFF1E161C),
            coverUri = coverPath,
            trackIds = distinctIds,
            isUserCreated = true
        )
        _userAlbums.add(newAlbum)
        persistUserAlbums()
        _albums.value = reconstructAlbumsList(_tracks.value)
        return newAlbum
    }

    fun updateAlbumCover(albumId: String, coverPath: String) {
        val idx = _userAlbums.indexOfFirst { it.id == albumId }
        if (idx != -1) {
            _userAlbums[idx] = _userAlbums[idx].copy(coverUri = coverPath)
            persistUserAlbums()
            _albums.value = reconstructAlbumsList(_tracks.value)
        }
    }

    /**
     * Removes an album grouping from ECHO without touching or deleting underlying MP3/audio files on storage.
     */
    fun deleteAlbum(albumId: String) {
        val customIdx = _userAlbums.indexOfFirst { it.id == albumId }
        if (customIdx != -1) {
            val removed = _userAlbums.removeAt(customIdx)
            if (removed.coverUri.isNotBlank()) {
                com.echo.musicplayer.platform.PlatformStorage.deleteCoverFile(removed.coverUri)
            }
            persistUserAlbums()
        } else {
            val target = _albums.value.firstOrNull { it.id == albumId }
            _hiddenAlbumKeys.add(albumId)
            if (target != null && target.title.isNotBlank()) {
                _hiddenAlbumKeys.add(albumTitleKey(target.title))
            }
            persistHiddenAlbums()
        }
        if (_activeAlbumDetailId.value == albumId) {
            _activeAlbumDetailId.value = null
        }
        _albums.value = reconstructAlbumsList(_tracks.value)
    }

    fun addFavorite(trackId: String, fallbackTrack: Track? = null) {
        if (trackId.isBlank() || trackId == "none") return
        val resolved = resolveTrackForFavorite(trackId, fallbackTrack)
        val aliases = canonicalIdVariants(trackId, resolved?.contentUri.orEmpty())
        if (aliases.none { it in _favoriteOrderIds }) {
            val canonicalId = resolved?.id ?: trackId
            _favoriteOrderIds.add(0, canonicalId)
            if (resolved != null) {
                _favoriteTrackSnapshots[canonicalId] = resolved.copy(isFavorite = true)
            }
            try {
                com.echo.musicplayer.platform.PlatformStorage.setString(
                    KEY_FAVORITES,
                    _favoriteOrderIds.joinToString(",")
                )
                persistFavoriteSnapshots()
            } catch (_: Throwable) {}
            applyFavoritesSet(_favoriteOrderIds.toSet(), syncPlayback = true)
        }
    }

    fun removeFavorite(trackId: String) {
        if (trackId.isBlank() || trackId == "none") return
        val aliases = canonicalIdVariants(trackId)
        val removed = _favoriteOrderIds.removeAll { it in aliases }
        aliases.forEach { _favoriteTrackSnapshots.remove(it) }
        if (removed) {
            try {
                com.echo.musicplayer.platform.PlatformStorage.setString(
                    KEY_FAVORITES,
                    _favoriteOrderIds.joinToString(",")
                )
                persistFavoriteSnapshots()
            } catch (_: Throwable) {}
            applyFavoritesSet(_favoriteOrderIds.toSet(), syncPlayback = true)
        }
    }

    fun applyMetadataCorrection(trackId: String, correctedTrack: Track) {
        val ov = TrackOverride(
            trackId = trackId,
            filePath = correctedTrack.filePath,
            title = correctedTrack.title,
            artist = correctedTrack.artist,
            artworkUri = correctedTrack.artworkUri
        )
        if (correctedTrack.filePath.isNotBlank()) {
            _trackOverrides[correctedTrack.filePath] = ov
        }
        _trackOverrides[trackId] = ov
        if (correctedTrack.artworkUri.isNotBlank() &&
            (correctedTrack.artworkUri.contains("song_covers") ||
                correctedTrack.artworkUri.contains("custom_covers") ||
                correctedTrack.artworkUri.startsWith("/"))
        ) {
            com.echo.musicplayer.platform.PlatformStorage.setCachedSongCoverPath(
                trackId = trackId,
                filePath = correctedTrack.filePath,
                coverPath = correctedTrack.artworkUri
            )
        }
        persistOverrides()

        val updatedTracks = _tracks.value.map { trk ->
            if (trk.id == trackId) correctedTrack else trk
        }
        _tracks.value = updatedTracks

        val updatedPlaylists = _playlists.value.map { pl ->
            pl.copy(tracks = pl.tracks.map { if (it.id == trackId) correctedTrack else it })
        }
        _playlists.value = updatedPlaylists

        val updatedAlbums = _albums.value.map { alb ->
            if (alb.title.equals(correctedTrack.album, ignoreCase = true)) {
                alb.copy(artist = correctedTrack.artist)
            } else alb
        }
        _albums.value = updatedAlbums

        val updatedArtists = _artists.value.map { art ->
            if (art.name.equals(correctedTrack.artist, ignoreCase = true)) {
                art.copy(genre = correctedTrack.genre)
            } else art
        }
        _artists.value = updatedArtists

        val updatedHistory = _history.value.map { hist ->
            if (hist.track.id == trackId) hist.copy(track = correctedTrack) else hist
        }
        _history.value = updatedHistory

        // Propagate to current playback manager and queue immediately
        try {
            com.echo.musicplayer.playback.EchoPlaybackManager.instance.updateTrackMetadata(correctedTrack)
        } catch (_: Exception) {}
        persistCachedLibraryAsync(_tracks.value)
    }

    /**
     * Application-wide original artwork updater.
     * Updates track artwork across tracks, albums, playlists, history,
     * and synchronizes current playback and queue reactively.
     */
    fun updateTrackArtwork(trackId: String, artworkUri: String, artworkType: String = "online") {
        val currentTracks = _tracks.value
        val target = currentTracks.firstOrNull { it.id == trackId } ?: return
        val updatedTrack = target.copy(artworkUri = artworkUri, artworkType = artworkType)
        applyMetadataCorrection(trackId, updatedTrack)
    }

    /**
     * Batch metadata override and persistence updater for Stage A / Stage B.
     * Efficiently applies a list of resolved tracks and re-persists storage in one pass.
     */
    fun saveBatchMetadataOverrides(updatedTracksList: List<Track>) {
        if (updatedTracksList.isEmpty()) return
        val currentMap = _tracks.value.associateBy { it.id }
        var addedOrig = false

        for (track in updatedTracksList) {
            // Preserve pre-override original title/artist if not captured yet
            if (!_originalTrackMeta.containsKey(track.id)) {
                val base = currentMap[track.id]
                _originalTrackMeta[track.id] = OriginalTrackMeta(
                    trackId = track.id,
                    filePath = base?.filePath ?: track.filePath,
                    originalTitle = base?.title ?: track.title,
                    originalArtist = base?.artist ?: track.artist
                )
                addedOrig = true
            }
            val ov = TrackOverride(
                trackId = track.id,
                filePath = track.filePath,
                title = track.title,
                artist = track.artist,
                artworkUri = track.artworkUri
            )
            if (track.filePath.isNotBlank()) {
                _trackOverrides[track.filePath] = ov
            }
            _trackOverrides[track.id] = ov
            if (track.artworkUri.isNotBlank() &&
                (track.artworkUri.contains("song_covers") || track.artworkUri.startsWith("/"))
            ) {
                com.echo.musicplayer.platform.PlatformStorage.setCachedSongCoverPath(
                    trackId = track.id,
                    filePath = track.filePath,
                    coverPath = track.artworkUri
                )
            }
        }
        if (addedOrig) persistOriginalTrackMeta()
        persistOverrides()
        rebuildDerivedStateFromTracks(updatedTracksList.associateBy { it.id })
        persistCachedLibraryAsync(_tracks.value)
    }

    fun applyUpdatedFilePaths(updatedPaths: Map<String, String>) {
        if (updatedPaths.isEmpty()) return
        val updatedTracks = mutableListOf<Track>()
        for (trk in _tracks.value) {
            val newPath = updatedPaths[trk.id]
            if (!newPath.isNullOrBlank() && newPath != trk.filePath) {
                val updated = trk.copy(filePath = newPath)
                updatedTracks.add(updated)
                val oldOv = _trackOverrides.remove(trk.filePath) ?: _trackOverrides[trk.id]
                if (oldOv != null) {
                    val migratedOv = oldOv.copy(filePath = newPath)
                    _trackOverrides[newPath] = migratedOv
                    _trackOverrides[trk.id] = migratedOv
                }
            }
        }
        if (updatedTracks.isNotEmpty()) {
            persistOverrides()
            rebuildDerivedStateFromTracks(updatedTracks.associateBy { it.id })
            persistCachedLibraryAsync(_tracks.value)
        }
    }

    /**
     * Reverts AI-resolved song titles and artists back to stored original metadata
     * while preserving downloaded artwork URIs. Returns the reverted tracks.
     */
    fun revertResolvedMetadataNames(): List<Track> {
        val reverted = mutableListOf<Track>()
        for (trk in _tracks.value) {
            val orig = _originalTrackMeta[trk.id] ?: continue
            if (trk.title != orig.originalTitle || trk.artist != orig.originalArtist) {
                val restored = trk.copy(
                    title = orig.originalTitle,
                    artist = orig.originalArtist
                )
                reverted.add(restored)
                val existingOv = _trackOverrides[trk.filePath] ?: _trackOverrides[trk.id]
                if (existingOv != null && existingOv.artworkUri.isNotBlank()) {
                    val artOnlyOv = existingOv.copy(
                        title = orig.originalTitle,
                        artist = orig.originalArtist
                    )
                    if (restored.filePath.isNotBlank()) _trackOverrides[restored.filePath] = artOnlyOv
                    _trackOverrides[restored.id] = artOnlyOv
                } else {
                    _trackOverrides.remove(trk.filePath)
                    _trackOverrides.remove(trk.id)
                }
            }
        }
        if (reverted.isNotEmpty()) {
            persistOverrides()
            rebuildDerivedStateFromTracks(reverted.associateBy { it.id })
            persistCachedLibraryAsync(_tracks.value)
        }
        return reverted
    }

    private fun rebuildDerivedStateFromTracks(trackMap: Map<String, Track>) {
        // Update tracks in-memory
        _tracks.value = _tracks.value.map { trk ->
            trackMap[trk.id] ?: trk
        }

        // Update playlists
        _playlists.value = _playlists.value.map { pl ->
            pl.copy(tracks = pl.tracks.map { trk -> trackMap[trk.id] ?: trk })
        }

        // Reconstruct albums and artists from effective tracks
        val allTracks = _tracks.value
        val effectiveAlbums = reconstructAlbumsList(allTracks)
        _albums.value = effectiveAlbums
        _artists.value = _followedArtists.value

        // Update history
        _history.value = _history.value.map { hist ->
            val replaced = trackMap[hist.track.id]
            if (replaced != null) hist.copy(track = replaced) else hist
        }

        // Propagate to current playback if playing
        try {
            val current = com.echo.musicplayer.playback.EchoPlaybackManager.instance.currentTrack.value
            if (current != null && trackMap.containsKey(current.id)) {
                com.echo.musicplayer.playback.EchoPlaybackManager.instance.updateTrackMetadata(trackMap[current.id]!!)
            }
        } catch (_: Exception) {}
    }

    fun updateArtist(artistId: String, newName: String = "", newPhotoUri: String = "") {
        val current = _artists.value
        val target = current.firstOrNull { it.id == artistId } ?: return
        val oldName = target.name
        val trimmedName = if (newName.isNotBlank()) newName.trim() else target.name
        val trimmedPhoto = if (newPhotoUri.isNotBlank()) newPhotoUri.trim() else target.photoUri

        val updatedArtists = current.map { art ->
            if (art.id == artistId) {
                art.copy(
                    name = trimmedName,
                    photoUri = trimmedPhoto,
                    originalName = if (art.originalName.isEmpty()) oldName else art.originalName,
                    originalPhotoUri = if (art.originalPhotoUri.isEmpty()) art.photoUri else art.originalPhotoUri
                )
            } else art
        }
        _artists.value = updatedArtists
        syncFollowedArtistsFromCurrent(updatedArtists)

        // Update associated songs without creating duplicate artists
        if (trimmedName != oldName) {
            val updatedTracks = _tracks.value.map { trk ->
                if (trk.artist.equals(oldName, ignoreCase = true) || trk.artist.contains(oldName, ignoreCase = true)) {
                    val replacedArtist = trk.artist.replace(oldName, trimmedName, ignoreCase = true)
                    trk.copy(artist = replacedArtist)
                } else trk
            }
            _tracks.value = updatedTracks

            // Update playlists and history
            val updatedPlaylists = _playlists.value.map { pl ->
                pl.copy(tracks = pl.tracks.map { trk ->
                    if (trk.artist.equals(oldName, ignoreCase = true) || trk.artist.contains(oldName, ignoreCase = true)) {
                        val replacedArtist = trk.artist.replace(oldName, trimmedName, ignoreCase = true)
                        trk.copy(artist = replacedArtist)
                    } else trk
                })
            }
            _playlists.value = updatedPlaylists

            val updatedHistory = _history.value.map { hist ->
                if (hist.track.artist.equals(oldName, ignoreCase = true) || hist.track.artist.contains(oldName, ignoreCase = true)) {
                    val replacedArtist = hist.track.artist.replace(oldName, trimmedName, ignoreCase = true)
                    hist.copy(track = hist.track.copy(artist = replacedArtist))
                } else hist
            }
            _history.value = updatedHistory
        }
    }

    fun restoreOriginalArtistName(artistId: String) {
        val current = _artists.value
        val target = current.firstOrNull { it.id == artistId } ?: return
        if (target.originalName.isEmpty() || target.originalName == target.name) return
        val restoredName = target.originalName
        val oldName = target.name

        val updatedArtists = current.map { art ->
            if (art.id == artistId) {
                art.copy(name = restoredName)
            } else art
        }
        _artists.value = updatedArtists
        syncFollowedArtistsFromCurrent(updatedArtists)

        val updatedTracks = _tracks.value.map { trk ->
            if (trk.artist.equals(oldName, ignoreCase = true) || trk.artist.contains(oldName, ignoreCase = true)) {
                val replacedArtist = trk.artist.replace(oldName, restoredName, ignoreCase = true)
                trk.copy(artist = replacedArtist)
            } else trk
        }
        _tracks.value = updatedTracks

        val updatedPlaylists = _playlists.value.map { pl ->
            pl.copy(tracks = pl.tracks.map { trk ->
                if (trk.artist.equals(oldName, ignoreCase = true) || trk.artist.contains(oldName, ignoreCase = true)) {
                    val replacedArtist = trk.artist.replace(oldName, restoredName, ignoreCase = true)
                    trk.copy(artist = replacedArtist)
                } else trk
            })
        }
        _playlists.value = updatedPlaylists

        val updatedHistory = _history.value.map { hist ->
            if (hist.track.artist.equals(oldName, ignoreCase = true) || hist.track.artist.contains(oldName, ignoreCase = true)) {
                val replacedArtist = hist.track.artist.replace(oldName, restoredName, ignoreCase = true)
                hist.copy(track = hist.track.copy(artist = replacedArtist))
            } else hist
        }
        _history.value = updatedHistory
    }

    fun restoreRetrievedArtistPhoto(artistId: String) {
        val current = _artists.value
        val target = current.firstOrNull { it.id == artistId } ?: return
        val originalPhoto = if (target.originalPhotoUri.isNotEmpty()) {
            target.originalPhotoUri
        } else {
            com.echo.musicplayer.ai.artist.ArtistImageRetrievalEngine.getKnownArtistPhoto(target.name)
        }
        if (originalPhoto.isEmpty()) return

        val updatedArtists = current.map { art ->
            if (art.id == artistId) {
                art.copy(photoUri = originalPhoto)
            } else art
        }
        _artists.value = updatedArtists
        syncFollowedArtistsFromCurrent(updatedArtists)
    }

    fun updateArtistPhotoByName(artistName: String, photoUri: String) {
        val current = _artists.value
        val target = current.firstOrNull { it.name.equals(artistName, ignoreCase = true) }
        if (target != null) {
            updateArtist(target.id, newPhotoUri = photoUri)
        } else {
            val updated = current.map { art ->
                if (art.name.equals(artistName, ignoreCase = true) || art.name.contains(artistName, ignoreCase = true)) {
                    art.copy(photoUri = photoUri)
                } else art
            }
            _artists.value = updated
            syncFollowedArtistsFromCurrent(updated)
        }
        try {
            if (com.echo.musicplayer.platform.PlatformStorage.isLocalCoverReadable(photoUri) &&
                photoUri.contains("artist_covers")
            ) {
                com.echo.musicplayer.platform.PlatformStorage.setCachedArtistCoverPath(artistName, photoUri)
            }
            com.echo.musicplayer.platform.PlatformStorage.setString("artist_photo_${artistName.lowercase().trim()}", photoUri)
        } catch (_: Throwable) {}
    }

    fun restoreOriginalArtist(artistId: String) {
        restoreOriginalArtistName(artistId)
        restoreRetrievedArtistPhoto(artistId)
    }

    // -------------------------------------------------------------------------
    // Downloaded Songs Deletion, Custom Song/Download Order & Followed Online Artists
    // -------------------------------------------------------------------------

    fun removeDownloadedTrack(downloadId: String = "", trackId: String = "", contentUri: String = "") {
        val dlTrackId = if (downloadId.isNotBlank()) "dl_$downloadId" else ""
        val mediaIdFromUri = UnifiedLibraryDeduplicator.extractMediaStoreNumericId(contentUri)
        val localMediaTrackId = mediaIdFromUri?.let { "local_$it" }

        fun matchesDeletedFile(track: Track): Boolean {
            if (dlTrackId.isNotBlank() && track.id == dlTrackId) return true
            if (localMediaTrackId != null && track.id == localMediaTrackId) return true
            if (contentUri.isNotBlank() && track.contentUri == contentUri) return true
            if (trackId.isNotBlank() && track.id == trackId &&
                (track.artworkType == "downloaded" || track.id.startsWith("local_") || track.id.startsWith("dl_"))
            ) {
                return true
            }
            return false
        }

        val removedTrackIds = linkedSetOf<String>()
        if (dlTrackId.isNotBlank()) removedTrackIds.add(dlTrackId)
        if (localMediaTrackId != null) removedTrackIds.add(localMediaTrackId)
        if (trackId.isNotBlank() && (trackId.startsWith("local_") || trackId.startsWith("dl_"))) {
            removedTrackIds.add(trackId)
        }

        val savedRemovedKeys = _savedSongs.values.filter(::matchesDeletedFile).map { it.id }
        removedTrackIds.addAll(savedRemovedKeys)
        savedRemovedKeys.forEach { _savedSongs.remove(it) }

        val nextTracks = _tracks.value.filterNot { trk ->
            val match = matchesDeletedFile(trk)
            if (match) removedTrackIds.add(trk.id)
            match
        }
        _tracks.value = nextTracks
        _albums.value = reconstructAlbumsList(nextTracks)

        if (_songsOrderIds.value.any { it in removedTrackIds }) {
            val nextOrder = _songsOrderIds.value.filterNot { it in removedTrackIds }
            _songsOrderIds.value = nextOrder
            persistIdListAsync(KEY_SONGS_ORDER, nextOrder)
        }
        if (_downloadOrderIds.value.any { it in removedTrackIds }) {
            val nextOrder = _downloadOrderIds.value.filterNot { it in removedTrackIds }
            _downloadOrderIds.value = nextOrder
            persistIdListAsync(KEY_DOWNLOAD_ORDER, nextOrder)
        }

        val updatedPlaylists = _playlists.value.map { pl ->
            if (!pl.isLikedSongs && pl.tracks.any { it.id in removedTrackIds || matchesDeletedFile(it) }) {
                val filtered = pl.tracks.filterNot { it.id in removedTrackIds || matchesDeletedFile(it) }
                pl.copy(tracks = filtered, trackCount = filtered.size)
            } else {
                pl
            }
        }
        _playlists.value = updatedPlaylists
        persistUserPlaylists()
        persistSavedSongsAsync()
        persistCachedLibraryAsync(nextTracks)
        updateTopTracksState()
    }

    private fun loadPersistedMostListenedCover() {
        runCatching {
            val raw = com.echo.musicplayer.platform.PlatformStorage.getString(KEY_MOST_LISTENED_COVER, "").trim()
            if (raw.isNotEmpty() &&
                (!raw.startsWith("/") || com.echo.musicplayer.platform.PlatformStorage.isLocalCoverReadable(raw))
            ) {
                _mostListenedCover.value = raw
            } else {
                _mostListenedCover.value = ""
            }
        }
    }

    private fun loadPersistedDownloadPlaylistCover() {
        try {
            val raw = com.echo.musicplayer.platform.PlatformStorage.getString(KEY_DOWNLOAD_PLAYLIST_COVER, "").trim()
            if (raw.isNotEmpty()) {
                val (resolved, _) = resolveOrMigratePlaylistCover(PLAYLIST_DOWNLOAD_ID, raw, "")
                _downloadPlaylistCover.value = resolved
            } else {
                _downloadPlaylistCover.value = ""
            }
        } catch (_: Throwable) {}
    }

    private fun loadPersistedSongsOrder() {
        try {
            val raw = com.echo.musicplayer.platform.PlatformStorage.getString(KEY_SONGS_ORDER, "")
            _songsOrderIds.value = raw.split(",").map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        } catch (_: Throwable) {}
    }

    private fun loadPersistedDownloadOrder() {
        try {
            val raw = com.echo.musicplayer.platform.PlatformStorage.getString(KEY_DOWNLOAD_ORDER, "")
            _downloadOrderIds.value = raw.split(",").map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        } catch (_: Throwable) {}
    }

    private fun persistIdListAsync(key: String, ids: List<String>) {
        val snapshot = ids.distinct()
        ioScope.launch {
            try {
                com.echo.musicplayer.platform.PlatformStorage.setString(key, snapshot.joinToString(","))
            } catch (_: Throwable) {}
        }
    }

    fun reorderSongs(reorderedTracks: List<Track>) {
        val ids = reorderedTracks.map { it.id }.filter { it.isNotBlank() }.distinct()
        _songsOrderIds.value = ids
        persistIdListAsync(KEY_SONGS_ORDER, ids)
    }

    fun reorderDownloadTracks(reorderedTracks: List<Track>) {
        val ids = reorderedTracks.map { it.id }.filter { it.isNotBlank() }.distinct()
        _downloadOrderIds.value = ids
        persistIdListAsync(KEY_DOWNLOAD_ORDER, ids)
    }

    fun applyCustomOrder(
        tracks: List<Track>,
        orderedIds: List<String>,
        newTracksFirst: Boolean = true
    ): List<Track> {
        if (orderedIds.isEmpty() || tracks.size <= 1) return tracks
        val byId = tracks.associateBy { it.id }
        val pinned = orderedIds.mapNotNull { byId[it] }
        val pinnedSet = pinned.map { it.id }.toSet()
        val remaining = tracks.filter { it.id !in pinnedSet }
        return if (newTracksFirst) remaining + pinned else pinned + remaining
    }

    private fun normalizeArtistKey(name: String): String = name.trim().lowercase()

    fun isArtistFollowed(artistId: String = "", artistName: String = ""): Boolean {
        val normName = normalizeArtistKey(artistName)
        return _followedArtists.value.any { existing ->
            (artistId.isNotBlank() && existing.id == artistId) ||
                (normName.isNotBlank() && normalizeArtistKey(existing.name) == normName)
        }
    }

    fun followOnlineArtist(onlineArtist: OnlineArtist): Artist {
        val cachedCover = com.echo.musicplayer.platform.PlatformStorage.getCachedArtistCoverPath(onlineArtist.name)
        val photo = cachedCover?.takeIf { it.isNotBlank() } ?: onlineArtist.artworkUrl.orEmpty()
        val domainArtist = Artist(
            id = onlineArtist.stableCompositeId,
            name = onlineArtist.name.trim(),
            genre = "${onlineArtist.provider.displayName} Artist",
            monthlyListeners = if (onlineArtist.trackCount > 0) "${onlineArtist.trackCount} tracks" else "Online",
            followers = "Followed",
            bio = onlineArtist.bio?.takeIf { it.isNotBlank() }
                ?: "Followed online artist on Graphene-0.",
            imageType = onlineArtist.provider.name.lowercase(),
            songCount = onlineArtist.trackCount.coerceAtLeast(0),
            photoUri = photo
        )
        return followArtist(domainArtist)
    }

    fun followArtist(artist: Artist): Artist {
        val normName = normalizeArtistKey(artist.name)
        val existingIdx = _followedArtists.value.indexOfFirst {
            it.id == artist.id || (normName.isNotBlank() && normalizeArtistKey(it.name) == normName)
        }
        val current = _followedArtists.value.toMutableList()
        val stored = if (existingIdx != -1) {
            val existing = current[existingIdx]
            val merged = existing.copy(
                photoUri = artist.photoUri.ifBlank { existing.photoUri },
                bio = artist.bio.ifBlank { existing.bio },
                genre = artist.genre.ifBlank { existing.genre },
                songCount = maxOf(existing.songCount, artist.songCount)
            )
            current[existingIdx] = merged
            merged
        } else {
            current.add(0, artist)
            artist
        }
        _followedArtists.value = current
        _artists.value = current
        persistFollowedArtists()
        return stored
    }

    fun unfollowArtist(artistId: String = "", artistName: String = "") {
        val normName = normalizeArtistKey(artistName)
        val next = _followedArtists.value.filterNot { existing ->
            (artistId.isNotBlank() && existing.id == artistId) ||
                (normName.isNotBlank() && normalizeArtistKey(existing.name) == normName)
        }
        if (next.size != _followedArtists.value.size) {
            _followedArtists.value = next
            _artists.value = next
            if (artistId.isNotBlank() && _activeArtistDetailId.value == artistId) {
                _activeArtistDetailId.value = null
            }
            persistFollowedArtists()
        }
    }

    fun toggleFollowOnlineArtist(onlineArtist: OnlineArtist): Boolean {
        val currentlyFollowed = isArtistFollowed(onlineArtist.stableCompositeId, onlineArtist.name)
        if (currentlyFollowed) {
            unfollowArtist(onlineArtist.stableCompositeId, onlineArtist.name)
            return false
        }
        followOnlineArtist(onlineArtist)
        return true
    }

    fun toggleFollowArtist(artist: Artist): Boolean {
        val currentlyFollowed = isArtistFollowed(artist.id, artist.name)
        if (currentlyFollowed) {
            unfollowArtist(artist.id, artist.name)
            return false
        }
        followArtist(artist)
        return true
    }

    private fun syncFollowedArtistsFromCurrent(updatedArtists: List<Artist>) {
        _followedArtists.value = updatedArtists
        persistFollowedArtists()
    }

    suspend fun reloadFromPersistedBackup(
        restoredDownloads: List<Track> = emptyList()
    ) = withContext(echoIoDispatcher) {
        restoreMutex.withLock {
            loadPersistedOriginalTrackMeta()
            loadPersistedOverrides()
            loadPersistedPlayStats()
            loadPersistedHomeRecOrder()
            loadPersistedOnlinePlayedTracks()
            loadPersistedDownloadPlaylistCover()
            loadPersistedMostListenedCover()
            loadPersistedSongsOrder()
            loadPersistedDownloadOrder()
            loadPersistedFollowedArtists()
            loadPersistedRecommendationState()
            _savedSongs.clear()
            loadPersistedSavedSongs()
            restoredDownloads.forEach { dl ->
                val readable = com.echo.musicplayer.platform.PlatformSongStorage.isSavedAudioReadable(dl.filePath) ||
                    com.echo.musicplayer.platform.PlatformSongStorage.isSavedAudioReadable(dl.contentUri)
                if (readable) {
                    _savedSongs[dl.id] = dl
                }
            }
            if (_savedSongs.isNotEmpty()) {
                persistSavedSongsAsync()
                applyLibrarySnapshot(_savedSongs.values.toList(), emptyList(), isManualRescan = false, persistCache = true)
            }
            loadPersistedFavorites(syncPlayback = true)
            loadPersistedHistory()
            loadPersistedPlaylists()
            loadPersistedAlbumsState()
            updateTopTracksState()
        }
    }

    private fun loadPersistedFollowedArtists() {
        try {
            val raw = com.echo.musicplayer.platform.PlatformStorage.getString(KEY_FOLLOWED_ARTISTS_V1, "")
            if (raw.isBlank()) {
                _followedArtists.value = emptyList()
                _artists.value = emptyList()
                return
            }
            val loaded = mutableListOf<Artist>()
            raw.split("\n").forEach { line ->
                val p = line.split("\t")
                if (p.size >= 8 && p[0].isNotBlank() && p[1].isNotBlank()) {
                    val cachedPhoto = com.echo.musicplayer.platform.PlatformStorage.getCachedArtistCoverPath(p[1])
                    val persistedPhoto = cachedPhoto?.takeIf { it.isNotBlank() } ?: p[7]
                    loaded.add(
                        Artist(
                            id = p[0],
                            name = p[1],
                            genre = p[2].ifBlank { "Online Artist" },
                            monthlyListeners = p[3].ifBlank { "Online" },
                            followers = p[4].ifBlank { "Followed" },
                            bio = p[5],
                            songCount = p[6].toIntOrNull() ?: 0,
                            photoUri = persistedPhoto,
                            originalName = p.getOrNull(8).orEmpty(),
                            originalPhotoUri = p.getOrNull(9).orEmpty()
                        )
                    )
                }
            }
            val deduped = loaded.distinctBy { it.id }
            _followedArtists.value = deduped
            _artists.value = deduped
        } catch (_: Throwable) {}
    }

    private fun persistFollowedArtists() {
        val snapshot = _followedArtists.value.toList()
        ioScope.launch {
            try {
                fun clean(s: String) = s.replace("\t", " ").replace("\n", " ")
                val lines = snapshot.map { a ->
                    listOf(
                        clean(a.id),
                        clean(a.name),
                        clean(a.genre),
                        clean(a.monthlyListeners),
                        clean(a.followers),
                        clean(a.bio),
                        a.songCount.toString(),
                        clean(a.photoUri),
                        clean(a.originalName),
                        clean(a.originalPhotoUri)
                    ).joinToString("\t")
                }
                com.echo.musicplayer.platform.PlatformStorage.setString(
                    KEY_FOLLOWED_ARTISTS_V1,
                    lines.joinToString("\n")
                )
            } catch (_: Throwable) {}
        }
    }

    fun hasExistingUserData(): Boolean {
        if (_tracks.value.isNotEmpty()) return true
        if (_history.value.isNotEmpty()) return true
        if (_followedArtists.value.isNotEmpty()) return true
        if (_favoriteIds.value.isNotEmpty()) return true
        return _playlists.value.any { pl ->
            pl.isUserCreated || (pl.tracks.isNotEmpty() && !pl.isLikedSongs)
        }
    }

    private fun autoMarkTasteOnboardingIfExistingUserData() {
        val prefs = com.echo.musicplayer.settings.EchoPreferencesManager.instance
        if (!prefs.isTasteOnboardingExplicitlyPersisted() && hasExistingUserData()) {
            prefs.setHasCompletedTasteOnboarding(true)
        }
    }

    fun setOnboardingShelfLabels(similarLabel: String? = null, artistMixLabel: String? = null) {
        _onboardingSimilarShelfLabel.value = similarLabel?.takeIf { it.isNotBlank() }
        _onboardingArtistMixShelfLabel.value = artistMixLabel?.takeIf { it.isNotBlank() }
    }

    fun seedOnboardingFollowedArtists(onlineArtists: List<OnlineArtist>) {
        if (onlineArtists.isEmpty()) return
        for (artist in onlineArtists.asReversed()) {
            followOnlineArtist(artist)
        }
    }

    fun seedInitialCurrentTrackIfUnset(topTrack: Track?, queue: List<Track>) {
        if (topTrack == null) return
        val manager = com.echo.musicplayer.playback.EchoPlaybackManager.instance
        val existing = manager.currentTrack.value
        if (existing == null || existing.id == "none") {
            manager.restoreInitialTrackIfUnset(
                topTrack,
                queue.ifEmpty { listOf(topTrack) }
            )
        }
    }

    companion object {
        val instance by lazy { MusicRepository() }
    }
}

