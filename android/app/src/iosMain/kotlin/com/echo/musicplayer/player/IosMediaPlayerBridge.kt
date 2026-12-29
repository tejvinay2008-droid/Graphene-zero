package com.echo.musicplayer.player

import com.echo.musicplayer.ai.network.PlatformHttpClient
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
import com.echo.musicplayer.platform.currentTimeMillis
import com.echo.musicplayer.settings.EchoPreferencesManager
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
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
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

    companion object {
        private val YOUTUBE_ID_REGEX = Regex("^[A-Za-z0-9_-]{11}$")
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val json = Json { ignoreUnknownKeys = true }
    private var resolveJob: Job? = null
    private var playRequestSeq = 0L
    private var suppressNativeForwarding = false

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
            startNativePlayback(item, q, updateLegacy = false)
        }

        override fun play() {
            if (suppressNativeForwarding) return
            IosMediaPlayerRegistry.bridge?.play()
        }

        override fun pause() {
            if (suppressNativeForwarding) return
            IosMediaPlayerRegistry.bridge?.pause()
        }

        override fun stop() {
            if (suppressNativeForwarding) return
            resolveJob?.cancel()
            IosMediaPlayerRegistry.bridge?.stop()
        }

        override fun togglePlayPause() {
            if (!suppressNativeForwarding) this@IosGraphenePlaybackController.togglePlayPause()
        }

        override fun playNext() {
            if (!suppressNativeForwarding) skipToNext()
        }

        override fun playPrevious() {
            if (!suppressNativeForwarding) skipToPrevious()
        }

        override fun seekTo(positionMs: Long) {
            if (!suppressNativeForwarding) IosMediaPlayerRegistry.bridge?.seekTo(positionMs)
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
                IosMediaPlayerRegistry.bridge?.setPlaybackRate(speed)
            }
        }
    }

    init {
        IosMediaPlayerRegistry.controller = this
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
        startNativePlayback(track, targetQueue, updateLegacy = true)
    }

    private fun startNativePlayback(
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
        val isVideo = track.mimeType.startsWith("video/", ignoreCase = true) ||
            uri.contains("video=1") ||
            parseGrapheneStreamVideoFlag(uri) == true
        IosMediaPlayerRegistry.updateExpectedVideo(isVideo)

        val bridge = IosMediaPlayerRegistry.bridge
        if (bridge == null) {
            _isPlaying.value = legacy.isPlaying.value
            return
        }

        if (uri.isNotBlank() && !uri.startsWith("graphene-stream://")) {
            _isBuffering.value = true
            bridge.loadAndPlay(
                url = uri,
                title = track.title,
                artist = track.artist,
                artworkUrl = track.artworkUrl,
                durationMs = track.durationMs,
                isVideo = isVideo
            )
            return
        }

        val videoId = extractResolvableVideoId(track, uri)
        val resolverBase = EchoPreferencesManager.instance.streamResolverBaseUrl.value.trim().trimEnd('/')
        if (videoId != null && (resolverBase.startsWith("https://") || resolverBase.startsWith("http://"))) {
            _isBuffering.value = true
            resolveJob = scope.launch {
                val resolvedUrl = resolveRemoteStreamUrl(resolverBase, videoId, isVideo)
                if (requestId != playRequestSeq) return@launch
                if (!resolvedUrl.isNullOrBlank()) {
                    bridge.loadAndPlay(
                        url = resolvedUrl,
                        title = track.title,
                        artist = track.artist,
                        artworkUrl = track.artworkUrl,
                        durationMs = track.durationMs,
                        isVideo = isVideo
                    )
                } else {
                    _isBuffering.value = false
                    _isPlaying.value = false
                    _playbackError.value = PlaybackErrorState(
                        trackId = track.id,
                        message = "Stream resolution failed on iOS",
                        isNetworkError = true
                    )
                }
            }
            return
        }

        _isBuffering.value = false
        _isPlaying.value = false
        if (track.playbackSource == PlaybackSource.AUTHORIZED_ONLINE || uri.startsWith("graphene-stream://")) {
            _playbackError.value = PlaybackErrorState(
                trackId = track.id,
                message = "Direct stream URL required on iOS",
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
        IosMediaPlayerRegistry.bridge?.play()
        _isPlaying.value = true
    }

    override fun pause() {
        withSuppressedLegacy { legacy.pause() }
        IosMediaPlayerRegistry.bridge?.pause()
        _isPlaying.value = false
    }

    override fun stop() {
        resolveJob?.cancel()
        withSuppressedLegacy { legacy.stop() }
        IosMediaPlayerRegistry.bridge?.stop()
        IosMediaPlayerRegistry.updateExpectedVideo(false)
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
        withSuppressedLegacy { legacy.setPlaybackSpeed(speed) }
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

    private suspend fun resolveRemoteStreamUrl(
        baseUrl: String,
        videoId: String,
        preferVideo: Boolean
    ): String? {
        val resolveUrl = "$baseUrl/resolve?videoId=$videoId&video=${if (preferVideo) 1 else 0}"
        val body = PlatformHttpClient.get(
            url = resolveUrl,
            headers = mapOf(
                "Accept" to "application/json",
                "User-Agent" to "GrapheneZero/1.0"
            )
        ) ?: return null
        val root = (runCatching { json.parseToJsonElement(body) }.getOrNull() as? JsonObject) ?: return null
        val expiresAtMs = root["expiresAtMs"]?.jsonPrimitive?.longOrNull ?: 0L
        if (expiresAtMs > 0L && expiresAtMs <= currentTimeMillis() + 5_000L) {
            return null
        }
        val audioUrl = (root["audioUrl"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
        val videoUrl = (root["videoUrl"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
        val isMuxed = (root["isMuxed"] as? JsonPrimitive)?.contentOrNull?.toBooleanStrictOrNull() ?: true
        val chosen = when {
            preferVideo && isMuxed && videoUrl.startsWith("http") -> videoUrl
            audioUrl.startsWith("http") -> audioUrl
            videoUrl.startsWith("http") -> videoUrl
            else -> ""
        }
        return chosen.ifBlank { null }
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
