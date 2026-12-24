package com.echo.musicplayer.music.playback

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.TextureView
import androidx.annotation.OptIn
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSourceBitmapLoader
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.TransferListener
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.drm.DrmSessionManagerProvider
import androidx.media3.exoplayer.source.CompositeMediaSource
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaPeriod
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.exoplayer.upstream.Allocator
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import androidx.media3.session.CacheBitmapLoader
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.echo.musicplayer.MainActivity
import com.echo.musicplayer.R
import com.echo.musicplayer.audiofx.AtmosSpatialAudioProcessor
import com.echo.musicplayer.audiofx.EightDAudioProcessor
import com.echo.musicplayer.audiofx.LosslessAudioProcessor
import com.echo.musicplayer.audiofx.PlatformAudioEffectManager
import com.echo.musicplayer.core.AppResult
import com.echo.musicplayer.di.GrapheneContainer
import com.echo.musicplayer.model.Track
import com.echo.musicplayer.music.domain.ProviderErrorCategory
import com.echo.musicplayer.music.domain.ProviderSource
import com.echo.musicplayer.music.health.ProviderHealthMonitor
import com.echo.musicplayer.music.providers.ytm.YouTubeMusicCatalogProvider
import com.echo.musicplayer.network.GrapheneOkHttpDataSourceFactory
import com.echo.musicplayer.network.NetworkConfig
import com.echo.musicplayer.playback.EchoPlaybackManager
import com.echo.musicplayer.platform.AppBranding
import com.echo.musicplayer.settings.EchoPreferencesManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.io.IOException
import java.lang.ref.WeakReference
import java.util.concurrent.ConcurrentHashMap

data class ServicePlaybackTelemetry(
    val mediaId: String = "",
    val queueIndex: Int = -1,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val bufferedPositionMs: Long = 0L,
    val durationMs: Long = 0L,
    val lastError: PlaybackException? = null,
    val hasVideoStream: Boolean = false
)

data class ServiceActiveMediaState(
    val mediaId: String = "",
    val queueIndex: Int = -1,
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val artworkUri: String = "",
    val durationMs: Long = 0L,
    val isVideo: Boolean = false
)

/**
 * Unified Media3 [MediaSessionService] for LOCAL, DOWNLOADED, and AUTHORIZED_ONLINE playback.
 *
 * Compliant with Android 8–17 (API 26–37) `mediaPlayback` foreground service rules:
 * - Starts only on explicit user playback initiation (`isExplicitlyPausedOrStopped` guard).
 * - Keeps service alive during transient buffering / network drops up to 10 minutes.
 * - Configures cross-protocol redirects and `GrapheneZero/1.0` User-Agent for online streams.
 * - Uses automatic Media3 audio focus (`USAGE_MEDIA`, `AUDIO_CONTENT_TYPE_MUSIC`) and noisy headset handling.
 * - Scales & caches notification artwork (`<= 512px`) via [CacheBitmapLoader].
 * - Binds ExoPlayer `audioSessionId` safely to the 5-band Graphic Equalizer.
 */
class GraphenePlaybackService : MediaSessionService() {

    private var player: ExoPlayer? = null
    private var mediaSession: MediaSession? = null
    @OptIn(UnstableApi::class)
    private val atmosSpatialAudioProcessor = AtmosSpatialAudioProcessor()
    @OptIn(UnstableApi::class)
    private val eightDAudioProcessor = EightDAudioProcessor()
    @OptIn(UnstableApi::class)
    private val losslessAudioProcessor = LosslessAudioProcessor()

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mainHandler = Handler(Looper.getMainLooper())
    private var preResolveJob: Job? = null
    private var videoToggleJob: Job? = null
    @Volatile
    private var lastPreResolvedAnchorKey: String = ""

    private val transientStopRunnable = Runnable {
        val exo = player ?: return@Runnable
        if (!exo.isPlaying && EchoPlaybackManager.instance.isExplicitlyPausedOrStopped.value) {
            stopSelf()
        }
    }

    private val telemetrySyncRunnable = object : Runnable {
        override fun run() {
            val exo = player ?: return
            if (EchoPlaybackManager.instance.isExplicitlyPausedOrStopped.value) {
                if (exo.playWhenReady || exo.isPlaying) {
                    exo.playWhenReady = false
                    exo.pause()
                }
                _telemetry.value = _telemetry.value.copy(isBuffering = false)
                return
            }

            val buffering = exo.playbackState == Player.STATE_BUFFERING
            val posMs = exo.currentPosition.coerceAtLeast(0L)
            val bufMs = exo.bufferedPosition.coerceAtLeast(posMs)
            val durMs = exo.duration.takeIf { it > 0L } ?: 0L
            val liveMediaItem = exo.currentMediaItem
            val liveMediaId = liveMediaItem?.mediaId.orEmpty()

            _telemetry.value = _telemetry.value.copy(
                mediaId = liveMediaId,
                queueIndex = exo.currentMediaItemIndex,
                isBuffering = buffering,
                positionMs = posMs,
                bufferedPositionMs = bufMs,
                durationMs = durMs
            )

            EchoPlaybackManager.instance.syncNativeProgress(
                positionMs = posMs,
                durationMs = durMs,
                isPlaying = exo.isPlaying
            )
            com.echo.musicplayer.widget.GrapheneWidgetManager.scheduleUpdate(applicationContext)

            // Ensure active track in EchoPlaybackManager stays aligned with ExoPlayer's live MediaItem
            if (liveMediaId.isNotBlank() &&
                liveMediaId != EchoPlaybackManager.instance.currentTrack.value?.id
            ) {
                syncActiveMediaToManager(exo, liveMediaItem, transitionReason = null)
            }

            if (exo.isPlaying || buffering || exo.playWhenReady) {
                mainHandler.postDelayed(this, 350L)
            }
        }
    }

    private fun startTelemetryUpdates() {
        mainHandler.removeCallbacks(telemetrySyncRunnable)
        mainHandler.post(telemetrySyncRunnable)
    }

    private fun stopTelemetryUpdates() {
        mainHandler.removeCallbacks(telemetrySyncRunnable)
    }

    private fun scheduleTransientStopGuard() {
        mainHandler.removeCallbacks(transientStopRunnable)
        mainHandler.postDelayed(transientStopRunnable, TRANSIENT_KEEP_ALIVE_MS)
    }

    private fun cancelTransientStopGuard() {
        mainHandler.removeCallbacks(transientStopRunnable)
    }

    @OptIn(UnstableApi::class)
    override fun onCreate() {
        super.onCreate()
        ensureMediaNotificationChannel()
        runCatching {
            val notifProvider = DefaultMediaNotificationProvider.Builder(this)
                .setChannelId(AppBranding.notificationChannelId)
                .setChannelName(R.string.app_name)
                .build()
            setMediaNotificationProvider(notifProvider)
        }

        com.echo.musicplayer.platform.PlatformStorage.init(applicationContext.filesDir, applicationContext)
        com.echo.musicplayer.platform.PlatformSongStorage.init(applicationContext.filesDir, applicationContext)
        val prefs = EchoPreferencesManager.instance
        prefs.reloadPersistedPreferences()
        PlatformAudioEffectManager.restorePersistedSettings()

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        GrapheneContainer.init(applicationContext)
        com.echo.musicplayer.widget.GrapheneWidgetManager.startObserving(applicationContext)
        val httpFactory = GrapheneOkHttpDataSourceFactory(GrapheneContainer.streamingOkHttpClient)
            .setAllowCrossProtocolRedirects(true)
            .setUserAgent(NetworkConfig.USER_AGENT)
        val baseDataSourceFactory = DefaultDataSource.Factory(this, httpFactory)
        val resolvingDataSourceFactory = DataSource.Factory {
            GrapheneResolvingAudioDataSource(
                appContext = applicationContext,
                fallbackSource = baseDataSourceFactory.createDataSource(),
                onStreamResolved = { mimeType ->
                    val isVideo = mimeType.startsWith("video/", ignoreCase = true)
                    _currentTrackIsVideo.value = isVideo
                    _telemetry.value = _telemetry.value.copy(hasVideoStream = isVideo)
                }
            )
        }
        val losslessPreferred = prefs.losslessAudioEnabled.value
        val trackSelector = DefaultTrackSelector(this).apply {
            parameters = buildUponParameters()
                .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, false)
                .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, false)
                .setMaxVideoSize(1280, 720)
                .setMaxAudioBitrate(if (losslessPreferred) Int.MAX_VALUE else 320_000)
                .setPreferredVideoMimeTypes("video/avc", "video/mp4", "video/webm")
                .let { builder ->
                    if (losslessPreferred) {
                        builder.setPreferredAudioMimeTypes(
                            "audio/flac",
                            "audio/alac",
                            "audio/wav",
                            "audio/x-wav",
                            "audio/mp4",
                            "audio/webm",
                            "audio/mpeg"
                        )
                    } else {
                        builder.setPreferredAudioMimeTypes("audio/mp4", "audio/mpeg", "audio/webm")
                    }
                }
                .build()
        }
        val grapheneMediaSourceFactory = GrapheneMediaSourceFactory(
            appContext = applicationContext,
            baseDataSourceFactory = baseDataSourceFactory,
            fallbackDelegate = DefaultMediaSourceFactory(resolvingDataSourceFactory)
                .setLoadErrorHandlingPolicy(DefaultLoadErrorHandlingPolicy(1)),
            onStreamResolved = { modeKey, isVideo ->
                resolvedVideoByMediaId[modeKey] = isVideo
                mainHandler.post {
                    val activeExo = player
                    val currentKey = activeExo?.currentMediaItem?.let { currentItemModeKey(it) } ?: activeMediaModeKeySnapshot
                    if (currentKey == null || currentKey == modeKey) {
                        _currentTrackIsVideo.value = isVideo
                        runCatching {
                            trackSelector.setParameters(
                                trackSelector.buildUponParameters()
                                    .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, !isVideo)
                            )
                        }
                        if (!isVideo) {
                            _hasActiveVideo.value = false
                            runCatching { activeExo?.clearVideoSurface() }
                        }
                        _telemetry.value = _telemetry.value.copy(hasVideoStream = isVideo)
                        android.util.Log.d(VIDEO_LOG_TAG, "Main thread streamResolved modeKey=$modeKey isVideo=$isVideo")
                    }
                }
            }
        )

        atmosSpatialAudioProcessor.isAtmosEnabled = prefs.dolbyAtmosEnabled.value
        eightDAudioProcessor.isEightDEnabled = prefs.eightDAudioEnabled.value
        losslessAudioProcessor.isLosslessEnabled = prefs.losslessAudioEnabled.value

        val renderersFactory = object : DefaultRenderersFactory(this) {
            override fun buildAudioSink(
                context: android.content.Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): AudioSink {
                return DefaultAudioSink.Builder(context)
                    .setEnableFloatOutput(false)
                    .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                    .setAudioProcessors(
                        arrayOf(
                            losslessAudioProcessor,
                            atmosSpatialAudioProcessor,
                            eightDAudioProcessor
                        )
                    )
                    .build()
            }
        }

        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                /* minBufferMs = */ 15_000,
                /* maxBufferMs = */ 50_000,
                /* bufferForPlaybackMs = */ 500,
                /* bufferForPlaybackAfterRebufferMs = */ 1_000
            )
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()

        val exoPlayer = ExoPlayer.Builder(this, renderersFactory)
            .setTrackSelector(trackSelector)
            .setMediaSourceFactory(grapheneMediaSourceFactory)
            .setLoadControl(loadControl)
            .setAudioAttributes(audioAttributes, /* handleAudioFocus = */ true)
            .setHandleAudioBecomingNoisy(prefs.pauseOnAudioFocusLoss.value)
            .setVideoScalingMode(C.VIDEO_SCALING_MODE_SCALE_TO_FIT)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()
            .apply {
                setPlaybackParameters(PlaybackParameters(prefs.playbackSpeed.value, 1.0f))
                addListener(object : Player.Listener {
                    override fun onVideoSizeChanged(videoSize: VideoSize) {
                        val active = prefs.videoInPlayer.value && videoSize.width > 0 && videoSize.height > 0
                        android.util.Log.d(
                            VIDEO_LOG_TAG,
                            "onVideoSizeChanged(width=${videoSize.width}, height=${videoSize.height}, ratio=${videoSize.pixelWidthHeightRatio}) active=$active"
                        )
                        _hasActiveVideo.value = active
                        _telemetry.value = _telemetry.value.copy(
                            hasVideoStream = prefs.videoInPlayer.value && (active || _currentTrackIsVideo.value)
                        )
                        if (active) {
                            val rawRatio = (videoSize.width.toFloat() * videoSize.pixelWidthHeightRatio) /
                                videoSize.height.toFloat().coerceAtLeast(1f)
                            val clampedRatio = rawRatio.coerceIn(0.5625f, 2.39f)
                            _videoAspectRatio.value = clampedRatio
                            EchoPlaybackManager.instance.updateVideoAspectRatio(clampedRatio)
                        }
                    }

                    override fun onTracksChanged(tracks: Tracks) {
                        var hasVideoGroup = false
                        var hasSelectedVideo = false
                        var isNativeLosslessTrack = false
                        for (group in tracks.groups) {
                            if (group.type == C.TRACK_TYPE_VIDEO) {
                                hasVideoGroup = true
                                if (group.isSelected) {
                                    hasSelectedVideo = true
                                }
                            } else if (group.type == C.TRACK_TYPE_AUDIO && group.isSelected) {
                                for (i in 0 until group.length) {
                                    if (group.isTrackSelected(i)) {
                                        val mime = group.getTrackFormat(i).sampleMimeType?.lowercase().orEmpty()
                                        if (mime.contains("flac") || mime.contains("alac") ||
                                            mime.contains("wav") || mime.contains("raw") ||
                                            mime.contains("aiff")
                                        ) {
                                            isNativeLosslessTrack = true
                                        }
                                    }
                                }
                            }
                        }
                        val currentUriForLossless = player?.currentMediaItem?.localConfiguration?.uri?.toString()?.lowercase().orEmpty()
                        losslessAudioProcessor.isNativeLosslessPassthrough = isNativeLosslessTrack ||
                            currentUriForLossless.endsWith(".flac") ||
                            currentUriForLossless.endsWith(".wav") ||
                            currentUriForLossless.endsWith(".alac") ||
                            currentUriForLossless.endsWith(".aiff")
                        val currentKey = player?.currentMediaItem?.let { currentItemModeKey(it) } ?: activeMediaModeKeySnapshot
                        val currentUriStr = player?.currentMediaItem?.localConfiguration?.uri?.toString().orEmpty()
                        val resolvedKnown = currentKey?.let { resolvedVideoByMediaId[it] }
                        val allowVideo = prefs.videoInPlayer.value
                        android.util.Log.d(
                            VIDEO_LOG_TAG,
                            "onTracksChanged hasVideoGroup=$hasVideoGroup hasSelectedVideo=$hasSelectedVideo groups=${tracks.groups.size} resolvedKnown=$resolvedKnown allowVideo=$allowVideo"
                        )
                        if (allowVideo && hasSelectedVideo) {
                            _currentTrackIsVideo.value = true
                            _hasActiveVideo.value = true
                            _telemetry.value = _telemetry.value.copy(hasVideoStream = true)
                        } else if (allowVideo && hasVideoGroup) {
                            _currentTrackIsVideo.value = true
                            _telemetry.value = _telemetry.value.copy(hasVideoStream = true)
                        } else if (!allowVideo || (tracks.groups.isNotEmpty() &&
                            (resolvedKnown == false || (!currentUriStr.startsWith(GRAPHENE_STREAM_SCHEME) && resolvedKnown != true)))
                        ) {
                            _currentTrackIsVideo.value = false
                            _hasActiveVideo.value = false
                            _telemetry.value = _telemetry.value.copy(hasVideoStream = false)
                        }
                    }

                    override fun onRenderedFirstFrame() {
                        android.util.Log.d(VIDEO_LOG_TAG, "onRenderedFirstFrame() fired for mediaId=${player?.currentMediaItem?.mediaId}")
                        _hasActiveVideo.value = true
                        _telemetry.value = _telemetry.value.copy(hasVideoStream = true, lastError = null)
                    }

                    override fun onAudioSessionIdChanged(audioSessionId: Int) {
                        runCatching {
                            PlatformAudioEffectManager.attachAudioSession(audioSessionId, applicationContext)
                        }
                    }

                    override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                        val exo = player ?: return
                        if (playWhenReady && EchoPlaybackManager.instance.isExplicitlyPausedOrStopped.value) {
                            exo.playWhenReady = false
                            exo.pause()
                            stopTelemetryUpdates()
                            return
                        }
                        if (playWhenReady) {
                            cancelTransientStopGuard()
                            startTelemetryUpdates()
                        } else {
                            stopTelemetryUpdates()
                            if (reason != Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM &&
                                reason != Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_FOCUS_LOSS
                            ) {
                                EchoPlaybackManager.instance.onNativePaused()
                                scheduleTransientStopGuard()
                            } else if (reason == Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_FOCUS_LOSS) {
                                EchoPlaybackManager.instance.onNativePaused()
                            }
                        }
                    }

                    override fun onIsPlayingChanged(isPlaying: Boolean) {
                        val exo = player ?: return
                        if (isPlaying && EchoPlaybackManager.instance.isExplicitlyPausedOrStopped.value) {
                            exo.playWhenReady = false
                            exo.pause()
                            stopTelemetryUpdates()
                            return
                        }
                        if (isPlaying) {
                            _telemetry.value = _telemetry.value.copy(lastError = null, isBuffering = false)
                            cancelTransientStopGuard()
                            runCatching { PlatformAudioEffectManager.attachAudioSession(exo.audioSessionId, applicationContext) }
                            syncActiveMediaToManager(exo, exo.currentMediaItem, transitionReason = null)
                            startTelemetryUpdates()
                        } else {
                            _telemetry.value = _telemetry.value.copy(
                                mediaId = exo.currentMediaItem?.mediaId.orEmpty(),
                                queueIndex = exo.currentMediaItemIndex,
                                isBuffering = exo.playbackState == Player.STATE_BUFFERING,
                                positionMs = exo.currentPosition.coerceAtLeast(0L),
                                bufferedPositionMs = exo.bufferedPosition.coerceAtLeast(0L),
                                durationMs = exo.duration.takeIf { it > 0L } ?: 0L
                            )
                            EchoPlaybackManager.instance.syncNativeProgress(
                                positionMs = exo.currentPosition.coerceAtLeast(0L),
                                durationMs = exo.duration,
                                isPlaying = false
                            )
                            com.echo.musicplayer.widget.GrapheneWidgetManager.scheduleUpdate(applicationContext, forceFull = true)
                            if (exo.playbackState != Player.STATE_BUFFERING) {
                                stopTelemetryUpdates()
                            }
                        }
                    }

                    override fun onTimelineChanged(timeline: Timeline, reason: Int) {
                        val exo = player ?: return
                        syncActiveMediaToManager(exo, exo.currentMediaItem, transitionReason = null)
                    }

                    override fun onEvents(player: Player, events: Player.Events) {
                        if (events.containsAny(
                                Player.EVENT_MEDIA_ITEM_TRANSITION,
                                Player.EVENT_MEDIA_METADATA_CHANGED,
                                Player.EVENT_TIMELINE_CHANGED,
                                Player.EVENT_PLAYBACK_STATE_CHANGED
                            )
                        ) {
                            val liveItem = player.currentMediaItem
                            if (liveItem != null) {
                                syncActiveMediaToManager(
                                    exo = player,
                                    mediaItem = liveItem,
                                    transitionReason = if (events.contains(Player.EVENT_MEDIA_ITEM_TRANSITION)) {
                                        Player.MEDIA_ITEM_TRANSITION_REASON_AUTO
                                    } else null
                                )
                            }
                        }
                    }

                    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                        activeMediaIdSnapshot = mediaItem?.mediaId
                        val uriStr = mediaItem?.localConfiguration?.uri?.toString().orEmpty()
                        val lowerUri = uriStr.lowercase()
                        val parsedVideoFlag = parseGrapheneStreamVideoFlag(uriStr)
                        val modeKey = mediaItem?.let { currentItemModeKey(it) }
                        activeMediaModeKeySnapshot = modeKey
                        if (parsedVideoFlag != null && modeKey != null) {
                            resolvedVideoByMediaId.remove(modeKey)
                        }
                        val hasExplicitMetaVideo = mediaItem?.mediaMetadata?.extras?.containsKey("is_video") == true
                        val metadataVideoFlag = mediaItem?.mediaMetadata?.extras?.getBoolean("is_video", false) == true
                        if (parsedVideoFlag == true || metadataVideoFlag) {
                            parseGrapheneStreamUri(uriStr)?.second?.let { knownVideoTrackIds.add(it) }
                        }
                        val resolvedForId = modeKey?.let { resolvedVideoByMediaId[it] }
                        val isVideoHint = resolvedForId ?: when {
                            parsedVideoFlag != null -> parsedVideoFlag
                            hasExplicitMetaVideo -> metadataVideoFlag
                            prefs.videoInPlayer.value && uriStr.startsWith("graphene-stream://") -> true
                            else -> prefs.videoInPlayer.value && (
                                lowerUri.contains(".mp4") ||
                                    lowerUri.contains(".mkv") ||
                                    lowerUri.contains(".webm") ||
                                    lowerUri.contains("/video/")
                                )
                        }
                        android.util.Log.d(
                            VIDEO_LOG_TAG,
                            "onMediaItemTransition mediaId=${mediaItem?.mediaId} modeKey=$modeKey reason=$reason resolvedKnown=$resolvedForId isVideoHint=$isVideoHint uri=$uriStr"
                        )
                        if (modeKey != null && isVideoHint) {
                            audioFallbackAttemptedForMediaId.remove(modeKey)
                        }
                        _currentTrackIsVideo.value = isVideoHint
                        _hasActiveVideo.value = false
                        _videoAspectRatio.value = 16f / 9f
                        EchoPlaybackManager.instance.resetVideoAspectRatio()
                        _telemetry.value = _telemetry.value.copy(
                            lastError = null,
                            hasVideoStream = isVideoHint
                        )
                        preResolveJob?.cancel()
                        runCatching {
                            trackSelector.setParameters(
                                trackSelector.buildUponParameters()
                                    .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, !isVideoHint)
                            )
                        }
                        if (!isVideoHint) {
                            runCatching { player?.clearVideoSurface() }
                        }
                        // Clean only near-expiry entries; wait until STATE_READY before pre-resolving next tracks
                        parseGrapheneStreamUri(uriStr)?.let { (prov, rawId) ->
                            if (prov == ProviderSource.YOUTUBE_MUSIC) {
                                runCatching {
                                    (GrapheneContainer.musicProviderRegistry.getProvider(prov) as? YouTubeMusicCatalogProvider)
                                        ?.invalidateOtherStreams(rawId)
                                }
                            }
                        }
                        val exo = player ?: return
                        if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO &&
                            EchoPlaybackManager.instance.isExplicitlyPausedOrStopped.value
                        ) {
                            exo.playWhenReady = false
                            exo.pause()
                            stopTelemetryUpdates()
                            return
                        }
                        syncActiveMediaToManager(
                            exo = exo,
                            mediaItem = mediaItem,
                            transitionReason = reason,
                            allowWhenPaused = reason == Player.MEDIA_ITEM_TRANSITION_REASON_SEEK
                        )
                        if (exo.playWhenReady) {
                            startTelemetryUpdates()
                        }
                    }

                    override fun onPlaybackStateChanged(playbackState: Int) {
                        val exo = player ?: return
                        when (playbackState) {
                            Player.STATE_BUFFERING -> {
                                // Keep foreground service alive during transient online buffering
                                cancelTransientStopGuard()
                                _telemetry.value = _telemetry.value.copy(
                                    mediaId = exo.currentMediaItem?.mediaId.orEmpty(),
                                    queueIndex = exo.currentMediaItemIndex,
                                    isBuffering = true,
                                    bufferedPositionMs = exo.bufferedPosition.coerceAtLeast(0L)
                                )
                                startTelemetryUpdates()
                            }
                            Player.STATE_READY -> {
                                cancelTransientStopGuard()
                                runCatching { PlatformAudioEffectManager.attachAudioSession(exo.audioSessionId, applicationContext) }
                                scheduleQueuePreResolution(exo)
                                _telemetry.value = _telemetry.value.copy(
                                    mediaId = exo.currentMediaItem?.mediaId.orEmpty(),
                                    queueIndex = exo.currentMediaItemIndex,
                                    isBuffering = false,
                                    bufferedPositionMs = exo.bufferedPosition.coerceAtLeast(0L),
                                    durationMs = exo.duration.takeIf { it > 0L } ?: 0L,
                                    lastError = null
                                )
                                syncActiveMediaToManager(exo, exo.currentMediaItem, transitionReason = null)
                                val readyParsed = parseGrapheneStreamUri(
                                    exo.currentMediaItem?.localConfiguration?.uri?.toString().orEmpty()
                                )
                                if (readyParsed != null) {
                                    serviceScope.launch(Dispatchers.IO) {
                                        runCatching {
                                            GrapheneContainer.providerHealthMonitor.recordSuccess(
                                                providerId = readyParsed.first.name,
                                                displayName = readyParsed.first.displayName,
                                                operation = "player_ready"
                                            )
                                        }
                                    }
                                }
                            }
                            Player.STATE_ENDED -> {
                                stopTelemetryUpdates()
                                _hasActiveVideo.value = false
                                _telemetry.value = _telemetry.value.copy(isBuffering = false)
                                EchoPlaybackManager.instance.handleNativeTrackEnded()
                                if (EchoPlaybackManager.instance.isExplicitlyPausedOrStopped.value) {
                                    stopSelf()
                                }
                            }
                            Player.STATE_IDLE -> {
                                _telemetry.value = _telemetry.value.copy(isBuffering = false)
                                if (exo.mediaItemCount == 0 && EchoPlaybackManager.instance.isExplicitlyPausedOrStopped.value) {
                                    _hasActiveVideo.value = false
                                    _currentTrackIsVideo.value = false
                                    stopTelemetryUpdates()
                                    cancelTransientStopGuard()
                                    stopSelf()
                                }
                            }
                        }
                    }

                    override fun onPlayerError(error: PlaybackException) {
                        val httpCause = error.cause as? HttpDataSource.InvalidResponseCodeException
                        android.util.Log.e(
                            VIDEO_LOG_TAG,
                            "PlaybackException code=${error.errorCodeName} http=${httpCause?.responseCode} msg=${error.message}",
                            error
                        )
                        val exo = player
                        val item = exo?.currentMediaItem
                        val uriStr = item?.localConfiguration?.uri?.toString().orEmpty()
                        val parsed = parseGrapheneStreamUri(uriStr)
                        val explicitVideoFlag = parseGrapheneStreamVideoFlag(uriStr)
                        val wasVideoAttempt = explicitVideoFlag == true ||
                            _currentTrackIsVideo.value ||
                            (explicitVideoFlag == null && prefs.videoInPlayer.value && parsed != null)
                        val fallbackKey = "${item?.mediaId.orEmpty()}|${parsed?.second.orEmpty()}|v=1"
                        if (exo != null && item != null && parsed != null && wasVideoAttempt &&
                            audioFallbackAttemptedForMediaId.add(fallbackKey)
                        ) {
                            android.util.Log.w(
                                VIDEO_LOG_TAG,
                                "Video PlaybackException recovery: falling back to audio + cover art for ${parsed.second}"
                            )
                            resolvedVideoByMediaId[currentItemModeKey(item)] = false
                            _hasActiveVideo.value = false
                            _currentTrackIsVideo.value = false
                            _telemetry.value = _telemetry.value.copy(hasVideoStream = false)
                            val audioOnlyUri = "$GRAPHENE_STREAM_SCHEME${parsed.first.name}/${parsed.second}?video=0"
                            val audioFallbackItem = item.buildUpon()
                                .setUri(Uri.parse(audioOnlyUri))
                                .build()
                            val resumePos = exo.currentPosition.coerceAtLeast(0L)
                            val shouldPlay = exo.playWhenReady || !EchoPlaybackManager.instance.isExplicitlyPausedOrStopped.value
                            replaceCurrentMediaItemPreservingQueue(exo, audioFallbackItem, resumePos, shouldPlay)
                            return
                        }
                        if (parsed != null && parsed.first == ProviderSource.YOUTUBE_MUSIC) {
                            val ytm = GrapheneContainer.musicProviderRegistry.getProvider(ProviderSource.YOUTUBE_MUSIC)
                                as? YouTubeMusicCatalogProvider
                            ytm?.invalidateCachedStream(parsed.second)
                        }
                        if (parsed != null) {
                            val httpCode = httpCause?.responseCode
                            val errCat = when (httpCode) {
                                401 -> ProviderErrorCategory.Http401
                                403 -> ProviderErrorCategory.Http403
                                404 -> ProviderErrorCategory.Http404
                                410 -> ProviderErrorCategory.ExpiredStreamUrl
                                429 -> ProviderErrorCategory.Http429
                                in 500..599 -> ProviderErrorCategory.Http5xx
                                else -> ProviderErrorCategory.PlaybackError
                            }
                            serviceScope.launch(Dispatchers.IO) {
                                runCatching {
                                    GrapheneContainer.providerHealthMonitor.recordFailure(
                                        providerId = parsed.first.name,
                                        displayName = parsed.first.displayName,
                                        operation = "media3_playback",
                                        category = errCat,
                                        httpStatusCode = httpCode,
                                        rawMessage = error.message
                                    )
                                }
                            }
                        }
                        stopTelemetryUpdates()
                        // Keep service alive up to 10 minutes during network drop recovery
                        scheduleTransientStopGuard()
                        _telemetry.value = _telemetry.value.copy(
                            isBuffering = false,
                            lastError = error
                        )
                    }
                })
            }

        player = exoPlayer
        activePlayerRef = WeakReference(exoPlayer)
        _activeExoPlayer.value = exoPlayer

        val sessionActivityIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val sessionActivityPendingIntent = PendingIntent.getActivity(
            this,
            0,
            sessionActivityIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val bitmapLoader = CacheBitmapLoader(
            DataSourceBitmapLoader(
                DataSourceBitmapLoader.DEFAULT_EXECUTOR_SERVICE.get(),
                baseDataSourceFactory,
                BitmapFactory.Options(),
                256
            )
        )

        runCatching { PlatformAudioEffectManager.attachAudioSession(exoPlayer.audioSessionId, applicationContext) }
        mediaSession = MediaSession.Builder(this, exoPlayer)
            .setId(AppBranding.mediaSessionId)
            .setBitmapLoader(bitmapLoader)
            .setSessionActivity(sessionActivityPendingIntent)
            .setCallback(MediaSessionCallback())
            .build()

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
        serviceScope.launch {
            prefs.dolbyAtmosEnabled.collect { enabled ->
                atmosSpatialAudioProcessor.isAtmosEnabled = enabled
                runCatching { PlatformAudioEffectManager.setSpatialAudioEnabled(enabled) }
            }
        }
        serviceScope.launch {
            prefs.eightDAudioEnabled.collect { enabled ->
                eightDAudioProcessor.isEightDEnabled = enabled
                runCatching { PlatformAudioEffectManager.setEightDAudioEnabled(enabled) }
            }
        }
        serviceScope.launch {
            prefs.losslessAudioEnabled.collect { enabled ->
                losslessAudioProcessor.isLosslessEnabled = enabled
                runCatching { PlatformAudioEffectManager.setLosslessCompressionBypass(enabled) }
                runCatching {
                    trackSelector.setParameters(
                        trackSelector.buildUponParameters()
                            .setMaxAudioBitrate(if (enabled) Int.MAX_VALUE else 320_000)
                            .let { builder ->
                                if (enabled) {
                                    builder.setPreferredAudioMimeTypes(
                                        "audio/flac",
                                        "audio/alac",
                                        "audio/wav",
                                        "audio/x-wav",
                                        "audio/mp4",
                                        "audio/webm",
                                        "audio/mpeg"
                                    )
                                } else {
                                    builder.setPreferredAudioMimeTypes("audio/mp4", "audio/mpeg", "audio/webm")
                                }
                            }
                    )
                }
            }
        }
        serviceScope.launch {
            prefs.videoInPlayer.drop(1).collect { enabled ->
                videoToggleJob?.cancel()
                videoToggleJob = serviceScope.launch {
                    val exo = player ?: return@launch
                    val savedPositionMs = exo.currentPosition.coerceAtLeast(0L)
                    val savedPlayWhenReady = exo.playWhenReady || !EchoPlaybackManager.instance.isExplicitlyPausedOrStopped.value
                    // Always reset hasActiveVideo immediately so the cover art shows cleanly until first frame renders
                    _hasActiveVideo.value = false

                    if (!enabled) {
                        _currentTrackIsVideo.value = false
                        _telemetry.value = _telemetry.value.copy(hasVideoStream = false)
                        runCatching { exo.clearVideoSurface() }
                        runCatching {
                            trackSelector.setParameters(
                                trackSelector.buildUponParameters()
                                    .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, true)
                            )
                        }
                    }

                    val item = exo.currentMediaItem ?: return@launch
                    val activeAppTrackId = EchoPlaybackManager.instance.currentTrack.value?.id
                    if (activeAppTrackId != null &&
                        item.mediaId != activeAppTrackId &&
                        normalizeComparableTrackId(item.mediaId) != normalizeComparableTrackId(activeAppTrackId)
                    ) {
                        // Ignore preference toggles mid-transition to a newly selected track
                        return@launch
                    }

                    val origUri = item.localConfiguration?.uri?.toString().orEmpty()
                    val parsed = parseGrapheneStreamUri(origUri)
                    if (parsed == null) {
                        // Local/downloaded video files: re-bind deterministically on Video turn-on or disable on Audio
                        val lower = origUri.lowercase()
                        val isLocalVideoUri = lower.contains(".mp4") ||
                            lower.contains(".mkv") ||
                            lower.contains(".webm") ||
                            lower.contains("/video/")
                        if (isLocalVideoUri) {
                            runCatching {
                                trackSelector.setParameters(
                                    trackSelector.buildUponParameters()
                                        .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, !enabled)
                                )
                            }
                            _currentTrackIsVideo.value = enabled
                            _telemetry.value = _telemetry.value.copy(hasVideoStream = enabled)
                            if (enabled) {
                                replaceCurrentMediaItemPreservingQueue(exo, item, savedPositionMs, savedPlayWhenReady)
                                attachedTextureViewRef?.get()?.let { tv ->
                                    runCatching { exo.setVideoTextureView(tv) }
                                }
                            } else {
                                _hasActiveVideo.value = false
                                runCatching { exo.clearVideoSurface() }
                            }
                        }
                        return@launch
                    }

                    val currentUriVideoFlag = parseGrapheneStreamVideoFlag(origUri)
                    val currentRawId = parsed.second
                    val itemMarkedAsVideo = item.mediaMetadata.extras?.getBoolean("is_video", false) == true
                    if (!enabled && (currentUriVideoFlag == true || itemMarkedAsVideo || _hasActiveVideo.value)) {
                        knownVideoTrackIds.add(currentRawId)
                    }
                    if (enabled) {
                        _currentTrackIsVideo.value = true
                        _telemetry.value = _telemetry.value.copy(hasVideoStream = true)
                    }

                    val targetRawId = if (enabled) {
                        val alreadyVideo = videoToOriginalAudioId.containsKey(currentRawId) ||
                            itemMarkedAsVideo ||
                            knownVideoTrackIds.contains(currentRawId)
                        val cachedVideoId = audioToOfficialVideoId[currentRawId]
                        when {
                            alreadyVideo -> currentRawId
                            !cachedVideoId.isNullOrBlank() -> cachedVideoId
                            parsed.first == ProviderSource.YOUTUBE_MUSIC -> {
                                val title = item.mediaMetadata.title?.toString().orEmpty()
                                val artist = item.mediaMetadata.artist?.toString().orEmpty()
                                val durationMs = exo.duration.takeIf { it > 0L } ?: 0L
                                val foundId: String? = withContext(Dispatchers.IO) {
                                    withTimeoutOrNull(6_000L) {
                                        resolveOfficialMusicVideoId(
                                            audioRawId = currentRawId,
                                            title = title,
                                            artist = artist,
                                            durationMs = durationMs
                                        )
                                    }
                                }
                                if (prefs.videoInPlayer.value != enabled ||
                                    exo.currentMediaItem?.localConfiguration?.uri?.toString() != origUri
                                ) {
                                    return@launch
                                }
                                if (!foundId.isNullOrBlank() && foundId != currentRawId) {
                                    audioToOfficialVideoId[currentRawId] = foundId
                                    videoToOriginalAudioId[foundId] = currentRawId
                                    foundId
                                } else {
                                    currentRawId
                                }
                            }
                            else -> currentRawId
                        }
                    } else {
                        videoToOriginalAudioId[currentRawId] ?: currentRawId
                    }

                    if (currentUriVideoFlag != enabled || targetRawId != currentRawId) {
                        resolvedVideoByMediaId.remove(currentItemModeKey(item))
                        audioFallbackAttemptedForMediaId.remove("${item.mediaId}|$currentRawId|v=1")
                        audioFallbackAttemptedForMediaId.remove("${item.mediaId}|$targetRawId|v=1")
                        val refreshedUri = if (enabled) {
                            buildGrapheneStreamUri(parsed.first, targetRawId, preferVideo = true)
                        } else {
                            "$GRAPHENE_STREAM_SCHEME${parsed.first.name}/$targetRawId?video=0"
                        }
                        val updatedExtras = android.os.Bundle(item.mediaMetadata.extras ?: android.os.Bundle()).apply {
                            putBoolean("is_video", enabled)
                        }
                        val updatedMeta = item.mediaMetadata.buildUpon()
                            .setExtras(updatedExtras)
                            .build()
                        val updatedItem = item.buildUpon()
                            .setUri(Uri.parse(refreshedUri))
                            .setMediaMetadata(updatedMeta)
                            .build()

                        runCatching {
                            trackSelector.setParameters(
                                trackSelector.buildUponParameters()
                                    .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, !enabled)
                            )
                        }
                        _currentTrackIsVideo.value = enabled
                        _telemetry.value = _telemetry.value.copy(hasVideoStream = enabled)
                        replaceCurrentMediaItemPreservingQueue(exo, updatedItem, savedPositionMs, savedPlayWhenReady)
                    }
                }
            }
        }
    }

    private fun replaceCurrentMediaItemPreservingQueue(
        exo: ExoPlayer,
        updatedItem: MediaItem,
        positionMs: Long,
        playWhenReady: Boolean
    ) {
        val currentIdx = exo.currentMediaItemIndex
        if (exo.mediaItemCount > 1 && currentIdx in 0 until exo.mediaItemCount) {
            exo.replaceMediaItem(currentIdx, updatedItem)
            exo.seekTo(currentIdx, positionMs.coerceAtLeast(0L))
        } else {
            exo.setMediaItem(updatedItem, positionMs.coerceAtLeast(0L))
        }
        exo.prepare()
        exo.playWhenReady = playWhenReady
    }

    private fun normalizeComparableTrackId(id: String): String = id
        .removePrefix("yt_")
        .removePrefix("youtube_music_")
        .removePrefix("dl_youtube_music:")
        .trim()

    private suspend fun resolveOfficialMusicVideoId(
        audioRawId: String,
        title: String,
        artist: String,
        durationMs: Long
    ): String? {
        val cleanTitle = title
            .replace(Regex("""\s*\([^)]*(?:audio|explicit|remaster|feat\.?[^)]*)\)|\s*\[[^\]]*\]""", RegexOption.IGNORE_CASE), "")
            .trim()
            .ifBlank { title.trim() }
        if (cleanTitle.isBlank()) return null
        val cleanArtist = artist.split(",", "&", "•", "·").firstOrNull()?.trim().orEmpty()
        val query = listOf(cleanTitle, cleanArtist).filter { it.isNotBlank() }.joinToString(" ")
        return runCatching {
            GrapheneContainer.init(applicationContext)
            val ytm = GrapheneContainer.musicProviderRegistry.getProvider(ProviderSource.YOUTUBE_MUSIC)
                as? YouTubeMusicCatalogProvider ?: return@runCatching null

            val primaryCandidates = (ytm.searchVideos(query = query, limit = 10, offset = 0)
                as? com.echo.musicplayer.core.AppResult.Success)?.data?.items.orEmpty()
            val boostedCandidates = if (primaryCandidates.none {
                    it.title.contains("official", ignoreCase = true) && it.title.contains("video", ignoreCase = true)
                }
            ) {
                (ytm.searchVideos(query = "$query official music video", limit = 6, offset = 0)
                    as? com.echo.musicplayer.core.AppResult.Success)?.data?.items.orEmpty()
            } else emptyList()

            val candidates = (primaryCandidates + boostedCandidates)
                .filter { it.id.isNotBlank() }
                .distinctBy { it.id }
            if (candidates.isEmpty()) return@runCatching null

            val normCleanTitle = cleanTitle.lowercase().replace(Regex("[^a-z0-9\\s]"), " ").replace(Regex("\\s+"), " ").trim()
            val titleTokens = normCleanTitle
                .split(Regex("\\s+"))
                .filter { it.length >= 2 }
                .toSet()
            val artistTokens = cleanArtist.lowercase()
                .replace(Regex("[^a-z0-9\\s]"), " ")
                .split(Regex("\\s+"))
                .filter { it.length >= 2 }
                .toSet()

            candidates.maxByOrNull { cand ->
                var score = 0
                val lowTitle = cand.title.lowercase()
                val lowArtist = cand.artistName.lowercase()
                val normCandTitle = lowTitle.replace(Regex("[^a-z0-9\\s]"), " ").replace(Regex("\\s+"), " ").trim()
                if (normCandTitle == normCleanTitle) score += 65
                else if (lowTitle.contains(cleanTitle.lowercase())) score += 45
                score += titleTokens.count { tok -> lowTitle.contains(tok) } * 12
                score += artistTokens.count { tok -> lowArtist.contains(tok) || lowTitle.contains(tok) } * 10
                if (lowArtist.contains("vevo") || (!cand.artistId.isNullOrBlank() && lowArtist.contains(cleanArtist.lowercase()))) {
                    score += 32
                }
                if (lowTitle.contains("official music video")) score += 42
                else if (lowTitle.contains("official") && (lowTitle.contains("video") || lowTitle.contains("mv"))) score += 28
                if (lowTitle.contains("4k") || lowTitle.contains("hd")) score += 10

                if (lowArtist.endsWith(" - topic") || lowTitle.contains("provided to youtube") || lowTitle.contains("auto-generated")) {
                    score -= 60
                }
                if (lowTitle.contains("shorts") || lowTitle.contains("reaction") || lowTitle.contains("cover") ||
                    lowTitle.contains("sped up") || lowTitle.contains("slowed") || lowTitle.contains("karaoke")
                ) {
                    score -= 55
                }
                if (cand.durationMs in 1L..29_999L) score -= 50
                if (durationMs > 0L && cand.durationMs > 0L) {
                    val ratio = cand.durationMs.toDouble() / durationMs.toDouble()
                    if (ratio in 0.65..1.55) score += 22 else if (ratio < 0.35 || ratio > 2.2) score -= 35
                }
                if (cand.id != audioRawId) score += 4
                score
            }?.id
        }.getOrNull()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_WIDGET_PLAY_PAUSE) {
            val activeTitle = EchoPlaybackManager.instance.currentTrack.value?.title
                ?.takeIf { it.isNotBlank() && it != "No Track" }
                ?: AppBranding.appName
            promoteForegroundSafely(activeTitle)
            val exo = player
            if (exo != null) {
                if (exo.isPlaying) {
                    EchoPlaybackManager.instance.pause()
                    exo.playWhenReady = false
                    exo.pause()
                } else {
                    if (exo.mediaItemCount == 0) {
                        val track = EchoPlaybackManager.instance.currentTrack.value
                        val queue = EchoPlaybackManager.instance.queue.value.ifEmpty {
                            listOfNotNull(track)
                        }.filter { it.id != "none" }
                        if (track != null && track.id != "none" && queue.isNotEmpty()) {
                            val idx = queue.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
                            exo.setMediaItems(
                                queue.map { buildMediaItem(it) },
                                idx,
                                EchoPlaybackManager.instance.currentPositionMs.value.coerceAtLeast(0L)
                            )
                            exo.prepare()
                        }
                    }
                    EchoPlaybackManager.instance.play()
                    exo.playWhenReady = true
                    exo.play()
                }
            }
            com.echo.musicplayer.widget.GrapheneWidgetManager.scheduleUpdate(applicationContext, forceFull = true)
        }
        return super.onStartCommand(intent, flags, startId)
    }

    private fun ensureMediaNotificationChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        runCatching {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            if (nm.getNotificationChannel(AppBranding.notificationChannelId) == null) {
                val channel = NotificationChannel(
                    AppBranding.notificationChannelId,
                    getString(R.string.app_name),
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Background audio and video playback controls"
                    setShowBadge(false)
                }
                nm.createNotificationChannel(channel)
            }
        }
    }

    private fun promoteForegroundSafely(trackTitle: String) {
        ensureMediaNotificationChannel()
        runCatching {
            val launchIntent = Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            val pi = PendingIntent.getActivity(
                this,
                0,
                launchIntent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            val notification = NotificationCompat.Builder(this, AppBranding.notificationChannelId)
                .setSmallIcon(R.drawable.ic_widget_music_note)
                .setContentTitle(trackTitle)
                .setContentText(getString(R.string.app_name))
                .setContentIntent(pi)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .build()
            val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            } else {
                0
            }
            ServiceCompat.startForeground(this, WIDGET_FGS_NOTIFICATION_ID, notification, fgsType)
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? =
        mediaSession

    private fun scheduleQueuePreResolution(exo: ExoPlayer) {
        val currentIdx = exo.currentMediaItemIndex
        val totalCount = exo.mediaItemCount
        if (currentIdx < 0 || totalCount <= currentIdx + 1) return

        val anchorKey = "${currentIdx}:${totalCount}:${exo.currentMediaItem?.mediaId.orEmpty()}"
        if (anchorKey == lastPreResolvedAnchorKey && preResolveJob?.isActive == true) return
        lastPreResolvedAnchorKey = anchorKey

        val upcomingItems = listOfNotNull(
            exo.getMediaItemAt(currentIdx + 1).takeIf { currentIdx + 1 < totalCount }
        )
        if (upcomingItems.isEmpty()) return

        val defaultPreferVideo = EchoPreferencesManager.instance.videoInPlayer.value
        preResolveJob?.cancel()
        preResolveJob = serviceScope.launch(Dispatchers.IO) {
            // Defer slightly so active ExoPlayer DataSource & WebView never contend during playback startup
            kotlinx.coroutines.delay(1_000L)
            GrapheneContainer.init(applicationContext)
            val ytmProvider = GrapheneContainer.musicProviderRegistry
                .getProvider(ProviderSource.YOUTUBE_MUSIC) as? YouTubeMusicCatalogProvider
                ?: return@launch

            for (item in upcomingItems) {
                val uriStr = item.localConfiguration?.uri?.toString().orEmpty()
                val parsed = parseGrapheneStreamUri(uriStr) ?: continue
                if (parsed.first != ProviderSource.YOUTUBE_MUSIC) continue
                val preferVideo = parseGrapheneStreamVideoFlag(uriStr) ?: defaultPreferVideo
                runCatching {
                    ytmProvider.resolveFreshAudioStream(parsed.second, preferVideo = preferVideo)
                }
            }
        }
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val exo = player
        if (exo == null || !exo.playWhenReady || EchoPlaybackManager.instance.isExplicitlyPausedOrStopped.value) {
            stopTelemetryUpdates()
            cancelTransientStopGuard()
            stopSelf()
        }
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        _hasActiveVideo.value = false
        _currentTrackIsVideo.value = false
        _activeExoPlayer.value = null
        activePlayerRef = null
        serviceScope.cancel()
        stopTelemetryUpdates()
        cancelTransientStopGuard()
        runCatching { PlatformAudioEffectManager.release() }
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
                EchoPlaybackManager.instance.onExternalUserPlay()
            } else if (playerCommand == Player.COMMAND_STOP) {
                EchoPlaybackManager.instance.onNativePaused()
            }
            return super.onPlayerCommandRequest(session, controller, playerCommand)
        }
    }

    companion object {
        const val ACTION_WIDGET_PLAY_PAUSE = "com.echo.musicplayer.action.WIDGET_PLAY_PAUSE"
        private const val WIDGET_FGS_NOTIFICATION_ID = 41092
        private const val TRANSIENT_KEEP_ALIVE_MS = 10L * 60L * 1000L
        private const val VIDEO_LOG_TAG = "GrapheneZeroVideo"
        private val resolvedVideoByMediaId = ConcurrentHashMap<String, Boolean>()
        internal val knownVideoTrackIds = java.util.Collections.synchronizedSet(mutableSetOf<String>())
        private val audioFallbackAttemptedForMediaId = java.util.Collections.synchronizedSet(mutableSetOf<String>())
        @Volatile
        private var activeMediaIdSnapshot: String? = null
        @Volatile
        private var activeMediaModeKeySnapshot: String? = null

        internal fun currentItemModeKey(item: MediaItem): String {
            val uriStr = item.localConfiguration?.uri?.toString().orEmpty()
            val parsedId = parseGrapheneStreamUri(uriStr)?.second ?: item.mediaId
            val flag = parseGrapheneStreamVideoFlag(uriStr)
                ?: (item.mediaMetadata.extras?.getBoolean("is_video", false) == true)
            return "${item.mediaId}|$parsedId|v=${if (flag) 1 else 0}"
        }

        fun syncCurrentVideoSize(videoSize: VideoSize) {
            if (EchoPreferencesManager.instance.videoInPlayer.value &&
                videoSize.width > 0 &&
                videoSize.height > 0
            ) {
                _hasActiveVideo.value = true
                _currentTrackIsVideo.value = true
                val rawRatio = (videoSize.width.toFloat() * videoSize.pixelWidthHeightRatio) /
                    videoSize.height.toFloat().coerceAtLeast(1f)
                val clampedRatio = rawRatio.coerceIn(0.5625f, 2.39f)
                _videoAspectRatio.value = clampedRatio
                EchoPlaybackManager.instance.updateVideoAspectRatio(clampedRatio)
                _telemetry.value = _telemetry.value.copy(hasVideoStream = true)
            }
        }

        fun syncActivePlayerSnapshot() {
            val block = Runnable {
                val exo = activePlayerRef?.get() ?: return@Runnable
                syncActiveMediaToManager(
                    exo = exo,
                    mediaItem = exo.currentMediaItem,
                    transitionReason = null,
                    allowWhenPaused = true
                )
                val posMs = exo.currentPosition.coerceAtLeast(0L)
                val durMs = exo.duration.takeIf { it > 0L } ?: 0L
                val bufMs = exo.bufferedPosition.coerceAtLeast(posMs)
                _telemetry.value = _telemetry.value.copy(
                    mediaId = exo.currentMediaItem?.mediaId.orEmpty(),
                    queueIndex = exo.currentMediaItemIndex,
                    isBuffering = exo.playbackState == Player.STATE_BUFFERING,
                    positionMs = posMs,
                    bufferedPositionMs = bufMs,
                    durationMs = durMs
                )
                EchoPlaybackManager.instance.syncNativeProgress(
                    positionMs = posMs,
                    durationMs = durMs,
                    isPlaying = exo.isPlaying
                )
            }
            if (Looper.myLooper() == Looper.getMainLooper()) {
                block.run()
            } else {
                mainThreadHandler.post(block)
            }
        }

        private fun syncActiveMediaToManager(
            exo: Player,
            mediaItem: MediaItem?,
            transitionReason: Int?,
            allowWhenPaused: Boolean = false
        ) {
            val item = mediaItem ?: exo.currentMediaItem ?: return
            val id = item.mediaId.trim()
            if (id.isEmpty()) return
            val meta = item.mediaMetadata
            val idx = exo.currentMediaItemIndex
            val posMs = exo.currentPosition.coerceAtLeast(0L)
            val durMs = exo.duration.takeIf { it > 0L } ?: 0L
            val bufMs = exo.bufferedPosition.coerceAtLeast(posMs)
            val uriStr = item.localConfiguration?.uri?.toString().orEmpty()
            val isVid = _currentTrackIsVideo.value ||
                (parseGrapheneStreamVideoFlag(uriStr) == true) ||
                (meta.extras?.getBoolean("is_video", false) == true)

            _activeMediaState.value = ServiceActiveMediaState(
                mediaId = id,
                queueIndex = idx,
                title = meta.title?.toString().orEmpty(),
                artist = meta.artist?.toString().orEmpty(),
                album = meta.albumTitle?.toString().orEmpty(),
                artworkUri = meta.artworkUri?.toString().orEmpty(),
                durationMs = durMs,
                isVideo = isVid
            )

            _telemetry.value = _telemetry.value.copy(
                mediaId = id,
                queueIndex = idx,
                positionMs = posMs,
                bufferedPositionMs = bufMs,
                durationMs = durMs.takeIf { it > 0L } ?: _telemetry.value.durationMs
            )

            EchoPlaybackManager.instance.onNativeMediaItemAutoAdvanced(
                mediaId = id,
                isSeekTransition = transitionReason == Player.MEDIA_ITEM_TRANSITION_REASON_SEEK,
                queueIndex = idx,
                title = meta.title?.toString(),
                artist = meta.artist?.toString(),
                album = meta.albumTitle?.toString(),
                artworkUri = meta.artworkUri?.toString(),
                durationMs = durMs,
                allowWhenPaused = allowWhenPaused
            )
        }

        private val _telemetry = MutableStateFlow(ServicePlaybackTelemetry())
        val liveTelemetry: StateFlow<ServicePlaybackTelemetry> = _telemetry.asStateFlow()

        private val _activeMediaState = MutableStateFlow<ServiceActiveMediaState?>(null)
        val activeMediaState: StateFlow<ServiceActiveMediaState?> = _activeMediaState.asStateFlow()

        private val audioToOfficialVideoId = java.util.concurrent.ConcurrentHashMap<String, String>()
        private val videoToOriginalAudioId = java.util.concurrent.ConcurrentHashMap<String, String>()

        fun resolveDownloadTrackIdForMode(rawTrackId: String, preferVideo: Boolean): String {
            val clean = rawTrackId.trim()
            if (clean.isEmpty()) return clean
            return if (preferVideo) {
                audioToOfficialVideoId[clean] ?: clean
            } else {
                videoToOriginalAudioId[clean] ?: clean
            }
        }

        fun clearAudioFallbackForTrack(rawTrackId: String) {
            val clean = rawTrackId.trim()
            if (clean.isEmpty()) return
            audioFallbackAttemptedForMediaId.removeIf { it.contains("|$clean|") }
        }

        private val _hasActiveVideo = MutableStateFlow(false)
        val hasActiveVideo: StateFlow<Boolean> = _hasActiveVideo.asStateFlow()

        private val _currentTrackIsVideo = MutableStateFlow(false)
        val currentTrackIsVideo: StateFlow<Boolean> = _currentTrackIsVideo.asStateFlow()

        private val _activeExoPlayer = MutableStateFlow<ExoPlayer?>(null)
        val activeExoPlayer: StateFlow<ExoPlayer?> = _activeExoPlayer.asStateFlow()

        private val _videoAspectRatio = MutableStateFlow(16f / 9f)
        val videoAspectRatio: StateFlow<Float> = _videoAspectRatio.asStateFlow()

        @Volatile
        private var activePlayerRef: WeakReference<ExoPlayer>? = null

        @Volatile
        private var attachedTextureViewRef: WeakReference<TextureView>? = null

        private val mainThreadHandler = Handler(Looper.getMainLooper())

        fun togglePlayPauseFromWidget(): Boolean {
            val exo = activePlayerRef?.get() ?: return false
            mainThreadHandler.post {
                if (exo.isPlaying) {
                    EchoPlaybackManager.instance.pause()
                    exo.playWhenReady = false
                    exo.pause()
                } else {
                    EchoPlaybackManager.instance.play()
                    exo.playWhenReady = true
                    exo.play()
                }
            }
            return true
        }

        fun attachVideoTextureView(textureView: TextureView?) {
            attachedTextureViewRef = textureView?.let { WeakReference(it) }
            val exo = activePlayerRef?.get() ?: return
            if (Looper.myLooper() == Looper.getMainLooper()) {
                exo.setVideoTextureView(textureView)
            } else {
                mainThreadHandler.post { activePlayerRef?.get()?.setVideoTextureView(textureView) }
            }
        }

        fun detachVideoTextureView(textureView: TextureView?) {
            val current = attachedTextureViewRef?.get()
            if (current == null || current === textureView) {
                attachedTextureViewRef = null
                val exo = activePlayerRef?.get() ?: return
                if (Looper.myLooper() == Looper.getMainLooper()) {
                    exo.clearVideoTextureView(textureView)
                } else {
                    mainThreadHandler.post { activePlayerRef?.get()?.clearVideoTextureView(textureView) }
                }
            }
        }

        fun buildMediaItem(track: Track): MediaItem =
            buildMediaItem(track.toPlayableTrack())

        fun buildMediaItem(track: PlayableTrack): MediaItem {
            val metadata = MediaMetadata.Builder()
                .setTitle(track.title)
                .setArtist(track.artist)
                .setAlbumTitle(track.album)
                .apply {
                    if (track.artworkUrl.isNotBlank()) {
                        setArtworkUri(Uri.parse(track.artworkUrl))
                    }
                    setExtras(
                        Bundle().apply {
                            putBoolean("is_video", track.hasVideoStream || track.isVideoTrack)
                        }
                    )
                }
                .build()

            val rawUri = track.resolvedMediaUri.ifBlank {
                if (track.sourceType == PlayableSourceType.AUTHORIZED_ONLINE &&
                    track.provider != null &&
                    !track.providerTrackId.isNullOrBlank()
                ) {
                    buildGrapheneStreamUri(
                        track.provider,
                        track.providerTrackId,
                        preferVideo = track.hasVideoStream || track.isVideoTrack
                    )
                } else ""
            }
            val mediaUri = when {
                rawUri.startsWith("/") -> Uri.fromFile(File(rawUri))
                rawUri.isNotBlank() -> Uri.parse(rawUri)
                else -> Uri.EMPTY
            }

            val streamModeKey = "${track.providerTrackId ?: track.id}|v=${if (track.hasVideoStream || track.isVideoTrack) 1 else 0}"
            return MediaItem.Builder()
                .setMediaId(track.id)
                .setCustomCacheKey(streamModeKey)
                .setUri(mediaUri)
                .setMediaMetadata(metadata)
                .build()
        }
    }
}

/**
 * Just-in-time Media3 [DataSource] for `graphene-stream://` URIs:
 * - Resolves a fresh `/youtubei/v1/player` stream right before playback starts (never reusing stale search URLs).
 * - Configures the HTTP transport with the exact matching mobile `User-Agent` and omits browser `Referer` headers.
 * - On HTTP 403 or 410, re-queries `/youtubei/v1/player` once and resumes at `dataSpec.position`.
 */
@UnstableApi
private data class KeyedStreamId(
    val provider: ProviderSource,
    val trackId: String,
    val preferVideo: Boolean
)

/**
 * Custom Media3 [MediaSource.Factory] resolving `graphene-stream://` items asynchronously
 * per-MediaItem on IO and building either a single muxed/audio [ProgressiveMediaSource] or
 * a paired video+audio [MergingMediaSource] when YouTube only provides adaptive streams.
 */
@UnstableApi
private class GrapheneMediaSourceFactory(
    private val appContext: android.content.Context,
    private val baseDataSourceFactory: DataSource.Factory,
    private val fallbackDelegate: MediaSource.Factory,
    private val onStreamResolved: (String, Boolean) -> Unit
) : MediaSource.Factory {

    override fun setDrmSessionManagerProvider(drmSessionManagerProvider: DrmSessionManagerProvider): MediaSource.Factory {
        fallbackDelegate.setDrmSessionManagerProvider(drmSessionManagerProvider)
        return this
    }

    override fun setLoadErrorHandlingPolicy(loadErrorHandlingPolicy: LoadErrorHandlingPolicy): MediaSource.Factory {
        fallbackDelegate.setLoadErrorHandlingPolicy(loadErrorHandlingPolicy)
        return this
    }

    override fun getSupportedTypes(): IntArray = fallbackDelegate.supportedTypes

    override fun createMediaSource(mediaItem: MediaItem): MediaSource {
        val uriStr = mediaItem.localConfiguration?.uri?.toString().orEmpty()
        val parsed = parseGrapheneStreamUri(uriStr)
        if (parsed == null) {
            return fallbackDelegate.createMediaSource(mediaItem)
        }
        val explicitVideo = parseGrapheneStreamVideoFlag(uriStr)
        return DeferredGrapheneMediaSource(
            appContext = appContext,
            targetMediaItem = mediaItem,
            providerSource = parsed.first,
            rawTrackId = parsed.second,
            explicitVideoFlag = explicitVideo,
            onStreamResolved = onStreamResolved
        )
    }
}

@UnstableApi
private class DeferredGrapheneMediaSource(
    private val appContext: android.content.Context,
    private val targetMediaItem: MediaItem,
    private val providerSource: ProviderSource,
    private val rawTrackId: String,
    private val explicitVideoFlag: Boolean?,
    private val onStreamResolved: (String, Boolean) -> Unit
) : CompositeMediaSource<Int>() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val streamByKey = ConcurrentHashMap<KeyedStreamId, YouTubeMusicCatalogProvider.ResolvedAudioStream>()
    private var resolveJob: Job? = null
    private var childSource: MediaSource? = null
    @Volatile
    private var resolveFailure: IOException? = null
    @Volatile
    private var isReleased = false

    override fun getMediaItem(): MediaItem = targetMediaItem

    override fun prepareSourceInternal(mediaTransferListener: TransferListener?) {
        super.prepareSourceInternal(mediaTransferListener)
        isReleased = false
        resolveFailure = null
        val playbackLooper = Looper.myLooper() ?: Looper.getMainLooper()
        val playbackHandler = Handler(playbackLooper)

        resolveJob?.cancel()
        resolveJob = scope.launch {
            try {
                val resolved = withTimeout(25_000L) {
                    GrapheneContainer.init(appContext)
                    val provider = GrapheneContainer.musicProviderRegistry.getProvider(providerSource)
                        ?: throw IOException("Provider $providerSource unavailable")
                    val preferVideo = explicitVideoFlag ?: EchoPreferencesManager.instance.videoInPlayer.value
                    val key = KeyedStreamId(providerSource, rawTrackId, preferVideo)

                    val trackTitle = targetMediaItem.mediaMetadata.title?.toString().orEmpty()
                    val trackArtist = targetMediaItem.mediaMetadata.artist?.toString().orEmpty()
                    val resolvedStream = if (provider is YouTubeMusicCatalogProvider) {
                        val res = provider.resolveFreshAudioStream(
                            trackId = rawTrackId,
                            preferVideo = preferVideo,
                            trackTitle = trackTitle,
                            trackArtist = trackArtist
                        )
                        if (res is AppResult.Error) {
                            android.util.Log.e(
                                "GrapheneStreamFix",
                                "DeferredGrapheneMediaSource resolver error for $rawTrackId preferVideo=$preferVideo: ${res.error}"
                            )
                        }
                        res.getOrNull()
                    } else {
                        val direct = provider.resolveStreamUrl(rawTrackId).getOrNull()
                        if (!direct.isNullOrBlank()) {
                            YouTubeMusicCatalogProvider.ResolvedAudioStream(
                                url = direct,
                                userAgent = NetworkConfig.USER_AGENT,
                                mimeType = "audio/mpeg",
                                itag = 0,
                                clientLabel = "direct",
                                videoId = rawTrackId
                            )
                        } else null
                    } ?: run {
                        android.util.Log.e(
                            "GrapheneStreamFix",
                            "DeferredGrapheneMediaSource resolved null stream for $rawTrackId preferVideo=$preferVideo"
                        )
                        throw IOException("Unable to resolve stream URL for $rawTrackId")
                    }
                    val cleanReq = rawTrackId
                        .removePrefix("yt_")
                        .removePrefix("youtube_music_")
                        .removePrefix("dl_youtube_music:")
                        .trim()
                    val isExplicitYtId = Regex("^[A-Za-z0-9_-]{11}$").matches(cleanReq)
                    if (isExplicitYtId &&
                        resolvedStream.videoId.isNotBlank() &&
                        resolvedStream.videoId != cleanReq &&
                        resolvedStream.clientLabel !in setOf("AUDIUS", "JAMENDO", "INTERNET_ARCHIVE")
                    ) {
                        throw IOException("Resolved mismatched videoId=${resolvedStream.videoId} for requested $rawTrackId")
                    }
                    key to resolvedStream
                }
                val (key, resolvedStream) = resolved

                streamByKey.clear()
                streamByKey[key] = resolvedStream

                val resolvedModeKey = GraphenePlaybackService.currentItemModeKey(targetMediaItem)
                val actualIsVideo = key.preferVideo && resolvedStream.isVideoStream
                if (actualIsVideo) {
                    GraphenePlaybackService.knownVideoTrackIds.add(rawTrackId)
                }
                playbackHandler.post {
                    if (isReleased) return@post
                    try {
                        onStreamResolved(resolvedModeKey, actualIsVideo)
                        val child = buildChildMediaSource(key, resolvedStream)
                        childSource = child
                        prepareChildSource(0, child)
                    } catch (prepErr: Throwable) {
                        val ioErr = (prepErr as? IOException)
                            ?: IOException(prepErr.message ?: "Failed preparing child media source", prepErr)
                        android.util.Log.e("GrapheneZeroVideo", "prepareChildSource error for $rawTrackId", ioErr)
                        resolveFailure = ioErr
                    }
                }
            } catch (e: Throwable) {
                val ioErr = (e as? IOException) ?: IOException(e.message ?: "Stream resolution failed", e)
                android.util.Log.e("GrapheneZeroVideo", "DeferredGrapheneMediaSource failure for $rawTrackId: ${ioErr.message}", ioErr)
                android.util.Log.e("GrapheneStreamFix", "DeferredGrapheneMediaSource exception for $rawTrackId: ${ioErr.message}", ioErr)
                resolveFailure = ioErr
                val resolvedModeKey = GraphenePlaybackService.currentItemModeKey(targetMediaItem)
                playbackHandler.post {
                    runCatching { onStreamResolved(resolvedModeKey, false) }
                }
            }
        }
    }

    private fun buildChildMediaSource(
        key: KeyedStreamId,
        resolved: YouTubeMusicCatalogProvider.ResolvedAudioStream
    ): MediaSource {
        val sharedClientHttpFactory = GrapheneOkHttpDataSourceFactory(GrapheneContainer.streamingOkHttpClient)
            .setAllowCrossProtocolRedirects(true)
            .setUserAgent(resolved.userAgent)
        if (resolved.extraHeaders.isNotEmpty()) {
            sharedClientHttpFactory.setDefaultRequestProperties(resolved.extraHeaders)
        }
        val fastErrorPolicy = DefaultLoadErrorHandlingPolicy(1)

        fun makeHttpFactory(isAudioCompanion: Boolean, isMerging: Boolean): DataSource.Factory {
            return DataSource.Factory {
                SingleItemRefreshingHttpDataSource(
                    appContext = appContext,
                    streamKey = key,
                    streamByKey = streamByKey,
                    sharedHttpFactory = sharedClientHttpFactory,
                    sharedUserAgent = resolved.userAgent,
                    sharedExtraHeaders = resolved.extraHeaders,
                    isAudioCompanion = isAudioCompanion,
                    isMergingSource = isMerging,
                    trackTitle = targetMediaItem.mediaMetadata.title?.toString().orEmpty(),
                    trackArtist = targetMediaItem.mediaMetadata.artist?.toString().orEmpty()
                )
            }
        }

        val primaryUrl = resolved.url.trim()
        val parsedPrimaryUri = Uri.parse(primaryUrl)
        if (primaryUrl.isBlank() || (parsedPrimaryUri.scheme != "http" && parsedPrimaryUri.scheme != "https")) {
            throw IOException("Invalid resolved stream URI for ${key.trackId}")
        }

        val companionUrl = resolved.companionAudioUrl?.trim().orEmpty()
        val host = parsedPrimaryUri.host
        if (companionUrl.isNotBlank() && resolved.isVideoStream) {
            val parsedCompanionUri = runCatching { Uri.parse(companionUrl) }.getOrNull()
            if (parsedCompanionUri != null &&
                (parsedCompanionUri.scheme == "http" || parsedCompanionUri.scheme == "https")
            ) {
                try {
                    android.util.Log.d(
                        "GrapheneZeroVideo",
                        "chosenVideoMime=${resolved.mimeType} usedMergingSource=true itag=${resolved.itag} client=${resolved.clientLabel} companionAudioMime=${resolved.companionAudioMimeType} host=$host"
                    )
                    val videoItem = MediaItem.Builder()
                        .setMediaId("${targetMediaItem.mediaId}_video")
                        .setUri(parsedPrimaryUri)
                        .build()
                    val audioItem = MediaItem.Builder()
                        .setMediaId("${targetMediaItem.mediaId}_audio")
                        .setUri(parsedCompanionUri)
                        .build()
                    val videoSrc = ProgressiveMediaSource.Factory(makeHttpFactory(isAudioCompanion = false, isMerging = true))
                        .setLoadErrorHandlingPolicy(fastErrorPolicy)
                        .createMediaSource(videoItem)
                    val audioSrc = ProgressiveMediaSource.Factory(makeHttpFactory(isAudioCompanion = true, isMerging = true))
                        .setLoadErrorHandlingPolicy(fastErrorPolicy)
                        .createMediaSource(audioItem)
                    return MergingMediaSource(
                        /* adjustPeriodTimeOffsets = */ true,
                        /* clipDurations = */ true,
                        videoSrc,
                        audioSrc
                    )
                } catch (mergeErr: Throwable) {
                    android.util.Log.w(
                        "GrapheneZeroVideo",
                        "chosenVideoMime=${resolved.mimeType} usedMergingSource=false MergingMediaSource failed, falling back to companion audio: ${mergeErr.message}"
                    )
                    val fallbackAudioItem = targetMediaItem.buildUpon()
                        .setUri(parsedCompanionUri)
                        .build()
                    return ProgressiveMediaSource.Factory(makeHttpFactory(isAudioCompanion = true, isMerging = false))
                        .setLoadErrorHandlingPolicy(fastErrorPolicy)
                        .createMediaSource(fallbackAudioItem)
                }
            }
        }

        android.util.Log.d(
            "GrapheneZeroVideo",
            "chosenVideoMime=${resolved.mimeType} usedMergingSource=false itag=${resolved.itag} client=${resolved.clientLabel} isVideo=${resolved.isVideoStream} host=$host"
        )
        val resolvedItem = targetMediaItem.buildUpon()
            .setUri(parsedPrimaryUri)
            .build()
        return ProgressiveMediaSource.Factory(makeHttpFactory(isAudioCompanion = false, isMerging = false))
            .setLoadErrorHandlingPolicy(fastErrorPolicy)
            .createMediaSource(resolvedItem)
    }

    override fun maybeThrowSourceInfoRefreshError() {
        resolveFailure?.let { throw it }
        super.maybeThrowSourceInfoRefreshError()
    }

    override fun createPeriod(
        id: MediaSource.MediaPeriodId,
        allocator: Allocator,
        startPositionUs: Long
    ): MediaPeriod {
        val activeChild = childSource ?: throw IOException("Media period requested before child source ready")
        return activeChild.createPeriod(id, allocator, startPositionUs)
    }

    override fun releasePeriod(mediaPeriod: MediaPeriod) {
        childSource?.releasePeriod(mediaPeriod)
    }

    override fun onChildSourceInfoRefreshed(
        childSourceId: Int,
        mediaSource: MediaSource,
        timeline: Timeline
    ) {
        refreshSourceInfo(timeline)
    }

    override fun releaseSourceInternal() {
        isReleased = true
        resolveJob?.cancel()
        resolveJob = null
        childSource = null
        streamByKey.clear()
        resolveFailure = null
        super.releaseSourceInternal()
    }
}

@UnstableApi
private class SingleItemRefreshingHttpDataSource(
    private val appContext: android.content.Context,
    private val streamKey: KeyedStreamId,
    private val streamByKey: ConcurrentHashMap<KeyedStreamId, YouTubeMusicCatalogProvider.ResolvedAudioStream>,
    private val sharedHttpFactory: GrapheneOkHttpDataSourceFactory,
    private val sharedUserAgent: String,
    private val sharedExtraHeaders: Map<String, String>,
    private val isAudioCompanion: Boolean,
    private val isMergingSource: Boolean = false,
    private val trackTitle: String = "",
    private val trackArtist: String = ""
) : DataSource {

    private val transferListeners = mutableListOf<TransferListener>()
    private var delegate: DataSource? = null

    override fun addTransferListener(transferListener: TransferListener) {
        transferListeners.add(transferListener)
        delegate?.addTransferListener(transferListener)
    }

    override fun open(dataSpec: DataSpec): Long {
        var currentEntry = streamByKey[streamKey]
            ?: throw IOException("Missing keyed stream for ${streamKey.trackId}")
        var lastError: Throwable? = null
        for (attempt in 0..1) {
            try {
                return openEntry(dataSpec, currentEntry)
            } catch (err: Throwable) {
                lastError = err
                val httpCode = (err as? HttpDataSource.InvalidResponseCodeException)?.responseCode
                android.util.Log.e(
                    "GrapheneStreamFix",
                    "DataSource.open failed attempt=$attempt trackId=${streamKey.trackId} client=${currentEntry.clientLabel} itag=${currentEntry.itag} httpCode=$httpCode err=${err.message}"
                )
                val isHttpFail = httpCode == 403 || httpCode == 404 || httpCode == 410
                val isNetworkFail = err is HttpDataSource.HttpDataSourceException || err is IOException
                runCatching { delegate?.close() }
                if (isHttpFail) {
                    // Evict rejected/expired CDN stream immediately and track (client, itag) per track on every attempt.
                    streamByKey.remove(streamKey)
                    GrapheneContainer.init(appContext)
                    val rejectedProvider = GrapheneContainer.musicProviderRegistry.getProvider(streamKey.provider)
                    if (rejectedProvider is YouTubeMusicCatalogProvider) {
                        val failedItag = if (isAudioCompanion) 140 else currentEntry.itag
                        rejectedProvider.markClientFailed(streamKey.trackId, currentEntry.clientLabel, failedItag)
                        rejectedProvider.invalidateCachedStream(streamKey.trackId)
                    }
                }
                if ((!isHttpFail && !isNetworkFail) || attempt >= 1) {
                    throw err
                }
                GrapheneContainer.init(appContext)
                val provider = GrapheneContainer.musicProviderRegistry.getProvider(streamKey.provider)
                if (provider !is YouTubeMusicCatalogProvider) throw err
                if (!isHttpFail) {
                    val failedItag = if (isAudioCompanion) 140 else currentEntry.itag
                    provider.markClientFailed(streamKey.trackId, currentEntry.clientLabel, failedItag)
                }
                val refreshed = runBlocking(Dispatchers.IO) {
                    withTimeoutOrNull(8_000L) {
                        // In video mode on HTTP 403/network failure, step down immediately to working audio
                        provider.resolveFreshAudioStream(
                            trackId = streamKey.trackId,
                            preferVideo = false,
                            trackTitle = trackTitle,
                            trackArtist = trackArtist
                        ).getOrNull()
                    }
                }
                if (refreshed == null) {
                    val cat = when (httpCode) {
                        401 -> ProviderErrorCategory.Http401
                        403 -> ProviderErrorCategory.Http403
                        404 -> ProviderErrorCategory.Http404
                        410 -> ProviderErrorCategory.ExpiredStreamUrl
                        429 -> ProviderErrorCategory.Http429
                        in 500..599 -> ProviderErrorCategory.Http5xx
                        else -> ProviderHealthMonitor.classifyThrowable(err).first
                    }
                    runBlocking(Dispatchers.IO) {
                        runCatching {
                            GrapheneContainer.providerHealthMonitor.recordFailure(
                                providerId = streamKey.provider.name,
                                displayName = streamKey.provider.displayName,
                                operation = "datasource_open",
                                category = cat,
                                httpStatusCode = httpCode,
                                rawMessage = err.message,
                                retryCount = attempt + 1
                            )
                        }
                    }
                    throw err
                }
                if (isMergingSource && !refreshed.isVideoStream) {
                    // Signal MergingMediaSource to step down cleanly to audio-only MediaSource
                    throw err
                }
                streamByKey[streamKey] = refreshed
                currentEntry = refreshed
            }
        }
        throw (lastError ?: IOException("Stream open failed for ${streamKey.trackId}"))
    }

    private fun openEntry(
        originalSpec: DataSpec,
        entry: YouTubeMusicCatalogProvider.ResolvedAudioStream
    ): Long {
        val targetUrl = if (isAudioCompanion) {
            entry.companionAudioUrl ?: entry.url
        } else entry.url
        val ua = if (isAudioCompanion) {
            entry.companionAudioUserAgent ?: entry.userAgent
        } else entry.userAgent
        val headers = if (isAudioCompanion) {
            entry.companionAudioHeaders.ifEmpty { entry.extraHeaders }
        } else entry.extraHeaders

        val matchesPrimaryClient = ua == sharedUserAgent && headers == sharedExtraHeaders
        val httpSource = if (matchesPrimaryClient) {
            sharedHttpFactory.createDataSource()
        } else {
            val httpFactory = GrapheneOkHttpDataSourceFactory(GrapheneContainer.streamingOkHttpClient)
                .setAllowCrossProtocolRedirects(true)
                .setUserAgent(ua)
            if (headers.isNotEmpty()) {
                httpFactory.setDefaultRequestProperties(headers)
            }
            httpFactory.createDataSource()
        }
        transferListeners.forEach { httpSource.addTransferListener(it) }
        delegate = httpSource
        val updatedSpec = originalSpec.buildUpon()
            .setUri(Uri.parse(targetUrl))
            .build()
        return httpSource.open(updatedSpec)
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        val active = delegate ?: return C.RESULT_END_OF_INPUT
        return active.read(buffer, offset, length)
    }

    override fun getUri(): Uri? = delegate?.uri

    override fun getResponseHeaders(): Map<String, List<String>> =
        delegate?.responseHeaders ?: emptyMap()

    override fun close() {
        val active = delegate
        delegate = null
        active?.close()
    }
}

/**
 * Fallback keyed DataSource for `graphene-stream://` URIs when invoked directly via `DefaultMediaSourceFactory`.
 */
@UnstableApi
private class GrapheneResolvingAudioDataSource(
    private val appContext: android.content.Context,
    private val fallbackSource: DataSource,
    private val onStreamResolved: (String) -> Unit = {}
) : DataSource {

    private val transferListeners = mutableListOf<TransferListener>()
    private val streamByKey = ConcurrentHashMap<KeyedStreamId, YouTubeMusicCatalogProvider.ResolvedAudioStream>()
    private var activeDelegate: DataSource? = null
    private var activeKey: KeyedStreamId? = null

    override fun addTransferListener(transferListener: TransferListener) {
        transferListeners.add(transferListener)
        fallbackSource.addTransferListener(transferListener)
        activeDelegate?.takeIf { it !== fallbackSource }?.addTransferListener(transferListener)
    }

    override fun open(dataSpec: DataSpec): Long {
        val uriStr = dataSpec.uri.toString()
        val parsed = parseGrapheneStreamUri(uriStr)
        if (parsed == null) {
            activeDelegate = fallbackSource
            return fallbackSource.open(dataSpec)
        }

        val (providerSource, rawTrackId) = parsed
        GrapheneContainer.init(appContext)
        val provider = GrapheneContainer.musicProviderRegistry.getProvider(providerSource)
            ?: throw IOException("Provider $providerSource unavailable")

        val preferVideo = parseGrapheneStreamVideoFlag(uriStr) ?: EchoPreferencesManager.instance.videoInPlayer.value
        val key = KeyedStreamId(providerSource, rawTrackId, preferVideo)

        if (activeKey != key || dataSpec.position == 0L || !streamByKey.containsKey(key)) {
            streamByKey.keys.removeIf { it != key }
            resolveFresh(provider, key)
        }

        var currentStream = streamByKey[key] ?: throw IOException("Unable to resolve stream URL for $rawTrackId")
        for (attempt in 0..2) {
            try {
                return openHttpWithMatchingAgent(dataSpec, currentStream.url, currentStream.userAgent, currentStream.extraHeaders)
            } catch (err: Throwable) {
                val isHttpFail = err is HttpDataSource.InvalidResponseCodeException &&
                    (err.responseCode == 403 || err.responseCode == 404 || err.responseCode == 410)
                val isNetworkFail = err is HttpDataSource.HttpDataSourceException || err is IOException
                runCatching { activeDelegate?.close() }
                if (isHttpFail) {
                    streamByKey.remove(key)
                    (provider as? YouTubeMusicCatalogProvider)?.let { ytm ->
                        ytm.markClientFailed(rawTrackId, currentStream.clientLabel, currentStream.itag)
                        ytm.invalidateCachedStream(rawTrackId)
                    }
                }
                if ((!isHttpFail && !isNetworkFail) || attempt >= 2) {
                    throw err
                }
                if (!isHttpFail) {
                    (provider as? YouTubeMusicCatalogProvider)?.let { ytm ->
                        ytm.markClientFailed(rawTrackId, currentStream.clientLabel, currentStream.itag)
                        ytm.invalidateCachedStream(rawTrackId)
                    }
                }
                val fallbackKey = if (attempt >= 1 && key.preferVideo) {
                    key.copy(preferVideo = false)
                } else {
                    key
                }
                resolveFresh(provider, fallbackKey)
                val refreshed = streamByKey[fallbackKey]
                    ?: throw IOException("Unable to refresh stream URL after failure")
                streamByKey[key] = refreshed
                currentStream = refreshed
            }
        }
        throw IOException("Unable to open stream URL for $rawTrackId")
    }

    private fun resolveFresh(
        provider: com.echo.musicplayer.music.providers.MusicProvider,
        key: KeyedStreamId
    ) {
        val stream = if (provider is YouTubeMusicCatalogProvider) {
            runBlocking(Dispatchers.IO) {
                withTimeoutOrNull(10_000L) {
                    provider.resolveFreshAudioStream(key.trackId, preferVideo = key.preferVideo).getOrNull()
                }
            }
        } else {
            val url = runBlocking(Dispatchers.IO) {
                withTimeoutOrNull(8_000L) { provider.resolveStreamUrl(key.trackId).getOrNull() }
            }
            if (!url.isNullOrBlank()) {
                YouTubeMusicCatalogProvider.ResolvedAudioStream(
                    url = url,
                    userAgent = NetworkConfig.USER_AGENT,
                    mimeType = "audio/mpeg",
                    itag = 0,
                    clientLabel = "direct",
                    videoId = key.trackId
                )
            } else null
        } ?: throw IOException("Unable to resolve stream URL for ${key.trackId}")

        activeKey = key
        streamByKey[key] = stream
        onStreamResolved(stream.mimeType)
    }

    private fun openHttpWithMatchingAgent(
        originalSpec: DataSpec,
        targetUrl: String,
        userAgent: String,
        extraHeaders: Map<String, String>
    ): Long {
        val factory = GrapheneOkHttpDataSourceFactory(GrapheneContainer.streamingOkHttpClient)
            .setAllowCrossProtocolRedirects(true)
            .setUserAgent(userAgent)
        if (extraHeaders.isNotEmpty()) {
            factory.setDefaultRequestProperties(extraHeaders)
        }
        val httpSource = factory.createDataSource()
        transferListeners.forEach { httpSource.addTransferListener(it) }
        activeDelegate = httpSource
        val targetSpec = originalSpec.buildUpon()
            .setUri(Uri.parse(targetUrl))
            .build()
        return httpSource.open(targetSpec)
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        val delegate = activeDelegate ?: return C.RESULT_END_OF_INPUT
        return delegate.read(buffer, offset, length)
    }

    override fun getUri(): Uri? = activeDelegate?.uri

    override fun getResponseHeaders(): Map<String, List<String>> =
        activeDelegate?.responseHeaders ?: emptyMap()

    override fun close() {
        val delegate = activeDelegate
        activeDelegate = null
        delegate?.close()
    }
}
