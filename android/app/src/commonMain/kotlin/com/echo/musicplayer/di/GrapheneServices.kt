package com.echo.musicplayer.di

import com.echo.musicplayer.domain.model.PlaybackSource
import com.echo.musicplayer.domain.model.TrackItem
import com.echo.musicplayer.domain.model.toTrackItem
import com.echo.musicplayer.domain.repository.OnlineCatalogRepository
import com.echo.musicplayer.domain.repository.UnifiedLibraryRepository
import com.echo.musicplayer.downloads.DownloadManagerController
import com.echo.musicplayer.metadata.MetadataRepository
import com.echo.musicplayer.music.domain.AppUpdateBridge
import com.echo.musicplayer.music.domain.OnlineArtist
import com.echo.musicplayer.music.domain.OnlineTrack
import com.echo.musicplayer.music.domain.PlaylistImporter
import com.echo.musicplayer.music.domain.ProviderDiagnosticsBridge
import com.echo.musicplayer.music.download.MusicDownloadManager
import com.echo.musicplayer.music.library.GrapheneUnifiedLibraryRepository
import com.echo.musicplayer.music.metadata.MetadataEnricher
import com.echo.musicplayer.music.playback.PlayableSourceType
import com.echo.musicplayer.music.playback.PlayableTrack
import com.echo.musicplayer.music.playback.PlaybackUiState
import com.echo.musicplayer.music.playback.toPlayableTrack
import com.echo.musicplayer.music.providers.MusicProviderRegistry
import com.echo.musicplayer.music.search.OnlineSearchRepository
import com.echo.musicplayer.playback.EchoPlaybackManager
import com.echo.musicplayer.player.GraphenePlaybackController
import com.echo.musicplayer.player.PlaybackErrorState
import com.echo.musicplayer.player.RepeatModeState
import com.echo.musicplayer.platform.BackupActionResult
import com.echo.musicplayer.settings.AutoBackupInterval
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlin.concurrent.Volatile

/**
 * KMP-safe build configuration flags bridged from Android `BuildConfig` during `GrapheneContainer.init`,
 * defaulting safely to `false` on `wasmJsMain`.
 */
object GrapheneBuildConfig {
    private val _isDeveloperBuildFlow = MutableStateFlow(false)
    val isDeveloperBuildFlow: StateFlow<Boolean> = _isDeveloperBuildFlow.asStateFlow()

    @Volatile
    var isDeveloperBuild: Boolean = false
        set(value) {
            field = value
            _isDeveloperBuildFlow.value = value
        }
}

/**
 * Common KMP service locator bridged to Android implementations (`GrapheneContainer`)
 * at application startup. Keeps `commonMain` Compose UI cleanly decoupled from Android libraries.
 */
object GrapheneServices {
    @Volatile
    var onlineCatalogRepository: OnlineCatalogRepository? = null

    @Volatile
    var downloadManagerController: DownloadManagerController? = null

    @Volatile
    var unifiedLibraryRepository: UnifiedLibraryRepository? = null

    @Volatile
    var grapheneUnifiedLibraryRepository: GrapheneUnifiedLibraryRepository? = null

    @Volatile
    var metadataRepository: MetadataRepository? = null

    @Volatile
    var providerRegistry: MusicProviderRegistry? = null

    @Volatile
    var onlineSearchRepository: OnlineSearchRepository? = null

    @Volatile
    var metadataEnricher: MetadataEnricher? = null

    @Volatile
    var playbackController: GraphenePlaybackController? = null

    @Volatile
    var musicDownloadManager: MusicDownloadManager? = null

    @Volatile
    var playlistImporter: PlaylistImporter? = null

    @Volatile
    var tasteOnboardingBridge: TasteOnboardingBridge? = null

    @Volatile
    var providerDiagnosticsBridge: ProviderDiagnosticsBridge? = null

    @Volatile
    var appUpdateBridge: AppUpdateBridge? = null

    @Volatile
    var autoSaveBridge: AutoSaveBridge? = null

    private val _servicesReady = MutableStateFlow(false)
    val servicesReady: StateFlow<Boolean> = _servicesReady.asStateFlow()

    fun markServicesReady() {
        _servicesReady.value = true
    }

    private val fallbackPlaybackController: GraphenePlaybackController by lazy {
        FallbackGraphenePlaybackController(EchoPlaybackManager.instance)
    }

    val uiPlaybackScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    fun activePlaybackController(): GraphenePlaybackController =
        playbackController ?: fallbackPlaybackController
}

/**
 * KMP-clean onboarding bridge implemented on Android by `HomeRecommendationService`
 * + `YouTubeMusicCatalogProvider` and bound via `GrapheneContainer`.
 */
interface TasteOnboardingBridge {
    suspend fun searchArtists(query: String, limit: Int = 18): List<OnlineArtist>
    suspend fun loadDefaultArtistsForLanguages(languages: List<String>, limit: Int = 18): List<OnlineArtist>
    suspend fun findSimilarArtists(artist: OnlineArtist, limit: Int = 3): List<OnlineArtist>
    suspend fun seedFromOnboarding(selectedArtists: List<OnlineArtist>, selectedLanguages: List<String>)
    suspend fun seedTrendingFallback()
}

/**
 * KMP-clean Auto-Save WorkManager bridge implemented by [AutoBackupWorker] +
 * [GrapheneDataBackupManager] in `androidMain` and bound via [GrapheneContainer].
 */
interface AutoSaveBridge {
    fun scheduleAutoSave(interval: AutoBackupInterval)
    fun cancelAutoSave()
    fun hasValidBackupFolder(): Boolean
    suspend fun runAutoSaveNow(): BackupActionResult
}

/**
 * Lightweight KMP fallback used on non-Android targets or design previews before
 * `AndroidGraphenePlaybackController` binds in `MainActivity.onCreate`.
 */
internal class FallbackGraphenePlaybackController(
    private val legacy: EchoPlaybackManager
) : GraphenePlaybackController {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)

    override val currentTrack: StateFlow<TrackItem?> =
        legacy.currentTrack.map { it?.toTrackItem() }
            .stateIn(scope, SharingStarted.Eagerly, legacy.currentTrack.value?.toTrackItem())

    override val queue: StateFlow<List<TrackItem>> =
        legacy.queue.map { list -> list.map { it.toTrackItem() } }
            .stateIn(scope, SharingStarted.Eagerly, legacy.queue.value.map { it.toTrackItem() })

    override val isPlaying: StateFlow<Boolean> = legacy.isPlaying
    override val isBuffering: StateFlow<Boolean> = MutableStateFlow(false).asStateFlow()
    override val positionMs: StateFlow<Long> = legacy.currentPositionMs
    override val durationMs: StateFlow<Long> = legacy.durationMs
    override val isShuffleEnabled: StateFlow<Boolean> = legacy.isShuffle
    override val repeatMode: StateFlow<RepeatModeState> =
        legacy.repeatMode.map { mode ->
            when (mode) {
                1 -> RepeatModeState.ONE
                2 -> RepeatModeState.ALL
                else -> RepeatModeState.OFF
            }
        }.stateIn(scope, SharingStarted.Eagerly, RepeatModeState.OFF)

    private val _playbackError = MutableStateFlow<PlaybackErrorState?>(null)
    override val playbackError: StateFlow<PlaybackErrorState?> = _playbackError.asStateFlow()

    override val playbackUiState: StateFlow<PlaybackUiState> = combine(
        currentTrack,
        queue,
        isPlaying,
        positionMs,
        _playbackError
    ) { cur, q, playing, pos, err ->
        PlaybackUiState(
            currentTrack = cur?.toPlayableTrack(),
            queue = q.map { it.toPlayableTrack() },
            isPlaying = playing,
            currentPositionMs = pos,
            durationMs = durationMs.value,
            isShuffleEnabled = isShuffleEnabled.value,
            repeatMode = repeatMode.value,
            errorMessage = err?.message,
            canRetry = err?.isNetworkError == true
        )
    }.stateIn(scope, SharingStarted.Eagerly, PlaybackUiState())

    override fun playTrack(track: TrackItem, newQueue: List<TrackItem>) {
        if (track.playbackSource == PlaybackSource.AUTHORIZED_ONLINE &&
            track.streamUrl.isBlank() && track.contentUri.isBlank()
        ) {
            _playbackError.value = PlaybackErrorState(track.id, "No stream URL available", isNetworkError = true)
            return
        }
        _playbackError.value = null
        legacy.playTrack(track.toLegacyTrack(), newQueue.map { it.toLegacyTrack() })
    }

    override fun playOnlineTrack(track: OnlineTrack, onlineQueue: List<OnlineTrack>) {
        if (!track.isFullTrackStreamAllowed) {
            _playbackError.value = PlaybackErrorState(track.stableCompositeId, "Full track streaming unavailable", isNetworkError = false)
            return
        }
        val playable = track.toTrackItem()
        val playableQueue = onlineQueue.filter { it.isFullTrackStreamAllowed }.map { it.toTrackItem() }
        playTrack(playable, playableQueue)
    }

    override fun playPlayableQueue(tracks: List<PlayableTrack>, startIndex: Int) {
        val target = tracks.getOrNull(startIndex) ?: return
        playTrack(target.toTrackItem(), tracks.map { it.toTrackItem() })
    }

    override fun addToQueue(track: PlayableTrack) {
        if (track.sourceType == PlayableSourceType.AUTHORIZED_ONLINE && !track.isFullTrackStreamAllowed) {
            _playbackError.value = PlaybackErrorState(track.id, "Full track streaming unavailable", isNetworkError = false)
            return
        }
        val updated = (legacy.queue.value + track.toLegacyTrack()).distinctBy { it.id }
        legacy.reorderQueue(updated)
    }

    override fun removeFromQueue(trackId: String) {
        val updated = legacy.queue.value.filterNot { it.id == trackId }
        if (updated.isNotEmpty()) legacy.reorderQueue(updated)
    }

    override fun play() = legacy.play()
    override fun pause() = legacy.pause()
    override fun stop() = legacy.stop()
    override fun dismissAndStop() {
        _playbackError.value = null
        legacy.dismissAndStop()
    }
    override fun togglePlayPause() = legacy.togglePlayPause()
    override fun seekTo(positionMs: Long) = legacy.seekTo(positionMs)
    override fun skipToNext() = legacy.playNext()
    override fun skipToPrevious() = legacy.playPrevious()
    override fun toggleShuffle() = legacy.toggleShuffle()
    override fun cycleRepeatMode() = legacy.cycleRepeatMode()
    override fun reorderQueue(newQueue: List<TrackItem>) =
        legacy.reorderQueue(newQueue.map { it.toLegacyTrack() })
    override fun setPlaybackSpeed(speed: Float) = legacy.setPlaybackSpeed(speed)
    override fun retryOnError() {}
    override fun clearError() { _playbackError.value = null }
    override suspend fun restorePersistedSession(libraryRepository: UnifiedLibraryRepository) {}
}
