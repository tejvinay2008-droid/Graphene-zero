package com.echo.musicplayer.ui.components

import android.view.LayoutInflater
import android.view.TextureView
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.annotation.OptIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.echo.musicplayer.R
import com.echo.musicplayer.music.playback.GraphenePlaybackService
import com.echo.musicplayer.platform.ActiveVideoTextureSampler

@OptIn(UnstableApi::class)
@Composable
actual fun EchoPlayerVideoSurface(
    modifier: Modifier,
    activeTrackId: String,
    videoInPlayer: Boolean
) {
    val exoPlayer by GraphenePlaybackService.activeExoPlayer.collectAsState()
    val lifecycleOwner = LocalLifecycleOwner.current
    val playerViewHolder = remember { arrayOfNulls<PlayerView>(1) }

    DisposableEffect(lifecycleOwner, videoInPlayer) {
        val observer = LifecycleEventObserver { _, event ->
            val pv = playerViewHolder[0] ?: return@LifecycleEventObserver
            when (event) {
                Lifecycle.Event.ON_STOP -> {
                    runCatching {
                        val tv = pv.videoSurfaceView as? TextureView
                        ActiveVideoTextureSampler.detach(tv)
                        pv.onPause()
                    }
                }
                Lifecycle.Event.ON_START -> {
                    if (videoInPlayer) {
                        runCatching {
                            val tv = pv.videoSurfaceView as? TextureView
                            if (tv != null) {
                                ActiveVideoTextureSampler.attach(tv)
                                pv.player?.setVideoTextureView(tv)
                            }
                            pv.onResume()
                        }
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            runCatching {
                val pv = playerViewHolder[0]
                val boundPlayer = pv?.player
                val tv = pv?.videoSurfaceView as? TextureView
                ActiveVideoTextureSampler.detach(tv)
                pv?.onPause()
                if (tv != null) {
                    boundPlayer?.clearVideoTextureView(tv)
                } else {
                    boundPlayer?.clearVideoSurface()
                }
                pv?.player = null
            }
            playerViewHolder[0] = null
        }
    }

    LaunchedEffect(exoPlayer, activeTrackId, videoInPlayer) {
        val pv = playerViewHolder[0] ?: return@LaunchedEffect
        val player = exoPlayer
        runCatching {
            if (player != null && videoInPlayer) {
                // Re-bind explicitly on player, track, or Audio<->Video toggle so SurfaceTexture never goes stale
                if (pv.player === player) {
                    pv.player = null
                }
                pv.player = player
                pv.useController = false
                pv.setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
                pv.setBackgroundColor(android.graphics.Color.TRANSPARENT)
                pv.setShutterBackgroundColor(android.graphics.Color.TRANSPARENT)
                pv.resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                (pv.videoSurfaceView as? TextureView)?.let { tv ->
                    ActiveVideoTextureSampler.attach(tv)
                    player.setVideoTextureView(tv)
                }
                pv.onResume()
                val hasSelectedVideo = player.currentTracks.groups.any {
                    it.type == C.TRACK_TYPE_VIDEO && it.isSelected
                }
                if (hasSelectedVideo && player.videoSize.width > 0 && player.videoSize.height > 0) {
                    GraphenePlaybackService.syncCurrentVideoSize(player.videoSize)
                }
            }
        }
    }

    AndroidView(
        factory = { ctx ->
            val view = runCatching {
                LayoutInflater.from(ctx).inflate(R.layout.echo_player_video_view, null, false) as PlayerView
            }.getOrElse {
                PlayerView(ctx).apply {
                    useController = false
                    setBackgroundColor(android.graphics.Color.TRANSPARENT)
                    setShutterBackgroundColor(android.graphics.Color.TRANSPARENT)
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                }
            }
            runCatching {
                view.layoutParams = FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                view.useController = false
                view.setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
                view.setBackgroundColor(android.graphics.Color.TRANSPARENT)
                view.setShutterBackgroundColor(android.graphics.Color.TRANSPARENT)
                view.resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                view.player = exoPlayer
                (view.videoSurfaceView as? TextureView)?.let { tv ->
                    ActiveVideoTextureSampler.attach(tv)
                    exoPlayer?.setVideoTextureView(tv)
                }
                exoPlayer?.videoSize?.let { vs ->
                    val hasSelectedVideo = exoPlayer?.currentTracks?.groups?.any {
                        it.type == C.TRACK_TYPE_VIDEO && it.isSelected
                    } == true
                    if (hasSelectedVideo && vs.width > 0 && vs.height > 0) {
                        GraphenePlaybackService.syncCurrentVideoSize(vs)
                    }
                }
                android.util.Log.d(
                    "GrapheneZeroVideo",
                    "EchoPlayerVideoSurface factory bound player=${exoPlayer != null} videoSize=${exoPlayer?.videoSize?.width}x${exoPlayer?.videoSize?.height}"
                )
                view.onResume()
            }
            playerViewHolder[0] = view
            view
        },
        update = { view ->
            runCatching {
                if (view.player !== exoPlayer) {
                    view.player = exoPlayer
                    exoPlayer?.videoSize?.let { GraphenePlaybackService.syncCurrentVideoSize(it) }
                    android.util.Log.d(
                        "GrapheneZeroVideo",
                        "EchoPlayerVideoSurface update bound player=${exoPlayer != null} videoSize=${exoPlayer?.videoSize?.width}x${exoPlayer?.videoSize?.height}"
                    )
                }
                view.useController = false
                view.setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
                view.setBackgroundColor(android.graphics.Color.TRANSPARENT)
                view.setShutterBackgroundColor(android.graphics.Color.TRANSPARENT)
                view.resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                (view.videoSurfaceView as? TextureView)?.let { tv ->
                    ActiveVideoTextureSampler.attach(tv)
                }
            }
            playerViewHolder[0] = view
        },
        modifier = modifier
    )
}

@Composable
actual fun rememberHasActiveVideo(): State<Boolean> {
    return GraphenePlaybackService.hasActiveVideo.collectAsState()
}

@Composable
actual fun rememberIsVideoStreamExpected(): State<Boolean> {
    return GraphenePlaybackService.currentTrackIsVideo.collectAsState()
}

@Composable
actual fun rememberVideoAspectRatio(): State<Float> {
    return GraphenePlaybackService.videoAspectRatio.collectAsState()
}
