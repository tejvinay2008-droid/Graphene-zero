package com.echo.musicplayer.playback

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSourceBitmapLoader
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.CacheBitmapLoader
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.echo.musicplayer.MainActivity
import com.echo.musicplayer.R
import com.echo.musicplayer.model.Track
import java.io.File
import com.echo.musicplayer.settings.EchoPreferencesManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * AndroidX Media3 MediaSessionService for background audio playback,
 * notification controls, explicit audio focus handling, and lock screen media info.
 * Enforces [EchoPlaybackManager.isExplicitlyPausedOrStopped] so paused/stopped songs
 * never auto-resume from AUDIOFOCUS_GAIN, delayed timers, or lifecycle events.
 */
class EchoMediaSessionService : MediaSessionService() {

    private var player: ExoPlayer? = null
    private var mediaSession: MediaSession? = null
    private var audioManager: AudioManager? = null
    private var audioFocusRequest: AudioFocusRequest? = null
    private var pausedByTransientFocusLoss = false

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val positionSyncRunnable = object : Runnable {
        override fun run() {
            val exo = player ?: return
            if (EchoPlaybackManager.instance.isExplicitlyPausedOrStopped.value) {
                if (exo.playWhenReady || exo.isPlaying) {
                    exo.playWhenReady = false
                    exo.pause()
                }
                return
            }
            if (exo.isPlaying) {
                EchoPlaybackManager.instance.syncNativeProgress(
                    positionMs = exo.currentPosition,
                    durationMs = exo.duration,
                    isPlaying = true
                )
                mainHandler.postDelayed(this, 400L)
            }
        }
    }

    private val audioFocusListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
        val exo = player ?: return@OnAudioFocusChangeListener
        val pauseOnFocus = EchoPreferencesManager.instance.pauseOnAudioFocusLoss.value
        when (focusChange) {
            AudioManager.AUDIOFOCUS_LOSS -> {
                if (!pauseOnFocus) return@OnAudioFocusChangeListener
                pausedByTransientFocusLoss = false
                EchoPlaybackManager.instance.pause()
                exo.playWhenReady = false
                exo.pause()
                abandonAudioFocus()
            }

            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                if (!pauseOnFocus) return@OnAudioFocusChangeListener
                // Only remember transient interruption if user was actively playing (never if explicitly paused/stopped)
                pausedByTransientFocusLoss =
                    !EchoPlaybackManager.instance.isExplicitlyPausedOrStopped.value &&
                        (exo.playWhenReady || exo.isPlaying)
                exo.playWhenReady = false
                exo.pause()
                EchoPlaybackManager.instance.syncNativeProgress(
                    positionMs = exo.currentPosition,
                    durationMs = exo.duration,
                    isPlaying = false
                )
            }

            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                if (!pauseOnFocus) return@OnAudioFocusChangeListener
                if (!EchoPlaybackManager.instance.isExplicitlyPausedOrStopped.value) {
                    exo.volume = 0.25f
                }
            }

            AudioManager.AUDIOFOCUS_GAIN -> {
                exo.volume = 1.0f
                // STRICT GUARD: Never resume playback after AUDIOFOCUS_GAIN if user paused or stopped!
                if (EchoPlaybackManager.instance.isExplicitlyPausedOrStopped.value || !pausedByTransientFocusLoss) {
                    pausedByTransientFocusLoss = false
                    exo.playWhenReady = false
                    if (exo.isPlaying) exo.pause()
                    return@OnAudioFocusChangeListener
                }
                pausedByTransientFocusLoss = false
                exo.playWhenReady = true
                exo.play()
            }
        }
    }

    private fun startPositionUpdates() {
        mainHandler.removeCallbacks(positionSyncRunnable)
        mainHandler.post(positionSyncRunnable)
    }

    private fun stopPositionUpdates() {
        mainHandler.removeCallbacks(positionSyncRunnable)
    }

    private fun requestAudioFocus(): Boolean {
        val am = audioManager ?: return false
        return try {
            val sysAttrs = android.media.AudioAttributes.Builder()
                .setUsage(android.media.AudioAttributes.USAGE_MEDIA)
                .setContentType(android.media.AudioAttributes.CONTENT_TYPE_MUSIC)
                .build()
            val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(sysAttrs)
                .setOnAudioFocusChangeListener(audioFocusListener, mainHandler)
                .build()
            audioFocusRequest = req
            am.requestAudioFocus(req) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        } catch (_: Throwable) {
            false
        }
    }

    private fun abandonAudioFocus() {
        try {
            audioFocusRequest?.let { req ->
                audioManager?.abandonAudioFocusRequest(req)
            }
        } catch (_: Throwable) {}
        audioFocusRequest = null
    }

    @OptIn(UnstableApi::class)
    override fun onCreate() {
        super.onCreate()
        try {
            val notifProvider = DefaultMediaNotificationProvider.Builder(this)
                .setChannelId(com.echo.musicplayer.platform.AppBranding.notificationChannelId)
                .setChannelName(R.string.app_name)
                .build()
            setMediaNotificationProvider(notifProvider)
        } catch (_: Throwable) {}
        audioManager = getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        com.echo.musicplayer.audiofx.PlatformAudioEffectManager.restorePersistedSettings()

        val audioAttributes = AudioAttributes.Builder()
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .setUsage(C.USAGE_MEDIA)
            .build()

        val prefs = EchoPreferencesManager.instance
        val httpFactory = DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(12_000)
            .setReadTimeoutMs(15_000)
            .setUserAgent(
                "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Mobile Safari/537.36"
            )
        val dataSourceFactory = DefaultDataSource.Factory(this, httpFactory)

        // Explicit audio focus management gives us full control with isExplicitlyPausedOrStopped
        player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
            .setAudioAttributes(audioAttributes, /* handleAudioFocus = */ false)
            .setHandleAudioBecomingNoisy(prefs.pauseOnAudioFocusLoss.value)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()
            .apply {
                setPlaybackParameters(PlaybackParameters(prefs.playbackSpeed.value, 1.0f))
                addListener(object : Player.Listener {
                    override fun onAudioSessionIdChanged(audioSessionId: Int) {
                        com.echo.musicplayer.audiofx.PlatformAudioEffectManager.attachAudioSession(audioSessionId)
                    }

                    override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                        val exo = player ?: return
                        if (playWhenReady) {
                            if (EchoPlaybackManager.instance.isExplicitlyPausedOrStopped.value) {
                                // Block unintended auto-play while explicitly paused/stopped
                                exo.playWhenReady = false
                                exo.pause()
                                stopPositionUpdates()
                                return
                            }
                            pausedByTransientFocusLoss = false
                            if (!requestAudioFocus()) {
                                EchoPlaybackManager.instance.pause()
                                exo.playWhenReady = false
                                exo.pause()
                            }
                        } else {
                            stopPositionUpdates()
                            if (!pausedByTransientFocusLoss) {
                                abandonAudioFocus()
                                if (reason != Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM) {
                                    EchoPlaybackManager.instance.onNativePaused()
                                }
                            }
                        }
                    }

                    override fun onIsPlayingChanged(isPlaying: Boolean) {
                        val exo = player ?: return
                        if (isPlaying && EchoPlaybackManager.instance.isExplicitlyPausedOrStopped.value) {
                            exo.playWhenReady = false
                            exo.pause()
                            stopPositionUpdates()
                            return
                        }
                        if (isPlaying) {
                            com.echo.musicplayer.audiofx.PlatformAudioEffectManager.attachAudioSession(exo.audioSessionId)
                            EchoPlaybackManager.instance.syncNativeProgress(
                                positionMs = exo.currentPosition,
                                durationMs = exo.duration,
                                isPlaying = true
                            )
                            startPositionUpdates()
                        } else {
                            stopPositionUpdates()
                            EchoPlaybackManager.instance.syncNativeProgress(
                                positionMs = exo.currentPosition,
                                durationMs = exo.duration,
                                isPlaying = false
                            )
                        }
                    }

                    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                        val exo = player ?: return
                        if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) {
                            if (EchoPlaybackManager.instance.isExplicitlyPausedOrStopped.value) {
                                exo.playWhenReady = false
                                exo.pause()
                                stopPositionUpdates()
                                return
                            }
                            EchoPlaybackManager.instance.onNativeMediaItemAutoAdvanced(mediaItem?.mediaId)
                        }
                    }

                    override fun onPlaybackStateChanged(playbackState: Int) {
                        val exo = player
                        if (playbackState == Player.STATE_READY && exo != null) {
                            com.echo.musicplayer.audiofx.PlatformAudioEffectManager.attachAudioSession(exo.audioSessionId)
                        } else if (playbackState == Player.STATE_ENDED) {
                            stopPositionUpdates()
                            EchoPlaybackManager.instance.handleNativeTrackEnded()
                        }
                    }
                })
            }

        val sessionActivityIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val sessionActivityPendingIntent = PendingIntent.getActivity(
            this,
            0,
            sessionActivityIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        player?.let { exo ->
            com.echo.musicplayer.audiofx.PlatformAudioEffectManager.attachAudioSession(exo.audioSessionId)
            val bitmapLoader = CacheBitmapLoader(
                DataSourceBitmapLoader(
                    DataSourceBitmapLoader.DEFAULT_EXECUTOR_SERVICE.get(),
                    dataSourceFactory,
                    BitmapFactory.Options(),
                    512
                )
            )
            mediaSession = MediaSession.Builder(this, exo)
                .setId(com.echo.musicplayer.platform.AppBranding.mediaSessionId)
                .setBitmapLoader(bitmapLoader)
                .setSessionActivity(sessionActivityPendingIntent)
                .setCallback(MediaSessionCallback())
                .build()
        }

        serviceScope.launch {
            prefs.playbackSpeed.collect { speed ->
                player?.setPlaybackParameters(PlaybackParameters(speed, 1.0f))
            }
        }
        serviceScope.launch {
            prefs.pauseOnAudioFocusLoss.collect { enabled ->
                player?.setHandleAudioBecomingNoisy(enabled)
            }
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        return mediaSession
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val exo = player
        if (exo == null || !exo.playWhenReady || EchoPlaybackManager.instance.isExplicitlyPausedOrStopped.value) {
            stopPositionUpdates()
            abandonAudioFocus()
            stopSelf()
        }
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        serviceScope.cancel()
        stopPositionUpdates()
        abandonAudioFocus()
        com.echo.musicplayer.audiofx.PlatformAudioEffectManager.release()
        mediaSession?.run {
            player.release()
            release()
            mediaSession = null
        }
        player = null
        super.onDestroy()
    }

    private inner class MediaSessionCallback : MediaSession.Callback {
        override fun onPlayerCommandRequest(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            playerCommand: Int
        ): Int {
            val exo = player
            if (playerCommand == Player.COMMAND_PLAY_PAUSE && exo != null && !exo.playWhenReady) {
                // Explicit user Play action from notification, lock screen, or headset
                EchoPlaybackManager.instance.onExternalUserPlay()
            } else if (playerCommand == Player.COMMAND_STOP) {
                EchoPlaybackManager.instance.onNativePaused()
            }
            return super.onPlayerCommandRequest(session, controller, playerCommand)
        }

        override fun onPlaybackResumption(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo
        ): com.google.common.util.concurrent.ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
            return super.onPlaybackResumption(mediaSession, controller)
        }
    }

    companion object {
        fun buildMediaItem(track: Track): MediaItem {
            val metadata = MediaMetadata.Builder()
                .setTitle(track.title)
                .setArtist(track.artist)
                .setAlbumTitle(track.album)
                .apply {
                    if (track.artworkUri.isNotEmpty()) {
                        setArtworkUri(Uri.parse(track.artworkUri))
                    }
                }
                .build()

            val mediaUri = if (track.contentUri.isNotEmpty()) {
                Uri.parse(track.contentUri)
            } else if (track.filePath.startsWith("/")) {
                Uri.fromFile(File(track.filePath))
            } else {
                Uri.parse(track.filePath)
            }

            return MediaItem.Builder()
                .setMediaId(track.id)
                .setUri(mediaUri)
                .setMediaMetadata(metadata)
                .build()
        }
    }
}
