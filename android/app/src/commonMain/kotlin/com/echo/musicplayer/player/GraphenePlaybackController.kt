package com.echo.musicplayer.player

import com.echo.musicplayer.domain.model.TrackItem
import com.echo.musicplayer.domain.repository.UnifiedLibraryRepository
import com.echo.musicplayer.music.domain.OnlineTrack
import com.echo.musicplayer.music.domain.ProviderSource
import com.echo.musicplayer.music.playback.PlayableTrack
import com.echo.musicplayer.music.playback.PlaybackUiState
import com.echo.musicplayer.music.playback.toPlayableTrack
import kotlinx.coroutines.flow.StateFlow

enum class RepeatModeState {
    OFF,
    ONE,
    ALL
}

data class PlaybackErrorState(
    val trackId: String,
    val message: String,
    val isNetworkError: Boolean = false,
    val retryCount: Int = 0,
    val canRetry: Boolean = true
)

/**
 * Clean Media3 playback facade supporting unified LOCAL, DOWNLOADED, and AUTHORIZED_ONLINE
 * playback, queue management, background MediaSessionService controls, audio focus,
 * repeat/shuffle, seek, buffering progress, network error recovery, and persistence.
 */
interface GraphenePlaybackController {
    val currentTrack: StateFlow<TrackItem?>
    val queue: StateFlow<List<TrackItem>>
    val isPlaying: StateFlow<Boolean>
    val isBuffering: StateFlow<Boolean>
    val positionMs: StateFlow<Long>
    val durationMs: StateFlow<Long>
    val isShuffleEnabled: StateFlow<Boolean>
    val repeatMode: StateFlow<RepeatModeState>
    val playbackError: StateFlow<PlaybackErrorState?>
    val playbackUiState: StateFlow<PlaybackUiState>

    fun cancelPendingResolution() {}
    fun setQueue(tracks: List<TrackItem>) {}
    fun playTrack(track: TrackItem, newQueue: List<TrackItem> = emptyList())
    fun switchVideoMode(
        track: TrackItem,
        enableVideo: Boolean,
        preserveCurrentPosition: Boolean = false
    ) {
        playTrack(track, queue.value)
    }
    fun resolveDownloadTrackIdForPlayerMode(rawTrackId: String, preferVideo: Boolean): String = rawTrackId
    fun fallbackDeletedDownloadToOnline(
        deletedTrackId: String,
        title: String,
        artist: String,
        remoteTrackId: String?,
        provider: ProviderSource?,
        preferVideo: Boolean
    ) {}
    fun playOnlineTrack(track: OnlineTrack, onlineQueue: List<OnlineTrack> = listOf(track))
    fun playPlayableQueue(tracks: List<PlayableTrack>, startIndex: Int = 0)
    fun addToQueue(track: PlayableTrack)
    fun removeFromQueue(trackId: String)
    fun play()
    fun pause()
    fun stop()
    fun dismissAndStop() { stop() }
    fun togglePlayPause()
    fun seekTo(positionMs: Long)
    fun skipToNext()
    fun skipToPrevious()
    fun toggleShuffle()
    fun cycleRepeatMode()
    fun reorderQueue(newQueue: List<TrackItem>)
    fun setPlaybackSpeed(speed: Float)
    fun retryOnError()
    fun clearError()
    fun syncFromActivePlayer() {}
    suspend fun restorePersistedSession(libraryRepository: UnifiedLibraryRepository)
}
