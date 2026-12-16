package com.echo.musicplayer.ui.image

import android.net.Uri
import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.annotation.OptIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.RawResourceDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.echo.musicplayer.R
import java.io.File

@OptIn(UnstableApi::class)
@Composable
actual fun PlatformVideoCoverSurface(
    videoUri: String,
    contentScale: ContentScale,
    modifier: Modifier,
    onFirstFrameRendered: () -> Unit,
    onVideoRatioResolved: ((Float) -> Unit)?,
    onPlaybackFailed: () -> Unit
) {
    val context = LocalContext.current.applicationContext
    val lifecycleOwner = LocalLifecycleOwner.current
    val playerViewHolder = remember { arrayOfNulls<PlayerView>(1) }
    val currentOnFirstFrame by rememberUpdatedState(onFirstFrameRendered)
    val currentOnVideoRatio by rememberUpdatedState(onVideoRatioResolved)
    val currentOnPlaybackFailed by rememberUpdatedState(onPlaybackFailed)

    val parsedUri = remember(videoUri) {
        when {
            videoUri == PREVIEW_URI_SPATIAL_AUDIO_VIDEO ->
                RawResourceDataSource.buildRawResourceUri(R.raw.spatial_audio_preview)
            videoUri.startsWith("/") -> Uri.fromFile(File(videoUri))
            else -> Uri.parse(videoUri)
        }
    }

    val loopPlayer = remember(videoUri) {
        val trackSelector = DefaultTrackSelector(context).apply {
            parameters = buildUponParameters()
                .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, true)
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                .build()
        }
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(1_200, 4_000, 200, 500)
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()

        ExoPlayer.Builder(context)
            .setTrackSelector(trackSelector)
            .setLoadControl(loadControl)
            // Standalone silent background cover loop: never request audio focus or interrupt music playback
            .setAudioAttributes(AudioAttributes.DEFAULT, /* handleAudioFocus = */ false)
            .setVideoScalingMode(C.VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING)
            .build()
            .apply {
                volume = 0f
                repeatMode = Player.REPEAT_MODE_ALL
                playWhenReady = true
            }
    }

    DisposableEffect(loopPlayer, parsedUri, lifecycleOwner) {
        val playerListener = object : Player.Listener {
            override fun onRenderedFirstFrame() {
                currentOnFirstFrame()
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) {
                    val ratio = (videoSize.width.toFloat() * videoSize.pixelWidthHeightRatio) /
                        videoSize.height.toFloat().coerceAtLeast(1f)
                    currentOnVideoRatio?.invoke(ratio)
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                runCatching { loopPlayer.pause() }
                currentOnPlaybackFailed()
            }
        }
        loopPlayer.addListener(playerListener)
        if (loopPlayer.playbackState == Player.STATE_IDLE) {
            runCatching {
                loopPlayer.setMediaItem(MediaItem.fromUri(parsedUri))
                loopPlayer.prepare()
                loopPlayer.playWhenReady = true
            }.onFailure {
                currentOnPlaybackFailed()
            }
        }

        val lifecycleObserver = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> {
                    runCatching {
                        loopPlayer.pause()
                        playerViewHolder[0]?.onPause()
                    }
                }
                Lifecycle.Event.ON_START, Lifecycle.Event.ON_RESUME -> {
                    runCatching {
                        playerViewHolder[0]?.onResume()
                        loopPlayer.playWhenReady = true
                        loopPlayer.play()
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(lifecycleObserver)

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(lifecycleObserver)
            loopPlayer.removeListener(playerListener)
            runCatching {
                playerViewHolder[0]?.onPause()
                playerViewHolder[0]?.player = null
                loopPlayer.clearVideoSurface()
                loopPlayer.release()
            }
            playerViewHolder[0] = null
        }
    }

    val resizeMode = if (contentScale == ContentScale.Fit || contentScale == ContentScale.Inside) {
        AspectRatioFrameLayout.RESIZE_MODE_FIT
    } else {
        AspectRatioFrameLayout.RESIZE_MODE_ZOOM
    }

    AndroidView(
        factory = { ctx ->
            val view = runCatching {
                LayoutInflater.from(ctx).inflate(R.layout.echo_player_video_view, null, false) as PlayerView
            }.getOrElse {
                PlayerView(ctx)
            }
            view.apply {
                layoutParams = FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                useController = false
                setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
                setShutterBackgroundColor(android.graphics.Color.TRANSPARENT)
                this.resizeMode = resizeMode
                player = loopPlayer
                onResume()
            }.also { playerViewHolder[0] = it }
        },
        update = { view ->
            if (view.player !== loopPlayer) {
                view.player = loopPlayer
            }
            view.useController = false
            view.setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
            view.setShutterBackgroundColor(android.graphics.Color.TRANSPARENT)
            view.resizeMode = resizeMode
            playerViewHolder[0] = view
        },
        modifier = modifier
    )
}
