package com.echo.musicplayer.ui.components

import android.net.Uri
import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.annotation.OptIn
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.RawResourceDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.echo.musicplayer.R
import kotlinx.coroutines.delay

@OptIn(UnstableApi::class)
@Composable
actual fun PlatformLoadingVideoAnimation(
    tintFallback: Color,
    modifier: Modifier
) {
    val context = LocalContext.current.applicationContext
    val lifecycleOwner = LocalLifecycleOwner.current
    val playerViewHolder = remember { arrayOfNulls<PlayerView>(1) }
    var playbackFailed by remember { mutableStateOf(false) }

    val animUri = remember(context.packageName) {
        Uri.parse("android.resource://${context.packageName}/${R.raw.cd_loading_anim}")
    }

    if (playbackFailed) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(
                color = tintFallback,
                strokeWidth = 2.4.dp,
                modifier = Modifier.size(22.dp)
            )
        }
        return
    }

    val loopPlayer = remember(animUri) {
        val trackSelector = DefaultTrackSelector(context).apply {
            parameters = buildUponParameters()
                .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, true)
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                .build()
        }
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(800, 3_500, 150, 300)
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()

        ExoPlayer.Builder(context)
            .setTrackSelector(trackSelector)
            .setLoadControl(loadControl)
            .setAudioAttributes(AudioAttributes.DEFAULT, /* handleAudioFocus = */ false)
            .setVideoScalingMode(C.VIDEO_SCALING_MODE_SCALE_TO_FIT)
            .build()
            .apply {
                volume = 0f
                repeatMode = Player.REPEAT_MODE_ALL
                playWhenReady = true
            }
    }

    DisposableEffect(loopPlayer, animUri, lifecycleOwner) {
        val listener = object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                runCatching { loopPlayer.pause() }
                playbackFailed = true
            }
        }
        loopPlayer.addListener(listener)
        if (loopPlayer.playbackState == Player.STATE_IDLE) {
            runCatching {
                loopPlayer.setMediaItem(MediaItem.fromUri(animUri))
                loopPlayer.prepare()
                loopPlayer.playWhenReady = true
            }.onFailure {
                playbackFailed = true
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
            loopPlayer.removeListener(listener)
            runCatching {
                playerViewHolder[0]?.onPause()
                playerViewHolder[0]?.player = null
                loopPlayer.clearVideoSurface()
                loopPlayer.release()
            }
            playerViewHolder[0] = null
        }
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
                setBackgroundColor(android.graphics.Color.BLACK)
                useController = false
                setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
                setShutterBackgroundColor(android.graphics.Color.BLACK)
                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                player = loopPlayer
                onResume()
            }.also { playerViewHolder[0] = it }
        },
        update = { view ->
            if (view.player !== loopPlayer) {
                view.player = loopPlayer
            }
            view.setBackgroundColor(android.graphics.Color.BLACK)
            view.useController = false
            view.setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
            view.setShutterBackgroundColor(android.graphics.Color.BLACK)
            view.resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
            playerViewHolder[0] = view
        },
        modifier = modifier
    )
}

@OptIn(UnstableApi::class)
@Composable
actual fun GrapheneIntroVideoOverlay(
    isAppInitialized: Boolean,
    modifier: Modifier,
    onStartExit: () -> Unit,
    onFinished: () -> Unit
) {
    val context = LocalContext.current.applicationContext
    val lifecycleOwner = LocalLifecycleOwner.current
    val playerViewHolder = remember { arrayOfNulls<PlayerView>(1) }
    var isVideoFinished by remember { mutableStateOf(false) }
    var hasPlaybackError by remember { mutableStateOf(false) }
    var isFirstFrameRendered by remember { mutableStateOf(false) }
    var minSettleElapsed by remember { mutableStateOf(false) }
    var isMaxCeilingReached by remember { mutableStateOf(false) }
    var playerReleased by remember { mutableStateOf(false) }

    val introUri = remember {
        RawResourceDataSource.buildRawResourceUri(R.raw.graphene_intro_video)
    }

    val introPlayer = remember(introUri) {
        val trackSelector = DefaultTrackSelector(context).apply {
            parameters = buildUponParameters()
                .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, true)
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                .build()
        }
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                /* minBufferMs = */ 400,
                /* maxBufferMs = */ 1_600,
                /* bufferForPlaybackMs = */ 50,
                /* bufferForPlaybackAfterRebufferMs = */ 100
            )
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()

        ExoPlayer.Builder(context)
            .setTrackSelector(trackSelector)
            .setLoadControl(loadControl)
            .setAudioAttributes(AudioAttributes.DEFAULT, /* handleAudioFocus = */ false)
            .setVideoScalingMode(C.VIDEO_SCALING_MODE_SCALE_TO_FIT)
            .build()
            .apply {
                volume = 0f
                repeatMode = Player.REPEAT_MODE_OFF
                playWhenReady = true
                runCatching {
                    setMediaItem(MediaItem.fromUri(introUri))
                    prepare()
                }.onFailure {
                    hasPlaybackError = true
                    isVideoFinished = true
                }
            }
    }

    fun releaseIntroPlayerImmediately() {
        if (playerReleased) return
        playerReleased = true
        runCatching {
            playerViewHolder[0]?.onPause()
            playerViewHolder[0]?.player = null
            introPlayer.stop()
            introPlayer.clearVideoSurface()
            introPlayer.release()
        }
        playerViewHolder[0] = null
    }

    // Cap overlay duration strictly to ~900ms visual settle / ~1400ms max ceiling once ready (never 8s)
    LaunchedEffect(introPlayer) {
        delay(900L)
        minSettleElapsed = true
        delay(500L)
        isMaxCeilingReached = true
    }

    DisposableEffect(introPlayer, lifecycleOwner) {
        val listener = object : Player.Listener {
            override fun onRenderedFirstFrame() {
                isFirstFrameRendered = true
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED) {
                    isVideoFinished = true
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                runCatching { introPlayer.pause() }
                hasPlaybackError = true
                isVideoFinished = true
            }
        }
        introPlayer.addListener(listener)

        val lifecycleObserver = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> {
                    runCatching {
                        if (!playerReleased) {
                            introPlayer.pause()
                            playerViewHolder[0]?.onPause()
                        }
                    }
                }
                Lifecycle.Event.ON_START, Lifecycle.Event.ON_RESUME -> {
                    runCatching {
                        if (!playerReleased && !isVideoFinished && !hasPlaybackError) {
                            playerViewHolder[0]?.onResume()
                            introPlayer.playWhenReady = true
                            introPlayer.play()
                        }
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(lifecycleObserver)

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(lifecycleObserver)
            introPlayer.removeListener(listener)
            releaseIntroPlayerImmediately()
        }
    }

    val exitEasing = remember { CubicBezierEasing(0.22f, 1f, 0.36f, 1f) }
    var entranceStarted by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { entranceStarted = true }

    val readyToExit = isAppInitialized && (
        minSettleElapsed || isMaxCeilingReached || hasPlaybackError || isVideoFinished
    )
    LaunchedEffect(readyToExit) {
        if (readyToExit) {
            onStartExit()
        }
    }

    val entranceScale by animateFloatAsState(
        targetValue = if (entranceStarted) 1.0f else 0.96f,
        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
        label = "grapheneIntroEntranceScale"
    )
    val entranceAlpha by animateFloatAsState(
        targetValue = if (entranceStarted) 1.0f else 0f,
        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
        label = "grapheneIntroEntranceAlpha"
    )
    val overlayAlpha by animateFloatAsState(
        targetValue = if (readyToExit) 0f else 1f,
        animationSpec = tween(durationMillis = 280, easing = exitEasing),
        label = "grapheneIntroExitAlpha"
    )
    val videoFrameAlpha by animateFloatAsState(
        targetValue = if (isFirstFrameRendered) 1f else 0f,
        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
        label = "grapheneIntroFirstFrameAlpha"
    )
    LaunchedEffect(readyToExit, overlayAlpha) {
        if (readyToExit && overlayAlpha <= 0.01f) {
            onFinished()
            releaseIntroPlayerImmediately()
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer { alpha = overlayAlpha }
            .background(Color.Black),
        contentAlignment = Alignment.Center
    ) {
        // Crisp Frame-0 brand visual shown immediately at 0ms while MediaCodec decodes frame 1
        if (videoFrameAlpha < 0.99f) {
            Column(
                modifier = Modifier.graphicsLayer {
                    val fScale = entranceScale
                    scaleX = fScale
                    scaleY = fScale
                    alpha = (1f - videoFrameAlpha) * entranceAlpha
                },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Canvas(modifier = Modifier.size(96.dp)) {
                    val outerRadius = size.minDimension * 0.45f
                    drawCircle(
                        color = Color.White.copy(alpha = 0.92f),
                        radius = outerRadius,
                        style = Stroke(width = 3.dp.toPx())
                    )
                    drawCircle(
                        color = Color.White.copy(alpha = 0.25f),
                        radius = outerRadius * 0.68f,
                        style = Stroke(width = 1.5.dp.toPx())
                    )
                    drawCircle(
                        color = Color.White.copy(alpha = 0.92f),
                        radius = outerRadius * 0.16f
                    )
                }
                Spacer(modifier = Modifier.height(18.dp))
                Text(
                    text = com.echo.musicplayer.platform.AppBranding.appNameUpper,
                    color = Color(0xFFDAD4D7),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = 4.sp
                )
            }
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
                    setBackgroundColor(android.graphics.Color.TRANSPARENT)
                    useController = false
                    setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
                    setShutterBackgroundColor(android.graphics.Color.TRANSPARENT)
                    setKeepContentOnPlayerReset(true)
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    player = introPlayer
                    onResume()
                }.also { playerViewHolder[0] = it }
            },
            update = { view ->
                if (!playerReleased && view.player !== introPlayer) {
                    view.player = introPlayer
                }
                view.setBackgroundColor(android.graphics.Color.TRANSPARENT)
                view.useController = false
                view.setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
                view.setShutterBackgroundColor(android.graphics.Color.TRANSPARENT)
                view.setKeepContentOnPlayerReset(true)
                view.resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                playerViewHolder[0] = view
            },
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = entranceScale
                    scaleY = entranceScale
                    alpha = videoFrameAlpha
                }
        )
    }
}
