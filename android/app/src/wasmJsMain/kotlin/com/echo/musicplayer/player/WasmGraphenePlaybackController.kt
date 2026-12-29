package com.echo.musicplayer.player

import com.echo.musicplayer.data.MusicRepository
import com.echo.musicplayer.domain.model.PlaybackSource
import com.echo.musicplayer.domain.model.TrackItem
import com.echo.musicplayer.domain.model.toTrackItem
import com.echo.musicplayer.domain.repository.UnifiedLibraryRepository
import com.echo.musicplayer.model.Track
import com.echo.musicplayer.music.domain.OnlineTrack
import com.echo.musicplayer.music.domain.ProviderSource
import com.echo.musicplayer.music.playback.PlayableSourceType
import com.echo.musicplayer.music.playback.PlayableTrack
import com.echo.musicplayer.music.playback.PlaybackUiState
import com.echo.musicplayer.music.playback.parseGrapheneStreamUri
import com.echo.musicplayer.music.playback.parseGrapheneStreamVideoFlag
import com.echo.musicplayer.music.playback.toPlayableTrack
import com.echo.musicplayer.playback.EchoPlaybackController
import com.echo.musicplayer.playback.EchoPlaybackManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Browser [GraphenePlaybackController] for `wasmJsMain` backed by [WasmStreamResolver]
 * and [WasmBrowserAudioEngine] (`<audio>`), disabling the timer-only fallback when attached
 * as [EchoPlaybackManager.nativeDelegate].
 */
class WasmGraphenePlaybackController(
    private val legacy: EchoPlaybackManager = EchoPlaybackManager.instance,
    private val repository: MusicRepository = MusicRepository.instance
) : GraphenePlaybackController {

    companion object {
        private val YOUTUBE_ID_REGEX = Regex("^[A-Za-z0-9_-]{11}$")
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var resolveJob: Job? = null
    private var playRequestSeq = 0L
    private var suppressNativeForwarding = false
    private var currentPlaybackRate = 1f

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

    private val audioEngine = WasmBrowserAudioEngine(
        onStateChanged = { playing, buffering, posMs, durMs ->
            _isPlaying.value = playing
            _isBuffering.value = buffering
            if (posMs >= 0L) _positionMs.value = posMs
            if (durMs > 0L) _durationMs.value = durMs
            legacy.syncNativeProgress(
                positionMs = if (posMs >= 0L) posMs else _positionMs.value,
                durationMs = if (durMs > 0L) durMs else _durationMs.value,
                isPlaying = playing
            )
        },
        onTrackEnded = {
            handleNativeTrackEnded()
        },
        onError = { message ->
            _isBuffering.value = false
            _isPlaying.value = false
            val id = _currentTrack.value?.id ?: return@WasmBrowserAudioEngine
            _playbackError.value = PlaybackErrorState(
                trackId = id,
                message = message.ifBlank { "Browser playback error" },
                isNetworkError = true
            )
        }
    )

    private val legacyBridge = object : EchoPlaybackController {
        override val currentTrack: StateFlow<Track?> = legacy.currentTrack
        override val isPlaying: StateFlow<Boolean> = legacy.isPlaying
        override val isExplicitlyPausedOrStopped: StateFlow<Boolean> = legacy.isExplicitlyPausedOrStopped
        override val currentPositionMs: StateFlow<Long> = legacy.currentPositionMs
        override val durationMs: StateFlow<Long> = legacy.durationMs
        override val queue: StateFlow<List<Track>> = legacy.queue
        override val isShuffle: StateFlow<Boolean> = legacy.isShuffle
        override val repeatMode: StateFlow<Int> = legacy.repeatMode

        override fun playTrack(track: Track, newQueue: List<Track>) {
            if (suppressNativeForwarding) return
            val item = track.toTrackItem()
            val q = if (newQueue.isNotEmpty()) newQueue.map { it.toTrackItem() } else listOf(item)
            startBrowserPlayback(item, q, updateLegacy = false)
        }

        override fun play() {
            if (suppressNativeForwarding) return
            audioEngine.play()
        }

        override fun pause() {
            if (suppressNativeForwarding) return
            audioEngine.pause()
        }

        override fun stop() {
            if (suppressNativeForwarding) return
            resolveJob?.cancel()
            audioEngine.stop()
        }

        override fun togglePlayPause() {
            if (!suppressNativeForwarding) this@WasmGraphenePlaybackController.togglePlayPause()
        }

        override fun playNext() {
            if (!suppressNativeForwarding) skipToNext()
        }

        override fun playPrevious() {
            if (!suppressNativeForwarding) skipToPrevious()
        }

        override fun seekTo(positionMs: Long) {
            if (!suppressNativeForwarding) audioEngine.seekTo(positionMs)
        }

        override fun toggleShuffle() {
            if (!suppressNativeForwarding) _isShuffleEnabled.value = legacy.isShuffle.value
        }

        override fun cycleRepeatMode() {
            if (!suppressNativeForwarding) {
                _repeatMode.value = when (legacy.repeatMode.value) {
                    1 -> RepeatModeState.ONE
                    2 -> RepeatModeState.ALL
                    else -> RepeatModeState.OFF
                }
            }
        }

        override fun reorderQueue(newQueue: List<Track>) {
            if (!suppressNativeForwarding) {
                _queue.value = newQueue.map { it.toTrackItem() }
            }
        }

        override fun setPlaybackSpeed(speed: Float) {
            if (!suppressNativeForwarding) {
                currentPlaybackRate = speed
                audioEngine.setPlaybackRate(speed)
            }
        }
    }

    init {
        legacy.nativeDelegate = legacyBridge
    }

    override fun setQueue(tracks: List<TrackItem>) {
        _queue.value = tracks
        withSuppressedLegacy {
            legacy.reorderQueue(tracks.map { it.toLegacyTrack() })
        }
    }

    override fun playTrack(track: TrackItem, newQueue: List<TrackItem>) {
        val targetQueue = if (newQueue.isNotEmpty()) newQueue else _queue.value.ifEmpty { listOf(track) }
        startBrowserPlayback(track, targetQueue, updateLegacy = true)
    }

    private fun startBrowserPlayback(
        track: TrackItem,
        targetQueue: List<TrackItem>,
        updateLegacy: Boolean
    ) {
        resolveJob?.cancel()
        val requestId = ++playRequestSeq

        _currentTrack.value = track
        _queue.value = targetQueue
        _positionMs.value = 0L
        _durationMs.value = track.durationMs.coerceAtLeast(0L)
        _playbackError.value = null

        if (updateLegacy) {
            withSuppressedLegacy {
                legacy.playTrack(track.toLegacyTrack(), targetQueue.map { it.toLegacyTrack() })
            }
        }

        val uri = track.playableUri.trim()
        if (uri.startsWith("http://", ignoreCase = true) ||
            uri.startsWith("https://", ignoreCase = true) ||
            uri.startsWith("blob:", ignoreCase = true)
        ) {
            _isBuffering.value = true
            audioEngine.loadAndPlay(uri, currentPlaybackRate)
            return
        }

        val videoId = extractResolvableVideoId(track, uri)
        val preferVideo = track.mimeType.startsWith("video/", ignoreCase = true) ||
            parseGrapheneStreamVideoFlag(uri) == true

        if (videoId != null) {
            val baseUrl = WasmStreamResolver.getConfiguredBaseUrl()
            if (baseUrl.isBlank()) {
                _isBuffering.value = false
                _isPlaying.value = false
                _playbackError.value = PlaybackErrorState(
                    trackId = track.id,
                    message = "Stream resolver URL not configured",
                    isNetworkError = true
                )
                return
            }

            _isBuffering.value = true
            resolveJob = scope.launch {
                val resolved = WasmStreamResolver.resolve(videoId, preferVideo)
                if (requestId != playRequestSeq) return@launch
                val playableUrl = resolved?.preferredPlayableUrl(preferVideo).orEmpty()
                if (playableUrl.isBlank()) {
                    _isBuffering.value = false
                    _isPlaying.value = false
                    _playbackError.value = PlaybackErrorState(
                        trackId = track.id,
                        message = "Stream resolution failed for $videoId",
                        isNetworkError = true
                    )
                    return@launch
                }
                audioEngine.loadAndPlay(playableUrl, currentPlaybackRate)
            }
            return
        }

        _isBuffering.value = false
        _isPlaying.value = false
        if (track.playbackSource == PlaybackSource.AUTHORIZED_ONLINE || uri.startsWith("graphene-stream://")) {
            _playbackError.value = PlaybackErrorState(
                trackId = track.id,
                message = "No browser-playable stream URL available",
                isNetworkError = true
            )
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
        withSuppressedLegacy { legacy.play() }
        audioEngine.play()
        _isPlaying.value = true
    }

    override fun pause() {
        withSuppressedLegacy { legacy.pause() }
        audioEngine.pause()
        _isPlaying.value = false
    }

    override fun stop() {
        resolveJob?.cancel()
        withSuppressedLegacy { legacy.stop() }
        audioEngine.stop()
        _isPlaying.value = false
        _isBuffering.value = false
        _positionMs.value = 0L
    }

    override fun dismissAndStop() {
        _playbackError.value = null
        stop()
        withSuppressedLegacy { legacy.dismissAndStop() }
    }

    override fun togglePlayPause() {
        if (_isPlaying.value) pause() else play()
    }

    override fun seekTo(positionMs: Long) {
        val clamped = positionMs.coerceAtLeast(0L)
        _positionMs.value = clamped
        withSuppressedLegacy { legacy.seekTo(clamped) }
        audioEngine.seekTo(clamped)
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
        withSuppressedLegacy { legacy.toggleShuffle() }
        _isShuffleEnabled.value = legacy.isShuffle.value
    }

    override fun cycleRepeatMode() {
        withSuppressedLegacy { legacy.cycleRepeatMode() }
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
        currentPlaybackRate = speed
        withSuppressedLegacy { legacy.setPlaybackSpeed(speed) }
        audioEngine.setPlaybackRate(speed)
    }

    override fun retryOnError() {
        val current = _currentTrack.value ?: return
        playTrack(current, _queue.value)
    }

    override fun clearError() {
        _playbackError.value = null
    }

    override suspend fun restorePersistedSession(libraryRepository: UnifiedLibraryRepository) = Unit

    private fun handleNativeTrackEnded() {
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

    private fun extractResolvableVideoId(track: TrackItem, uri: String): String? {
        val parsed = parseGrapheneStreamUri(uri)
        if (parsed != null) {
            val (provider, rawId) = parsed
            if (provider == ProviderSource.YOUTUBE_MUSIC || YOUTUBE_ID_REGEX.matches(rawId)) {
                return rawId
            }
        }
        val candidates = listOf(
            track.id.removePrefix("youtube_music_").removePrefix("dl_youtube_music:"),
            track.legacyTrackId.orEmpty().removePrefix("youtube_music_").removePrefix("dl_youtube_music:")
        )
        return candidates.firstOrNull { YOUTUBE_ID_REGEX.matches(it) }
    }

    private inline fun withSuppressedLegacy(block: () -> Unit) {
        suppressNativeForwarding = true
        try {
            block()
        } finally {
            suppressNativeForwarding = false
        }
    }
}
