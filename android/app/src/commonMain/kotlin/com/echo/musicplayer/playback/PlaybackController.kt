package com.echo.musicplayer.playback

import com.echo.musicplayer.data.MusicRepository
import com.echo.musicplayer.model.Track
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Shared Playback Controller contract across all ECHO screens and platforms.
 */
interface EchoPlaybackController {
    val currentTrack: StateFlow<Track?>
    val isPlaying: StateFlow<Boolean>
    val isExplicitlyPausedOrStopped: StateFlow<Boolean>
    val currentPositionMs: StateFlow<Long>
    val durationMs: StateFlow<Long>
    val queue: StateFlow<List<Track>>
    val isShuffle: StateFlow<Boolean>
    val repeatMode: StateFlow<Int> // 0 = OFF, 1 = ONE, 2 = ALL

    fun playTrack(track: Track, newQueue: List<Track> = emptyList())
    fun play()
    fun pause()
    fun stop()
    fun togglePlayPause()
    fun playNext()
    fun playPrevious()
    fun seekTo(positionMs: Long)
    fun toggleShuffle()
    fun cycleRepeatMode()
    fun reorderQueue(newQueue: List<Track>) {}
    fun setPlaybackSpeed(speed: Float) {}
}

/**
 * Central Playback Manager shared by Home, MiniPlayer, NowPlaying, and all content pages.
 * On Android, this synchronizes directly with AndroidX Media3 ExoPlayer & MediaSessionService.
 * On other targets, it maintains an accurate in-memory audio state with background timer.
 */
class EchoPlaybackManager(
    private val repository: MusicRepository = MusicRepository.instance
) : EchoPlaybackController {

    private val scope = CoroutineScope(Dispatchers.Default)
    private var progressJob: Job? = null

    private val _currentTrack = MutableStateFlow<Track?>(repository.tracks.value.firstOrNull())
    override val currentTrack: StateFlow<Track?> = _currentTrack.asStateFlow()

    private val _isPlaying = MutableStateFlow(false)
    override val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    // Explicit user pause/stop guard: stays true until user explicitly taps Play, picks a song, or skips/swipes tracks.
    private val _isExplicitlyPausedOrStopped = MutableStateFlow(true)
    override val isExplicitlyPausedOrStopped: StateFlow<Boolean> = _isExplicitlyPausedOrStopped.asStateFlow()

    private val _isDismissed = MutableStateFlow(false)
    val isDismissed: StateFlow<Boolean> = _isDismissed.asStateFlow()

    private val _currentPositionMs = MutableStateFlow(0L)
    override val currentPositionMs: StateFlow<Long> = _currentPositionMs.asStateFlow()

    private val _durationMs = MutableStateFlow(
        (_currentTrack.value?.durationSeconds ?: 0) * 1000L
    )
    override val durationMs: StateFlow<Long> = _durationMs.asStateFlow()

    private val _queue = MutableStateFlow<List<Track>>(emptyList())
    override val queue: StateFlow<List<Track>> = _queue.asStateFlow()

    private val _isShuffle = MutableStateFlow(false)
    override val isShuffle: StateFlow<Boolean> = _isShuffle.asStateFlow()

    private val _repeatMode = MutableStateFlow(0)
    override val repeatMode: StateFlow<Int> = _repeatMode.asStateFlow()

    private val _videoAspectRatio = MutableStateFlow(16f / 9f)
    val videoAspectRatio: StateFlow<Float> = _videoAspectRatio.asStateFlow()

    fun updateVideoAspectRatio(ratio: Float) {
        if (ratio.isFinite() && ratio > 0f) {
            _videoAspectRatio.value = ratio.coerceIn(0.5625f, 2.39f)
        }
    }

    fun resetVideoAspectRatio() {
        _videoAspectRatio.value = 16f / 9f
    }

    // Native platform delegate (bound on Android by MainActivity / MediaSessionService)
    var nativeDelegate: EchoPlaybackController? = null
        set(value) {
            field = value
            if (value != null) {
                progressJob?.cancel()
                progressJob = null
            }
        }

    private var _qualifiedTrackIdForSession: String? = null

    override fun playTrack(track: Track, newQueue: List<Track>) {
        val hydratedTrack = repository.hydrateDownloadedTrack(track).let { dl ->
            if (repository.isFavorite(dl) && !dl.isFavorite) dl.copy(isFavorite = true) else dl
        }
        val hydratedQueue = newQueue.map { item ->
            repository.hydrateDownloadedTrack(item).let { dl ->
                if (repository.isFavorite(dl) && !dl.isFavorite) dl.copy(isFavorite = true) else dl
            }
        }
        val normalizedQueue = when {
            hydratedQueue.isEmpty() -> listOf(hydratedTrack)
            hydratedQueue.any { it.id == hydratedTrack.id } -> hydratedQueue
            else -> listOf(hydratedTrack) + hydratedQueue
        }
        _queue.value = normalizedQueue
        _isDismissed.value = false
        _isExplicitlyPausedOrStopped.value = false
        _currentTrack.value = hydratedTrack
        _qualifiedTrackIdForSession = null
        _currentPositionMs.value = 0L
        _durationMs.value = hydratedTrack.durationSeconds * 1000L
        _isPlaying.value = true

        // Record listening history & persist last played track
        repository.recordHistory(hydratedTrack)
        repository.setLastPlayedTrackId(hydratedTrack.id)

        nativeDelegate?.playTrack(hydratedTrack, normalizedQueue)
        startPositionTickerIfNeeded()
    }

    override fun play() {
        _isDismissed.value = false
        _isExplicitlyPausedOrStopped.value = false
        _isPlaying.value = true
        nativeDelegate?.play()
        startPositionTickerIfNeeded()
    }

    override fun pause() {
        _isExplicitlyPausedOrStopped.value = true
        _isPlaying.value = false
        progressJob?.cancel()
        progressJob = null
        nativeDelegate?.pause()
    }

    override fun stop() {
        _isExplicitlyPausedOrStopped.value = true
        _isPlaying.value = false
        _currentPositionMs.value = 0L
        progressJob?.cancel()
        progressJob = null
        nativeDelegate?.stop()
    }

    /**
     * Stops playback completely, clears active track/queue, and hides the floating Mini-Player
     * until the user explicitly starts playing another track.
     */
    fun dismissAndStop() {
        _isDismissed.value = true
        _isExplicitlyPausedOrStopped.value = true
        _isPlaying.value = false
        _currentPositionMs.value = 0L
        _durationMs.value = 0L
        _qualifiedTrackIdForSession = null
        _currentTrack.value = null
        _queue.value = emptyList()
        progressJob?.cancel()
        progressJob = null
        repository.setLastPlayedTrackId("")
        nativeDelegate?.stop()
    }

    override fun togglePlayPause() {
        if (_isPlaying.value) {
            pause()
        } else {
            play()
        }
    }

    override fun playNext() {
        playNextInternal(userInitiated = true)
    }

    private fun playNextInternal(userInitiated: Boolean) {
        if (!userInitiated && _isExplicitlyPausedOrStopped.value) {
            pause()
            return
        }
        val q = _queue.value
        if (q.isEmpty()) return
        val currentIndex = q.indexOfFirst { it.id == _currentTrack.value?.id }
        val nextIndex = if (_isShuffle.value && q.size > 1) {
            val valid = q.indices.filter { it != currentIndex }
            valid.random()
        } else {
            if (currentIndex in 0 until q.lastIndex) currentIndex + 1 else 0
        }
        if (userInitiated) {
            _isExplicitlyPausedOrStopped.value = false
        }
        playTrack(q[nextIndex], q)
        nativeDelegate?.playNext()
    }

    override fun playPrevious() {
        val q = _queue.value
        if (q.isEmpty()) return
        val currentIndex = q.indexOfFirst { it.id == _currentTrack.value?.id }
        val prevIndex = if (currentIndex > 0) currentIndex - 1 else q.lastIndex
        _isDismissed.value = false
        _isExplicitlyPausedOrStopped.value = false
        playTrack(q[prevIndex], q)
        nativeDelegate?.playPrevious()
    }

    /** Called by Android MediaSession notification/headset user Play action. */
    fun onExternalUserPlay() {
        _isDismissed.value = false
        _isExplicitlyPausedOrStopped.value = false
        _isPlaying.value = true
    }

    /** Called when ExoPlayer pauses from notification/focus loss/noisy output so state & timers stop immediately. */
    fun onNativePaused() {
        _isExplicitlyPausedOrStopped.value = true
        _isPlaying.value = false
        progressJob?.cancel()
        progressJob = null
    }

    /** Called by Media3 service to keep position & playing UI synced without synthetic drift. */
    fun syncNativeProgress(positionMs: Long, durationMs: Long, isPlaying: Boolean) {
        if (durationMs > 0L) {
            _durationMs.value = durationMs
        }
        if (positionMs >= 0L) {
            val maxDur = _durationMs.value.coerceAtLeast(positionMs)
            _currentPositionMs.value = positionMs.coerceIn(0L, maxDur)
        }
        if (_isExplicitlyPausedOrStopped.value) {
            _isPlaying.value = false
            progressJob?.cancel()
            progressJob = null
        } else {
            _isPlaying.value = isPlaying
            val activeTrack = _currentTrack.value
            if (isPlaying && activeTrack != null && positionMs >= 15_000L && _qualifiedTrackIdForSession != activeTrack.id) {
                _qualifiedTrackIdForSession = activeTrack.id
                repository.recordQualifiedListen(activeTrack)
            }
        }
    }

    /** Called when Media3 ExoPlayer reaches STATE_ENDED. Strictly blocked if paused/stopped. */
    fun handleNativeTrackEnded() {
        if (_isExplicitlyPausedOrStopped.value) {
            _isPlaying.value = false
            progressJob?.cancel()
            progressJob = null
            return
        }
        val activeTrack = _currentTrack.value
        if (activeTrack != null && _qualifiedTrackIdForSession != activeTrack.id) {
            _qualifiedTrackIdForSession = activeTrack.id
            repository.recordQualifiedListen(activeTrack)
        }
        when (_repeatMode.value) {
            1 -> {
                _qualifiedTrackIdForSession = null
                if (activeTrack != null) {
                    repository.recordHistory(activeTrack)
                }
                seekTo(0L)
                play()
            }
            2 -> playNextInternal(userInitiated = false)
            else -> {
                val q = _queue.value
                val currentIndex = q.indexOfFirst { it.id == _currentTrack.value?.id }
                if (currentIndex in 0 until q.lastIndex) {
                    playNextInternal(userInitiated = false)
                } else {
                    _isExplicitlyPausedOrStopped.value = true
                    _isPlaying.value = false
                    _currentPositionMs.value = _durationMs.value
                    progressJob?.cancel()
                    progressJob = null
                    nativeDelegate?.pause()
                }
            }
        }
    }

    override fun seekTo(positionMs: Long) {
        _currentPositionMs.value = positionMs.coerceIn(0L, _durationMs.value)
        nativeDelegate?.seekTo(positionMs)
    }

    override fun toggleShuffle() {
        _isShuffle.value = !_isShuffle.value
        nativeDelegate?.toggleShuffle()
    }

    override fun cycleRepeatMode() {
        _repeatMode.value = (_repeatMode.value + 1) % 3
        nativeDelegate?.cycleRepeatMode()
    }

    override fun reorderQueue(newQueue: List<Track>) {
        if (newQueue.isEmpty()) return
        val distinct = newQueue.distinctBy { it.id }
        _queue.value = distinct
        nativeDelegate?.reorderQueue(distinct)
    }

    override fun setPlaybackSpeed(speed: Float) {
        nativeDelegate?.setPlaybackSpeed(speed)
    }

    /** Called by Media3 when auto-advancing, repeating, or seeking across the live timeline queue. */
    fun onNativeMediaItemAutoAdvanced(
        mediaId: String?,
        isSeekTransition: Boolean = false,
        queueIndex: Int = -1,
        title: String? = null,
        artist: String? = null,
        album: String? = null,
        artworkUri: String? = null,
        durationMs: Long = 0L,
        allowWhenPaused: Boolean = false
    ) {
        if (mediaId.isNullOrBlank()) return
        if (_isDismissed.value && _isExplicitlyPausedOrStopped.value) return
        if (!isSeekTransition && !allowWhenPaused && _isExplicitlyPausedOrStopped.value) {
            pause()
            return
        }
        val currentQ = _queue.value
        val byIndex = currentQ.getOrNull(queueIndex)?.takeIf { it.id == mediaId }
        val resolvedRaw = byIndex
            ?: currentQ.firstOrNull { it.id == mediaId }
            ?: repository.tracks.value.firstOrNull { it.id == mediaId }
            ?: repository.playlists.value.asSequence().flatMap { it.tracks.asSequence() }.firstOrNull { it.id == mediaId }
            ?: repository.history.value.firstOrNull { it.track.id == mediaId }?.track
            ?: title?.takeIf { it.isNotBlank() }?.let { nonBlankTitle ->
                Track(
                    id = mediaId,
                    title = nonBlankTitle,
                    artist = artist.orEmpty(),
                    album = album.orEmpty(),
                    durationSeconds = (durationMs / 1000L).toInt().coerceAtLeast(1),
                    artworkType = "online",
                    artworkUri = artworkUri.orEmpty()
                )
            }
            ?: return
        val nextTrack = repository.hydrateDownloadedTrack(resolvedRaw).let { hydrated ->
            if (repository.isFavorite(hydrated) && !hydrated.isFavorite) hydrated.copy(isFavorite = true) else hydrated
        }

        val currentActive = _currentTrack.value
        if (currentActive?.id == nextTrack.id) {
            val updatedMeta = currentActive.copy(
                title = currentActive.title.ifBlank { nextTrack.title },
                artist = currentActive.artist.ifBlank { nextTrack.artist },
                album = currentActive.album.ifBlank { nextTrack.album },
                artworkUri = currentActive.artworkUri.ifBlank { nextTrack.artworkUri },
                durationSeconds = if (durationMs > 0L) (durationMs / 1000L).toInt().coerceAtLeast(1) else currentActive.durationSeconds
            )
            if (updatedMeta != currentActive) {
                _currentTrack.value = updatedMeta
            }
            if (durationMs > 0L) {
                _durationMs.value = durationMs
            }
            return
        }
        _currentTrack.value = nextTrack
        _qualifiedTrackIdForSession = null
        _currentPositionMs.value = 0L
        _durationMs.value = if (durationMs > 0L) durationMs else nextTrack.durationSeconds * 1000L
        if (!_isExplicitlyPausedOrStopped.value) {
            _isPlaying.value = true
        }
        repository.recordHistory(nextTrack)
        repository.setLastPlayedTrackId(nextTrack.id)
    }

    /**
     * Update metadata for an existing track across current track and play queue.
     * Called when AI metadata corrections or artwork updates are approved.
     */
    fun updateTrackMetadata(correctedTrack: Track) {
        if (_currentTrack.value?.id == correctedTrack.id) {
            _currentTrack.value = correctedTrack
        }
        _queue.value = _queue.value.map { if (it.id == correctedTrack.id) correctedTrack else it }
    }

    /**
     * Restore last-played track and library queue as soon as cached or scanned tracks arrive.
     */
    fun restoreInitialTrackIfUnset(track: Track?, tracks: List<Track>) {
        if (_isDismissed.value) return
        if (tracks.isNotEmpty() && _queue.value.isEmpty()) {
            _queue.value = tracks
        }
        if (track != null && _currentTrack.value == null) {
            _currentTrack.value = track
            _durationMs.value = track.durationSeconds * 1000L
        }
    }

    /**
     * Restores persisted track, queue, seek position, shuffle, and repeat flags on startup
     * without triggering unintended auto-playback.
     */
    fun syncPersistedSession(
        lastTrack: Track?,
        queueTracks: List<Track>,
        positionMs: Long,
        shuffleEnabled: Boolean,
        repeatModeValue: Int
    ) {
        _isExplicitlyPausedOrStopped.value = true
        _isPlaying.value = false
        if (lastTrack != null) {
            _isDismissed.value = false
        }
        if (queueTracks.isNotEmpty()) {
            _queue.value = queueTracks.distinctBy { it.id }
        }
        if (lastTrack != null) {
            _currentTrack.value = lastTrack
            val durMs = (lastTrack.durationSeconds * 1000L).coerceAtLeast(positionMs)
            _durationMs.value = durMs
            _currentPositionMs.value = positionMs.coerceIn(0L, durMs)
        }
        _isShuffle.value = shuffleEnabled
        _repeatMode.value = repeatModeValue.coerceIn(0, 2)
    }

    /**
     * Synchronize favorite star status immediately across current playing track and active queue.
     */
    fun updateTrackFavorite(trackId: String, isFavorite: Boolean) {
        if (_currentTrack.value?.id == trackId) {
            _currentTrack.value = _currentTrack.value?.copy(isFavorite = isFavorite)
        }
        _queue.value = _queue.value.map { if (it.id == trackId) it.copy(isFavorite = isFavorite) else it }
    }

    fun syncFavoritesSet(
        expandedFavIds: Set<String>,
        variantsResolver: (String, String) -> Set<String>
    ) {
        _currentTrack.value?.let { cur ->
            val fav = variantsResolver(cur.id, cur.contentUri).any { it in expandedFavIds }
            if (cur.isFavorite != fav) {
                _currentTrack.value = cur.copy(isFavorite = fav)
            }
        }
        if (_queue.value.isNotEmpty()) {
            _queue.value = _queue.value.map { item ->
                val fav = variantsResolver(item.id, item.contentUri).any { it in expandedFavIds }
                if (item.isFavorite != fav) item.copy(isFavorite = fav) else item
            }
        }
    }

    private fun startPositionTickerIfNeeded() {
        progressJob?.cancel()
        progressJob = null
        // On Android (nativeDelegate != null), ExoPlayer drives real audio position and completion.
        // Do NOT run a parallel synthetic timer that could drift and trigger playNext() while paused!
        if (nativeDelegate != null) return
        if (_isExplicitlyPausedOrStopped.value || !_isPlaying.value) return

        progressJob = scope.launch {
            while (isActive && _isPlaying.value && !_isExplicitlyPausedOrStopped.value) {
                delay(500)
                if (_isExplicitlyPausedOrStopped.value || !_isPlaying.value) break
                val newPos = _currentPositionMs.value + 500
                if (newPos >= _durationMs.value) {
                    when (_repeatMode.value) {
                        1 -> seekTo(0L) // Repeat One
                        2 -> playNextInternal(userInitiated = false)  // Repeat All
                        else -> {
                            val q = _queue.value
                            val currentIndex = q.indexOfFirst { it.id == _currentTrack.value?.id }
                            if (currentIndex < q.lastIndex) {
                                playNextInternal(userInitiated = false)
                            } else {
                                _isExplicitlyPausedOrStopped.value = true
                                _isPlaying.value = false
                                _currentPositionMs.value = _durationMs.value
                            }
                        }
                    }
                } else {
                    _currentPositionMs.value = newPos
                }
            }
        }
    }

    companion object {
        val instance by lazy { EchoPlaybackManager() }
    }
}
