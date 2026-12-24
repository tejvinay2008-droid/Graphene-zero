package com.echo.musicplayer.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.SmartDisplay
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import com.echo.musicplayer.di.GrapheneServices
import com.echo.musicplayer.domain.model.toTrackItem
import com.echo.musicplayer.music.playback.toPlayableTrack
import com.echo.musicplayer.platform.echoFrostBlur
import com.echo.musicplayer.lyrics.model.LrcLine
import com.echo.musicplayer.lyrics.model.TrackLyrics
import com.echo.musicplayer.lyrics.repository.LyricsRepository
import com.echo.musicplayer.model.Track
import kotlinx.coroutines.launch
import com.echo.musicplayer.model.formatSeconds
import com.echo.musicplayer.ui.components.AddToPlaylistSheet
import com.echo.musicplayer.ui.components.AmbientLightStageBackdrop
import com.echo.musicplayer.ui.components.FrostBlurStageBackdrop
import com.echo.musicplayer.ui.components.ResolvedMediaAmbientColors
import com.echo.musicplayer.ui.components.rememberAnimatedMediaAmbientColors
import com.echo.musicplayer.ui.image.ArtworkCache
import com.echo.musicplayer.ui.components.EchoAnimSpecs
import com.echo.musicplayer.ui.components.EchoCircledMoreIcon
import com.echo.musicplayer.ui.components.EchoPauseIcon
import com.echo.musicplayer.ui.components.EchoPlayIcon
import com.echo.musicplayer.ui.components.EchoPlayPauseTransition
import com.echo.musicplayer.ui.components.EchoPlayerIcon
import com.echo.musicplayer.ui.components.EchoPlayerIcons
import com.echo.musicplayer.ui.components.EchoSkipNextIcon
import com.echo.musicplayer.ui.components.EchoSkipPreviousIcon
import com.echo.musicplayer.ui.components.EchoSleepMoonZIcon
import com.echo.musicplayer.ui.components.EchoTrackSwapContent
import com.echo.musicplayer.ui.components.EchoPlayerVideoSurface
import com.echo.musicplayer.ui.components.EqualizerDialog
import com.echo.musicplayer.ui.components.ExplicitBadge
import com.echo.musicplayer.ui.components.GridMeshBackground
import com.echo.musicplayer.ui.components.LocalEchoAdaptiveMetrics
import com.echo.musicplayer.ui.components.LocalGrapheneScale
import com.echo.musicplayer.ui.components.LocalGrapheneWindowInfo
import com.echo.musicplayer.ui.components.ManualLyricsSheet
import com.echo.musicplayer.ui.components.sdp
import com.echo.musicplayer.ui.components.ssp
import com.echo.musicplayer.ui.components.MoreOptionsMenu
import com.echo.musicplayer.ui.components.MusicArtwork
import com.echo.musicplayer.ui.components.SleepTimerDialog
import com.echo.musicplayer.ui.components.SongListItem
import com.echo.musicplayer.ui.components.TrackInfoSheet
import com.echo.musicplayer.ui.components.echoDragReorderItem
import com.echo.musicplayer.ui.components.echoPressScale
import com.echo.musicplayer.ui.components.rememberEchoDragReorderState
import com.echo.musicplayer.ui.components.rememberHasActiveVideo
import com.echo.musicplayer.ui.components.rememberIsVideoStreamExpected
import com.echo.musicplayer.ui.components.rememberVideoAspectRatio
import com.echo.musicplayer.settings.EchoPreferencesManager
import com.echo.musicplayer.settings.PlayerStyleMode
import com.echo.musicplayer.ui.navigation.EchoScreen
import com.echo.musicplayer.ui.theme.EchoBackground
import com.echo.musicplayer.ui.theme.EchoFontFamily
import com.echo.musicplayer.ui.theme.getFontFamilyFor
import com.echo.musicplayer.ui.theme.EchoOriginalBorder
import com.echo.musicplayer.ui.theme.EchoOriginalControlTint
import com.echo.musicplayer.ui.theme.EchoOriginalSurface
import com.echo.musicplayer.ui.theme.EchoOriginalSurfaceVariant
import com.echo.musicplayer.ui.theme.EchoOriginalTextPrimary
import com.echo.musicplayer.ui.theme.EchoOriginalTextSecondary
import com.echo.musicplayer.ui.theme.EchoSurface
import com.echo.musicplayer.ui.theme.EchoSurfaceVariant
import com.echo.musicplayer.ui.theme.EchoTextMuted
import com.echo.musicplayer.ui.theme.EchoTextPrimary
import com.echo.musicplayer.ui.theme.EchoTextSecondary
import com.echo.musicplayer.ui.theme.LocalEchoStrings

/**
 * Presentation view mode of the unified Now Playing Screen.
 */
enum class NowPlayingViewMode {
    NORMAL,
    QUEUE,
    LYRICS
}

@Composable
fun NowPlayingScreen(
    track: Track,
    isPlaying: Boolean,
    progress: Float? = null,
    durationMs: Long? = null,
    currentPositionMs: Long? = null,
    queue: List<Track> = emptyList(),
    isShuffle: Boolean = false,
    repeatMode: Int = 0, // 0 = OFF, 1 = ONE, 2 = ALL
    isFavorite: Boolean = track.isFavorite,
    originatingScreen: EchoScreen = EchoScreen.Home,
    isMenuOpen: Boolean = false,
    onToggleMenu: () -> Unit = {},
    onSearchClick: () -> Unit = {},
    onPlayPauseClick: () -> Unit = {},
    onPreviousClick: () -> Unit = {},
    onNextClick: () -> Unit = {},
    onSeek: (Float) -> Unit = {},
    onToggleShuffle: () -> Unit = {},
    onCycleRepeatMode: () -> Unit = {},
    onToggleFavorite: () -> Unit = {},
    onTrackSelect: (Track) -> Unit = {},
    onCollapseClick: () -> Unit = {},
    onLyricsClick: () -> Unit = {},
    onGoToArtist: () -> Unit = {},
    initialQueueExpanded: Boolean = false,
    initialLyricsExpanded: Boolean = false,
    initialSheet: String? = null,
    modifier: Modifier = Modifier
) {
    val s = LocalEchoStrings.current
    var viewMode by remember {
        mutableStateOf(
            when {
                initialLyricsExpanded -> NowPlayingViewMode.LYRICS
                initialQueueExpanded -> NowPlayingViewMode.QUEUE
                else -> NowPlayingViewMode.NORMAL
            }
        )
    }

    // Mobile Bottom Sheet States
    var showMoreOptions by remember { mutableStateOf(initialSheet == "more") }
    var moreOptionsTargetTrack by remember { mutableStateOf<Track?>(null) }
    var showAddToPlaylist by remember {
        mutableStateOf(
            initialSheet == "playlist" ||
            initialSheet == "create_playlist" ||
            initialSheet == "create_playlist_error"
        )
    }
    var showTrackInfo by remember { mutableStateOf(initialSheet == "info") }
    var showSleepTimer by remember { mutableStateOf(initialSheet == "timer") }
    var showEqualizer by remember { mutableStateOf(false) }
    var showManualLyrics by remember { mutableStateOf(false) }
    var activeSleepMinutes by remember { mutableStateOf<Int?>(null) }

    // Single-finger swipe gesture tracking on player:
    // - Swipe Down: Exit full player back to originating screen
    // Horizontal & Vertical swipe gestures across cover canvas:
    // - Swipe Left (dragged left, swipeAccumulatorX < 0): Next track
    // - Swipe Right (dragged right, swipeAccumulatorX > 0): Previous track
    // - Swipe Up: Open Queue view
    // - Swipe Down: Collapse / exit Player
    val latestOnNext by rememberUpdatedState(onNextClick)
    val latestOnPrevious by rememberUpdatedState(onPreviousClick)
    val latestOnCollapse by rememberUpdatedState(onCollapseClick)
    var swipeAccumulatorX by remember { mutableFloatStateOf(0f) }
    var swipeAccumulatorY by remember { mutableFloatStateOf(0f) }
    val swipeDistanceThreshold = 50f
    val dominanceRatio = 1.25f

    val swipeModifier = Modifier.pointerInput(viewMode) {
        detectDragGestures(
            onDragStart = { _ ->
                swipeAccumulatorX = 0f
                swipeAccumulatorY = 0f
            },
            onDragEnd = {
                val absX = kotlin.math.abs(swipeAccumulatorX)
                val absY = kotlin.math.abs(swipeAccumulatorY)

                if (absX >= swipeDistanceThreshold && absX >= absY * dominanceRatio) {
                    if (swipeAccumulatorX < 0) {
                        // Swipe Left (dragged left) -> Next Track
                        latestOnNext()
                    } else {
                        // Swipe Right (dragged right) -> Previous Track
                        latestOnPrevious()
                    }
                } else if (absY >= swipeDistanceThreshold && absY >= absX * dominanceRatio) {
                    if (swipeAccumulatorY > 0) {
                        // Swipe Down (dragged down) -> Exit player back to previous screen
                        if (viewMode == NowPlayingViewMode.QUEUE || viewMode == NowPlayingViewMode.LYRICS) {
                            viewMode = NowPlayingViewMode.NORMAL
                        } else {
                            latestOnCollapse()
                        }
                    } else {
                        // Swipe Up (dragged up) -> Open Queue view
                        viewMode = NowPlayingViewMode.QUEUE
                    }
                }
                swipeAccumulatorX = 0f
                swipeAccumulatorY = 0f
            },
            onDragCancel = {
                swipeAccumulatorX = 0f
                swipeAccumulatorY = 0f
            },
            onDrag = { change, dragAmount ->
                swipeAccumulatorX += dragAmount.x
                swipeAccumulatorY += dragAmount.y
                val absX = kotlin.math.abs(swipeAccumulatorX)
                val absY = kotlin.math.abs(swipeAccumulatorY)
                if (absX > 30f || absY > 30f) {
                    change.consume()
                }
            }
        )
    }

    // Derive active track from live controller + EchoPlaybackManager state so background auto-advance
    // and ON_RESUME reconciliation immediately rebind title, artist, artwork, lyrics, queue, and scrubber.
    val repo = com.echo.musicplayer.data.MusicRepository.instance
    val allTracks by repo.tracks.collectAsState()
    val favoriteIds by repo.favoriteIds.collectAsState()
    val playbackController = remember { GrapheneServices.activePlaybackController() }
    val controllerCurrentTrackItem by playbackController.currentTrack.collectAsState()
    val controllerQueueItems by playbackController.queue.collectAsState()
    val liveManagerTrack by com.echo.musicplayer.playback.EchoPlaybackManager.instance.currentTrack.collectAsState()
    val uiStateTrack = remember(controllerCurrentTrackItem) {
        controllerCurrentTrackItem?.toLegacyTrack()
    }
    val liveTrack = remember(allTracks, track, liveManagerTrack, uiStateTrack, favoriteIds) {
        val activeBase = when {
            uiStateTrack != null && uiStateTrack.id.isNotBlank() && uiStateTrack.id != "none" -> {
                val mgr = liveManagerTrack?.takeIf { it.id == uiStateTrack.id }
                uiStateTrack.copy(
                    title = uiStateTrack.title.ifBlank { mgr?.title.orEmpty() },
                    artist = uiStateTrack.artist.ifBlank { mgr?.artist.orEmpty() },
                    album = uiStateTrack.album.ifBlank { mgr?.album.orEmpty() },
                    artworkUri = uiStateTrack.artworkUri.ifBlank { mgr?.artworkUri.orEmpty() },
                    durationSeconds = if (uiStateTrack.durationSeconds > 0) uiStateTrack.durationSeconds else (mgr?.durationSeconds ?: 0)
                )
            }
            liveManagerTrack != null && liveManagerTrack!!.id.isNotBlank() && liveManagerTrack!!.id != "none" -> liveManagerTrack!!
            else -> track
        }
        val fromRepo = allTracks.firstOrNull { it.id == activeBase.id }
        val merged = if (fromRepo != null) {
            fromRepo.copy(
                artworkUri = fromRepo.artworkUri.ifBlank { activeBase.artworkUri },
                durationSeconds = if (activeBase.durationSeconds > 0) activeBase.durationSeconds else fromRepo.durationSeconds
            )
        } else {
            activeBase
        }
        merged.copy(isFavorite = repo.isFavorite(merged) || merged.isFavorite)
    }
    val effectiveQueue = remember(controllerQueueItems, queue) {
        if (controllerQueueItems.isNotEmpty()) {
            controllerQueueItems.map { it.toLegacyTrack() }
        } else {
            queue
        }
    }

    val playerStyleMode by EchoPreferencesManager.instance.playerStyleMode.collectAsState()
    val showBackgroundGrid by EchoPreferencesManager.instance.showBackgroundGrid.collectAsState()
    val videoInPlayerGlobal by EchoPreferencesManager.instance.videoInPlayer.collectAsState()
    val hasActiveVideoGlobal by rememberHasActiveVideo()
    val isVideoStreamExpectedGlobal by rememberIsVideoStreamExpected()
    val isLocalVideoGlobal = remember(liveTrack) {
        liveTrack.mimeType.startsWith("video/", ignoreCase = true) ||
            liveTrack.contentUri.endsWith(".mp4", ignoreCase = true) ||
            liveTrack.contentUri.endsWith(".mkv", ignoreCase = true)
    }
    val isVideoActiveGlobal = videoInPlayerGlobal &&
        (hasActiveVideoGlobal || isVideoStreamExpectedGlobal || isLocalVideoGlobal)
    val isAmbientMode = playerStyleMode == PlayerStyleMode.AMBIENT_LIGHT
    val isFrostBlurMode = playerStyleMode == PlayerStyleMode.FROST_BLUR
    val isLightPlayerInk = isAmbientMode || isFrostBlurMode
    val resolvedMediaAmbientColors = if (isLightPlayerInk) {
        rememberAnimatedMediaAmbientColors(
            artworkUri = liveTrack.artworkUri,
            fallbackPrimary = liveTrack.primaryColor,
            fallbackSecondary = liveTrack.secondaryColor,
            isVideoActive = isVideoActiveGlobal && hasActiveVideoGlobal,
            enableLiveVideoSampling = isPlaying && viewMode == NowPlayingViewMode.NORMAL
        )
    } else {
        null
    }
    val playerCardFill = when (playerStyleMode) {
        PlayerStyleMode.CLASSIC_GRID -> EchoOriginalSurface
        PlayerStyleMode.FROST_BLUR -> Color(0xFF2D2328).copy(alpha = 0.54f)
        PlayerStyleMode.AMBIENT_LIGHT -> EchoOriginalSurface
    }
    val playerCardBorder = when (playerStyleMode) {
        PlayerStyleMode.CLASSIC_GRID -> EchoOriginalBorder.copy(alpha = 0.5f)
        PlayerStyleMode.FROST_BLUR -> Color.White.copy(alpha = 0.16f)
        PlayerStyleMode.AMBIENT_LIGHT -> EchoOriginalBorder
    }

    val playerBgInteraction = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                when (playerStyleMode) {
                    PlayerStyleMode.AMBIENT_LIGHT -> Color(0xFF121114)
                    PlayerStyleMode.FROST_BLUR -> Color(0xFF19161B)
                    PlayerStyleMode.CLASSIC_GRID -> EchoBackground
                }
            )
            .clickable(
                interactionSource = playerBgInteraction,
                indication = null,
                onClick = {}
            )
    ) {
        when (playerStyleMode) {
            PlayerStyleMode.CLASSIC_GRID -> {
                // Classic Grid (Default): subtle grid/mesh background when global background grid is enabled
                if (showBackgroundGrid) {
                    GridMeshBackground()
                }
            }
            PlayerStyleMode.FROST_BLUR -> {
                // Frost Blur Mode: soft blurred cover-art/video backdrop behind frosted glass cards
                FrostBlurStageBackdrop(
                    artworkUri = liveTrack.artworkUri,
                    fallbackPrimary = liveTrack.primaryColor,
                    fallbackSecondary = liveTrack.secondaryColor,
                    isVideoActive = isVideoActiveGlobal && hasActiveVideoGlobal,
                    enableLiveVideoSampling = isPlaying && viewMode == NowPlayingViewMode.NORMAL,
                    blurRadiusPx = 24f,
                    frostedVeilAlpha = 0.14f,
                    modifier = Modifier.fillMaxSize()
                )
            }
            PlayerStyleMode.AMBIENT_LIGHT -> {
                // Ambient Light Mode: diffused artwork/video glow bleeding into dark background
                AmbientLightStageBackdrop(
                    artworkUri = liveTrack.artworkUri,
                    fallbackPrimary = liveTrack.primaryColor,
                    fallbackSecondary = liveTrack.secondaryColor,
                    isVideoActive = isVideoActiveGlobal && hasActiveVideoGlobal,
                    enableLiveVideoSampling = isPlaying && viewMode == NowPlayingViewMode.NORMAL,
                    mediaCenterYFraction = if (viewMode == NowPlayingViewMode.NORMAL) 0.34f else 0.24f,
                    resolvedColors = resolvedMediaAmbientColors,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        val windowInfo = LocalGrapheneWindowInfo.current
        val isCompactHeight = windowInfo.isCompactHeight && !windowInfo.isLandscape

        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Space reserved for the top expanding header with swipe-down detector
            Spacer(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .height(if (isCompactHeight) 56.dp.sdp else 60.dp.sdp)
                    .then(swipeModifier)
            )

            // Center Morph Stage: Pure GPU graphicsLayer cover glide + non-relayout Queue/Lyrics/Player transitions
            PlayerMorphStage(
                viewMode = viewMode,
                track = liveTrack,
                isPlaying = isPlaying,
                overrideProgress = progress,
                overrideDurationMs = durationMs,
                overridePositionMs = currentPositionMs,
                queue = effectiveQueue,
                isFavorite = isFavorite || liveTrack.isFavorite,
                playerStyleMode = playerStyleMode,
                cardFill = playerCardFill,
                cardBorder = playerCardBorder,
                useLightPlayerInk = isLightPlayerInk,
                resolvedAmbientColors = resolvedMediaAmbientColors,
                onToggleFavorite = onToggleFavorite,
                onSeek = onSeek,
                onPlayPauseClick = onPlayPauseClick,
                onPreviousClick = onPreviousClick,
                onNextClick = onNextClick,
                onTrackSelect = onTrackSelect,
                onSleepTimerClick = { showSleepTimer = true },
                onEqualizerClick = { showEqualizer = true },
                onMoreOptionsClick = { showMoreOptions = true },
                onMoreTrackClick = { queueTrack ->
                    moreOptionsTargetTrack = queueTrack
                    showMoreOptions = true
                },
                onReorderQueue = { reorderedQueue ->
                    GrapheneServices.activePlaybackController().reorderQueue(
                        reorderedQueue.map { it.toTrackItem() }
                    )
                },
                onAddLyricsClick = { showManualLyrics = true },
                onGoToArtist = onGoToArtist,
                swipeModifier = swipeModifier,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            )

            // Bottom Action Dock: fixed 0.94f layout with GPU scaleX transition so dock icons never re-layout
            val dockScaleX by animateFloatAsState(
                targetValue = if (viewMode == NowPlayingViewMode.NORMAL) (0.90f / 0.94f) else 1f,
                animationSpec = EchoAnimSpecs.snappyFloatSpring,
                label = "bottomDockScaleX"
            )
            val lyricsActive = viewMode == NowPlayingViewMode.LYRICS
            val queueActive = viewMode == NowPlayingViewMode.QUEUE
            val lyricsTint by animateColorAsState(
                targetValue = if (lyricsActive) Color(0xFFEAE5E7) else Color(0xFFADA5A9),
                animationSpec = tween(durationMillis = 150, easing = FastOutSlowInEasing),
                label = "lyricsTint"
            )
            val queueTint by animateColorAsState(
                targetValue = if (queueActive) Color(0xFFEAE5E7) else Color(0xFFADA5A9),
                animationSpec = tween(durationMillis = 150, easing = FastOutSlowInEasing),
                label = "queueTint"
            )
            val repeatTint by animateColorAsState(
                targetValue = if (repeatMode > 0 || isShuffle) Color(0xFFEAE5E7) else Color(0xFFADA5A9),
                animationSpec = tween(durationMillis = 150, easing = FastOutSlowInEasing),
                label = "repeatTint"
            )
            val lyricsIconScale by animateFloatAsState(
                targetValue = if (lyricsActive) 1.10f else 1f,
                animationSpec = EchoAnimSpecs.snappyMicroSpring,
                label = "lyricsIconScale"
            )
            val queueIconScale by animateFloatAsState(
                targetValue = if (queueActive) 1.10f else 1f,
                animationSpec = EchoAnimSpecs.snappyMicroSpring,
                label = "queueIconScale"
            )
            val repeatActive = repeatMode > 0 || isShuffle
            val repeatIconScale by animateFloatAsState(
                targetValue = if (repeatActive) 1.10f else 1f,
                animationSpec = EchoAnimSpecs.snappyMicroSpring,
                label = "repeatIconScale"
            )
            val addInteraction = remember { MutableInteractionSource() }
            val lyricsInteraction = remember { MutableInteractionSource() }
            val queueInteraction = remember { MutableInteractionSource() }
            val repeatInteraction = remember { MutableInteractionSource() }

            val dockInteraction = remember { MutableInteractionSource() }
            val dockHeight = if (isCompactHeight) 56.dp.sdp else 68.dp.sdp
            val dockRadius = if (isCompactHeight) 22.dp.sdp else 28.dp.sdp
            val dockBtnSize = if (isCompactHeight) 42.dp.sdp else 46.dp.sdp
            val dockIconSize = if (isCompactHeight) 23.dp.sdp else 27.dp.sdp
            Box(
                modifier = Modifier
                    .windowInsetsPadding(
                        WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal)
                    )
                    .widthIn(max = if (windowInfo.isTablet) 600.dp else 580.dp.sdp)
                    .fillMaxWidth(0.94f)
                    .height(dockHeight)
                    .graphicsLayer { scaleX = dockScaleX }
                    .clip(RoundedCornerShape(dockRadius))
                    .background(playerCardFill)
                    .border(1.dp, playerCardBorder, RoundedCornerShape(dockRadius))
                    .clickable(
                        interactionSource = dockInteraction,
                        indication = null,
                        onClick = {}
                    )
                    .padding(horizontal = if (isCompactHeight) 20.dp.sdp else 26.dp.sdp),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // 1. Add to playlist -> Opens AddToPlaylist Bottom Sheet (matching image_47a4a4.png)
                    IconButton(
                        onClick = { showAddToPlaylist = true },
                        interactionSource = addInteraction,
                        modifier = Modifier
                            .size(dockBtnSize)
                            .echoPressScale(addInteraction, 0.88f)
                    ) {
                        EchoPlayerIcon(
                            bitmap = EchoPlayerIcons.addToPlaylistBitmap,
                            fallbackVector = Icons.AutoMirrored.Rounded.PlaylistAdd,
                            contentDescription = "Add to Playlist",
                            tint = Color(0xFFADA5A9),
                            size = dockIconSize
                        )
                    }

                    // 2. Lyrics Button: Morphs smoothly into Expanded Lyrics (matching image_47a4a4.png)
                    IconButton(
                        onClick = {
                            viewMode = if (viewMode == NowPlayingViewMode.LYRICS) {
                                NowPlayingViewMode.NORMAL
                            } else {
                                NowPlayingViewMode.LYRICS
                            }
                        },
                        interactionSource = lyricsInteraction,
                        modifier = Modifier
                            .size(dockBtnSize)
                            .echoPressScale(lyricsInteraction, 0.88f)
                            .graphicsLayer {
                                scaleX = lyricsIconScale
                                scaleY = lyricsIconScale
                            }
                    ) {
                        EchoPlayerIcon(
                            bitmap = EchoPlayerIcons.lyricsBitmap,
                            fallbackVector = Icons.Rounded.Lyrics,
                            contentDescription = "Lyrics",
                            tint = lyricsTint,
                            size = dockIconSize
                        )
                    }

                    // 3. Playback Queue Button: Morphs smoothly into Expanded Queue (matching image_47a4a4.png)
                    IconButton(
                        onClick = {
                            viewMode = if (viewMode == NowPlayingViewMode.QUEUE) {
                                NowPlayingViewMode.NORMAL
                            } else {
                                NowPlayingViewMode.QUEUE
                            }
                        },
                        interactionSource = queueInteraction,
                        modifier = Modifier
                            .size(dockBtnSize)
                            .echoPressScale(queueInteraction, 0.88f)
                            .graphicsLayer {
                                scaleX = queueIconScale
                                scaleY = queueIconScale
                            }
                    ) {
                        EchoPlayerIcon(
                            bitmap = EchoPlayerIcons.playerQueueBitmap,
                            fallbackVector = Icons.Rounded.SmartDisplay,
                            contentDescription = "Playback Queue",
                            tint = queueTint,
                            size = dockIconSize
                        )
                    }

                    // 4. Shuffle / Repeat toggle (matching image_47a4a4.png)
                    IconButton(
                        onClick = onCycleRepeatMode,
                        interactionSource = repeatInteraction,
                        modifier = Modifier
                            .size(dockBtnSize)
                            .echoPressScale(repeatInteraction, 0.88f)
                            .graphicsLayer {
                                scaleX = repeatIconScale
                                scaleY = repeatIconScale
                            }
                    ) {
                        EchoPlayerIcon(
                            bitmap = EchoPlayerIcons.repeatShuffleBitmap,
                            fallbackVector = when (repeatMode) {
                                1 -> Icons.Rounded.RepeatOne
                                2 -> Icons.Rounded.Repeat
                                else -> if (isShuffle) Icons.Rounded.Shuffle else Icons.Rounded.Repeat
                            },
                            contentDescription = "Repeat / Shuffle",
                            tint = repeatTint,
                            size = dockIconSize
                        )
                    }
                }
            }

            Spacer(
                modifier = Modifier
                    .windowInsetsPadding(
                        WindowInsets.navigationBars
                            .union(WindowInsets.displayCutout)
                            .only(WindowInsetsSides.Bottom)
                    )
                    // Preserve 1 grid square offset on tall phones; tighten cleanly on compact 16:9 / 18:9 phones
                    .height(if (isCompactHeight || (windowInfo.isLandscape && windowInfo.isTablet)) 12.dp.sdp else 56.dp)
            )
        }

        // ==========================================
        // MOBILE-OPTIMIZED BOTTOM SHEETS
        // ==========================================

        // 1. More Options Bottom Sheet
        if (showMoreOptions) {
            val activeMenuTrack = moreOptionsTargetTrack ?: liveTrack
            MoreOptionsMenu(
                track = activeMenuTrack,
                onDismiss = {
                    showMoreOptions = false
                    moreOptionsTargetTrack = null
                },
                onPlayNext = {
                    onTrackSelect(activeMenuTrack)
                    showMoreOptions = false
                    moreOptionsTargetTrack = null
                },
                onAddToQueue = if (moreOptionsTargetTrack == null) {
                    {
                        GrapheneServices.activePlaybackController().addToQueue(activeMenuTrack.toPlayableTrack())
                        showMoreOptions = false
                        moreOptionsTargetTrack = null
                    }
                } else null,
                onRemoveFromQueue = if (moreOptionsTargetTrack != null) {
                    {
                        GrapheneServices.activePlaybackController().removeFromQueue(activeMenuTrack.id)
                        showMoreOptions = false
                        moreOptionsTargetTrack = null
                    }
                } else null,
                onAddToPlaylist = {
                    showMoreOptions = false
                    moreOptionsTargetTrack = null
                    showAddToPlaylist = true
                },
                onToggleFavorite = {
                    com.echo.musicplayer.data.MusicRepository.instance.toggleFavorite(
                        activeMenuTrack.id,
                        activeMenuTrack
                    )
                    showMoreOptions = false
                    moreOptionsTargetTrack = null
                },
                onWatchVideo = {
                    showMoreOptions = false
                    moreOptionsTargetTrack = null
                    viewMode = NowPlayingViewMode.NORMAL
                },
                onAudioWithCover = {
                    showMoreOptions = false
                    moreOptionsTargetTrack = null
                    viewMode = NowPlayingViewMode.NORMAL
                },
                onlineTrack = if (moreOptionsTargetTrack == null) controllerCurrentTrackItem else null,
                showModeSwitchOptions = false,
                useActiveToggleDownloadMode = true,
                showLosslessOption = true
            )
        }

        // 2. Add to Playlist Bottom Sheet
        if (showAddToPlaylist) {
            AddToPlaylistSheet(
                track = liveTrack,
                initialCreatingNew = initialSheet == "create_playlist" || initialSheet == "create_playlist_error",
                initialErrorMessage = if (initialSheet == "create_playlist_error") s.pleaseEnterPlaylistName else null,
                onDismiss = { showAddToPlaylist = false }
            )
        }

        // 3. Track Information Bottom Sheet
        if (showTrackInfo) {
            TrackInfoSheet(
                track = liveTrack,
                onDismiss = { showTrackInfo = false }
            )
        }

        // 5. Manual Lyrics Sheet (Add / Edit Lyrics)
        if (showManualLyrics) {
            ManualLyricsSheet(
                track = liveTrack,
                onDismiss = { showManualLyrics = false },
                onLyricsSaved = {
                    showManualLyrics = false
                }
            )
        }

        // 5. Sleep Timer Bottom Sheet
        if (showSleepTimer) {
            SleepTimerDialog(
                selectedMinutes = activeSleepMinutes,
                onSelectMinutes = { activeSleepMinutes = it },
                onDismiss = { showSleepTimer = false }
            )
        }

        // 6. Graphic Equalizer Bottom Sheet
        if (showEqualizer) {
            EqualizerDialog(
                onDismiss = { showEqualizer = false }
            )
        }
    }
}

/**
 * Reusable Interactive Scrubber Bar collecting playback position locally so progress ticks
 * never trigger recomposition in parent player layouts, and scaling fill purely on GPU.
 */
@Composable
private fun EchoScrubberBar(
    fallbackDurationSeconds: Int,
    overrideProgress: Float?,
    overrideDurationMs: Long?,
    overridePositionMs: Long?,
    onSeek: (Float) -> Unit,
    trackId: String = "",
    trackTint: Color = EchoOriginalControlTint,
    textTint: Color = EchoOriginalTextPrimary,
    modifier: Modifier = Modifier
) {
    val playbackController = remember { GrapheneServices.activePlaybackController() }
    val playbackUiState by playbackController.playbackUiState.collectAsState()
    val livePosMs = playbackUiState.currentPositionMs
    val liveDurMs = playbackUiState.durationMs

    val effectiveDurMs = (overrideDurationMs ?: liveDurMs)
        .let { if (it > 0L) it else (fallbackDurationSeconds * 1000L).coerceAtLeast(1000L) }
    val posMs = overridePositionMs ?: livePosMs
    val progress = overrideProgress ?: (posMs.toFloat() / effectiveDurMs.toFloat()).coerceIn(0f, 1f)
    val bufferedProgress = if (overrideProgress == null && effectiveDurMs > 0L) {
        (playbackUiState.bufferedPositionMs.toFloat() / effectiveDurMs.toFloat()).coerceIn(progress, 1f)
    } else 0f

    var isDragging by remember(trackId) { mutableStateOf(false) }
    var dragProgress by remember(trackId) { mutableFloatStateOf(0f) }

    val activeProgress = if (isDragging) dragProgress else progress.coerceIn(0f, 1f)
    val displayCurrentSeconds = if (isDragging) {
        ((dragProgress * effectiveDurMs) / 1000).toInt()
    } else {
        (posMs / 1000).toInt()
    }
    val elapsedText = formatSeconds(displayCurrentSeconds)
    val totalSeconds = (effectiveDurMs / 1000).toInt().coerceAtLeast(1)
    val totalText = formatSeconds(totalSeconds)

    Column(modifier = modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(16.dp)
                .pointerInput(effectiveDurMs) {
                    detectTapGestures { offset ->
                        val fraction = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                        onSeek(fraction)
                    }
                }
                .pointerInput(effectiveDurMs) {
                    detectHorizontalDragGestures(
                        onDragStart = { offset ->
                            isDragging = true
                            dragProgress = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                        },
                        onDragEnd = {
                            isDragging = false
                            onSeek(dragProgress)
                        },
                        onDragCancel = {
                            isDragging = false
                        },
                        onHorizontalDrag = { change, _ ->
                            change.consume()
                            dragProgress = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                        }
                    )
                },
            contentAlignment = Alignment.CenterStart
        ) {
            // Inactive track line
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.5.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(trackTint.copy(alpha = 0.25f))
            )
            // Secondary buffered stream progress fill (visible for online Media3 streams)
            if (bufferedProgress > 0f) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.5.dp)
                        .graphicsLayer {
                            scaleX = bufferedProgress.coerceIn(0.015f, 1f)
                            transformOrigin = TransformOrigin(0f, 0.5f)
                        }
                        .clip(RoundedCornerShape(3.dp))
                        .background(trackTint.copy(alpha = 0.42f))
                )
            }
            // Active progress fill driven by GPU graphicsLayer scaleX (zero re-layout on ticks)
            val animatedActiveProgress by animateFloatAsState(
                targetValue = activeProgress.coerceIn(0.015f, 1f),
                animationSpec = tween(durationMillis = if (isDragging) 0 else 110, easing = FastOutSlowInEasing),
                label = "scrubberFill"
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.5.dp)
                    .graphicsLayer {
                        scaleX = animatedActiveProgress
                        transformOrigin = TransformOrigin(0f, 0.5f)
                    }
                    .clip(RoundedCornerShape(3.dp))
                    .background(trackTint)
            )
        }

        Spacer(modifier = Modifier.height(3.dp.sdp))

        // Timestamps (0:00 and 2:54) + optional manual retry action only on stream failure
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = elapsedText,
                style = TextStyle(fontFamily = EchoFontFamily, fontFeatureSettings = "tnum"),
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = textTint
            )

            val statusErr = playbackUiState.errorMessage
            if (statusErr != null) {
                Text(
                    text = if (playbackUiState.canRetry) "Retry stream" else statusErr,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = textTint,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(EchoOriginalSurface)
                        .then(
                            if (playbackUiState.canRetry) {
                                Modifier.clickable { playbackController.retryOnError() }
                            } else {
                                Modifier
                            }
                        )
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                )
            }

            Text(
                text = totalText,
                style = TextStyle(fontFamily = EchoFontFamily, fontFeatureSettings = "tnum"),
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = textTint
            )
        }
    }
}

/**
 * 60fps/120fps Morphing Stage using pure GPU graphicsLayer transforms on fixed-size child layouts
 * so LazyColumn rows and artwork never trigger per-frame re-measurement during mode switches.
 */
@Composable
private fun PlayerMorphStage(
    viewMode: NowPlayingViewMode,
    track: Track,
    isPlaying: Boolean,
    overrideProgress: Float?,
    overrideDurationMs: Long?,
    overridePositionMs: Long?,
    queue: List<Track>,
    isFavorite: Boolean,
    playerStyleMode: PlayerStyleMode = PlayerStyleMode.CLASSIC_GRID,
    cardFill: Color = EchoOriginalSurface,
    cardBorder: Color = EchoOriginalBorder.copy(alpha = 0.5f),
    useLightPlayerInk: Boolean = false,
    resolvedAmbientColors: ResolvedMediaAmbientColors? = null,
    onToggleFavorite: () -> Unit,
    onSeek: (Float) -> Unit,
    onPlayPauseClick: () -> Unit,
    onPreviousClick: () -> Unit,
    onNextClick: () -> Unit,
    onTrackSelect: (Track) -> Unit,
    onSleepTimerClick: () -> Unit,
    onEqualizerClick: () -> Unit,
    onMoreOptionsClick: () -> Unit,
    onMoreTrackClick: (Track) -> Unit,
    onReorderQueue: (List<Track>) -> Unit = {},
    onAddLyricsClick: () -> Unit,
    onGoToArtist: () -> Unit = {},
    swipeModifier: Modifier = Modifier,
    modifier: Modifier = Modifier
) {
    BoxWithConstraints(modifier = modifier) {
        val density = LocalDensity.current
        val containerW = maxWidth
        val containerH = maxHeight

        val videoInPlayer by EchoPreferencesManager.instance.videoInPlayer.collectAsState()
        val hasActiveVideo by rememberHasActiveVideo()
        val isVideoStreamExpected by rememberIsVideoStreamExpected()
        val liveVideoAspectRatio by rememberVideoAspectRatio()
        val isLocalVideo = remember(track) {
            track.mimeType.startsWith("video/", ignoreCase = true) ||
                track.contentUri.endsWith(".mp4", ignoreCase = true) ||
                track.contentUri.endsWith(".mkv", ignoreCase = true)
        }
        val isOnlineOrVideoCapable = remember(track, isLocalVideo) {
            isLocalVideo ||
                track.contentUri.startsWith("graphene-stream://") ||
                track.contentUri.startsWith("http") ||
                track.artworkType == "online" ||
                track.id.startsWith("yt_") ||
                track.id.startsWith("youtube_music")
        }
        val isAudioModeOnly = !videoInPlayer
        // Mount video surface immediately whenever videoInPlayer == true on any video-capable track,
        // breaking the hasActiveVideo <-> TextureView mounting deadlock.
        val shouldMountVideoSurface = videoInPlayer && (isOnlineOrVideoCapable || isVideoStreamExpected || hasActiveVideo)
        val isVideoActive = videoInPlayer && (hasActiveVideo || isVideoStreamExpected || isLocalVideo)
        val targetMediaAspectRatio = if (isVideoActive) {
            liveVideoAspectRatio.coerceIn(0.5625f, 2.39f)
        } else {
            1f
        }
        val animatedAspectRatio by animateFloatAsState(
            targetValue = targetMediaAspectRatio,
            animationSpec = spring(dampingRatio = 0.88f, stiffness = 420f),
            label = "playerMediaAspectRatio"
        )
        val uiScale = LocalGrapheneScale.current
        val windowInfo = LocalGrapheneWindowInfo.current
        val isCompactHeight = windowInfo.isCompactHeight && !windowInfo.isLandscape
        val isSplitTabletLandscape = windowInfo.isLandscape && (windowInfo.isTablet || containerW >= 680.dp)
        fun scaled(dpVal: Float) = (dpVal * uiScale).dp
        val effectiveRatio = animatedAspectRatio.coerceIn(0.5625f, 2.39f)

        val coverHorizontalPadding: Dp
        val toggleTopY: Dp
        val toggleHeight: Dp
        val toggleAreaWidth: Dp
        val normalCoverWidth: Dp
        val normalCoverHeight: Dp
        val normalCoverX: Dp
        val normalCoverY: Dp
        val normalTitleX: Dp
        val normalTitleY: Dp
        val normalTitleWidth: Dp
        val normalCardWidth: Dp
        val normalCardHeight: Dp
        val normalCardX: Dp
        val normalCardY: Dp
        val availableMediaHeight: Dp
        val compactOuterWidth: Dp
        val compactLeftX: Dp
        val compactTopY: Dp
        val compactCoverSize: Dp
        val targetCoverScale: Float
        val compactCenteredTopY: Dp
        val expandedCardX: Dp
        val expandedCardWidth: Dp
        val expandedCardY: Dp
        val expandedCardHeight: Dp

        if (isSplitTabletLandscape) {
            val leftPaneWidth = containerW * 0.46f
            val rightPaneX = leftPaneWidth + scaled(10f)
            val rightPaneWidth = (containerW - rightPaneX - scaled(24f)).coerceAtLeast(scaled(240f))
            coverHorizontalPadding = scaled(20f)
            toggleHeight = scaled(32f)
            val toggleCoverGap = scaled(10f)
            val maxLeftAvailW = (leftPaneWidth - scaled(36f)).coerceAtLeast(scaled(180f))
            val maxLeftAvailH = (containerH - toggleHeight - toggleCoverGap - scaled(24f))
                .coerceAtLeast(scaled(160f))
            availableMediaHeight = maxLeftAvailH
            normalCoverWidth = if (isVideoActive) {
                minOf(maxLeftAvailW, maxLeftAvailH * effectiveRatio).coerceAtLeast(scaled(160f))
            } else {
                minOf(maxLeftAvailW, maxLeftAvailH).coerceAtLeast(scaled(160f))
            }
            normalCoverHeight = (normalCoverWidth / effectiveRatio).coerceAtMost(maxLeftAvailH)
            val totalLeftGroupH = toggleHeight + toggleCoverGap + normalCoverHeight
            toggleTopY = ((containerH - totalLeftGroupH) / 2f).coerceAtLeast(scaled(6f))
            toggleAreaWidth = leftPaneWidth
            normalCoverX = scaled(16f) + ((leftPaneWidth - scaled(16f) - normalCoverWidth) / 2f)
                .coerceAtLeast(0.dp)
            normalCoverY = toggleTopY + toggleHeight + toggleCoverGap

            val titleBlockAllowance = scaled(70f)
            normalCardWidth = rightPaneWidth
            normalCardHeight = (normalCardWidth / 1.72f)
                .coerceIn(scaled(180f), minOf(scaled(252f), (containerH * 0.56f).coerceAtLeast(scaled(160f))))
            val rightTotalH = titleBlockAllowance + scaled(14f) + normalCardHeight
            normalTitleX = rightPaneX
            normalTitleY = ((containerH - rightTotalH) / 2f).coerceAtLeast(scaled(12f))
            normalTitleWidth = rightPaneWidth
            normalCardX = rightPaneX
            normalCardY = (normalTitleY + titleBlockAllowance + scaled(14f))
                .coerceAtMost((containerH - normalCardHeight - scaled(10f)).coerceAtLeast(normalTitleY))

            // Keep cover/video large on the left half while Queue/Lyrics occupy the right pane!
            compactOuterWidth = rightPaneWidth
            compactLeftX = normalCoverX
            compactTopY = normalCoverY
            compactCoverSize = normalCoverWidth
            targetCoverScale = 1f
            compactCenteredTopY = normalCoverY
            expandedCardX = rightPaneX
            expandedCardWidth = rightPaneWidth
            expandedCardY = scaled(10f)
            expandedCardHeight = (containerH - scaled(20f)).coerceAtLeast(scaled(200f))
        } else {
            coverHorizontalPadding = if (isVideoActive) scaled(18f) else scaled(40f)
            val maxCardHByViewport = (containerH * if (isCompactHeight) 0.39f else 0.42f)
                .coerceAtLeast(scaled(144f))
            val minCardH = if (isCompactHeight) scaled(154f) else scaled(186f)
            normalCardWidth = minOf(containerW * 0.90f, if (windowInfo.isTablet) 580.dp else scaled(540f))
            normalCardX = (containerW - normalCardWidth) / 2f
            normalCardHeight = (normalCardWidth / 1.72f)
                .coerceIn(minCardH, minOf(scaled(246f), maxCardHByViewport))
                .coerceAtMost(maxCardHByViewport)
            toggleTopY = if (isCompactHeight) scaled(2f) else scaled(6f)
            toggleHeight = if (isCompactHeight) scaled(30f) else scaled(34f)
            toggleAreaWidth = containerW
            val toggleCoverGap = if (isCompactHeight) scaled(6f) else scaled(10f)
            normalCoverY = toggleTopY + toggleHeight + toggleCoverGap
            val titleGap = if (isCompactHeight) scaled(8f) else scaled(12f)
            val titleBlockAllowance = if (isCompactHeight) scaled(54f) else scaled(68f)
            val cardTopGap = if (isCompactHeight) scaled(8f) else scaled(12f)
            val cardBottomGap = if (isCompactHeight) scaled(8f) else scaled(12f)
            val rawAvailableMediaH = (
                containerH - normalCoverY - titleGap - titleBlockAllowance - cardTopGap - normalCardHeight - cardBottomGap
                ).coerceAtLeast(scaled(108f))
            val windowCapMediaH = windowInfo.windowHeightDp * if (isCompactHeight) 0.36f else 0.44f
            availableMediaHeight = minOf(rawAvailableMediaH, windowCapMediaH).coerceAtLeast(scaled(108f))
            val maxCoverWidthByContainer = (containerW - coverHorizontalPadding * 2).coerceAtLeast(scaled(140f))
            normalCoverWidth = if (isVideoActive) {
                minOf(maxCoverWidthByContainer, availableMediaHeight * effectiveRatio).coerceAtLeast(scaled(120f))
            } else {
                minOf(maxCoverWidthByContainer, availableMediaHeight).coerceAtLeast(scaled(120f))
            }
            normalCoverHeight = (normalCoverWidth / effectiveRatio).coerceAtMost(availableMediaHeight)
            normalCoverX = (containerW - normalCoverWidth) / 2f
            normalTitleX = 0.dp
            normalTitleWidth = containerW
            normalTitleY = normalCoverY + normalCoverHeight + titleGap
            normalCardY = (containerH - normalCardHeight - cardBottomGap)
                .coerceAtLeast(normalTitleY + titleBlockAllowance + cardTopGap)

            compactOuterWidth = minOf(containerW * 0.94f, if (windowInfo.isTablet) 680.dp else scaled(640f))
            compactLeftX = (containerW - compactOuterWidth) / 2f
            compactTopY = scaled(12f)
            compactCoverSize = (compactOuterWidth * 0.455f)
                .coerceIn(scaled(128f), minOf(scaled(200f), (containerH * 0.30f).coerceAtLeast(scaled(128f))))
            val normalCoverPxCalc = with(density) { normalCoverWidth.toPx().coerceAtLeast(1f) }
            val compactCoverPxCalc = with(density) { compactCoverSize.toPx() }
            targetCoverScale = (compactCoverPxCalc / normalCoverPxCalc).coerceIn(0.25f, 1f)
            val compactScaledHeight = normalCoverHeight * targetCoverScale
            compactCenteredTopY = compactTopY + ((compactCoverSize - compactScaledHeight) / 2f).coerceAtLeast(0.dp)
            expandedCardX = compactLeftX
            expandedCardWidth = compactOuterWidth
            expandedCardY = compactTopY + compactCoverSize + scaled(14f)
            expandedCardHeight = (containerH - expandedCardY - scaled(12f)).coerceAtLeast(scaled(180f))
        }

        val isCompact = viewMode != NowPlayingViewMode.NORMAL
        val panelSpringFloat = EchoAnimSpecs.snappyFloatSpring
        val panelSpringIntOffset = EchoAnimSpecs.snappyOffsetSpring

        val morphProgress by animateFloatAsState(
            targetValue = if (isCompact) 1f else 0f,
            animationSpec = panelSpringFloat,
            label = "playerCoverMorphProgress"
        )
        val mediaSwitchScale = remember { Animatable(1f) }
        LaunchedEffect(isVideoActive) {
            mediaSwitchScale.snapTo(0.965f)
            mediaSwitchScale.animateTo(targetValue = 1f, animationSpec = panelSpringFloat)
        }

        // Precompute pixel targets once per layout size so graphicsLayer lambda stays allocation-free
        val normalCoverXPx = with(density) { normalCoverX.toPx() }
        val compactLeftXPx = with(density) { compactLeftX.toPx() }
        val isSoftEdgeMedia = playerStyleMode == PlayerStyleMode.AMBIENT_LIGHT ||
            playerStyleMode == PlayerStyleMode.FROST_BLUR
        val normalCoverCornerDp = if (isSoftEdgeMedia) (11f * uiScale).dp else (22f * uiScale).dp
        val normalCoverYPx = with(density) { normalCoverY.toPx() }
        val compactTopYPx = with(density) { compactCenteredTopY.toPx() }
        val coverCornerPx = with(density) { normalCoverCornerDp.toPx() }
        val underGlowBlurPx = with(density) { (36f * uiScale).dp.toPx() }

        // Background swipe surface kept behind cards so inner LazyColumns scroll freely
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(swipeModifier)
        )

        // 0. Centered AUDIO | VIDEO segmented pill toggle directly above the cover
        AnimatedVisibility(
            visible = !isCompact || isSplitTabletLandscape,
            enter = fadeIn(tween(220, easing = FastOutSlowInEasing)),
            exit = fadeOut(tween(180, easing = FastOutSlowInEasing)),
            modifier = Modifier
                .offset(x = 0.dp, y = toggleTopY)
                .width(toggleAreaWidth)
                .height(toggleHeight)
        ) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                EchoPlayerAudioVideoPillToggle(
                    isVideoSelected = videoInPlayer,
                    pillSurface = if (playerStyleMode == PlayerStyleMode.FROST_BLUR) {
                        cardFill
                    } else {
                        EchoOriginalSurface
                    },
                    pillBorder = cardBorder,
                    onSelectVideo = { selectedVideo ->
                        if (selectedVideo != videoInPlayer) {
                            GrapheneServices.activePlaybackController().switchVideoMode(
                                track = track.toTrackItem(),
                                enableVideo = selectedVideo,
                                preserveCurrentPosition = true
                            )
                        }
                    }
                )
            }
        }

        // 1. Shared Morphing Media Stage: dynamically adapts aspect ratio to active video dimensions (0.5625..2.39) or strictly 1:1 square cover in Audio mode
        val coverOverlayAlpha by animateFloatAsState(
            targetValue = if (shouldMountVideoSurface && hasActiveVideo) 0f else 1f,
            animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
            label = "playerCoverVideoFade"
        )

        // Seamless full-screen ambient/frost stage is rendered by root NowPlayingScreen Box(fillMaxSize());
        // avoid any bounded mid-screen RenderEffect blur box that would create a horizontal seam below the title.

        Box(
            modifier = Modifier
                .width(normalCoverWidth)
                .heightIn(max = availableMediaHeight)
                .aspectRatio(effectiveRatio)
                .graphicsLayer {
                    val p = morphProgress
                    val s = lerp(1f, targetCoverScale, p) * mediaSwitchScale.value
                    translationX = lerp(normalCoverXPx, compactLeftXPx, p)
                    translationY = lerp(normalCoverYPx, compactTopYPx, p)
                    scaleX = s
                    scaleY = s
                    transformOrigin = TransformOrigin(0f, 0f)
                    shape = RoundedCornerShape(coverCornerPx / s.coerceAtLeast(0.1f))
                    clip = true
                }
                .background(if (isSoftEdgeMedia || isVideoActive || hasActiveVideo) Color.Transparent else EchoSurface)
                .then(swipeModifier),
            contentAlignment = Alignment.Center
        ) {
            val mediaContentModifier = if (isSoftEdgeMedia) {
                Modifier
                    .fillMaxSize()
                    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                    .drawWithContent {
                        drawContent()
                        val edgeSpan = 0.055f
                        drawRect(
                            brush = Brush.horizontalGradient(
                                0.0f to Color.White.copy(alpha = 0.55f),
                                edgeSpan to Color.White,
                                (1f - edgeSpan) to Color.White,
                                1.0f to Color.White.copy(alpha = 0.55f)
                            ),
                            blendMode = BlendMode.DstIn
                        )
                        drawRect(
                            brush = Brush.verticalGradient(
                                0.0f to Color.White.copy(alpha = 0.55f),
                                edgeSpan to Color.White,
                                (1f - edgeSpan) to Color.White,
                                1.0f to Color.White.copy(alpha = 0.55f)
                            ),
                            blendMode = BlendMode.DstIn
                        )
                    }
            } else {
                Modifier.fillMaxSize()
            }

            Box(modifier = mediaContentModifier, contentAlignment = Alignment.Center) {
                if (shouldMountVideoSurface) {
                    androidx.compose.runtime.key("echo_player_video_surface") {
                        EchoPlayerVideoSurface(
                            modifier = Modifier.fillMaxSize(),
                            activeTrackId = track.id,
                            videoInPlayer = videoInPlayer
                        )
                    }
                }
                if (!shouldMountVideoSurface || !hasActiveVideo || coverOverlayAlpha > 0.01f) {
                    EchoTrackSwapContent(
                        targetKey = track,
                        contentKey = { it.id },
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer { alpha = coverOverlayAlpha }
                    ) { activeTrack ->
                        MusicArtwork(
                            track = activeTrack,
                            modifier = Modifier.fillMaxSize(),
                            cornerRadius = 0.dp,
                            enableVideoPlayback = false,
                            showBorder = !isSoftEdgeMedia,
                            targetSizePx = ArtworkCache.HERO_ARTWORK_SIZE_PX
                        )
                    }
                }
            }
        }

        // 2. Normal Title & Artist Block (GPU fade + slide, anchored cleanly in NORMAL)
        AnimatedVisibility(
            visible = !isCompact,
            enter = fadeIn(tween(170, easing = LinearOutSlowInEasing)) +
                    slideInVertically(panelSpringIntOffset) { -it / 6 },
            exit = fadeOut(tween(125, easing = FastOutSlowInEasing)) +
                   slideOutVertically(tween(135, easing = FastOutSlowInEasing)) { -it / 8 },
            modifier = Modifier
                .offset(x = normalTitleX, y = normalTitleY)
                .width(normalTitleWidth)
                .then(if (isSplitTabletLandscape) Modifier else Modifier.padding(horizontal = coverHorizontalPadding))
        ) {
            EchoTrackSwapContent(
                targetKey = track,
                contentKey = { it.id }
            ) { activeTrack ->
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.Start
                ) {
                    val titleColor = if (useLightPlayerInk) Color(0xFFEFEEED) else EchoTextPrimary
                    val artistColor = if (useLightPlayerInk) Color(0xFFADA5A9) else EchoTextPrimary
                    Text(
                        text = activeTrack.title,
                        fontSize = if (isCompactHeight) 24.sp.ssp else 32.sp.ssp,
                        lineHeight = if (isCompactHeight) 30.sp.ssp else 40.sp.ssp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = getFontFamilyFor(activeTrack.title),
                        color = titleColor,
                        letterSpacing = (-0.5).sp.ssp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    Spacer(modifier = Modifier.height(if (isCompactHeight) 2.dp.sdp else 4.dp.sdp))

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp.sdp))
                            .clickable(onClick = onGoToArtist)
                            .padding(vertical = 2.dp.sdp)
                    ) {
                        if (activeTrack.isExplicit) {
                            ExplicitBadge(tint = artistColor)
                            Spacer(modifier = Modifier.width(8.dp.sdp))
                        }
                        Text(
                            text = activeTrack.artist,
                            fontSize = if (isCompactHeight) 16.sp.ssp else 19.5.sp.ssp,
                            lineHeight = if (isCompactHeight) 21.sp.ssp else 25.sp.ssp,
                            fontWeight = FontWeight.SemiBold,
                            fontFamily = getFontFamilyFor(activeTrack.artist),
                            color = artistColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // 3. Compact Right-Hand Header Controls (portrait / phone compact Queue/Lyrics mode)
        AnimatedVisibility(
            visible = isCompact && !isSplitTabletLandscape,
            enter = fadeIn(tween(170, easing = LinearOutSlowInEasing)) +
                    slideInHorizontally(panelSpringIntOffset) { it / 8 },
            exit = fadeOut(tween(125, easing = FastOutSlowInEasing)) +
                   slideOutHorizontally(tween(135, easing = FastOutSlowInEasing)) { it / 8 },
            modifier = Modifier
                .offset(x = compactLeftX + compactCoverSize + 14.dp, y = compactTopY)
                .width((compactOuterWidth - compactCoverSize - 14.dp).coerceAtLeast(120.dp))
                .height(compactCoverSize)
                .then(swipeModifier)
        ) {
            CompactPlayerControlsColumn(
                track = track,
                isPlaying = isPlaying,
                useLightPlayerInk = useLightPlayerInk,
                overrideProgress = overrideProgress,
                overrideDurationMs = overrideDurationMs,
                overridePositionMs = overridePositionMs,
                onSeek = onSeek,
                onPlayPauseClick = onPlayPauseClick,
                onPreviousClick = onPreviousClick,
                onNextClick = onNextClick,
                onGoToArtist = onGoToArtist
            )
        }

        // 4A. Normal Player Control Card (fixed size, animated via graphicsLayer fade/scale/slide)
        AnimatedVisibility(
            visible = !isCompact,
            enter = fadeIn(tween(170, easing = LinearOutSlowInEasing)) +
                    scaleIn(panelSpringFloat, initialScale = 0.94f) +
                    slideInVertically(panelSpringIntOffset) { -it / 10 },
            exit = fadeOut(tween(125, easing = FastOutSlowInEasing)) +
                   scaleOut(tween(140, easing = FastOutSlowInEasing), targetScale = 0.94f) +
                   slideOutVertically(tween(145, easing = FastOutSlowInEasing)) { it / 8 },
            modifier = Modifier
                .offset(x = normalCardX, y = normalCardY)
                .width(normalCardWidth)
                .height(normalCardHeight)
        ) {
            val normalShape = RoundedCornerShape(30.dp)
            val normalCardInteraction = remember { MutableInteractionSource() }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(normalShape)
                    .background(cardFill)
                    .border(1.dp, cardBorder, normalShape)
                    .clickable(
                        interactionSource = normalCardInteraction,
                        indication = null,
                        onClick = {}
                    )
            ) {
                NormalControlCardContent(
                    trackId = track.id,
                    trackDurationSeconds = track.durationSeconds,
                    isPlaying = isPlaying,
                    overrideProgress = overrideProgress,
                    overrideDurationMs = overrideDurationMs,
                    overridePositionMs = overridePositionMs,
                    isFavorite = isFavorite,
                    onToggleFavorite = onToggleFavorite,
                    onSeek = onSeek,
                    onPlayPauseClick = onPlayPauseClick,
                    onPreviousClick = onPreviousClick,
                    onNextClick = onNextClick,
                    onSleepTimerClick = onSleepTimerClick,
                    onEqualizerClick = onEqualizerClick,
                    onMoreOptionsClick = onMoreOptionsClick
                )
            }
        }

        // Remember active compact submode (QUEUE / LYRICS) so exiting back to NORMAL never flashes wrong content
        var lastCompactMode by remember { mutableStateOf(NowPlayingViewMode.QUEUE) }
        if (viewMode == NowPlayingViewMode.QUEUE || viewMode == NowPlayingViewMode.LYRICS) {
            lastCompactMode = viewMode
        }

        // 4B. Expanded Queue / Lyrics Panel (measured ONCE at full target height -> zero LazyColumn relayout)
        AnimatedVisibility(
            visible = isCompact,
            enter = fadeIn(tween(170, easing = LinearOutSlowInEasing)) +
                    scaleIn(
                        animationSpec = panelSpringFloat,
                        initialScale = 0.94f,
                        transformOrigin = TransformOrigin(0.5f, 0.92f)
                    ) +
                    slideInVertically(panelSpringIntOffset) { it / 8 },
            exit = fadeOut(tween(130, easing = FastOutSlowInEasing)) +
                   scaleOut(
                       animationSpec = tween(145, easing = FastOutSlowInEasing),
                       targetScale = 0.94f,
                       transformOrigin = TransformOrigin(0.5f, 0.92f)
                   ) +
                   slideOutVertically(tween(145, easing = FastOutSlowInEasing)) { it / 8 },
            modifier = Modifier
                .offset(x = expandedCardX, y = expandedCardY)
                .width(expandedCardWidth)
                .height(expandedCardHeight)
        ) {
            val expandedShape = RoundedCornerShape(28.dp)
            val expandedCardInteraction = remember { MutableInteractionSource() }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(expandedShape)
                    .background(cardFill)
                    .border(1.dp, cardBorder, expandedShape)
                    .clickable(
                        interactionSource = expandedCardInteraction,
                        indication = null,
                        onClick = {}
                    )
            ) {
                AnimatedContent(
                    targetState = lastCompactMode,
                    transitionSpec = {
                        val hSlide = EchoAnimSpecs.snappyOffsetSpring
                        if (targetState == NowPlayingViewMode.LYRICS) {
                            (fadeIn(tween(165, easing = LinearOutSlowInEasing)) + slideInHorizontally(hSlide) { -it / 6 })
                                .togetherWith(fadeOut(tween(125, easing = FastOutSlowInEasing)) + slideOutHorizontally(tween(145, easing = FastOutSlowInEasing)) { it / 6 })
                        } else {
                            (fadeIn(tween(165, easing = LinearOutSlowInEasing)) + slideInHorizontally(hSlide) { it / 6 })
                                .togetherWith(fadeOut(tween(125, easing = FastOutSlowInEasing)) + slideOutHorizontally(tween(145, easing = FastOutSlowInEasing)) { -it / 6 })
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                    label = "CompactPanelContentSwitch"
                ) { activeCompactMode ->
                    if (activeCompactMode == NowPlayingViewMode.QUEUE) {
                        QueueCardContent(
                            track = track,
                            queue = queue,
                            onTrackSelect = onTrackSelect,
                            onMoreTrackClick = onMoreTrackClick,
                            onReorderQueue = onReorderQueue
                        )
                    } else {
                        LyricsCardContent(
                            track = track,
                            isPlaying = isPlaying,
                            overrideDurationMs = overrideDurationMs,
                            overridePositionMs = overridePositionMs,
                            onSeek = onSeek,
                            onAddLyricsClick = onAddLyricsClick
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EchoPlayerAudioVideoPillToggle(
    isVideoSelected: Boolean,
    pillSurface: Color = EchoOriginalSurface.copy(alpha = 0.92f),
    pillBorder: Color = EchoOriginalBorder.copy(alpha = 0.45f),
    onSelectVideo: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val capsuleShape = androidx.compose.foundation.shape.CircleShape
    val density = androidx.compose.ui.platform.LocalDensity.current
    val tabWidth = 72.dp.sdp
    val tabWidthPx = with(density) { tabWidth.toPx() }
    val slideFraction by animateFloatAsState(
        targetValue = if (isVideoSelected) 1f else 0f,
        animationSpec = EchoAnimSpecs.snappyFloatSpring,
        label = "audioVideoPillSlide"
    )
    val pillInteraction = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .echoPressScale(pillInteraction, 0.97f)
            .clip(capsuleShape)
            .background(pillSurface)
            .border(1.dp, pillBorder, capsuleShape)
            .padding(horizontal = 3.dp.sdp, vertical = 3.dp.sdp)
    ) {
        // GPU-translated sliding active capsule behind labels (zero layout thrash)
        Box(
            modifier = Modifier
                .width(tabWidth)
                .height(26.dp.sdp)
                .graphicsLayer {
                    translationX = slideFraction * tabWidthPx
                }
                .clip(capsuleShape)
                .background(Color(0xFF4C4B4D))
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            val options = listOf(false to "AUDIO", true to "VIDEO")
            options.forEach { (isVideoOption, label) ->
                val selected = isVideoSelected == isVideoOption
                val tabInteraction = remember { MutableInteractionSource() }
                Box(
                    modifier = Modifier
                        .width(tabWidth)
                        .height(26.dp.sdp)
                        .echoPressScale(tabInteraction, 0.95f)
                        .clip(capsuleShape)
                        .clickable(
                            interactionSource = tabInteraction,
                            indication = null
                        ) {
                            if (isVideoSelected != isVideoOption) {
                                onSelectVideo(isVideoOption)
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        fontSize = 11.5.sp.ssp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                        letterSpacing = 0.7.sp.ssp,
                        color = if (selected) Color(0xFFEFEEED) else Color(0xFFADA5A9),
                        maxLines = 1
                    )
                }
            }
        }
    }
}

/**
 * Compact Right-Hand Title, Artist, Transport, and Scrubber shared between Expanded Queue and Lyrics.
 */
@Composable
private fun CompactPlayerControlsColumn(
    track: Track,
    isPlaying: Boolean,
    useLightPlayerInk: Boolean = false,
    overrideProgress: Float?,
    overrideDurationMs: Long?,
    overridePositionMs: Long?,
    onSeek: (Float) -> Unit,
    onPlayPauseClick: () -> Unit,
    onPreviousClick: () -> Unit,
    onNextClick: () -> Unit,
    onGoToArtist: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val prevInteraction = remember { MutableInteractionSource() }
    val playInteraction = remember { MutableInteractionSource() }
    val nextInteraction = remember { MutableInteractionSource() }

    val compactColInteraction = remember { MutableInteractionSource() }
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val uiScaleCompact = LocalGrapheneScale.current
        Column(
            modifier = Modifier
                .fillMaxSize()
                .clickable(
                    interactionSource = compactColInteraction,
                    indication = null,
                    onClick = {}
                ),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            EchoTrackSwapContent(
                targetKey = track,
                contentKey = { it.id }
            ) { activeTrack ->
                Column {
                    val compactTitleColor = if (useLightPlayerInk) Color(0xFFEFEEED) else EchoTextPrimary
                    val compactArtistColor = if (useLightPlayerInk) Color(0xFFADA5A9) else EchoTextPrimary
                    Text(
                        text = activeTrack.title,
                        fontSize = (32f * uiScaleCompact).sp,
                        lineHeight = (38f * uiScaleCompact).sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = getFontFamilyFor(activeTrack.title),
                        color = compactTitleColor,
                        letterSpacing = (-0.5f * uiScaleCompact).sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    Spacer(modifier = Modifier.height(3.dp.sdp))

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp.sdp))
                            .clickable(onClick = onGoToArtist)
                            .padding(vertical = 2.dp.sdp)
                    ) {
                        if (activeTrack.isExplicit) {
                            ExplicitBadge(tint = compactArtistColor)
                            Spacer(modifier = Modifier.width(6.dp.sdp))
                        }
                        Text(
                            text = activeTrack.artist,
                            fontSize = (20f * uiScaleCompact).sp,
                            lineHeight = (25f * uiScaleCompact).sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFamily = getFontFamilyFor(activeTrack.artist),
                            color = compactArtistColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Transport controls row: Previous, Play/Pause, Next
            val skipBtnSize = 50.dp.sdp
            val skipIconSize = 46.dp.sdp
            val playBtnSize = 56.dp.sdp
            val playIconSize = 50.dp.sdp
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onPreviousClick,
                    interactionSource = prevInteraction,
                    modifier = Modifier
                        .size(skipBtnSize)
                        .echoPressScale(prevInteraction, 0.86f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SkipPrevious,
                        contentDescription = "Previous",
                        tint = EchoTextPrimary,
                        modifier = Modifier.size(skipIconSize)
                    )
                }

                val isStreamLoading = rememberIsPlaybackStreamLoading(overrideProgress)
                IconButton(
                    onClick = onPlayPauseClick,
                    interactionSource = playInteraction,
                    modifier = Modifier
                        .size(playBtnSize)
                        .echoPressScale(playInteraction, 0.86f)
                ) {
                    if (isStreamLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(26.dp.sdp),
                            strokeWidth = 2.6.dp.sdp,
                            color = EchoTextPrimary
                        )
                    } else {
                        EchoPlayPauseTransition(isPlaying = isPlaying) { playing ->
                            Icon(
                                imageVector = if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (playing) "Pause" else "Play",
                                tint = EchoTextPrimary,
                                modifier = Modifier.size(playIconSize)
                            )
                        }
                    }
                }

                IconButton(
                    onClick = onNextClick,
                    interactionSource = nextInteraction,
                    modifier = Modifier
                        .size(skipBtnSize)
                        .echoPressScale(nextInteraction, 0.86f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SkipNext,
                        contentDescription = "Next",
                        tint = EchoTextPrimary,
                        modifier = Modifier.size(skipIconSize)
                    )
                }
            }

            // Progress Scrubber bar directly beneath transport controls
            EchoScrubberBar(
                fallbackDurationSeconds = track.durationSeconds,
                overrideProgress = overrideProgress,
                overrideDurationMs = overrideDurationMs,
                overridePositionMs = overridePositionMs,
                onSeek = onSeek,
                trackId = track.id,
                trackTint = EchoTextPrimary,
                textTint = EchoTextPrimary
            )
        }
    }
}

/**
 * Queue list inner content inside the expanded #2D2328 card (6 visible rows with thin dividers).
 */
@Composable
private fun QueueCardContent(
    track: Track,
    queue: List<Track>,
    onTrackSelect: (Track) -> Unit,
    onMoreTrackClick: (Track) -> Unit,
    onReorderQueue: (List<Track>) -> Unit = {},
    modifier: Modifier = Modifier
) {
    // Non-destructive queue: preserve all tracks in order (played songs before active + active + upcoming)
    val displayQueue = remember(queue) {
        queue.distinctBy { it.id }
    }

    val listState = rememberLazyListState()
    LaunchedEffect(track.id) {
        val currentIdx = displayQueue.indexOfFirst { it.id == track.id }
        if (currentIdx >= 0) {
            listState.scrollToItem((currentIdx - 1).coerceAtLeast(0))
        }
    }
    val workingQueue = remember { mutableStateListOf<Track>() }
    val dragState = rememberEchoDragReorderState(
        listState = listState,
        headerItemsCount = 0,
        movableItemsCount = workingQueue.size,
        onSwap = { from, to ->
            if (from in workingQueue.indices && to in workingQueue.indices && from != to) {
                workingQueue.add(to, workingQueue.removeAt(from))
            }
        },
        onDragComplete = {
            if (workingQueue.isNotEmpty()) {
                onReorderQueue(workingQueue.toList())
            }
        }
    )

    LaunchedEffect(displayQueue, dragState.draggedItemKey) {
        if (dragState.draggedItemKey == null) {
            workingQueue.clear()
            workingQueue.addAll(displayQueue)
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 6.dp)
    ) {
        val targetRowHeight = (maxHeight / 6f).coerceAtLeast(78.dp.sdp)
        val dynamicThumbSize = (targetRowHeight - 16.dp.sdp).coerceIn(58.dp.sdp, 78.dp.sdp)
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize()
        ) {
            itemsIndexed(
                items = workingQueue,
                key = { _, queueTrack -> "queue_${queueTrack.id}" },
                contentType = { _, _ -> "queue_song" }
            ) { index, queueTrack ->
                val itemKey = "queue_${queueTrack.id}"
                val isDragging = dragState.draggedItemKey == itemKey
                val isActive = queueTrack.id == track.id
                SongListItem(
                    track = queueTrack,
                    isPlaying = isActive,
                    onClick = { onTrackSelect(queueTrack) },
                    onMoreClick = { onMoreTrackClick(queueTrack) },
                    showDivider = index < workingQueue.lastIndex,
                    thumbnailSize = dynamicThumbSize,
                    thumbnailCornerRadius = 12.dp.sdp,
                    titleFontSize = 20.sp.ssp,
                    artistFontSize = 15.sp.ssp,
                    durationFontSize = 14.5.sp.ssp,
                    moreIconSize = 26.dp.sdp,
                    titleColor = if (isActive) Color.White else Color(0xFFADA5A9),
                    subtitleColor = if (isActive) Color.White.copy(alpha = 0.85f) else Color(0xFFADA5A9).copy(alpha = 0.85f),
                    controlTint = if (isActive) Color.White else Color(0xFFADA5A9),
                    dividerColor = Color(0xFFADA5A9).copy(alpha = 0.34f),
                    dividerStartPadding = dynamicThumbSize + 14.dp.sdp,
                    alignRightToThumbnail = true,
                    fillRowHeight = true,
                    modifier = Modifier
                        .height(targetRowHeight)
                        .then(
                            if (isActive) {
                                Modifier
                                    .clip(RoundedCornerShape(14.dp.sdp))
                                    .background(Color(0xFF382E33).copy(alpha = 0.72f))
                            } else {
                                Modifier
                            }
                        )
                        .echoDragReorderItem(state = dragState, itemKey = itemKey)
                        .then(if (isDragging) Modifier else Modifier.animateItem())
                )
            }
        }
    }
}

/**
 * Expanded Lyrics inner content inside the #2D2328 card (preserves LYRICS header & 30dp music-sparkle icon).
 * Uses derivedStateOf around position ticks so lyric rows only recompose when the active line changes.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LyricsCardContent(
    track: Track,
    isPlaying: Boolean,
    overrideDurationMs: Long?,
    overridePositionMs: Long?,
    onSeek: (Float) -> Unit,
    onAddLyricsClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val lyricsRepo = remember { LyricsRepository.instance }
    val cacheVersion by lyricsRepo.cacheUpdateVersion.collectAsState()
    val loadingTrackIds by lyricsRepo.loadingTrackIds.collectAsState()
    val errorMessages by lyricsRepo.errorMessages.collectAsState()
    val aiScope = rememberCoroutineScope()

    val isLoading = loadingTrackIds.contains(track.id)
    val errorMessage = errorMessages[track.id]

    val trackLyrics = remember(track.id, track.title, track.artist, cacheVersion) {
        lyricsRepo.getLyricsForTrack(track)
    }

    // Auto-fetch real lyrics or upgrade partial stubs whenever track or resolved metadata changes
    LaunchedEffect(track.id, track.title, track.artist) {
        val currentCached = lyricsRepo.getLyricsForTrack(track)
        val needsUpgrade = currentCached == null ||
            (currentCached.completeness == com.echo.musicplayer.lyrics.model.LyricsCompleteness.PARTIAL &&
                !currentCached.source.contains("Custom", ignoreCase = true))
        if (needsUpgrade && !isLoading) {
            lyricsRepo.fetchLyricsForTrack(track)
        }
    }

    val lines = trackLyrics?.lines ?: emptyList()
    val isSynced = trackLyrics?.isSynchronized ?: false
    val playbackController = remember { GrapheneServices.activePlaybackController() }
    val overridePosState = rememberUpdatedState(overridePositionMs)
    val livePositionState = playbackController.positionMs.collectAsState()

    val activeLyricIndex by remember(track.id, lines, isSynced) {
        derivedStateOf {
            if (!isSynced || lines.isEmpty()) {
                -1
            } else {
                val pos = overridePosState.value ?: livePositionState.value
                // Small lookahead tolerance stabilizes boundary transitions against tick jitter
                val effectivePos = pos + 180L
                val idx = lines.indexOfLast { it.timestampMs <= effectivePos }
                if (idx >= 0) idx else 0
            }
        }
    }

    val s = LocalEchoStrings.current
    val listState = rememberLazyListState()
    var isLyricsRevealed by remember(track.id) { mutableStateOf(false) }
    val haptic = LocalHapticFeedback.current
    var userScrollPaused by remember(track.id) { mutableStateOf(false) }
    var lastUserScrollMs by remember(track.id) { mutableLongStateOf(0L) }
    var isProgrammaticScroll by remember(track.id) { mutableStateOf(false) }
    var viewportCenterOffsetPx by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    val scrollScope = rememberCoroutineScope()

    // Reset scroll & tracking state when song changes
    LaunchedEffect(track.id) {
        userScrollPaused = false
        isProgrammaticScroll = true
        try {
            listState.scrollToItem(0)
        } finally {
            isProgrammaticScroll = false
        }
    }

    // Detect manual user drags/scrolls so live auto-scroll pauses cleanly while reading ahead
    LaunchedEffect(listState, track.id, isSynced) {
        snapshotFlow { listState.isScrollInProgress }
            .collect { scrolling ->
                if (scrolling && !isProgrammaticScroll && isSynced) {
                    userScrollPaused = true
                    lastUserScrollMs = com.echo.musicplayer.platform.currentTimeMillis()
                }
            }
    }

    // Auto-resume live tracking after brief inactivity while reading ahead
    LaunchedEffect(userScrollPaused, lastUserScrollMs, isSynced, isPlaying) {
        if (isSynced && userScrollPaused && isPlaying) {
            kotlinx.coroutines.delay(4_500L)
            userScrollPaused = false
        }
    }

    // Auto-scroll smoothly into upper-middle reading zone when active line advances
    LaunchedEffect(activeLyricIndex, isPlaying, userScrollPaused, viewportCenterOffsetPx) {
        if (isSynced && isPlaying && !userScrollPaused && activeLyricIndex in lines.indices) {
            isProgrammaticScroll = true
            try {
                listState.animateScrollToItem(
                    index = activeLyricIndex,
                    scrollOffset = -viewportCenterOffsetPx
                )
            } finally {
                isProgrammaticScroll = false
            }
        }
    }

    val edgeFadeBrush = remember {
        Brush.verticalGradient(
            0.0f to Color.Transparent,
            0.08f to Color.Black,
            0.89f to Color.Black,
            1.0f to Color.Transparent
        )
    }

    Box(modifier = modifier.fillMaxSize()) {
        // Static frosted artwork backdrop inside the Lyrics card (zero RenderEffect on scrolling Text rows)
        FrostBlurStageBackdrop(
            artworkUri = track.artworkUri,
            fallbackPrimary = track.primaryColor,
            fallbackSecondary = track.secondaryColor,
            isVideoActive = false,
            enableLiveVideoSampling = false,
            blurRadiusPx = 22f,
            frostedVeilAlpha = 0.28f,
            modifier = Modifier.matchParentSize()
        )
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(Color(0xFF1A1418).copy(alpha = 0.56f))
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp, vertical = 20.dp)
        ) {
            // Top bar: LYRICS on left, clean music-note + sparkle icon (30dp) on right (tap refreshes partial/missing)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = s.lyricsHeader,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold,
                    color = EchoTextPrimary,
                    letterSpacing = 0.5.sp
                )

                val buttonInteraction = remember { MutableInteractionSource() }
                val glassFillAlpha by animateFloatAsState(
                    targetValue = if (isLyricsRevealed) 0.24f else 0.14f,
                    animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
                    label = "lyricsGlassFill"
                )
                val glassBorderAlpha by animateFloatAsState(
                    targetValue = if (isLyricsRevealed) 0.36f else 0.22f,
                    animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
                    label = "lyricsGlassBorder"
                )
                Box(
                    modifier = Modifier
                        .size(36.dp.sdp)
                        .echoPressScale(buttonInteraction, pressedScale = 0.92f)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = glassFillAlpha))
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.White.copy(alpha = 0.14f),
                                    Color.Transparent
                                )
                            )
                        )
                        .border(
                            width = 1.dp.sdp,
                            brush = Brush.linearGradient(
                                colors = listOf(
                                    Color.White.copy(alpha = glassBorderAlpha),
                                    Color.White.copy(alpha = glassBorderAlpha * 0.35f)
                                )
                            ),
                            shape = CircleShape
                        )
                        .combinedClickable(
                            interactionSource = buttonInteraction,
                            indication = null,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                isLyricsRevealed = !isLyricsRevealed
                            },
                            onLongClick = {
                                if (!isLoading) {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    aiScope.launch { lyricsRepo.fetchLyricsForTrack(track, forceRefresh = true) }
                                }
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    EchoPlayerIcon(
                        bitmap = EchoPlayerIcons.lyricsNoteSparkleBitmap,
                        fallbackVector = Icons.Rounded.AutoAwesome,
                        contentDescription = if (isLyricsRevealed) "Blur surrounding lyrics" else "Reveal full lyrics",
                        tint = EchoTextPrimary,
                        size = 22.dp.sdp
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            if (lines.isNotEmpty()) {
                val density = LocalDensity.current
                BoxWithConstraints(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    LaunchedEffect(maxHeight) {
                        viewportCenterOffsetPx = with(density) { (maxHeight * 0.28f).toPx().toInt() }.coerceAtLeast(0)
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                            .drawWithContent {
                                drawContent()
                                drawRect(
                                    brush = edgeFadeBrush,
                                    blendMode = BlendMode.DstIn
                                )
                            }
                    ) {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(top = 12.dp, bottom = 44.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            itemsIndexed(
                                items = lines,
                                key = { index, line -> "lyric_${index}_${line.timestampMs}" },
                                contentType = { _, _ -> "lyric_line" }
                            ) { index, line ->
                                val isActive by remember(index, isSynced) {
                                    derivedStateOf { isSynced && index == activeLyricIndex }
                                }
                                val distanceFromActive by remember(index, isSynced) {
                                    derivedStateOf {
                                        if (!isSynced || activeLyricIndex < 0) 0
                                        else kotlin.math.abs(index - activeLyricIndex)
                                    }
                                }
                                val shouldDim = isSynced && activeLyricIndex >= 0 && !isLyricsRevealed && !isActive
                                LyricLineRow(
                                    line = line,
                                    isSynced = isSynced,
                                    isActive = isActive,
                                    shouldFrost = shouldDim,
                                    distanceFromActive = distanceFromActive,
                                    onToggleRevealAll = { isLyricsRevealed = !isLyricsRevealed },
                                    onSeekToLine = {
                                        val effectiveDurationMs = overrideDurationMs ?: playbackController.durationMs.value
                                        if (isSynced && effectiveDurationMs > 0) {
                                            userScrollPaused = false
                                            val fraction = (line.timestampMs.toFloat() / effectiveDurationMs.toFloat()).coerceIn(0f, 1f)
                                            onSeek(fraction)
                                        }
                                    }
                                )
                            }

                            item(key = "lyrics_footer", contentType = "lyrics_footer") {
                                Spacer(modifier = Modifier.height(16.dp))
                            }
                        }
                    }

                    // Compact floating pill to re-center immediately when user scrolled ahead
                    androidx.compose.animation.AnimatedVisibility(
                        visible = isSynced && userScrollPaused && activeLyricIndex in lines.indices,
                        enter = fadeIn(tween(180)) + scaleIn(initialScale = 0.92f),
                        exit = fadeOut(tween(150)) + scaleOut(targetScale = 0.92f),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 8.dp)
                    ) {
                        val syncInteraction = remember { MutableInteractionSource() }
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(Color(0xFF2D2328).copy(alpha = 0.92f))
                                .border(1.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(50))
                                .clickable(
                                    interactionSource = syncInteraction,
                                    indication = null
                                ) {
                                    userScrollPaused = false
                                    scrollScope.launch {
                                        if (activeLyricIndex in lines.indices) {
                                            isProgrammaticScroll = true
                                            try {
                                                listState.animateScrollToItem(
                                                    index = activeLyricIndex,
                                                    scrollOffset = -viewportCenterOffsetPx
                                                )
                                            } finally {
                                                isProgrammaticScroll = false
                                            }
                                        }
                                    }
                                }
                                .padding(horizontal = 14.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MyLocation,
                                contentDescription = "Sync to current",
                                tint = Color.White,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "Sync to current",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White
                            )
                        }
                    }
                }
            } else if (isLoading) {
                Column(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = "Loading",
                        tint = EchoTextPrimary,
                        modifier = Modifier.size(42.dp)
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    Text(
                        text = s.searchingLyrics,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = EchoTextPrimary
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    Text(
                        text = "Searching lyrics for \"${track.title}\"",
                        fontSize = 13.sp,
                        color = EchoTextSecondary,
                        textAlign = TextAlign.Center
                    )
                }
            } else {
                Column(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = if (errorMessage != null) s.connectionError else s.noLyricsAvailable,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = EchoTextPrimary
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    Text(
                        text = s.tapToAddLyricsManually,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = EchoTextSecondary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(EchoSurfaceVariant)
                            .clickable { onAddLyricsClick() }
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LyricLineRow(
    line: LrcLine,
    isSynced: Boolean,
    isActive: Boolean,
    shouldFrost: Boolean,
    distanceFromActive: Int,
    onToggleRevealAll: () -> Unit,
    onSeekToLine: () -> Unit
) {
    val lineColor by animateColorAsState(
        targetValue = if (isActive) Color.White else EchoTextSecondary,
        animationSpec = tween(durationMillis = 165, easing = FastOutSlowInEasing),
        label = "lyricLineColor"
    )
    val focusSpringFloat = EchoAnimSpecs.snappyFloatSpring
    val lineScale by animateFloatAsState(
        targetValue = when {
            !isSynced -> 1f
            isActive -> 1.03f
            else -> 0.985f
        },
        animationSpec = focusSpringFloat,
        label = "lyricLineScale"
    )
    val targetBlurDp = when {
        !isSynced || isActive || !shouldFrost -> 0.dp
        distanceFromActive <= 1 -> 2.dp.sdp
        distanceFromActive == 2 -> 3.2.dp.sdp
        else -> 4.2.dp.sdp
    }
    val blurDp by animateDpAsState(
        targetValue = targetBlurDp,
        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
        label = "lyricLineBlur"
    )
    val targetAlpha = when {
        !isSynced -> 0.90f
        isActive -> 1f
        !shouldFrost -> 0.88f
        distanceFromActive <= 1 -> 0.72f
        distanceFromActive == 2 -> 0.62f
        else -> 0.50f
    }
    val lineAlpha by animateFloatAsState(
        targetValue = targetAlpha,
        animationSpec = focusSpringFloat,
        label = "lyricLineAlpha"
    )
    val rowInteraction = remember { MutableInteractionSource() }

    Text(
        text = line.text,
        fontFamily = getFontFamilyFor(line.text),
        fontSize = 19.sp,
        fontWeight = if (isActive) FontWeight.ExtraBold else FontWeight.SemiBold,
        color = lineColor,
        lineHeight = 28.sp,
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (blurDp >= 0.5.dp) {
                    Modifier.blur(
                        radius = blurDp,
                        edgeTreatment = BlurredEdgeTreatment.Unbounded
                    )
                } else {
                    Modifier
                }
            )
            .graphicsLayer {
                alpha = lineAlpha
                scaleX = lineScale
                scaleY = lineScale
                transformOrigin = TransformOrigin(0f, 0.5f)
            }
            .clip(RoundedCornerShape(8.dp))
            .then(
                if (isSynced) {
                    Modifier.combinedClickable(
                        interactionSource = rowInteraction,
                        indication = null,
                        onClick = onSeekToLine,
                        onLongClick = onToggleRevealAll
                    )
                } else {
                    Modifier
                }
            )
            .padding(horizontal = 4.dp, vertical = 4.dp)
    )
}

/**
 * Main Player Control Card inner content matching image_47a507.png & #ADA5A9 styling.
 */
@Composable
private fun NormalControlCardContent(
    trackId: String = "",
    trackDurationSeconds: Int,
    isPlaying: Boolean,
    overrideProgress: Float?,
    overrideDurationMs: Long?,
    overridePositionMs: Long?,
    isFavorite: Boolean,
    onToggleFavorite: () -> Unit,
    onSeek: (Float) -> Unit,
    onPlayPauseClick: () -> Unit,
    onPreviousClick: () -> Unit,
    onNextClick: () -> Unit,
    onSleepTimerClick: () -> Unit,
    onEqualizerClick: () -> Unit,
    onMoreOptionsClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val controlAccent = Color(0xFFADA5A9)
    val sleepInteraction = remember { MutableInteractionSource() }
    val eqInteraction = remember { MutableInteractionSource() }
    val favInteraction = remember { MutableInteractionSource() }
    val moreInteraction = remember { MutableInteractionSource() }
    val prevInteraction = remember { MutableInteractionSource() }
    val playInteraction = remember { MutableInteractionSource() }
    val nextInteraction = remember { MutableInteractionSource() }

    val favScale by animateFloatAsState(
        targetValue = if (isFavorite) 1.14f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessHigh),
        label = "favStarScale"
    )

    val windowInfo = LocalGrapheneWindowInfo.current
    val isCompactHeight = windowInfo.isCompactHeight && !windowInfo.isLandscape

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(
                horizontal = if (isCompactHeight) 20.dp.sdp else 24.dp.sdp,
                vertical = if (isCompactHeight) 14.dp.sdp else 22.dp.sdp
            ),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        // Top Row: Sleep moon-z, Equalizer, Favorite star, Circled 3-dots
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(14.dp.sdp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onSleepTimerClick,
                    interactionSource = sleepInteraction,
                    modifier = Modifier
                        .size(38.dp.sdp)
                        .echoPressScale(sleepInteraction, 0.86f)
                ) {
                    EchoSleepMoonZIcon(
                        tint = controlAccent,
                        size = 28.dp.sdp
                    )
                }

                IconButton(
                    onClick = onEqualizerClick,
                    interactionSource = eqInteraction,
                    modifier = Modifier
                        .size(38.dp.sdp)
                        .echoPressScale(eqInteraction, 0.86f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Tune,
                        contentDescription = LocalEchoStrings.current.graphicEqualizer,
                        tint = controlAccent,
                        modifier = Modifier.size(26.dp.sdp)
                    )
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp.sdp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onToggleFavorite,
                    interactionSource = favInteraction,
                    modifier = Modifier
                        .size(40.dp.sdp)
                        .echoPressScale(favInteraction, 0.85f)
                        .graphicsLayer {
                            scaleX = favScale
                            scaleY = favScale
                        }
                ) {
                    Icon(
                        imageVector = if (isFavorite) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                        contentDescription = "Favorite",
                        tint = controlAccent,
                        modifier = Modifier.size(30.dp.sdp)
                    )
                }

                IconButton(
                    onClick = onMoreOptionsClick,
                    interactionSource = moreInteraction,
                    modifier = Modifier
                        .size(40.dp.sdp)
                        .echoPressScale(moreInteraction, 0.86f)
                ) {
                    EchoCircledMoreIcon(
                        tint = controlAccent,
                        size = 28.dp.sdp
                    )
                }
            }
        }

        // Middle Row: Scrubber bar and timestamps
        EchoScrubberBar(
            fallbackDurationSeconds = trackDurationSeconds,
            overrideProgress = overrideProgress,
            overrideDurationMs = overrideDurationMs,
            overridePositionMs = overridePositionMs,
            onSeek = onSeek,
            trackId = trackId,
            trackTint = controlAccent,
            textTint = controlAccent
        )

        // Bottom Row: Chunky Previous, Pause/Play, Next (matching image_47a507.png)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onPreviousClick,
                interactionSource = prevInteraction,
                modifier = Modifier
                    .size(54.dp.sdp)
                    .echoPressScale(prevInteraction, 0.86f)
            ) {
                EchoSkipPreviousIcon(
                    tint = controlAccent,
                    size = 40.dp.sdp
                )
            }

            Spacer(modifier = Modifier.width(28.dp.sdp))

            val isStreamLoading = rememberIsPlaybackStreamLoading(overrideProgress)
            IconButton(
                onClick = onPlayPauseClick,
                interactionSource = playInteraction,
                modifier = Modifier
                    .size(58.dp.sdp)
                    .echoPressScale(playInteraction, 0.86f)
            ) {
                if (isStreamLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(26.dp.sdp),
                        strokeWidth = 2.6.dp.sdp,
                        color = controlAccent
                    )
                } else {
                    EchoPlayPauseTransition(isPlaying = isPlaying) { playing ->
                        if (playing) {
                            EchoPauseIcon(
                                tint = controlAccent,
                                size = 42.dp.sdp
                            )
                        } else {
                            EchoPlayIcon(
                                tint = controlAccent,
                                size = 42.dp.sdp
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.width(28.dp.sdp))

            IconButton(
                onClick = onNextClick,
                interactionSource = nextInteraction,
                modifier = Modifier
                    .size(54.dp.sdp)
                    .echoPressScale(nextInteraction, 0.86f)
            ) {
                EchoSkipNextIcon(
                    tint = controlAccent,
                    size = 40.dp.sdp
                )
            }
        }
    }
}

@Composable
private fun rememberIsPlaybackStreamLoading(overrideProgress: Float?): Boolean {
    val playbackController = remember { GrapheneServices.activePlaybackController() }
    val playbackUiState by playbackController.playbackUiState.collectAsState()
    return overrideProgress == null &&
        (playbackUiState.isBuffering || playbackUiState.isResolvingStream)
}
