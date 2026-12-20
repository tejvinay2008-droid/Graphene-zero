package com.echo.musicplayer.player

import android.content.ComponentName
import android.content.Context
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.HttpDataSource
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.echo.musicplayer.core.DispatcherProvider
import com.echo.musicplayer.di.GrapheneContainer
import com.echo.musicplayer.domain.model.PlaybackSource
import com.echo.musicplayer.domain.model.TrackItem
import com.echo.musicplayer.domain.model.toTrackItem
import com.echo.musicplayer.domain.repository.UnifiedLibraryRepository
import com.echo.musicplayer.music.data.DownloadDao
import com.echo.musicplayer.music.data.DownloadedTrackEntity
import com.echo.musicplayer.music.data.PlaybackStateDao
import com.echo.musicplayer.music.data.PlaybackStateEntity
import com.echo.musicplayer.music.download.AudioFormat
import com.echo.musicplayer.music.domain.OnlineTrack
import com.echo.musicplayer.music.domain.ProviderSource
import com.echo.musicplayer.music.playback.GraphenePlaybackService
import com.echo.musicplayer.music.playback.PlayableSourceType
import com.echo.musicplayer.music.playback.PlayableTrack
import com.echo.musicplayer.music.playback.PlaybackUiState
import com.echo.musicplayer.music.playback.buildGrapheneStreamUri
import com.echo.musicplayer.music.playback.parseGrapheneStreamUri
import com.echo.musicplayer.music.playback.parseGrapheneStreamVideoFlag
import com.echo.musicplayer.music.playback.toPlayableTrack
import com.echo.musicplayer.music.providers.MusicProviderRegistry
import com.echo.musicplayer.music.providers.ytm.YouTubeMusicCatalogProvider
import com.echo.musicplayer.playback.EchoPlaybackManager
import com.echo.musicplayer.platform.currentTimeMillis
import com.echo.musicplayer.settings.EchoPreferencesManager
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * Android Media3 facade wrapping [EchoPlaybackManager] and [GraphenePlaybackService]
 * to handle LOCAL, DOWNLOADED, and AUTHORIZED_ONLINE tracks with fresh provider stream
 * resolution, buffering telemetry, Room queue/position persistence, and exponential
 * backoff recovery on transient network drops.
 */
class AndroidGraphenePlaybackController(
    private val context: Context,
    private val legacyPlaybackManager: EchoPlaybackManager,
    private val providerRegistry: MusicProviderRegistry,
    private val playbackStateDao: PlaybackStateDao,
    private val downloadDao: DownloadDao,
    private val dispatchers: DispatcherProvider
) : GraphenePlaybackController {

    private val completedDownloadsCache = MutableStateFlow<List<DownloadedTrackEntity>>(emptyList())

    companion object {
        private const val MAX_AUTO_RETRY = 0
        private const val INITIAL_RETRY_BACKOFF_MS = 350L
    }

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val json = Json { ignoreUnknownKeys = true }

    init {
        scope.launch(dispatchers.io) {
            runCatching {
                downloadDao.observeCompleted().collect { entities ->
                    completedDownloadsCache.value = entities
                }
            }
        }
        // Continuous service-scoped sync so background / screen-off ExoPlayer transitions update
        // EchoPlaybackManager & playbackUiState immediately even when UI lifecycle is ON_STOP.
        scope.launch {
            GraphenePlaybackService.activeMediaState
                .filterNotNull()
                .collect { state ->
                    syncFromServiceMediaState(state)
                }
        }
        scope.launch {
            GraphenePlaybackService.liveTelemetry
                .distinctUntilChanged { a, b ->
                    a.mediaId == b.mediaId && a.queueIndex == b.queueIndex && a.durationMs == b.durationMs
                }
                .collect { tel ->
                    if (tel.mediaId.isNotBlank()) {
                        val activeState = GraphenePlaybackService.activeMediaState.value
                        if (activeState != null && activeState.mediaId == tel.mediaId) {
                            syncFromServiceMediaState(activeState, overrideDurationMs = tel.durationMs)
                        } else {
                            legacyPlaybackManager.onNativeMediaItemAutoAdvanced(
                                mediaId = tel.mediaId,
                                queueIndex = tel.queueIndex,
                                durationMs = tel.durationMs,
                                allowWhenPaused = true
                            )
                        }
                    }
                }
        }
    }

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var mediaController: MediaController? = null
    private var resolvePlayJob: Job? = null
    private var retryRecoveryJob: Job? = null

    private val _isResolvingStream = MutableStateFlow(false)
    private val _playableById = ConcurrentHashMap<String, PlayableTrack>()
    // Preserves immutable (audioTrackId, videoTrackId) variants per track ID across AUDIO <-> VIDEO toggles
    private val trackVariantCache = ConcurrentHashMap<String, Pair<String?, String?>>()

    private fun mergePreservedVariants(track: PlayableTrack): PlayableTrack {
        val existing = trackVariantCache[track.id]
        val prevPlayable = _playableById[track.id]
        val resolvedAudio = track.audioTrackId
            ?: prevPlayable?.audioTrackId
            ?: existing?.first
            ?: (!track.isVideoSource).let { if (it) track.providerTrackId else null }
        val resolvedVideo = track.videoTrackId
            ?: prevPlayable?.videoTrackId
            ?: existing?.second
            ?: (if (track.isVideoSource || track.hasVideoStream) track.providerTrackId else null)
        if (resolvedAudio != null || resolvedVideo != null) {
            trackVariantCache[track.id] = resolvedAudio to resolvedVideo
        }
        return track.copy(
            audioTrackId = resolvedAudio,
            videoTrackId = resolvedVideo,
            isVideoSource = track.isVideoSource || prevPlayable?.isVideoSource == true || resolvedVideo != null
        )
    }

    private val _playbackError = MutableStateFlow<PlaybackErrorState?>(null)
    override val playbackError: StateFlow<PlaybackErrorState?> = _playbackError.asStateFlow()

    override val currentTrack: StateFlow<TrackItem?> =
        legacyPlaybackManager.currentTrack
            .map { it?.toTrackItem() }
            .stateIn(scope, SharingStarted.Eagerly, legacyPlaybackManager.currentTrack.value?.toTrackItem())

    override val queue: StateFlow<List<TrackItem>> =
        legacyPlaybackManager.queue
            .map { list -> list.map { it.toTrackItem() } }
            .stateIn(scope, SharingStarted.Eagerly, legacyPlaybackManager.queue.value.map { it.toTrackItem() })

    override val isPlaying: StateFlow<Boolean> = legacyPlaybackManager.isPlaying

    override val isBuffering: StateFlow<Boolean> =
        GraphenePlaybackService.liveTelemetry
            .map { it.isBuffering }
            .stateIn(scope, SharingStarted.Eagerly, false)

    override val positionMs: StateFlow<Long> = legacyPlaybackManager.currentPositionMs
    override val durationMs: StateFlow<Long> = legacyPlaybackManager.durationMs
    override val isShuffleEnabled: StateFlow<Boolean> = legacyPlaybackManager.isShuffle

    override val repeatMode: StateFlow<RepeatModeState> =
        legacyPlaybackManager.repeatMode
            .map { mode ->
                when (mode) {
                    1 -> RepeatModeState.ONE
                    2 -> RepeatModeState.ALL
                    else -> RepeatModeState.OFF
                }
            }
            .stateIn(scope, SharingStarted.Eagerly, RepeatModeState.OFF)

    override val playbackUiState: StateFlow<PlaybackUiState> = combine(
        currentTrack,
        queue,
        isPlaying,
        positionMs,
        durationMs,
        GraphenePlaybackService.liveTelemetry,
        _isResolvingStream,
        playbackError
    ) { values ->
        val cur = values[0] as TrackItem?
        @Suppress("UNCHECKED_CAST")
        val q = values[1] as List<TrackItem>
        val playing = values[2] as Boolean
        val pos = values[3] as Long
        val dur = values[4] as Long
        val tel = values[5] as com.echo.musicplayer.music.playback.ServicePlaybackTelemetry
        val resolving = values[6] as Boolean
        val err = values[7] as PlaybackErrorState?

        val enrichedCur = cur?.let { _playableById[it.id] ?: it.toPlayableTrack() }
        val enrichedQueue = q.map { _playableById[it.id] ?: it.toPlayableTrack() }
        PlaybackUiState(
            currentTrack = enrichedCur,
            queue = enrichedQueue,
            isPlaying = playing,
            isBuffering = tel.isBuffering,
            isResolvingStream = resolving,
            currentPositionMs = pos,
            bufferedPositionMs = tel.bufferedPositionMs,
            durationMs = dur.takeIf { it > 0L } ?: tel.durationMs,
            isShuffleEnabled = isShuffleEnabled.value,
            repeatMode = repeatMode.value,
            errorMessage = err?.message,
            canRetry = err?.canRetry == true
        )
    }.combine(GraphenePlaybackService.videoAspectRatio) { state, ratio ->
        state.copy(videoAspectRatio = ratio.coerceIn(0.5625f, 2.39f))
    }.stateIn(scope, SharingStarted.Eagerly, PlaybackUiState())

    private fun syncFromServiceMediaState(
        state: com.echo.musicplayer.music.playback.ServiceActiveMediaState,
        overrideDurationMs: Long = 0L
    ) {
        if (state.mediaId.isBlank()) return
        val repo = com.echo.musicplayer.data.MusicRepository.instance
        val resolvedFromCache = _playableById[state.mediaId]
            ?: queue.value.firstOrNull { it.id == state.mediaId }?.let { hydrateOfflinePlayable(it.toPlayableTrack()) }
            ?: repo.findDownloadedTrack(state.mediaId, state.title, state.artist)?.toPlayableTrack()
            ?: repo.tracks.value.firstOrNull { it.id == state.mediaId }?.let { hydrateOfflinePlayable(it.toPlayableTrack()) }
            ?: repo.playlists.value.asSequence().flatMap { it.tracks.asSequence() }
                .firstOrNull { it.id == state.mediaId }?.let { hydrateOfflinePlayable(it.toPlayableTrack()) }
            ?: repo.history.value.firstOrNull { it.track.id == state.mediaId }?.track?.let {
                hydrateOfflinePlayable(it.toPlayableTrack())
            }
        val effectiveDur = overrideDurationMs.takeIf { it > 0L } ?: state.durationMs
        if (resolvedFromCache != null) {
            val enriched = resolvedFromCache.copy(
                title = resolvedFromCache.title.ifBlank { state.title },
                artist = resolvedFromCache.artist.ifBlank { state.artist },
                album = resolvedFromCache.album.ifBlank { state.album },
                artworkUrl = resolvedFromCache.artworkUrl.ifBlank { state.artworkUri },
                durationMs = if (effectiveDur > 0L) effectiveDur else resolvedFromCache.durationMs,
                hasVideoStream = resolvedFromCache.hasVideoStream || state.isVideo
            )
            _playableById[state.mediaId] = enriched
        } else if (state.title.isNotBlank()) {
            _playableById[state.mediaId] = PlayableTrack(
                id = state.mediaId,
                title = state.title,
                artist = state.artist,
                album = state.album,
                artworkUrl = state.artworkUri,
                durationMs = effectiveDur,
                sourceType = PlayableSourceType.AUTHORIZED_ONLINE,
                hasVideoStream = state.isVideo
            )
        }
        legacyPlaybackManager.onNativeMediaItemAutoAdvanced(
            mediaId = state.mediaId,
            queueIndex = state.queueIndex,
            title = state.title.takeIf { it.isNotBlank() },
            artist = state.artist.takeIf { it.isNotBlank() },
            album = state.album.takeIf { it.isNotBlank() },
            artworkUri = state.artworkUri.takeIf { it.isNotBlank() },
            durationMs = effectiveDur,
            allowWhenPaused = true
        )
    }

    private fun reconcileFromPlayerInstance(p: Player, allowWhenPaused: Boolean) {
        val item = p.currentMediaItem ?: return
        val id = item.mediaId.trim()
        if (id.isEmpty()) return
        val meta = item.mediaMetadata
        val durMs = p.duration.takeIf { it > 0L } ?: 0L
        val posMs = p.currentPosition.coerceAtLeast(0L)
        if (p.isPlaying || (p.playWhenReady && p.playbackState == Player.STATE_BUFFERING)) {
            legacyPlaybackManager.onExternalUserPlay()
        } else if (!p.playWhenReady && p.playbackState != Player.STATE_IDLE) {
            legacyPlaybackManager.onNativePaused()
        }
        legacyPlaybackManager.onNativeMediaItemAutoAdvanced(
            mediaId = id,
            queueIndex = p.currentMediaItemIndex,
            title = meta.title?.toString(),
            artist = meta.artist?.toString(),
            album = meta.albumTitle?.toString(),
            artworkUri = meta.artworkUri?.toString(),
            durationMs = durMs,
            allowWhenPaused = allowWhenPaused
        )
        legacyPlaybackManager.syncNativeProgress(
            positionMs = posMs,
            durationMs = durMs,
            isPlaying = p.isPlaying
        )
    }

    override fun syncFromActivePlayer() {
        ensureSessionConnected()
        scope.launch {
            GraphenePlaybackService.syncActivePlayerSnapshot()
            val activePlayer = GraphenePlaybackService.activeExoPlayer.value ?: mediaController
            if (activePlayer != null) {
                reconcileFromPlayerInstance(activePlayer, allowWhenPaused = true)
            }
        }
    }

    private val playerListener = object : Player.Listener {
        override fun onMediaItemTransition(mediaItem: androidx.media3.common.MediaItem?, reason: Int) {
            val ctrl = mediaController ?: return
            val id = mediaItem?.mediaId
            if (!id.isNullOrBlank()) {
                _playbackError.value = null
                val meta = mediaItem.mediaMetadata
                legacyPlaybackManager.onNativeMediaItemAutoAdvanced(
                    mediaId = id,
                    isSeekTransition = reason == Player.MEDIA_ITEM_TRANSITION_REASON_SEEK,
                    queueIndex = ctrl.currentMediaItemIndex,
                    title = meta.title?.toString(),
                    artist = meta.artist?.toString(),
                    album = meta.albumTitle?.toString(),
                    artworkUri = meta.artworkUri?.toString(),
                    durationMs = ctrl.duration.takeIf { it > 0L } ?: 0L,
                    allowWhenPaused = reason == Player.MEDIA_ITEM_TRANSITION_REASON_SEEK
                )
            }
        }

        override fun onTimelineChanged(timeline: androidx.media3.common.Timeline, reason: Int) {
            val ctrl = mediaController ?: return
            reconcileFromPlayerInstance(ctrl, allowWhenPaused = true)
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_READY) {
                _playbackError.value = null
            }
            val ctrl = mediaController ?: return
            reconcileFromPlayerInstance(ctrl, allowWhenPaused = true)
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (isPlaying) {
                _playbackError.value = null
            }
            val ctrl = mediaController ?: return
            reconcileFromPlayerInstance(ctrl, allowWhenPaused = true)
        }

        override fun onPlayerError(error: PlaybackException) {
            handlePlayerError(error)
        }
    }

    private fun handlePlayerError(error: PlaybackException) {
        val activeExo = GraphenePlaybackService.activeExoPlayer.value
        if (GraphenePlaybackService.liveTelemetry.value.lastError == null &&
            activeExo != null &&
            (activeExo.playbackState == Player.STATE_BUFFERING || activeExo.playbackState == Player.STATE_READY)
        ) {
            // Service already recovered transparently (e.g., stepped down from video=1 to audio-only); clear error cleanly
            _playbackError.value = null
            return
        }
        val active = currentTrack.value ?: return
        val httpCode = (error.cause as? HttpDataSource.InvalidResponseCodeException)?.responseCode
        val isNetwork = error.errorCode in listOf(
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
            PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
            PlaybackException.ERROR_CODE_IO_UNSPECIFIED,
            PlaybackException.ERROR_CODE_TIMEOUT
        )
        val friendlyMsg = when (httpCode) {
            401 -> "Authentication required (HTTP 401)"
            403 -> "Stream access forbidden (HTTP 403) — tap Retry"
            404 -> "Stream unavailable (HTTP 404)"
            410 -> "Stream link expired — tap Retry"
            429 -> "Rate limited by stream host (HTTP 429)"
            in 500..599 -> "Stream host error (HTTP $httpCode) — tap Retry"
            else -> error.localizedMessage?.takeIf { it.isNotBlank() } ?: "Stream unavailable"
        }
        val prevRetry = _playbackError.value?.takeIf { it.trackId == active.id }?.retryCount ?: 0
        if (isNetwork &&
            active.playbackSource == PlaybackSource.AUTHORIZED_ONLINE &&
            prevRetry < MAX_AUTO_RETRY &&
            !legacyPlaybackManager.isExplicitlyPausedOrStopped.value
        ) {
            val nextRetry = prevRetry + 1
            val backoffMs = INITIAL_RETRY_BACKOFF_MS * (1L shl (nextRetry - 1))
            _playbackError.value = PlaybackErrorState(
                trackId = active.id,
                message = "Stream interrupted — reconnecting ($nextRetry/$MAX_AUTO_RETRY)...",
                isNetworkError = true,
                retryCount = nextRetry
            )
            // Evict cached stream URL so next retry resolves a fresh URL from MusicProvider
            val playable = _playableById[active.id] ?: active.toPlayableTrack()
            val parsed = parseGrapheneStreamUri(playable.streamUrl)
            val prov = playable.provider ?: parsed?.first
            val rawId = playable.providerTrackId ?: parsed?.second
            if (prov != null && !rawId.isNullOrBlank()) {
                (providerRegistry.getProvider(prov) as? YouTubeMusicCatalogProvider)
                    ?.invalidateCachedStream(rawId)
            }
            retryRecoveryJob?.cancel()
            retryRecoveryJob = scope.launch {
                delay(backoffMs)
                if (!legacyPlaybackManager.isExplicitlyPausedOrStopped.value) {
                    retryOnErrorInternal(preserveRetryCount = nextRetry)
                }
            }
        } else {
            _playbackError.value = PlaybackErrorState(
                trackId = active.id,
                message = friendlyMsg,
                isNetworkError = isNetwork,
                retryCount = prevRetry,
                canRetry = true
            )
        }
    }

    fun ensureSessionConnected() {
        if (controllerFuture != null) return
        val token = SessionToken(appContext, ComponentName(appContext, GraphenePlaybackService::class.java))
        val future = MediaController.Builder(appContext, token).buildAsync()
        controllerFuture = future
        future.addListener({
            runCatching {
                mediaController = future.get().also { ctrl ->
                    ctrl.addListener(playerListener)
                }
            }
        }, MoreExecutors.directExecutor())
    }

    override fun cancelPendingResolution() {
        resolvePlayJob?.cancel()
        resolvePlayJob = null
        retryRecoveryJob?.cancel()
        retryRecoveryJob = null
        _isResolvingStream.value = false
    }

    override fun setQueue(tracks: List<TrackItem>) {
        val hydrated = tracks.map { hydrateOfflinePlayable(it.toPlayableTrack()) }
        hydrated.forEach { _playableById[it.id] = it }
        legacyPlaybackManager.reorderQueue(hydrated.map { it.toLegacyTrack() })
        persistSnapshotAsync(positionMs.value)
    }

    override fun playTrack(track: TrackItem, newQueue: List<TrackItem>) {
        val incomingPlayable = mergePreservedVariants(hydrateOfflinePlayable(track.toPlayableTrack()))
        val cachedPlayable = _playableById[track.id]?.let { mergePreservedVariants(hydrateOfflinePlayable(it)) }
        val playable = when {
            incomingPlayable.sourceType == PlayableSourceType.DOWNLOADED -> incomingPlayable
            track.streamUrl.isNotBlank() || track.contentUri.isNotBlank() -> incomingPlayable
            cachedPlayable != null -> cachedPlayable
            else -> incomingPlayable
        }
        val baseQueue = if (newQueue.isNotEmpty()) {
            newQueue.map { item ->
                if (item.id == track.id) {
                    playable
                } else {
                    hydrateOfflinePlayable(_playableById[item.id] ?: item.toPlayableTrack())
                }
            }
        } else {
            listOf(playable)
        }
        val playableQueue = if (baseQueue.isEmpty() || baseQueue.any { it.id == playable.id }) {
            baseQueue
        } else {
            listOf(playable) + baseQueue
        }
        playPlayableTrackInternal(playable, playableQueue)
    }

    override fun playOnlineTrack(track: OnlineTrack, onlineQueue: List<OnlineTrack>) {
        val playable = hydrateOfflinePlayable(track.toPlayableTrack())
        if (playable.sourceType == PlayableSourceType.AUTHORIZED_ONLINE && !playable.isFullTrackStreamAllowed) {
            _playbackError.value = PlaybackErrorState(
                trackId = playable.id,
                message = "Full-track streaming is unavailable for '${track.title}'.",
                isNetworkError = false
            )
            return
        }
        val rawQueue = onlineQueue
            .map { item ->
                val resolved = hydrateOfflinePlayable(item.toPlayableTrack())
                if (resolved.id == playable.id) playable else resolved
            }
            .filter { it.sourceType != PlayableSourceType.AUTHORIZED_ONLINE || it.isFullTrackStreamAllowed }
        rawQueue.forEach { _playableById[it.id] = it }
        _playableById[playable.id] = playable
        val playableQueue = if (rawQueue.any { it.id == playable.id }) {
            rawQueue
        } else {
            listOf(playable) + rawQueue
        }
        playPlayableTrackInternal(playable, playableQueue)
    }

    override fun switchVideoMode(
        track: TrackItem,
        enableVideo: Boolean,
        preserveCurrentPosition: Boolean
    ) {
        cancelPendingResolution()
        val incoming = mergePreservedVariants(track.toPlayableTrack())
        val activeTrack = currentTrack.value
        val activeRawId = activeTrack?.playableUri?.let { parseGrapheneStreamUri(it)?.second }
        val baseRawId = incoming.providerTrackId ?: parseGrapheneStreamUri(incoming.streamUrl)?.second
        val isSameAsActive = activeTrack != null && (
            activeTrack.id == track.id ||
                (!activeRawId.isNullOrBlank() && activeRawId == baseRawId) ||
                activeTrack.title.equals(track.title, ignoreCase = true)
            )
        val exo = GraphenePlaybackService.activeExoPlayer.value
        val resumePos = if (preserveCurrentPosition && isSameAsActive) {
            (exo?.currentPosition?.takeIf { it > 0L } ?: positionMs.value).coerceAtLeast(0L)
        } else {
            0L
        }

        val targetRawId = if (enableVideo) {
            incoming.videoTrackId
                ?: baseRawId?.let { GraphenePlaybackService.resolveDownloadTrackIdForMode(it, preferVideo = true) }
                ?: baseRawId
        } else {
            incoming.audioTrackId
                ?: baseRawId?.let { GraphenePlaybackService.resolveDownloadTrackIdForMode(it, preferVideo = false) }
                ?: baseRawId
        }
        val preservedAudioId = incoming.audioTrackId ?: if (!enableVideo) targetRawId else baseRawId
        val preservedVideoId = incoming.videoTrackId ?: if (enableVideo) targetRawId else null
        if (preservedAudioId != null || preservedVideoId != null) {
            trackVariantCache[incoming.id] = preservedAudioId to preservedVideoId
        }

        EchoPreferencesManager.instance.setVideoInPlayer(enableVideo)
        // If ExoPlayer already holds this active item in GraphenePlaybackService, let its dedicated
        // videoInPlayer collector execute the single atomic setMediaItem(item, savedPositionMs) + prepare().
        val exoActiveUri = exo?.currentMediaItem?.localConfiguration?.uri?.toString().orEmpty()
        if (exo != null && isSameAsActive && exo.currentMediaItem != null &&
            (parseGrapheneStreamUri(exoActiveUri) != null || incoming.sourceType != PlayableSourceType.AUTHORIZED_ONLINE)
        ) {
            _playableById[incoming.id] = incoming.copy(
                audioTrackId = preservedAudioId,
                videoTrackId = preservedVideoId,
                isVideoSource = incoming.isVideoSource || preservedVideoId != null
            )
            return
        }

        val updatedUri = if (incoming.sourceType == PlayableSourceType.AUTHORIZED_ONLINE &&
            incoming.provider != null &&
            !targetRawId.isNullOrBlank()
        ) {
            buildGrapheneStreamUri(incoming.provider, targetRawId, preferVideo = enableVideo)
        } else {
            incoming.streamUrl
        }
        val updatedPlayable = incoming.copy(
            provider = incoming.provider,
            providerTrackId = targetRawId,
            hasVideoStream = enableVideo && (incoming.sourceType == PlayableSourceType.AUTHORIZED_ONLINE || incoming.isVideoTrack),
            streamUrl = updatedUri,
            audioTrackId = preservedAudioId,
            videoTrackId = preservedVideoId,
            isVideoSource = incoming.isVideoSource || preservedVideoId != null
        )
        _playableById[updatedPlayable.id] = updatedPlayable
        val updatedQueue = queue.value.map { item ->
            if (item.id == updatedPlayable.id) updatedPlayable else (_playableById[item.id] ?: item.toPlayableTrack())
        }.let { q -> if (q.any { it.id == updatedPlayable.id }) q else listOf(updatedPlayable) + q }

        playPlayableTrackInternal(
            rawTrack = updatedPlayable,
            rawQueueItems = updatedQueue,
            resumePosMs = resumePos
        )
    }

    override fun resolveDownloadTrackIdForPlayerMode(rawTrackId: String, preferVideo: Boolean): String {
        return GraphenePlaybackService.resolveDownloadTrackIdForMode(rawTrackId, preferVideo)
    }

    override fun fallbackDeletedDownloadToOnline(
        deletedTrackId: String,
        title: String,
        artist: String,
        remoteTrackId: String?,
        provider: ProviderSource?,
        preferVideo: Boolean
    ) {
        scope.launch {
            val cleanRemoteId = remoteTrackId
                ?.trim()
                ?.removePrefix("youtube_music:")
                ?.removePrefix("youtube_music_")
                ?.removePrefix("yt_")
                ?.takeIf { it.isNotBlank() }
            val resolvedProvider = provider ?: if (cleanRemoteId != null) ProviderSource.YOUTUBE_MUSIC else null

            // Purge any stale cached offline PlayableTrack matching the deleted download
            val matchingKeys = _playableById.entries
                .filter { (key, item) ->
                    key == deletedTrackId ||
                        item.id == deletedTrackId ||
                        item.id == "dl_${deletedTrackId.removePrefix("dl_")}" ||
                        (!cleanRemoteId.isNullOrBlank() && item.providerTrackId == cleanRemoteId &&
                            item.sourceType == PlayableSourceType.DOWNLOADED) ||
                        (title.isNotBlank() && item.title.equals(title, ignoreCase = true) &&
                            (artist.isBlank() || item.artist.equals(artist, ignoreCase = true)) &&
                            item.sourceType == PlayableSourceType.DOWNLOADED)
                }
                .map { it.key }
            matchingKeys.forEach { _playableById.remove(it) }

            val active = currentTrack.value ?: return@launch
            val activePlayable = _playableById[active.id] ?: active.toPlayableTrack()
            val isActiveMatch = active.id == deletedTrackId ||
                active.id == "dl_${deletedTrackId.removePrefix("dl_")}" ||
                (!cleanRemoteId.isNullOrBlank() && activePlayable.providerTrackId == cleanRemoteId) ||
                (title.isNotBlank() && active.title.equals(title, ignoreCase = true) &&
                    (artist.isBlank() || active.artist.equals(artist, ignoreCase = true)))
            if (!isActiveMatch) return@launch
            if (cleanRemoteId == null || resolvedProvider == null) return@launch

            val exo = GraphenePlaybackService.activeExoPlayer.value
            val resumePosMs = (exo?.currentPosition?.takeIf { it > 0L } ?: positionMs.value).coerceAtLeast(0L)
            val wasPlaying = exo?.isPlaying == true ||
                (exo?.playWhenReady == true && !legacyPlaybackManager.isExplicitlyPausedOrStopped.value)

            val onlineUri = buildGrapheneStreamUri(
                provider = resolvedProvider,
                trackId = cleanRemoteId,
                preferVideo = preferVideo
            )
            val switchedTrack = activePlayable.copy(
                sourceType = PlayableSourceType.AUTHORIZED_ONLINE,
                provider = resolvedProvider,
                providerTrackId = cleanRemoteId,
                hasVideoStream = preferVideo,
                streamUrl = onlineUri,
                audioTrackId = resolveDownloadTrackIdForPlayerMode(cleanRemoteId, preferVideo = false),
                videoTrackId = if (preferVideo) cleanRemoteId else activePlayable.videoTrackId
            )
            val updatedQueue = queue.value.map { item ->
                val p = _playableById[item.id] ?: item.toPlayableTrack()
                if (p.id == switchedTrack.id ||
                    (p.title.equals(title, ignoreCase = true) && p.artist.equals(artist, ignoreCase = true))
                ) {
                    switchedTrack
                } else {
                    p
                }
            }
            playPlayableTrackInternal(
                rawTrack = switchedTrack,
                rawQueueItems = updatedQueue,
                resumePosMs = resumePosMs,
                skipHydration = true
            )
            if (!wasPlaying) {
                pause()
            }
        }
    }

    override fun playPlayableQueue(tracks: List<PlayableTrack>, startIndex: Int) {
        val hydratedQueue = tracks.map(::hydrateOfflinePlayable)
        val target = hydratedQueue.getOrNull(startIndex) ?: return
        playPlayableTrackInternal(target, hydratedQueue)
    }

    private fun hydrateOfflinePlayable(playable: PlayableTrack): PlayableTrack {
        val directLocalUri = playable.localUriOrPath.trim().takeIf {
            it.startsWith("content://") || it.startsWith("file://") || (it.startsWith("/") && File(it).exists())
        } ?: playable.streamUrl.trim().takeIf {
            it.startsWith("content://") || it.startsWith("file://") || (it.startsWith("/") && File(it).exists())
        }
        if (directLocalUri != null) {
            val resolvedType = if (playable.sourceType == PlayableSourceType.LOCAL) {
                PlayableSourceType.LOCAL
            } else {
                PlayableSourceType.DOWNLOADED
            }
            val fixed = playable.copy(
                sourceType = resolvedType,
                localUriOrPath = directLocalUri,
                streamUrl = directLocalUri
            )
            if (validateLocalOrDownloaded(fixed) == null) {
                return fixed
            }
        }
        if (playable.sourceType != PlayableSourceType.AUTHORIZED_ONLINE &&
            validateLocalOrDownloaded(playable) == null
        ) {
            return playable
        }

        val candidateRawIds = buildSet {
            fun addRaw(raw: String?) {
                val clean = raw?.trim().orEmpty()
                if (clean.isEmpty()) return
                val extracted = if (clean.startsWith("graphene-stream://")) {
                    parseGrapheneStreamUri(clean)?.second.orEmpty()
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
                if (stripped.isNotBlank()) {
                    add(stripped.lowercase())
                    val videoVariant = resolveDownloadTrackIdForPlayerMode(stripped, true).lowercase()
                    val audioVariant = resolveDownloadTrackIdForPlayerMode(stripped, false).lowercase()
                    if (videoVariant.isNotBlank()) add(videoVariant)
                    if (audioVariant.isNotBlank()) add(audioVariant)
                }
            }
            addRaw(playable.id)
            addRaw(playable.providerTrackId)
            addRaw(playable.streamUrl)
        }

        fun usableUriForEntity(entity: DownloadedTrackEntity): String? {
            val fUri = entity.fileUri.trim()
            if (fUri.startsWith("content://") || fUri.startsWith("file://")) return fUri
            val path = entity.localFilePath.trim()
            if (path.startsWith("/") && File(path).exists()) return path
            return null
        }

        val normTitle = playable.title.lowercase().replace(Regex("\\s+"), " ").trim()
        val normArtist = playable.artist.lowercase().replace(Regex("\\s+"), " ").trim()
        val daoPool = completedDownloadsCache.value
        val matchedEntity = daoPool.firstOrNull { dl ->
            usableUriForEntity(dl) != null && (
                dl.remoteTrackId.trim().lowercase() in candidateRawIds ||
                    dl.downloadId.trim().lowercase() in candidateRawIds ||
                    "dl_${dl.downloadId}".lowercase() in candidateRawIds
                )
        } ?: if (normTitle.isNotBlank() && normArtist.isNotBlank()) {
            daoPool.firstOrNull { dl ->
                usableUriForEntity(dl) != null &&
                    dl.originalTitle.lowercase().replace(Regex("\\s+"), " ").trim() == normTitle &&
                    dl.artist.lowercase().replace(Regex("\\s+"), " ").trim() == normArtist
            }
        } else null

        if (matchedEntity != null) {
            val localUri = usableUriForEntity(matchedEntity)!!
            val fmt = runCatching { AudioFormat.valueOf(matchedEntity.audioFormat) }.getOrNull()
            val isVid = matchedEntity.mimeType.startsWith("video/", ignoreCase = true) ||
                fmt?.isVideo == true ||
                localUri.endsWith(".mp4", ignoreCase = true) ||
                localUri.endsWith(".mkv", ignoreCase = true)
            return playable.copy(
                sourceType = PlayableSourceType.DOWNLOADED,
                localUriOrPath = localUri,
                streamUrl = localUri,
                artworkUrl = matchedEntity.localCoverPath.ifBlank { playable.artworkUrl },
                hasVideoStream = isVid,
                isFullTrackStreamAllowed = true
            )
        }

        // Fallback to MusicRepository._savedSongs / verified local tracks
        val savedMatch = com.echo.musicplayer.data.MusicRepository.instance.findDownloadedTrack(
            videoIdOrTrackId = playable.providerTrackId ?: playable.id,
            title = playable.title,
            artist = playable.artist
        )
        if (savedMatch != null) {
            val localUri = savedMatch.contentUri.ifBlank { savedMatch.filePath }.trim()
            if (localUri.startsWith("content://") || localUri.startsWith("file://") ||
                (localUri.startsWith("/") && File(localUri).exists())
            ) {
                val isVid = savedMatch.mimeType.startsWith("video/", ignoreCase = true) ||
                    savedMatch.audioFormat.equals("MP4", ignoreCase = true) ||
                    savedMatch.audioFormat.equals("MKV", ignoreCase = true) ||
                    localUri.endsWith(".mp4", ignoreCase = true) ||
                    localUri.endsWith(".mkv", ignoreCase = true)
                return playable.copy(
                    sourceType = PlayableSourceType.DOWNLOADED,
                    localUriOrPath = localUri,
                    streamUrl = localUri,
                    artworkUrl = savedMatch.artworkUri.ifBlank { playable.artworkUrl },
                    hasVideoStream = isVid,
                    isFullTrackStreamAllowed = true
                )
            }
        }
        return playable
    }

    override fun addToQueue(track: PlayableTrack) {
        _playableById[track.id] = track
        val updated = (queue.value.map { _playableById[it.id] ?: it.toPlayableTrack() } + track)
            .distinctBy { it.id }
        legacyPlaybackManager.reorderQueue(updated.map { it.toLegacyTrack() })
        persistSnapshotAsync(positionMs.value)
    }

    override fun removeFromQueue(trackId: String) {
        val updated = queue.value
            .filterNot { it.id == trackId }
            .map { _playableById[it.id] ?: it.toPlayableTrack() }
        if (updated.isNotEmpty()) {
            legacyPlaybackManager.reorderQueue(updated.map { it.toLegacyTrack() })
            persistSnapshotAsync(positionMs.value)
        }
    }

    private fun playPlayableTrackInternal(
        rawTrack: PlayableTrack,
        rawQueueItems: List<PlayableTrack>,
        resumePosMs: Long = 0L,
        preserveRetryCount: Int = 0,
        skipHydration: Boolean = false
    ) {
        ensureSessionConnected()
        resolvePlayJob?.cancel()
        retryRecoveryJob?.cancel()

        val track = if (skipHydration) rawTrack else hydrateOfflinePlayable(rawTrack)
        val queueItems = if (skipHydration) {
            rawQueueItems
        } else {
            rawQueueItems.map { item ->
                if (item.id == track.id) track else hydrateOfflinePlayable(item)
            }
        }
        queueItems.forEach { _playableById[it.id] = it }
        _playableById[track.id] = track

        if (track.sourceType == PlayableSourceType.AUTHORIZED_ONLINE && !track.isFullTrackStreamAllowed) {
            _playbackError.value = PlaybackErrorState(
                trackId = track.id,
                message = "Full-track playback is not authorized for '${track.title}'.",
                isNetworkError = false
            )
            return
        }

        if (track.sourceType != PlayableSourceType.AUTHORIZED_ONLINE) {
            val validationError = validateLocalOrDownloaded(track)
            if (validationError != null) {
                _playbackError.value = PlaybackErrorState(track.id, validationError, isNetworkError = false)
                return
            }
            if (preserveRetryCount == 0) _playbackError.value = null
            val targetQueue = queueItems.ifEmpty { queue.value.map { _playableById[it.id] ?: it.toPlayableTrack() } }
            legacyPlaybackManager.playTrack(track.toLegacyTrack(), targetQueue.map { it.toLegacyTrack() })
            if (resumePosMs > 0L) legacyPlaybackManager.seekTo(resumePosMs)
            persistSnapshotAsync(resumePosMs)
            return
        }

        // For dynamic just-in-time providers (YouTube Music), delegate stream resolution directly
        // to Media3's GrapheneResolvingAudioDataSource right before ExoPlayer opens the HTTP socket.
        val parsed = parseGrapheneStreamUri(track.streamUrl)
        val providerSource = track.provider ?: parsed?.first
        val rawTrackId = track.providerTrackId ?: parsed?.second
        // Evict stale resolved URLs for all other tracks when preparing a specific track
        if (providerSource == ProviderSource.YOUTUBE_MUSIC && !rawTrackId.isNullOrBlank()) {
            (providerRegistry.getProvider(ProviderSource.YOUTUBE_MUSIC) as? YouTubeMusicCatalogProvider)
                ?.invalidateOtherStreams(rawTrackId)
            _isResolvingStream.value = false
            if (preserveRetryCount == 0) _playbackError.value = null
            val explicitFlag = parseGrapheneStreamVideoFlag(track.streamUrl)
            val effectivePreferVideo = explicitFlag
                ?: (track.hasVideoStream || track.isVideoTrack || EchoPreferencesManager.instance.videoInPlayer.value)
            val deferredUri = buildGrapheneStreamUri(
                provider = providerSource,
                trackId = rawTrackId,
                preferVideo = effectivePreferVideo
            )
            val readyTrack = track.copy(
                provider = providerSource,
                providerTrackId = rawTrackId,
                hasVideoStream = effectivePreferVideo,
                streamUrl = deferredUri
            )
            _playableById[readyTrack.id] = readyTrack
            val baseQueue = queueItems.ifEmpty { listOf(readyTrack) }
            val readyQueue = (if (baseQueue.any { it.id == readyTrack.id }) baseQueue else listOf(readyTrack) + baseQueue)
                .map { item -> if (item.id == readyTrack.id) readyTrack else item }
            legacyPlaybackManager.playTrack(readyTrack.toLegacyTrack(), readyQueue.map { it.toLegacyTrack() })
            if (resumePosMs > 0L) legacyPlaybackManager.seekTo(resumePosMs)
            persistSnapshotAsync(resumePosMs)
            return
        }

        // Resolve non-YouTube provider stream URLs before starting playback
        _isResolvingStream.value = true
        if (preserveRetryCount == 0) _playbackError.value = null

        resolvePlayJob = scope.launch {
            val freshUrl = resolveFreshAuthorizedUrl(track)
            _isResolvingStream.value = false
            if (freshUrl.isNullOrBlank()) {
                _playbackError.value = PlaybackErrorState(
                    trackId = track.id,
                    message = "Unable to resolve authorized stream URL for '${track.title}'.",
                    isNetworkError = true,
                    retryCount = preserveRetryCount
                )
                return@launch
            }

            val readyTrack = track.copy(streamUrl = freshUrl)
            _playableById[readyTrack.id] = readyTrack
            val readyQueue = queueItems.ifEmpty { listOf(readyTrack) }.map { item ->
                if (item.id == readyTrack.id) readyTrack else item
            }
            legacyPlaybackManager.playTrack(readyTrack.toLegacyTrack(), readyQueue.map { it.toLegacyTrack() })
            if (resumePosMs > 0L) legacyPlaybackManager.seekTo(resumePosMs)
            persistSnapshotAsync(resumePosMs)
        }
    }

    private suspend fun resolveFreshAuthorizedUrl(track: PlayableTrack): String? {
        val parsed = parseGrapheneStreamUri(track.streamUrl)
        val providerSource = track.provider ?: parsed?.first
        val rawId = track.providerTrackId ?: parsed?.second
        if (providerSource != null && !rawId.isNullOrBlank()) {
            val resolved = providerRegistry.getProvider(providerSource)
                ?.resolveStreamUrl(rawId)
                ?.getOrNull()
            if (!resolved.isNullOrBlank()) {
                return resolved
            }
        }

        return track.streamUrl.takeIf { it.startsWith("http://") || it.startsWith("https://") }
    }

    private fun validateLocalOrDownloaded(track: PlayableTrack): String? {
        val uri = track.localUriOrPath
        return when {
            uri.startsWith("content://") -> null
            uri.startsWith("file://") -> null
            uri.startsWith("/") && File(uri).exists() -> null
            else -> "Audio file is unavailable on device storage."
        }
    }

    override fun play() {
        ensureSessionConnected()
        _playbackError.value = null
        legacyPlaybackManager.play()
    }

    override fun pause() {
        resolvePlayJob?.cancel()
        retryRecoveryJob?.cancel()
        legacyPlaybackManager.pause()
        persistSnapshotAsync(positionMs.value)
    }

    override fun stop() {
        resolvePlayJob?.cancel()
        retryRecoveryJob?.cancel()
        legacyPlaybackManager.stop()
        persistSnapshotAsync(0L)
    }

    override fun dismissAndStop() {
        resolvePlayJob?.cancel()
        retryRecoveryJob?.cancel()
        _playbackError.value = null
        legacyPlaybackManager.dismissAndStop()
        mediaController?.let { ctrl ->
            runCatching {
                ctrl.playWhenReady = false
                ctrl.stop()
                ctrl.clearMediaItems()
            }
        }
        persistSnapshotAsync(0L)
    }

    override fun togglePlayPause() {
        if (isPlaying.value) pause() else play()
    }

    override fun seekTo(positionMs: Long) {
        val clamped = positionMs.coerceAtLeast(0L)
        legacyPlaybackManager.seekTo(clamped)
        persistSnapshotAsync(clamped)
    }

    override fun skipToNext() {
        retryRecoveryJob?.cancel()
        _playbackError.value = null
        val activeQueue = queue.value.map { _playableById[it.id] ?: it.toPlayableTrack() }
        if (activeQueue.isEmpty()) {
            legacyPlaybackManager.playNext()
            persistSnapshotAsync(0L)
            return
        }
        val currentId = currentTrack.value?.id
        val currentIndex = activeQueue.indexOfFirst { it.id == currentId }
        val nextIndex = if (isShuffleEnabled.value && activeQueue.size > 1) {
            activeQueue.indices.filter { it != currentIndex }.random()
        } else {
            if (currentIndex in 0 until activeQueue.lastIndex) currentIndex + 1 else 0
        }
        playPlayableTrackInternal(activeQueue[nextIndex], activeQueue)
    }

    override fun skipToPrevious() {
        retryRecoveryJob?.cancel()
        _playbackError.value = null
        val activeQueue = queue.value.map { _playableById[it.id] ?: it.toPlayableTrack() }
        if (activeQueue.isEmpty()) {
            legacyPlaybackManager.playPrevious()
            persistSnapshotAsync(0L)
            return
        }
        val currentId = currentTrack.value?.id
        val currentIndex = activeQueue.indexOfFirst { it.id == currentId }
        val prevIndex = if (currentIndex > 0) currentIndex - 1 else activeQueue.lastIndex
        playPlayableTrackInternal(activeQueue[prevIndex], activeQueue)
    }

    override fun toggleShuffle() {
        legacyPlaybackManager.toggleShuffle()
        persistSnapshotAsync(positionMs.value)
    }

    override fun cycleRepeatMode() {
        legacyPlaybackManager.cycleRepeatMode()
        persistSnapshotAsync(positionMs.value)
    }

    override fun reorderQueue(newQueue: List<TrackItem>) {
        if (newQueue.isEmpty()) return
        newQueue.forEach { _playableById.putIfAbsent(it.id, it.toPlayableTrack()) }
        legacyPlaybackManager.reorderQueue(newQueue.map { it.toLegacyTrack() })
        persistSnapshotAsync(positionMs.value)
    }

    override fun setPlaybackSpeed(speed: Float) {
        legacyPlaybackManager.setPlaybackSpeed(speed)
    }

    override fun retryOnError() {
        _playbackError.value = null
        val current = currentTrack.value
        if (current != null) {
            val playable = _playableById[current.id] ?: current.toPlayableTrack()
            val parsed = parseGrapheneStreamUri(playable.streamUrl)
            val prov = playable.provider ?: parsed?.first
            val rawId = (playable.providerTrackId ?: parsed?.second ?: playable.id)
                .removePrefix("dl_youtube_music:")
                .removePrefix("dl_youtube_music_")
                .removePrefix("youtube_music:")
                .removePrefix("youtube_music_")
                .removePrefix("yt_")
                .trim()
            if (prov != null && rawId.isNotBlank()) {
                (providerRegistry.getProvider(prov) as? YouTubeMusicCatalogProvider)
                    ?.clearFailedClients(rawId)
                GraphenePlaybackService.clearAudioFallbackForTrack(rawId)
                GrapheneContainer.providerHealthMonitor.clearProviderCooldownImmediate(
                    providerId = prov.name,
                    includeYtmClients = (prov == ProviderSource.YOUTUBE_MUSIC)
                )
                scope.launch(dispatchers.io) {
                    runCatching {
                        GrapheneContainer.providerHealthMonitor.clearProviderCooldown(
                            providerId = prov.name,
                            includeYtmClients = (prov == ProviderSource.YOUTUBE_MUSIC)
                        )
                    }
                }
            }
        }
        retryOnErrorInternal(preserveRetryCount = 0)
    }

    private fun retryOnErrorInternal(preserveRetryCount: Int) {
        val current = currentTrack.value ?: return
        val playable = _playableById[current.id] ?: current.toPlayableTrack()
        val activeQueue = queue.value.map { _playableById[it.id] ?: it.toPlayableTrack() }
        val resumePos = positionMs.value.coerceAtLeast(0L)
        playPlayableTrackInternal(
            rawTrack = playable,
            rawQueueItems = activeQueue,
            resumePosMs = resumePos,
            preserveRetryCount = preserveRetryCount
        )
    }

    override fun clearError() {
        _playbackError.value = null
    }

    override suspend fun restorePersistedSession(libraryRepository: UnifiedLibraryRepository) {
        val saved = playbackStateDao.getSavedState() ?: return
        val restoredQueue = runCatching {
            if (saved.queueJson.isNotBlank()) json.decodeFromString<List<PlayableTrack>>(saved.queueJson)
            else emptyList()
        }.getOrDefault(emptyList())

        if (restoredQueue.isEmpty() && saved.activeTrackId.isBlank()) return

        restoredQueue.forEach { _playableById[it.id] = it }
        val activePlayable = restoredQueue.getOrNull(saved.activeIndex)
            ?: restoredQueue.firstOrNull { it.id == saved.activeTrackId }
            ?: libraryRepository.getTrackById(saved.activeTrackId)?.toPlayableTrack()

        val repeatInt = when (saved.repeatMode) {
            RepeatModeState.ONE.name -> 1
            RepeatModeState.ALL.name -> 2
            else -> 0
        }

        // Hydrate without triggering auto-play on cold launch
        legacyPlaybackManager.syncPersistedSession(
            lastTrack = activePlayable?.toLegacyTrack(),
            queueTracks = restoredQueue.map { it.toLegacyTrack() },
            positionMs = saved.positionMs.coerceAtLeast(0L),
            shuffleEnabled = saved.shuffleEnabled,
            repeatModeValue = repeatInt
        )
    }

    private fun persistSnapshotAsync(currentPosMs: Long) {
        val qSnapshot = queue.value.map { _playableById[it.id] ?: it.toPlayableTrack() }.take(200)
        val activeId = currentTrack.value?.id.orEmpty()
        val activeIdx = qSnapshot.indexOfFirst { it.id == activeId }.coerceAtLeast(0)
        val shuffle = isShuffleEnabled.value
        val repeat = repeatMode.value.name
        scope.launch(dispatchers.io) {
            val encodedQueue = runCatching { json.encodeToString(qSnapshot) }.getOrDefault("[]")
            playbackStateDao.saveState(
                PlaybackStateEntity(
                    id = PlaybackStateEntity.SINGLETON_ROW_ID,
                    queueJson = encodedQueue,
                    activeIndex = activeIdx,
                    activeTrackId = activeId,
                    positionMs = currentPosMs.coerceAtLeast(0L),
                    shuffleEnabled = shuffle,
                    repeatMode = repeat,
                    updatedAtMs = currentTimeMillis()
                )
            )
        }
    }

    fun release() {
        resolvePlayJob?.cancel()
        retryRecoveryJob?.cancel()
        mediaController?.removeListener(playerListener)
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controllerFuture = null
        mediaController = null
    }
}
