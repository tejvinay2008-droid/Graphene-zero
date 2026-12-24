package com.echo.musicplayer.player

import com.echo.musicplayer.data.MusicRepository
import com.echo.musicplayer.domain.model.PlaybackSource
import com.echo.musicplayer.domain.model.TrackItem
import com.echo.musicplayer.domain.model.toTrackItem
import com.echo.musicplayer.domain.repository.UnifiedLibraryRepository
import com.echo.musicplayer.music.domain.OnlineTrack
import com.echo.musicplayer.music.domain.ProviderSource
import com.echo.musicplayer.music.playback.PlayableSourceType
import com.echo.musicplayer.music.playback.PlayableTrack
import com.echo.musicplayer.music.playback.PlaybackUiState
import com.echo.musicplayer.music.playback.toPlayableTrack
import com.echo.musicplayer.playback.EchoPlaybackManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlin.concurrent.Volatile

/**
 * Native iOS playback bridge implemented in Swift (`IosAudioEngine.swift`)
 * on top of `AVPlayer`, `AVAudioSession`, `MPNowPlayingInfoCenter`, and `MPRemoteCommandCenter`.
 */
interface IosMediaPlayerBridge {
    fun loadAndPlay(
        url: String,
        title: String,
        artist: String,
        artworkUrl: String,
        durationMs: Long,
        isVideo: Boolean
    )

    fun play()
    fun pause()
    fun stop()
    fun seekTo(positionMs: Long)
    fun setPlaybackRate(rate: Float)
    fun updateNowPlayingMetadata(
        title: String,
        artist: String,
        artworkUrl: String,
        durationMs: Long,
        elapsedMs: Long,
        isPlaying: Boolean
    )

    fun createVideoContainerView(): Any?
    fun attachVideoContainerView(view: Any?, activeTrackId: String)
}

/**
 * Shared registry bridging Swift `AVPlayer` state & lock-screen remote commands
 * back into KMP `IosGraphenePlaybackController` and Compose UI state.
 */
object IosMediaPlayerRegistry {
    @Volatile
    var bridge: IosMediaPlayerBridge? = null
        private set

    @Volatile
    internal var controller: IosGraphenePlaybackController? = null

    private val _hasActiveVideo = MutableStateFlow(false)
    val hasActiveVideo: StateFlow<Boolean> = _hasActiveVideo.asStateFlow()

    private val _isVideoStreamExpected = MutableStateFlow(false)
    val isVideoStreamExpected: StateFlow<Boolean> = _isVideoStreamExpected.asStateFlow()

    private val _videoAspectRatio = MutableStateFlow(16f / 9f)
    val videoAspectRatio: StateFlow<Float> = _videoAspectRatio.asStateFlow()

    fun attachBridge(playerBridge: IosMediaPlayerBridge) {
        bridge = playerBridge
    }

    fun updateExpectedVideo(expected: Boolean) {
        _isVideoStreamExpected.value = expected
        if (!expected) {
            _hasActiveVideo.value = false
        }
    }

    fun onPlaybackStateUpdated(
        isPlaying: Boolean,
        isBuffering: Boolean,
        positionMs: Long,
        durationMs: Long
    ) {
        controller?.handleNativeStateUpdate(isPlaying, isBuffering, positionMs, durationMs)
    }

    fun onVideoDimensionsChanged(width: Int, height: Int, active: Boolean) {
        _hasActiveVideo.value = active
        if (width > 0 && height > 0) {
            val ratio = (width.toFloat() / height.toFloat()).coerceIn(0.5625f, 2.39f)
            _videoAspectRatio.value = ratio
            EchoPlaybackManager.instance.updateVideoAspectRatio(ratio)
        } else if (!active) {
            EchoPlaybackManager.instance.resetVideoAspectRatio()
        }
    }

    fun onTrackEnded() {
        controller?.handleNativeTrackEnded()
    }

    fun onPlaybackError(message: String) {
        controller?.handleNativeError(message)
    }

    fun onRemotePlayPause() {
        controller?.togglePlayPause()
    }

    fun onRemotePlay() {
        controller?.play()
    }

    fun onRemotePause() {
        controller?.pause()
    }

    fun onRemoteNext() {
        controller?.skipToNext()
    }

    fun onRemotePrevious() {
        controller?.skipToPrevious()
    }

    fun onRemoteSeek(positionMs: Long) {
        controller?.seekTo(positionMs)
    }
}

/**
 * KMP [GraphenePlaybackController] implementation for `iosMain` synchronizing
 * `EchoPlaybackManager` queue state with Swift's `AVPlayer` via [IosMediaPlayerBridge].
 */
class IosGraphenePlaybackController(
    private val legacy: EchoPlaybackManager = EchoPlaybackManager.instance,
    private val repository: MusicRepository = MusicRepository.instance
) : GraphenePlaybackController {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _currentTrack = MutableStateFlow<TrackItem?>(legacy.currentTrack.value?.toTrackItem())
    override val currentTrack: StateFlow<TrackItem?> = _currentTrack.asStateFlow()

    private val _queue = MutableStateFlow<List<TrackItem>>(legacy.queue.value.map { it.toTrackItem() })
    override val queue: StateFlow<List<TrackItem>> = _queue.asStateFlow()

    private val _isPlaying = MutableStateFlow(false)
    override val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _isBuffering = MutableStateFlow(false)
    override val isBuffering: StateFlow<Boolean> = _isBuffering.asStateFlow()

    private val _positionMs = MutableStateFlow(0L)
    override val positionMs: StateFlow<Long> = _positionMs.asStateFlow()

    private val _durationMs = MutableStateFlow((_currentTrack.value?.durationMs ?: 0L).coerceAtLeast(0L))
    override val durationMs: StateFlow<Long> = _durationMs.asStateFlow()

    private val _isShuffleEnabled = MutableStateFlow(legacy.isShuffle.value)
    override val isShuffleEnabled: StateFlow<Boolean> = _isShuffleEnabled.asStateFlow()

    private val _repeatMode = MutableStateFlow(
        when (legacy.repeatMode.value) {
            1 -> RepeatModeState.ONE
            2 -> RepeatModeState.ALL
            else -> RepeatModeState.OFF
        }
    )
    override val repeatMode: StateFlow<RepeatModeState> = _repeatMode.asStateFlow()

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
            durationMs = _durationMs.value,
            isShuffleEnabled = _isShuffleEnabled.value,
            repeatMode = _repeatMode.value,
            errorMessage = err?.message,
            canRetry = err?.isNetworkError == true
        )
    }.stateIn(scope, SharingStarted.Eagerly, PlaybackUiState())

    init {
        IosMediaPlayerRegistry.controller = this
    }

    override fun setQueue(tracks: List<TrackItem>) {
        _queue.value = tracks
        legacy.reorderQueue(tracks.map { it.toLegacyTrack() })
    }

    override fun playTrack(track: TrackItem, newQueue: List<TrackItem>) {
        val targetQueue = if (newQueue.isNotEmpty()) newQueue else _queue.value.ifEmpty { listOf(track) }
        _currentTrack.value = track
        _queue.value = targetQueue
        _positionMs.value = 0L
        _durationMs.value = track.durationMs.coerceAtLeast(0L)
        _playbackError.value = null

        val legacyTrack = track.toLegacyTrack()
        val legacyQueue = targetQueue.map { it.toLegacyTrack() }
        legacy.playTrack(legacyTrack, legacyQueue)

        val uri = track.playableUri
        val isVideo = track.mimeType.startsWith("video/", ignoreCase = true) || uri.contains("video=1")
        IosMediaPlayerRegistry.updateExpectedVideo(isVideo)

        val bridge = IosMediaPlayerRegistry.bridge
        if (bridge != null && uri.isNotBlank() && !uri.startsWith("graphene-stream://")) {
            _isBuffering.value = true
            bridge.loadAndPlay(
                url = uri,
                title = track.title,
                artist = track.artist,
                artworkUrl = track.artworkUrl,
                durationMs = track.durationMs,
                isVideo = isVideo
            )
        } else if (uri.isBlank() || uri.startsWith("graphene-stream://")) {
            _isBuffering.value = false
            _isPlaying.value = false
            if (track.playbackSource == PlaybackSource.AUTHORIZED_ONLINE) {
                _playbackError.value = PlaybackErrorState(
                    trackId = track.id,
                    message = "Direct stream URL required on iOS",
                    isNetworkError = true
                )
            }
        } else {
            _isPlaying.value = legacy.isPlaying.value
        }
    }

    override fun switchVideoMode(
        track: TrackItem,
        enableVideo: Boolean,
        preserveCurrentPosition: Boolean
    ) {
        val savedPos = if (preserveCurrentPosition) _positionMs.value else 0L
        val updated = track.copy(mimeType = if (enableVideo) "video/mp4" else "audio/*")
        playTrack(updated, _queue.value)
        if (preserveCurrentPosition && savedPos > 0L) {
            seekTo(savedPos)
        }
    }

    override fun playOnlineTrack(track: OnlineTrack, onlineQueue: List<OnlineTrack>) {
        if (!track.isFullTrackStreamAllowed) {
            _playbackError.value = PlaybackErrorState(
                trackId = track.stableCompositeId,
                message = "Full track streaming unavailable",
                isNetworkError = false
            )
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
            _playbackError.value = PlaybackErrorState(
                trackId = track.id,
                message = "Full track streaming unavailable",
                isNetworkError = false
            )
            return
        }
        val updated = (_queue.value + track.toTrackItem()).distinctBy { it.id }
        setQueue(updated)
    }

    override fun removeFromQueue(trackId: String) {
        val updated = _queue.value.filterNot { it.id == trackId }
        if (updated.isNotEmpty()) setQueue(updated)
    }

    override fun play() {
        legacy.play()
        IosMediaPlayerRegistry.bridge?.play()
        _isPlaying.value = true
    }

    override fun pause() {
        legacy.pause()
        IosMediaPlayerRegistry.bridge?.pause()
        _isPlaying.value = false
    }

    override fun stop() {
        legacy.stop()
        IosMediaPlayerRegistry.bridge?.stop()
        IosMediaPlayerRegistry.updateExpectedVideo(false)
        _isPlaying.value = false
        _isBuffering.value = false
        _positionMs.value = 0L
    }

    override fun dismissAndStop() {
        _playbackError.value = null
        stop()
        legacy.dismissAndStop()
    }

    override fun togglePlayPause() {
        if (_isPlaying.value) pause() else play()
    }

    override fun seekTo(positionMs: Long) {
        val clamped = positionMs.coerceAtLeast(0L)
        _positionMs.value = clamped
        legacy.seekTo(clamped)
        IosMediaPlayerRegistry.bridge?.seekTo(clamped)
    }

    override fun skipToNext() {
        val list = _queue.value
        if (list.isEmpty()) return
        val curIdx = list.indexOfFirst { it.id == _currentTrack.value?.id }
        val nextIdx = if (_isShuffleEnabled.value && list.size > 1) {
            list.indices.filter { it != curIdx }.random()
        } else if (curIdx + 1 < list.size) {
            curIdx + 1
        } else {
            0
        }
        playTrack(list[nextIdx], list)
    }

    override fun skipToPrevious() {
        if (_positionMs.value > 3500L) {
            seekTo(0L)
            return
        }
        val list = _queue.value
        if (list.isEmpty()) return
        val curIdx = list.indexOfFirst { it.id == _currentTrack.value?.id }
        val prevIdx = if (curIdx > 0) curIdx - 1 else list.lastIndex
        playTrack(list[prevIdx], list)
    }

    override fun toggleShuffle() {
        legacy.toggleShuffle()
        _isShuffleEnabled.value = legacy.isShuffle.value
    }

    override fun cycleRepeatMode() {
        legacy.cycleRepeatMode()
        _repeatMode.value = when (legacy.repeatMode.value) {
            1 -> RepeatModeState.ONE
            2 -> RepeatModeState.ALL
            else -> RepeatModeState.OFF
        }
    }

    override fun reorderQueue(newQueue: List<TrackItem>) {
        setQueue(newQueue)
    }

    override fun setPlaybackSpeed(speed: Float) {
        legacy.setPlaybackSpeed(speed)
        IosMediaPlayerRegistry.bridge?.setPlaybackRate(speed)
    }

    override fun retryOnError() {
        val current = _currentTrack.value ?: return
        playTrack(current, _queue.value)
    }

    override fun clearError() {
        _playbackError.value = null
    }

    override suspend fun restorePersistedSession(libraryRepository: UnifiedLibraryRepository) {
        // Session restoration on iOS relies on MusicRepository persisted tracks.
    }

    internal fun handleNativeStateUpdate(
        playing: Boolean,
        buffering: Boolean,
        posMs: Long,
        durMs: Long
    ) {
        _isPlaying.value = playing
        _isBuffering.value = buffering
        if (posMs >= 0L) _positionMs.value = posMs
        if (durMs > 0L) _durationMs.value = durMs
        legacy.syncNativeProgress(
            positionMs = if (posMs >= 0L) posMs else _positionMs.value,
            durationMs = if (durMs > 0L) durMs else _durationMs.value,
            isPlaying = playing
        )
    }

    internal fun handleNativeTrackEnded() {
        when (_repeatMode.value) {
            RepeatModeState.ONE -> {
                seekTo(0L)
                play()
            }
            RepeatModeState.ALL -> skipToNext()
            RepeatModeState.OFF -> {
                val list = _queue.value
                val curIdx = list.indexOfFirst { it.id == _currentTrack.value?.id }
                if (curIdx in 0 until list.lastIndex) {
                    skipToNext()
                } else {
                    _isPlaying.value = false
                    _positionMs.value = 0L
                }
            }
        }
    }

    internal fun handleNativeError(message: String) {
        _isBuffering.value = false
        _isPlaying.value = false
        val id = _currentTrack.value?.id ?: return
        _playbackError.value = PlaybackErrorState(
            trackId = id,
            message = message.ifBlank { "Playback error" },
            isNetworkError = true
        )
    }
}
