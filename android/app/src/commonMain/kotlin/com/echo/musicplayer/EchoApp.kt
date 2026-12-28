package com.echo.musicplayer

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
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
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerSnapDistance
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalGraphicsContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import kotlin.math.absoluteValue
import kotlinx.coroutines.flow.distinctUntilChanged
import com.echo.musicplayer.data.MusicRepository
import com.echo.musicplayer.data.ScanningStatus
import com.echo.musicplayer.di.GrapheneServices
import com.echo.musicplayer.domain.model.toTrackItem
import com.echo.musicplayer.model.Track
import com.echo.musicplayer.music.download.PLAYLIST_DOWNLOAD_ID
import com.echo.musicplayer.platform.EchoBackHandler
import com.echo.musicplayer.platform.PlatformStorage
import com.echo.musicplayer.platform.supportsTrueBackdropBlur
import com.echo.musicplayer.playback.EchoPlaybackManager
import com.echo.musicplayer.player.RepeatModeState
import com.echo.musicplayer.settings.AppStyleMode
import com.echo.musicplayer.settings.EchoPreferencesManager
import com.echo.musicplayer.settings.SearchIconPosition
import com.echo.musicplayer.ui.components.AmbientLightStageBackdrop
import com.echo.musicplayer.ui.components.EchoDockBackdropHolder
import com.echo.musicplayer.ui.components.EchoExpandingHeader
import com.echo.musicplayer.ui.components.EchoReusableHomeSearchOverlay
import com.echo.musicplayer.ui.components.FrostBlurStageBackdrop
import com.echo.musicplayer.ui.components.GrapheneBottomNavBarWithSearch
import com.echo.musicplayer.ui.components.GrapheneReleaseNotesDialog
import com.echo.musicplayer.ui.components.GrapheneSplashOverlay
import com.echo.musicplayer.ui.components.GrapheneStartupUpdateBanner
import com.echo.musicplayer.ui.components.GridMeshBackground
import com.echo.musicplayer.ui.components.LocalEchoAdaptiveMetrics
import com.echo.musicplayer.ui.components.LocalEchoDockBackdrop
import com.echo.musicplayer.ui.components.LocalEchoTransitionBusy
import com.echo.musicplayer.ui.components.LocalGrapheneProportionalScale
import com.echo.musicplayer.ui.components.LocalGrapheneScale
import com.echo.musicplayer.ui.components.LocalGrapheneWindowInfo
import com.echo.musicplayer.ui.components.PermissionRationaleDialog
import com.echo.musicplayer.ui.components.PersistentNowPlayingBar
import com.echo.musicplayer.ui.components.ScanningProgressDialog
import com.echo.musicplayer.ui.components.computeEchoAdaptiveMetrics
import com.echo.musicplayer.ui.components.rememberGrapheneWindowInfo
import com.echo.musicplayer.ui.components.rememberHasActiveVideo
import com.echo.musicplayer.ui.components.rememberProportionalScale
import com.echo.musicplayer.ui.components.sdp
import com.echo.musicplayer.ui.navigation.EchoScreen
import com.echo.musicplayer.ui.screens.ArtistScreen
import com.echo.musicplayer.ui.screens.DirectoryScreen
import com.echo.musicplayer.ui.screens.HistoryScreen
import com.echo.musicplayer.ui.screens.HomeScreen
import com.echo.musicplayer.ui.screens.LyricsScreen
import com.echo.musicplayer.ui.screens.MostListenedCoverSheet
import com.echo.musicplayer.ui.screens.MostListenedScreen
import com.echo.musicplayer.ui.screens.NowPlayingScreen
import com.echo.musicplayer.ui.screens.PlaylistScreen
import com.echo.musicplayer.ui.screens.ProfileScreen
import com.echo.musicplayer.ui.screens.SearchScreen
import com.echo.musicplayer.ui.screens.SettingsScreen
import com.echo.musicplayer.ui.screens.TasteOnboardingScreen
import com.echo.musicplayer.ui.theme.EchoBackground
import com.echo.musicplayer.ui.theme.EchoSurface
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Root Application Composable.
 * Follows a strict mobile portrait form factor matching the Figma reference (ECHO_2.jpg).
 * Phase 5 Architecture:
 * - Backed by central EchoPlaybackManager (ExoPlayer + MediaSessionService on Android).
 * - Backed by single-source-of-truth MusicRepository (MediaStore Scanner).
 * - Navigation is handled by the custom expanding header container.
 * - Mini-player anchored at bottom across all screens with shared live playback state.
 */
@Composable
fun EchoApp(
    initialScreen: EchoScreen = EchoScreen.Home,
    initialOriginatingScreen: EchoScreen = EchoScreen.Home,
    initialTrackIndex: Int = 0,
    initialQueueExpanded: Boolean = false,
    initialLyricsExpanded: Boolean = false,
    initialSheet: String? = null,
    initialPositionMs: Long = 0L,
    initialMenuOpen: Boolean = false,
    initialMenuScrollToBottom: Boolean = false,
    initialSearchOpen: Boolean = false,
    initialSearchQuery: String = "",
    showLaunchOverlay: Boolean = true,
    externalOpenPlayerTick: Int = 0,
    onRequestPermission: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onRescan: () -> Unit = {}
) {
    val playbackManager = remember { EchoPlaybackManager.instance }
    val graphenePlayback = remember { GrapheneServices.activePlaybackController() }
    val repository = remember { MusicRepository.instance }
    val coroutineScope = rememberCoroutineScope()

    // 1. Reactive state from unified playback facade & repository
    val currentDomainTrack by graphenePlayback.currentTrack.collectAsState()
    val currentTrackNullable by playbackManager.currentTrack.collectAsState()
    val isPlaybackDismissed by playbackManager.isDismissed.collectAsState()
    val isPlaying by graphenePlayback.isPlaying.collectAsState()
    val queue by playbackManager.queue.collectAsState()
    val isShuffle by graphenePlayback.isShuffleEnabled.collectAsState()
    val repeatModeState by graphenePlayback.repeatMode.collectAsState()
    val repeatMode = when (repeatModeState) {
        RepeatModeState.OFF -> 0
        RepeatModeState.ONE -> 1
        RepeatModeState.ALL -> 2
    }
    val playbackError by graphenePlayback.playbackError.collectAsState()
    val scanningStatus by repository.scanningStatus.collectAsState()
    val scannedTracks by repository.tracks.collectAsState()
    val favoriteIds by repository.favoriteIds.collectAsState()
    val isInitialLoadComplete by repository.isInitialLoadComplete.collectAsState()

    val mostListenedCoverUri by repository.mostListenedCover.collectAsState()

    val allTracks = if (queue.isNotEmpty()) queue else scannedTracks
    // Fallback completion signal when hosted without MainActivity's IO startup pipeline
    LaunchedEffect(showLaunchOverlay) {
        if (showLaunchOverlay) {
            repository.markInitialLoadComplete()
        }
    }
    var introDismissed by remember { mutableStateOf(!showLaunchOverlay) }
    var isIntroExitingDirect by remember { mutableStateOf(!showLaunchOverlay) }
    val isLaunchLoading = !isInitialLoadComplete
    val hasCompletedTasteOnboarding by EchoPreferencesManager.instance.hasCompletedTasteOnboarding.collectAsState()
    var showManualTasteOnboarding by remember { mutableStateOf(false) }
    val shouldShowTasteOnboarding = !isLaunchLoading && (!hasCompletedTasteOnboarding || showManualTasteOnboarding)
    val baseCurrentTrack: Track = currentTrackNullable
        ?: currentDomainTrack?.toLegacyTrack()
        ?: allTracks.firstOrNull()
        ?: Track(
            id = "none",
            title = if (isLaunchLoading) com.echo.musicplayer.platform.AppBranding.appName else "No Track",
            artist = if (isLaunchLoading) "" else com.echo.musicplayer.platform.AppBranding.appName,
            album = "",
            durationSeconds = 0
        )
    val currentTrack: Track = remember(baseCurrentTrack, favoriteIds) {
        baseCurrentTrack.copy(
            isFavorite = repository.isFavorite(baseCurrentTrack) || baseCurrentTrack.isFavorite
        )
    }

    // 2. Navigation State
    var currentScreen by remember { mutableStateOf<EchoScreen>(initialScreen) }
    var originatingScreen by remember { mutableStateOf<EchoScreen>(initialOriginatingScreen) }
    val backStack = remember {
        mutableStateListOf<EchoScreen>().apply {
            if (initialScreen != EchoScreen.Home) {
                add(initialOriginatingScreen)
            }
            add(initialScreen)
        }
    }

    var isMenuOpen by remember { mutableStateOf(initialMenuOpen) }
    var isSearchOpen by remember { mutableStateOf(initialSearchOpen) }
    var isHomeSearchOpen by remember { mutableStateOf(false) }
    var showMostListenedCoverSheet by remember { mutableStateOf(false) }
    var isProfileModalSheetOpen by remember { mutableStateOf(false) }
    var isWrappedStoryOpen by remember { mutableStateOf(false) }
    var activeInlineSearchScreen by remember { mutableStateOf<EchoScreen?>(null) }
    var searchQueryState by remember { mutableStateOf(initialSearchQuery) }
    var searchFilterState by remember { mutableStateOf(com.echo.musicplayer.music.domain.SearchFilterType.SONGS) }
    val globalOverlaySearchController = com.echo.musicplayer.music.search.rememberScopedOnlineSearchController(
        com.echo.musicplayer.music.search.SearchContextScope.ALL
    )
    var showRationaleDialog by remember { mutableStateOf(false) }

    // Clear inline or overlay search on back only when Search is the active top overlay (never steal Back from NowPlaying)
    EchoBackHandler(enabled = isSearchOpen && !isMenuOpen && currentScreen != EchoScreen.NowPlaying) {
        isSearchOpen = false
    }
    EchoBackHandler(enabled = isHomeSearchOpen && !isMenuOpen && currentScreen != EchoScreen.NowPlaying) {
        isHomeSearchOpen = false
    }
    EchoBackHandler(enabled = !isSearchOpen && !isHomeSearchOpen && !isMenuOpen && currentScreen != EchoScreen.NowPlaying && activeInlineSearchScreen != null) {
        activeInlineSearchScreen = null
    }

    // Initial track selection if non-default provided
    LaunchedEffect(initialTrackIndex, initialPositionMs) {
        if (initialTrackIndex in 0 until allTracks.size) {
            val target = allTracks[initialTrackIndex]
            if (initialScreen == EchoScreen.NowPlaying) {
                playbackManager.playTrack(target, allTracks)
                if (initialPositionMs > 0L) {
                    playbackManager.seekTo(initialPositionMs)
                }
            }
        }
    }

    LaunchedEffect(playbackError) {
        playbackError?.let { err ->
            if (!err.canRetry || !err.isNetworkError || err.retryCount >= 2) {
                PlatformStorage.showToast(err.message)
                if (!err.canRetry) {
                    graphenePlayback.clearError()
                }
            }
        }
    }

    val onPlayerSeek: (Float) -> Unit = remember(graphenePlayback) {
        { fraction -> graphenePlayback.seekTo((fraction * graphenePlayback.durationMs.value).toLong()) }
    }
    val onToggleShuffle = remember(graphenePlayback) { { graphenePlayback.toggleShuffle() } }
    val onCycleRepeatMode = remember(graphenePlayback) { { graphenePlayback.cycleRepeatMode() } }
    val onToggleCurrentFavorite = remember(repository, graphenePlayback, currentTrack) {
        {
            val activeId = currentTrack.id.takeIf { it.isNotBlank() && it != "none" }
                ?: graphenePlayback.currentTrack.value?.id
            if (!activeId.isNullOrBlank() && activeId != "none") {
                repository.toggleFavorite(activeId, currentTrack)
            }
        }
    }

    // 3. Playback Controller Actions routed through independent GraphenePlaybackController
    val playNextTrack = remember(graphenePlayback) {
        { graphenePlayback.skipToNext() }
    }

    val playPreviousTrack = remember(graphenePlayback) {
        { graphenePlayback.skipToPrevious() }
    }

    val selectTrack: (Track) -> Unit = remember(graphenePlayback) {
        { selected ->
            val selectedItem = selected.toTrackItem()
            val existingQueue = graphenePlayback.queue.value
            val preservedQueue = if (existingQueue.any { it.id == selectedItem.id }) {
                existingQueue
            } else {
                listOf(selectedItem)
            }
            graphenePlayback.playTrack(selectedItem, preservedQueue)
        }
    }

    val togglePlayPause = remember(graphenePlayback) {
        { graphenePlayback.togglePlayPause() }
    }

    val toggleMenu = remember {
        { isMenuOpen = !isMenuOpen }
    }

    // 4. Downloads-Only Library Refresh (zero local device MediaStore audio scanning)
    val triggerScan: () -> Unit = {
        onRescan()
        coroutineScope.launch {
            runCatching {
                GrapheneServices.unifiedLibraryRepository?.triggerNonDestructiveRescan()
                Unit
            }
            repository.setScanningStatus(ScanningStatus.Idle)
        }
    }

    // 5. Navigation Handlers & Strict Page & Swipe Order:
    // Home <-> Playlist <-> Artist <-> History <-> Settings
    val pagerScreens = remember {
        listOf(
            EchoScreen.Home,
            EchoScreen.Playlist,
            EchoScreen.Artists,
            EchoScreen.History,
            EchoScreen.Settings
        )
    }

    val initialPageIndex = remember(initialScreen) {
        pagerScreens.indexOf(initialScreen).coerceAtLeast(0)
    }
    val pagerState = rememberPagerState(
        initialPage = initialPageIndex,
        pageCount = { pagerScreens.size }
    )
    val isPagerScreen = currentScreen in pagerScreens
    LaunchedEffect(isPagerScreen, pagerState.currentPage) {
        if (!isPagerScreen || pagerScreens[pagerState.currentPage] != EchoScreen.History) {
            isWrappedStoryOpen = false
        }
    }

    // Sync user swipe settle -> currentScreen (single directional sync, zero rebound loop)
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }
            .distinctUntilChanged()
            .collect { settledIdx ->
                val targetScreen = pagerScreens.getOrNull(settledIdx) ?: return@collect
                if (currentScreen in pagerScreens && currentScreen != targetScreen) {
                    if (targetScreen != EchoScreen.Playlist) {
                        repository.setActivePlaylistDetailId(null)
                    }
                    if (targetScreen != EchoScreen.Artists) {
                        repository.setActiveArtistDetailId(null)
                        repository.setPreviewArtist(null)
                    }
                    if (activeInlineSearchScreen != null && activeInlineSearchScreen != targetScreen) {
                        activeInlineSearchScreen = null
                    }
                    isHomeSearchOpen = false
                    currentScreen = targetScreen
                    if (backStack.lastOrNull() != targetScreen) {
                        backStack.add(targetScreen)
                    }
                }
            }
    }

    val pagerSpringSpec = remember {
        spring<Float>(
            dampingRatio = 0.90f,
            stiffness = 420f
        )
    }
    val isUiTransitioning by remember(pagerState) {
        derivedStateOf { pagerState.isScrollInProgress }
    }

    LaunchedEffect(externalOpenPlayerTick) {
        if (externalOpenPlayerTick > 0 && currentTrack.id != "none" && currentScreen != EchoScreen.NowPlaying) {
            originatingScreen = if (currentScreen in pagerScreens) currentScreen else EchoScreen.Home
            backStack.add(EchoScreen.NowPlaying)
            currentScreen = EchoScreen.NowPlaying
        }
    }

    val navigateTo: (EchoScreen) -> Unit = { screen ->
        val isOverlayDestination = screen !in pagerScreens
        val targetPageIdx = pagerScreens.indexOf(screen)
        // Never wipe Sub-Playlist / Sub-Artist state when opening Player / Lyrics / Directory / Search overlay.
        if (!isOverlayDestination) {
            if (screen != EchoScreen.Playlist) {
                repository.setActivePlaylistDetailId(null)
            }
            if (screen != EchoScreen.Artists) {
                repository.setActiveArtistDetailId(null)
                repository.setPreviewArtist(null)
            }
            if (activeInlineSearchScreen != null && activeInlineSearchScreen != screen) {
                activeInlineSearchScreen = null
            }
            isHomeSearchOpen = false
        }
        if (currentScreen != screen) {
            backStack.add(screen)
            currentScreen = screen
        }
        if (targetPageIdx >= 0 && pagerState.currentPage != targetPageIdx) {
            coroutineScope.launch {
                pagerState.scrollToPage(targetPageIdx)
            }
        }
    }

    val popBack: () -> Unit = {
        val leavingScreen = currentScreen
        val prevScreen = if (backStack.size > 1) {
            backStack.removeAt(backStack.lastIndex)
            backStack.last()
        } else {
            backStack.clear()
            backStack.add(EchoScreen.Home)
            EchoScreen.Home
        }
        val returningFromOverlay = leavingScreen == EchoScreen.NowPlaying ||
            leavingScreen == EchoScreen.Lyrics ||
            leavingScreen == EchoScreen.Directory ||
            leavingScreen == EchoScreen.MostListened ||
            leavingScreen == EchoScreen.Profile
        if (!returningFromOverlay) {
            isHomeSearchOpen = false
            isSearchOpen = false
        }
        currentScreen = prevScreen
        val targetPageIdx = pagerScreens.indexOf(prevScreen)
        // Return immediately without disturbing active sub-detail or saved list scroll position
        if (targetPageIdx >= 0 && pagerState.currentPage != targetPageIdx) {
            coroutineScope.launch {
                pagerState.scrollToPage(targetPageIdx)
            }
        }
    }

    // Stabilized screen callbacks so HorizontalPager children never reallocate closures on swipe/state ticks
    val onOpenNowPlayingFrom: (EchoScreen, Track) -> Unit = remember(selectTrack) {
        { sourceScreen, track ->
            selectTrack(track)
            originatingScreen = sourceScreen
            navigateTo(EchoScreen.NowPlaying)
        }
    }
    val onHomeTrackSelect = remember(onOpenNowPlayingFrom) { { track: Track -> onOpenNowPlayingFrom(EchoScreen.Home, track) } }
    val onPlaylistTrackSelect = remember(onOpenNowPlayingFrom) { { track: Track -> onOpenNowPlayingFrom(EchoScreen.Playlist, track) } }
    val onArtistTrackSelect = remember(onOpenNowPlayingFrom) { { track: Track -> onOpenNowPlayingFrom(EchoScreen.Artists, track) } }
    val onHistoryTrackSelect = remember(onOpenNowPlayingFrom) { { track: Track -> onOpenNowPlayingFrom(EchoScreen.History, track) } }
    val onHomeMiniPlayerClick = remember {
        {
            originatingScreen = EchoScreen.Home
            navigateTo(EchoScreen.NowPlaying)
        }
    }
    val onGoToArtistFromPlayer = remember(currentTrack, currentScreen) {
        {
            repository.openArtistForTrack(currentTrack)
            originatingScreen = currentScreen
            navigateTo(EchoScreen.Artists)
        }
    }
    val onOpenSearch = remember { { isHomeSearchOpen = true } }

    // Base pager back handler (lowest priority, overridden by detail / overlay / menu / search handlers below)
    EchoBackHandler(enabled = isPagerScreen && !isHomeSearchOpen && (backStack.size > 1 || currentScreen != EchoScreen.Home)) {
        popBack()
    }

    val fluidFadeEasing = remember { CubicBezierEasing(0.22f, 1f, 0.36f, 1f) }
    val overlayAlpha by animateFloatAsState(
        targetValue = if (isMenuOpen) 0.65f else 0f,
        animationSpec = tween(durationMillis = 200, easing = fluidFadeEasing),
        label = "overlayAlpha"
    )

    val isNowPlayingFullscreen = currentScreen == EchoScreen.NowPlaying
    val appStyleMode by EchoPreferencesManager.instance.appStyleMode.collectAsState()
    val searchIconPosition by EchoPreferencesManager.instance.searchIconPosition.collectAsState()
    val videoInPlayerBackdrop by EchoPreferencesManager.instance.videoInPlayer.collectAsState()
    val hasActiveVideoBackdrop by rememberHasActiveVideo()
    val isVideoBackdropActive = videoInPlayerBackdrop && hasActiveVideoBackdrop
    val rootAppBackground = when (appStyleMode) {
        AppStyleMode.DEFAULT_THEME -> EchoBackground
        AppStyleMode.AMBIENT_THEME -> Color(0xFF121114)
        AppStyleMode.FROST_GLASS_THEME -> Color(0xFF19161B)
    }

    val isHostContentRevealed = if (showLaunchOverlay) {
        !isLaunchLoading && (introDismissed || isIntroExitingDirect)
    } else {
        !isLaunchLoading
    }
    val revealScale by animateFloatAsState(
        targetValue = if (isHostContentRevealed) 1f else 0.985f,
        animationSpec = tween(durationMillis = 280, easing = fluidFadeEasing),
        label = "launchRevealScale"
    )
    val revealAlpha by animateFloatAsState(
        targetValue = if (isHostContentRevealed) 1f else 0f,
        animationSpec = tween(durationMillis = 280, easing = fluidFadeEasing),
        label = "launchRevealAlpha"
    )

    // Root container: Full-bleed edge-to-edge viewport across all tablets, foldables, and phone aspect ratios
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(rootAppBackground)
    ) {
        val proportionalScale = rememberProportionalScale(maxWidth, maxHeight)
        val adaptiveMetrics = remember(maxWidth, maxHeight) {
            computeEchoAdaptiveMetrics(maxWidth, maxHeight)
        }
        val windowInfo = rememberGrapheneWindowInfo(maxWidth, maxHeight)
        val viewportModifier = Modifier.fillMaxSize()
        val graphicsContext = LocalGraphicsContext.current
        val dockBackdropLayer = remember(graphicsContext) { graphicsContext.createGraphicsLayer() }
        DisposableEffect(graphicsContext, dockBackdropLayer) {
            onDispose { graphicsContext.releaseGraphicsLayer(dockBackdropLayer) }
        }
        val dockBackdropHolder = remember(dockBackdropLayer) { EchoDockBackdropHolder(dockBackdropLayer) }
        val supportsDockBackdropBlur = remember { supportsTrueBackdropBlur() }

        CompositionLocalProvider(
            LocalGrapheneScale provides proportionalScale.uiScale,
            LocalGrapheneProportionalScale provides proportionalScale,
            LocalGrapheneWindowInfo provides windowInfo,
            LocalEchoAdaptiveMetrics provides adaptiveMetrics,
            LocalEchoTransitionBusy provides isUiTransitioning,
            LocalEchoDockBackdrop provides dockBackdropHolder
        ) {
            Box(modifier = viewportModifier) {
            val hasLoadedTrack = currentTrack.id != "none"
            val backdropArtworkUri = if (hasLoadedTrack) currentTrack.artworkUri else ""
            val backdropFallbackPrimary = if (hasLoadedTrack) currentTrack.primaryColor else EchoBackground
            val backdropFallbackSecondary = if (hasLoadedTrack) currentTrack.secondaryColor else EchoSurface
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(rootAppBackground)
                    .onGloballyPositioned { coords ->
                        dockBackdropHolder.rootOriginInRoot = coords.positionInRoot()
                    }
                    .drawWithContent {
                        if (supportsDockBackdropBlur &&
                            !isUiTransitioning &&
                            isPagerScreen &&
                            !isMenuOpen &&
                            !isNowPlayingFullscreen &&
                            !isSearchOpen &&
                            !isHomeSearchOpen &&
                            activeInlineSearchScreen == null &&
                            !shouldShowTasteOnboarding
                        ) {
                            dockBackdropHolder.isRecording = true
                            try {
                                dockBackdropHolder.layer.record {
                                    this@drawWithContent.drawContent()
                                }
                                dockBackdropHolder.hasValidFrame =
                                    !dockBackdropHolder.layer.isReleased &&
                                        dockBackdropHolder.layer.size.width > 0 &&
                                        dockBackdropHolder.layer.size.height > 0
                            } finally {
                                dockBackdropHolder.isRecording = false
                            }
                            if (dockBackdropHolder.canDraw()) {
                                drawLayer(dockBackdropHolder.layer)
                            } else {
                                drawContent()
                            }
                        } else {
                            drawContent()
                        }
                    }
            ) {
            when (appStyleMode) {
                AppStyleMode.DEFAULT_THEME -> Unit
                AppStyleMode.AMBIENT_THEME -> {
                    AmbientLightStageBackdrop(
                        artworkUri = backdropArtworkUri,
                        fallbackPrimary = backdropFallbackPrimary,
                        fallbackSecondary = backdropFallbackSecondary,
                        isVideoActive = hasLoadedTrack && isVideoBackdropActive,
                        enableLiveVideoSampling = isPlaying && !isNowPlayingFullscreen && !isUiTransitioning,
                        mediaCenterYFraction = 0.28f,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                AppStyleMode.FROST_GLASS_THEME -> {
                    FrostBlurStageBackdrop(
                        artworkUri = backdropArtworkUri,
                        fallbackPrimary = backdropFallbackPrimary,
                        fallbackSecondary = backdropFallbackSecondary,
                        isVideoActive = false,
                        enableLiveVideoSampling = false,
                        blurRadiusPx = 28f,
                        frostedVeilAlpha = 0.16f,
                        amplifyAmbientDiffusion = false,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
            val contentModifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = revealScale
                    scaleY = revealScale
                    alpha = if (showLaunchOverlay) revealAlpha else 1f
                }

            // Main Screen Content isolated from dockBackdropHolder recording
            CompositionLocalProvider(LocalEchoDockBackdrop provides null) {
            Box(modifier = contentModifier) {
                val hidePagerBehindOverlay = !isPagerScreen || isSearchOpen
                val pagerContainerAlpha = if (hidePagerBehindOverlay) 0f else 1f
                // Base Horizontal Pager for primary pages (Home <-> Playlist <-> Artist <-> History <-> Settings)
                HorizontalPager(
                    state = pagerState,
                    beyondViewportPageCount = 4,
                    key = { page -> pagerScreens[page].route },
                    userScrollEnabled = false,
                    flingBehavior = PagerDefaults.flingBehavior(
                        state = pagerState,
                        pagerSnapDistance = PagerSnapDistance.atMost(1),
                        snapAnimationSpec = pagerSpringSpec
                    ),
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            alpha = pagerContainerAlpha
                        }
                ) { page ->
                    val pageScreen = pagerScreens[page]
                    val pageBottomPadding = 142.dp.sdp
                    CompositionLocalProvider(
                        com.echo.musicplayer.ui.components.LocalEchoBottomBarPadding provides pageBottomPadding
                    ) {
                        Box(modifier = Modifier.fillMaxSize()) {
                        when (pageScreen) {
                            EchoScreen.Home -> {
                                HomeScreen(
                                    currentTrack = currentTrack,
                                    isPlaying = isPlaying,
                                    onTrackSelect = onHomeTrackSelect,
                                    onPlayPauseClick = togglePlayPause,
                                    onPreviousClick = playPreviousTrack,
                                    onNextClick = playNextTrack,
                                    isScreenActive = isPagerScreen && currentScreen == EchoScreen.Home && !isMenuOpen && !isSearchOpen && !isHomeSearchOpen && !showMostListenedCoverSheet,
                                    onSearchClick = {
                                        activeInlineSearchScreen = if (activeInlineSearchScreen == EchoScreen.Home) {
                                            null
                                        } else {
                                            EchoScreen.Home
                                        }
                                    },
                                    onMiniPlayerClick = onHomeMiniPlayerClick,
                                    isSearchActive = activeInlineSearchScreen == EchoScreen.Home,
                                    onCloseSearch = { activeInlineSearchScreen = null },
                                    onOpenNowPlaying = {
                                        originatingScreen = EchoScreen.Home
                                        navigateTo(EchoScreen.NowPlaying)
                                    },
                                    onOpenMostListened = {
                                        originatingScreen = EchoScreen.Home
                                        navigateTo(EchoScreen.MostListened)
                                    },
                                    showBackgroundGrid = false
                                )
                            }

                            EchoScreen.Playlist -> {
                                PlaylistScreen(
                                    currentTrack = currentTrack,
                                    onTrackSelect = onPlaylistTrackSelect,
                                    isScreenActive = isPagerScreen && currentScreen == EchoScreen.Playlist && !isMenuOpen && !isSearchOpen && !isHomeSearchOpen,
                                    isSearchActive = activeInlineSearchScreen == EchoScreen.Playlist,
                                    onCloseSearch = { activeInlineSearchScreen = null },
                                    onOpenNowPlaying = {
                                        originatingScreen = EchoScreen.Playlist
                                        navigateTo(EchoScreen.NowPlaying)
                                    }
                                )
                            }

                            EchoScreen.Artists -> {
                                ArtistScreen(
                                    currentTrack = currentTrack,
                                    onTrackSelect = onArtistTrackSelect,
                                    isScreenActive = isPagerScreen && currentScreen == EchoScreen.Artists && !isMenuOpen && !isSearchOpen && !isHomeSearchOpen,
                                    isSearchActive = activeInlineSearchScreen == EchoScreen.Artists,
                                    onOpenSearch = { isHomeSearchOpen = true },
                                    onCloseSearch = { activeInlineSearchScreen = null },
                                    onOpenNowPlaying = {
                                        originatingScreen = EchoScreen.Artists
                                        navigateTo(EchoScreen.NowPlaying)
                                    }
                                )
                            }

                            EchoScreen.History -> {
                                HistoryScreen(
                                    currentTrack = currentTrack,
                                    onTrackSelect = onHistoryTrackSelect,
                                    onOpenNowPlaying = {
                                        originatingScreen = EchoScreen.History
                                        navigateTo(EchoScreen.NowPlaying)
                                    },
                                    onOpenHome = {
                                        navigateTo(EchoScreen.Home)
                                    },
                                    onOpenSearch = {
                                        isHomeSearchOpen = true
                                    },
                                    onStoryVisibilityChanged = { isWrappedStoryOpen = it },
                                    showBackgroundGrid = false
                                )
                            }

                            EchoScreen.Settings -> {
                                SettingsScreen(
                                    onRescanClick = triggerScan,
                                    onOpenDownloads = {
                                        originatingScreen = EchoScreen.Settings
                                        repository.setActivePlaylistDetailId(PLAYLIST_DOWNLOAD_ID)
                                        navigateTo(EchoScreen.Playlist)
                                    },
                                    onOpenTasteOnboarding = {
                                        EchoPreferencesManager.instance.resetTasteOnboarding()
                                        showManualTasteOnboarding = true
                                    },
                                    showBackgroundGrid = false
                                )
                            }

                            else -> Unit
                        }
                    }
                    }
                }

                // Overlay Transition Layer for non-pager screens (NowPlaying, Lyrics, Directory, Search, MostListened)
                val playerSpringOffsetSpec = remember {
                    spring<IntOffset>(
                        dampingRatio = 0.86f,
                        stiffness = 500f
                    )
                }
                val playerSpringFloatSpec = remember {
                    spring<Float>(
                        dampingRatio = 0.86f,
                        stiffness = 500f
                    )
                }
                AnimatedContent(
                    targetState = if (isPagerScreen) null else currentScreen,
                    transitionSpec = {
                        if (targetState == EchoScreen.NowPlaying) {
                            (slideInVertically(animationSpec = playerSpringOffsetSpec) { (it * 0.28f).toInt() } +
                                    scaleIn(
                                        initialScale = 0.93f,
                                        animationSpec = playerSpringFloatSpec
                                    ) +
                                    fadeIn(animationSpec = tween(220, easing = FastOutSlowInEasing)))
                                .togetherWith(ExitTransition.None)
                        } else if (initialState == EchoScreen.NowPlaying && targetState == null) {
                            EnterTransition.None
                                .togetherWith(
                                    slideOutVertically(animationSpec = playerSpringOffsetSpec) { (it * 0.28f).toInt() } +
                                            scaleOut(
                                                targetScale = 0.93f,
                                                animationSpec = playerSpringFloatSpec
                                            ) +
                                            fadeOut(animationSpec = tween(190, easing = FastOutSlowInEasing))
                                )
                        } else {
                            (fadeIn(animationSpec = tween(260, easing = fluidFadeEasing)) +
                                    scaleIn(
                                        initialScale = 0.965f,
                                        animationSpec = playerSpringFloatSpec
                                    )) togetherWith
                                    (fadeOut(animationSpec = tween(240, easing = fluidFadeEasing)) +
                                        scaleOut(targetScale = 0.985f, animationSpec = playerSpringFloatSpec))
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                    label = "OverlayScreenTransition"
                ) { overlayScreen ->
                    val overlayBottomPad = if (overlayScreen == EchoScreen.NowPlaying) 0.dp else 82.dp.sdp
                    CompositionLocalProvider(
                        com.echo.musicplayer.ui.components.LocalEchoBottomBarPadding provides overlayBottomPad
                    ) {
                    when (overlayScreen) {
                        null -> Unit

                        EchoScreen.Directory -> {
                            DirectoryScreen(
                                currentTrack = currentTrack,
                                onTrackSelect = { track ->
                                    val dirQueue = repository.tracks.value.map { it.toTrackItem() }
                                    val selectedItem = track.toTrackItem()
                                    val targetQueue = if (dirQueue.any { it.id == selectedItem.id }) dirQueue else listOf(selectedItem)
                                    graphenePlayback.playTrack(selectedItem, targetQueue)
                                    originatingScreen = EchoScreen.Directory
                                    navigateTo(EchoScreen.NowPlaying)
                                },
                                isMenuOpen = isMenuOpen,
                                onToggleMenu = { isMenuOpen = !isMenuOpen }
                            )
                        }

                        EchoScreen.Lyrics -> {
                            LyricsScreen(
                                currentTrack = currentTrack,
                                isPlaying = isPlaying,
                                onPlayPauseClick = togglePlayPause
                            )
                        }

                        EchoScreen.NowPlaying -> {
                            NowPlayingScreen(
                                track = currentTrack,
                                isPlaying = isPlaying,
                                queue = queue,
                                isShuffle = isShuffle,
                                repeatMode = repeatMode,
                                isFavorite = currentTrack.isFavorite,
                                originatingScreen = originatingScreen,
                                isMenuOpen = isMenuOpen,
                                onToggleMenu = { isMenuOpen = !isMenuOpen },
                                onSearchClick = onOpenSearch,
                                onPlayPauseClick = togglePlayPause,
                                onPreviousClick = playPreviousTrack,
                                onNextClick = playNextTrack,
                                onSeek = onPlayerSeek,
                                onToggleShuffle = onToggleShuffle,
                                onCycleRepeatMode = onCycleRepeatMode,
                                onToggleFavorite = onToggleCurrentFavorite,
                                onTrackSelect = selectTrack,
                                onCollapseClick = popBack,
                                onLyricsClick = {},
                                onGoToArtist = onGoToArtistFromPlayer,
                                initialQueueExpanded = initialQueueExpanded,
                                initialLyricsExpanded = initialLyricsExpanded,
                                initialSheet = initialSheet
                            )
                        }

                        EchoScreen.Search -> {
                            SearchScreen(
                                currentTrack = currentTrack,
                                initialQuery = searchQueryState,
                                initialFilter = searchFilterState,
                                onQueryChange = { searchQueryState = it },
                                onFilterChange = { searchFilterState = it },
                                onTrackSelect = { track ->
                                    selectTrack(track)
                                    originatingScreen = EchoScreen.Search
                                    navigateTo(EchoScreen.NowPlaying)
                                },
                                onOpenNowPlaying = {
                                    originatingScreen = EchoScreen.Search
                                    navigateTo(EchoScreen.NowPlaying)
                                },
                                onOpenDownloads = {
                                    originatingScreen = EchoScreen.Search
                                    repository.setActivePlaylistDetailId(PLAYLIST_DOWNLOAD_ID)
                                    navigateTo(EchoScreen.Playlist)
                                },
                                onArtistSelect = { _ ->
                                    originatingScreen = EchoScreen.Search
                                    navigateTo(EchoScreen.Artists)
                                },
                                onPlaylistSelect = { _ ->
                                    originatingScreen = EchoScreen.Search
                                    navigateTo(EchoScreen.Playlist)
                                },
                                onBackClick = popBack
                            )
                        }

                        EchoScreen.MostListened -> {
                            MostListenedScreen(
                                currentTrack = currentTrack,
                                onBackClick = popBack,
                                onTrackSelect = { track -> onOpenNowPlayingFrom(EchoScreen.MostListened, track) },
                                onOpenNowPlaying = {
                                    originatingScreen = EchoScreen.MostListened
                                    navigateTo(EchoScreen.NowPlaying)
                                },
                                onCustomizeCoverClick = { showMostListenedCoverSheet = true },
                                isScreenActive = currentScreen == EchoScreen.MostListened && !isMenuOpen && !isSearchOpen && !isHomeSearchOpen && !showMostListenedCoverSheet
                            )
                        }

                        EchoScreen.Profile -> {
                            ProfileScreen(
                                currentTrack = currentTrack,
                                isScreenActive = currentScreen == EchoScreen.Profile && !isMenuOpen && !isSearchOpen && !isHomeSearchOpen && !shouldShowTasteOnboarding,
                                onBackClick = popBack,
                                onOpenNowPlaying = {
                                    originatingScreen = EchoScreen.Profile
                                    navigateTo(EchoScreen.NowPlaying)
                                },
                                onOpenMostListened = {
                                    originatingScreen = EchoScreen.Profile
                                    navigateTo(EchoScreen.MostListened)
                                },
                                onOpenHistory = {
                                    navigateTo(EchoScreen.History)
                                },
                                onOpenArtist = { artist ->
                                    repository.setActiveArtistDetailId(artist.id)
                                    navigateTo(EchoScreen.Artists)
                                },
                                onOpenSettings = {
                                    navigateTo(EchoScreen.Settings)
                                },
                                onOpenBackupSettings = {
                                    navigateTo(EchoScreen.Settings)
                                },
                                onEditTaste = {
                                    EchoPreferencesManager.instance.resetTasteOnboarding()
                                    showManualTasteOnboarding = true
                                },
                                onEditSheetVisibilityChanged = { visible ->
                                    isProfileModalSheetOpen = visible
                                }
                            )
                        }

                        else -> Unit
                    }
                    }
                }
            }
            }
            }

            // Unified Frost Blur Home Search overlay across Playlist overview, Artist, History, Settings, Most Listened & Player
            AnimatedVisibility(
                visible = isHomeSearchOpen && !isNowPlayingFullscreen && !isMenuOpen,
                enter = fadeIn(animationSpec = tween(200, easing = FastOutSlowInEasing)) +
                        scaleIn(initialScale = 0.98f, animationSpec = spring(0.88f, 480f)),
                exit = fadeOut(animationSpec = tween(170, easing = FastOutSlowInEasing)) +
                        scaleOut(targetScale = 0.98f, animationSpec = tween(170, easing = FastOutSlowInEasing)),
                modifier = Modifier.fillMaxSize()
            ) {
                EchoReusableHomeSearchOverlay(
                    currentTrack = currentTrack,
                    onOpenNowPlaying = {
                        originatingScreen = if (isPagerScreen) pagerScreens[pagerState.currentPage] else currentScreen
                        navigateTo(EchoScreen.NowPlaying)
                    },
                    onCloseSearch = { isHomeSearchOpen = false },
                    searchController = globalOverlaySearchController
                )
            }

            // Full-screen Search Overlay rendered before bottom Mini-Player so persistent Mini-Player remains interactive above it
            AnimatedVisibility(
                visible = isSearchOpen && !isNowPlayingFullscreen && !isMenuOpen,
                enter = fadeIn(animationSpec = tween(200, easing = fluidFadeEasing)) +
                        scaleIn(initialScale = 0.98f, animationSpec = spring(0.88f, 480f)),
                exit = fadeOut(animationSpec = tween(170, easing = fluidFadeEasing)) +
                        scaleOut(targetScale = 0.98f, animationSpec = tween(170, easing = fluidFadeEasing)),
                modifier = Modifier.fillMaxSize()
            ) {
                SearchScreen(
                    currentTrack = currentTrack,
                    initialQuery = searchQueryState,
                    initialFilter = searchFilterState,
                    onQueryChange = { searchQueryState = it },
                    onFilterChange = { searchFilterState = it },
                    onTrackSelect = { track ->
                        selectTrack(track)
                        originatingScreen = currentScreen
                        navigateTo(EchoScreen.NowPlaying)
                    },
                    onOpenNowPlaying = {
                        originatingScreen = currentScreen
                        navigateTo(EchoScreen.NowPlaying)
                    },
                    onOpenDownloads = {
                        isSearchOpen = false
                        originatingScreen = currentScreen
                        repository.setActivePlaylistDetailId(PLAYLIST_DOWNLOAD_ID)
                        navigateTo(EchoScreen.Playlist)
                    },
                    onArtistSelect = { artist ->
                        isSearchOpen = false
                        originatingScreen = currentScreen
                        navigateTo(EchoScreen.Artists)
                    },
                    onAlbumSelect = { _ ->
                        isSearchOpen = false
                    },
                    onPlaylistSelect = { playlist ->
                        isSearchOpen = false
                        originatingScreen = currentScreen
                        navigateTo(EchoScreen.Playlist)
                    },
                    onBackClick = { isSearchOpen = false }
                )
            }

            val onTriggerSearch: () -> Unit = {
                val activeScreen = if (isPagerScreen) pagerScreens[pagerState.currentPage] else currentScreen
                isMenuOpen = false
                activeInlineSearchScreen = null
                if (activeScreen == EchoScreen.Playlist) {
                    repository.setActivePlaylistDetailId(null)
                }
                isHomeSearchOpen = !isHomeSearchOpen
            }

            // Single persistent floating Mini-Player + Bottom Pill Nav Bar anchored above backdrop
            EchoBottomChromeContainer(
                isPagerScreen = isPagerScreen,
                currentScreen = currentScreen,
                isNowPlayingFullscreen = isNowPlayingFullscreen || isProfileModalSheetOpen || isWrappedStoryOpen || shouldShowTasteOnboarding,
                isMenuOpen = isMenuOpen,
                isSearchOverlayVisible = isSearchOpen ||
                    isHomeSearchOpen ||
                    activeInlineSearchScreen == EchoScreen.Home,
                isPlaybackDismissed = isPlaybackDismissed,
                pagerState = pagerState,
                pagerScreens = pagerScreens,
                searchIconPosition = searchIconPosition,
                scrimColor = if (appStyleMode == AppStyleMode.DEFAULT_THEME) EchoBackground else rootAppBackground,
                currentTrack = currentTrack,
                isPlaying = isPlaying,
                onPlayPauseClick = togglePlayPause,
                onPreviousClick = playPreviousTrack,
                onNextClick = playNextTrack,
                onToggleFavorite = onToggleCurrentFavorite,
                onDismissStop = { graphenePlayback.dismissAndStop() },
                onBarOpenPlayer = { active ->
                    originatingScreen = active
                    navigateTo(EchoScreen.NowPlaying)
                },
                onNavigate = { screen ->
                    isMenuOpen = false
                    isHomeSearchOpen = false
                    isSearchOpen = false
                    if (screen == EchoScreen.Playlist) {
                        repository.setActivePlaylistDetailId(null)
                    } else if (screen == EchoScreen.Artists) {
                        repository.setActiveArtistDetailId(null)
                    }
                    navigateTo(screen)
                },
                onSearchClick = onTriggerSearch
            )

            // Dark Scrim Overlay when Top Menu is open (covers entire screen behind header)
            if (overlayAlpha > 0f) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = overlayAlpha))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {
                            isMenuOpen = false
                        }
                )
            }

            // Custom Expanding Header Navigation isolated from pager recomposition during swipes
            if (!isWrappedStoryOpen) {
                EchoHeaderContainer(
                    isPagerScreen = isPagerScreen,
                    currentScreen = currentScreen,
                    originatingScreen = originatingScreen,
                    pagerState = pagerState,
                    pagerScreens = pagerScreens,
                    isMenuOpen = isMenuOpen,
                    showSearchIcon = searchIconPosition == SearchIconPosition.HEADER,
                    onToggleExpanded = toggleMenu,
                    onNavigate = { screen ->
                        isMenuOpen = false
                        isHomeSearchOpen = false
                        isSearchOpen = false
                        if (screen == EchoScreen.Playlist) {
                            repository.setActivePlaylistDetailId(null)
                        } else if (screen == EchoScreen.Artists) {
                            repository.setActiveArtistDetailId(null)
                        }
                        navigateTo(screen)
                    },
                    onSearchClick = onTriggerSearch,
                    initialMenuScrollToBottom = initialMenuScrollToBottom,
                    repository = repository
                )
            }

            // Higher-priority BackHandlers registered AFTER HorizontalPager so NowPlaying & Menu always win
            EchoBackHandler(enabled = isNowPlayingFullscreen && !isMenuOpen) {
                popBack()
            }
            EchoBackHandler(enabled = !isPagerScreen && !isNowPlayingFullscreen && !isMenuOpen && !isSearchOpen && !isHomeSearchOpen) {
                popBack()
            }
            EchoBackHandler(enabled = isMenuOpen) {
                isMenuOpen = false
            }
            EchoBackHandler(enabled = isSearchOpen && !isNowPlayingFullscreen && !isMenuOpen) {
                isSearchOpen = false
            }
            EchoBackHandler(enabled = isHomeSearchOpen && !isNowPlayingFullscreen && !isMenuOpen) {
                isHomeSearchOpen = false
            }

            // Scanning Progress Dialog (only after initial launch overlay dismisses)
            if (!isLaunchLoading && scanningStatus !is ScanningStatus.Idle) {
                ScanningProgressDialog(
                    status = scanningStatus,
                    onDismiss = {
                        repository.setScanningStatus(ScanningStatus.Idle)
                    }
                )
            }

            // Launch splash overlay when hosted directly outside MainActivity
            if (showLaunchOverlay && !introDismissed) {
                GrapheneSplashOverlay(
                    isAppInitialized = isInitialLoadComplete,
                    modifier = Modifier.fillMaxSize(),
                    onStartExit = { isIntroExitingDirect = true },
                    onFinished = { introDismissed = true }
                )
            }

            // Conditional in-app GitHub release update banner (rendered only when a newer release exists)
            val appServicesReady by GrapheneServices.servicesReady.collectAsState()
            val appUpdateBridge = remember(appServicesReady) { GrapheneServices.appUpdateBridge }
            val appUpdateState by (appUpdateBridge?.updateState
                ?: remember { kotlinx.coroutines.flow.MutableStateFlow<com.echo.musicplayer.music.domain.AppUpdateUiState>(com.echo.musicplayer.music.domain.AppUpdateUiState.Idle) })
                .collectAsState()
            val dismissedUpdateTag by (appUpdateBridge?.dismissedVersionTag
                ?: remember { kotlinx.coroutines.flow.MutableStateFlow<String?>(null) })
                .collectAsState()
            var startupReleaseNotesAvail by remember {
                mutableStateOf<com.echo.musicplayer.music.domain.UpdateAvailability?>(null)
            }
            val bannerVersionTag = when (val st = appUpdateState) {
                is com.echo.musicplayer.music.domain.AppUpdateUiState.UpdateAvailable -> st.availability.versionTag
                is com.echo.musicplayer.music.domain.AppUpdateUiState.Downloading -> st.availability.versionTag
                is com.echo.musicplayer.music.domain.AppUpdateUiState.ReadyToInstall -> st.availability.versionTag
                else -> null
            }
            val showStartupUpdateBanner = !isLaunchLoading &&
                !shouldShowTasteOnboarding &&
                !isNowPlayingFullscreen &&
                currentScreen != EchoScreen.Settings &&
                bannerVersionTag != null &&
                bannerVersionTag != dismissedUpdateTag

            AnimatedVisibility(
                visible = showStartupUpdateBanner,
                enter = fadeIn(tween(220, easing = FastOutSlowInEasing)),
                exit = fadeOut(tween(180, easing = FastOutSlowInEasing)),
                modifier = Modifier.align(Alignment.TopCenter)
            ) {
                GrapheneStartupUpdateBanner(
                    state = appUpdateState,
                    onDownloadUpdate = { avail -> appUpdateBridge?.downloadUpdate(avail) },
                    onInstallApk = { path, releaseUrl ->
                        appUpdateBridge?.launchApkInstaller(path, releaseUrl)
                    },
                    onOpenReleaseNotes = { avail -> startupReleaseNotesAvail = avail },
                    onDismiss = { tag -> appUpdateBridge?.dismissPromptForVersion(tag) }
                )
            }

            val startupNotesTarget = startupReleaseNotesAvail
            if (startupNotesTarget != null) {
                val readyPath = (appUpdateState as? com.echo.musicplayer.music.domain.AppUpdateUiState.ReadyToInstall)
                    ?.takeIf { it.availability.versionTag == startupNotesTarget.versionTag }
                    ?.filePath
                GrapheneReleaseNotesDialog(
                    availability = startupNotesTarget,
                    isDownloading = appUpdateState is com.echo.musicplayer.music.domain.AppUpdateUiState.Downloading,
                    readyApkPath = readyPath,
                    onDownloadUpdate = { appUpdateBridge?.downloadUpdate(startupNotesTarget) },
                    onInstallApk = { path ->
                        appUpdateBridge?.launchApkInstaller(path, startupNotesTarget.releasePageUrl)
                    },
                    onOpenGitHubRelease = {
                        appUpdateBridge?.openReleasePage(startupNotesTarget.releasePageUrl)
                    },
                    onDismiss = { startupReleaseNotesAvail = null }
                )
            }

            // Permission Rationale Dialog (Phase 5 permission explanation)
            if (showRationaleDialog) {
                PermissionRationaleDialog(
                    onDismiss = { showRationaleDialog = false },
                    onRequestPermission = {
                        showRationaleDialog = false
                        onRequestPermission()
                    },
                    onOpenSettings = {
                        showRationaleDialog = false
                        onOpenSettings()
                    }
                )
            }

            if (showMostListenedCoverSheet) {
                MostListenedCoverSheet(
                    currentCoverUri = mostListenedCoverUri,
                    onDismiss = { showMostListenedCoverSheet = false },
                    repository = repository
                )
            }

            // First-Time Spotify-Style Taste Onboarding Overlay (appears right after launch loading)
            AnimatedVisibility(
                visible = shouldShowTasteOnboarding,
                enter = fadeIn(tween(240, easing = FastOutSlowInEasing)),
                exit = fadeOut(tween(220, easing = FastOutSlowInEasing)),
                modifier = Modifier.fillMaxSize()
            ) {
                TasteOnboardingScreen(
                    onCompleted = {
                        showManualTasteOnboarding = false
                    }
                )
            }
            }
        }
    }
}

@Composable
private fun BoxScope.EchoBottomChromeContainer(
    isPagerScreen: Boolean,
    currentScreen: EchoScreen,
    isNowPlayingFullscreen: Boolean,
    isMenuOpen: Boolean,
    isSearchOverlayVisible: Boolean,
    isPlaybackDismissed: Boolean,
    pagerState: PagerState,
    pagerScreens: List<EchoScreen>,
    searchIconPosition: SearchIconPosition,
    scrimColor: Color,
    currentTrack: Track,
    isPlaying: Boolean,
    onPlayPauseClick: () -> Unit,
    onPreviousClick: () -> Unit,
    onNextClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    onDismissStop: () -> Unit,
    onBarOpenPlayer: (EchoScreen) -> Unit,
    onNavigate: (EchoScreen) -> Unit,
    onSearchClick: () -> Unit
) {
    val activeHeaderScreen by remember(isPagerScreen, currentScreen, pagerScreens) {
        derivedStateOf {
            if (isPagerScreen) pagerScreens[pagerState.currentPage] else currentScreen
        }
    }
    val density = LocalDensity.current
    val isKeyboardOpen = WindowInsets.ime.getBottom(density) > 0
    val hasPlayableTrack = !isPlaybackDismissed && currentTrack.id != "none"
    val isOverlayCoveringBottomNav = isNowPlayingFullscreen || isMenuOpen || isSearchOverlayVisible
    val showBottomNav = isPagerScreen && !isOverlayCoveringBottomNav
    val showMiniBar = hasPlayableTrack &&
        !isNowPlayingFullscreen &&
        !isMenuOpen &&
        !(isSearchOverlayVisible && isKeyboardOpen)

    val barVisibilitySpring = remember { spring<Float>(dampingRatio = 0.88f, stiffness = 480f) }
    val miniBarAlpha by animateFloatAsState(
        targetValue = if (showMiniBar) 1f else 0f,
        animationSpec = barVisibilitySpring,
        label = "miniBarAlpha"
    )
    val bottomNavAlpha by animateFloatAsState(
        targetValue = if (showBottomNav) 1f else 0f,
        animationSpec = barVisibilitySpring,
        label = "bottomNavAlpha"
    )
    val hideTranslatePx = with(density) { 44.dp.sdp.toPx() }
    val scrimAlpha = maxOf(miniBarAlpha, bottomNavAlpha)

    if (scrimAlpha > 0.01f) {
        val scrimBrush = remember(scrimColor) {
            Brush.verticalGradient(
                0.0f to Color.Transparent,
                0.45f to scrimColor.copy(alpha = 0.10f),
                1.0f to scrimColor.copy(alpha = 0.28f)
            )
        }
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(if (showMiniBar && showBottomNav) 168.dp.sdp else 98.dp.sdp)
                .graphicsLayer { alpha = scrimAlpha }
                .background(scrimBrush)
        )
    }

    if (miniBarAlpha > 0.005f || bottomNavAlpha > 0.005f) {
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .windowInsetsPadding(
                    WindowInsets.navigationBars
                        .union(WindowInsets.displayCutout)
                        .only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)
                )
                .padding(bottom = if (showBottomNav || bottomNavAlpha > 0.01f || showMiniBar) 10.dp.sdp else 0.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (hasPlayableTrack && miniBarAlpha > 0.005f) {
                Box(
                    modifier = Modifier.graphicsLayer {
                        alpha = miniBarAlpha
                        translationY = (1f - miniBarAlpha) * hideTranslatePx
                    }
                ) {
                    PersistentNowPlayingBar(
                        track = currentTrack,
                        isPlaying = isPlaying,
                        onPlayPauseClick = onPlayPauseClick,
                        onPreviousClick = onPreviousClick,
                        onNextClick = onNextClick,
                        onToggleFavorite = onToggleFavorite,
                        onDismissStop = onDismissStop,
                        onBarClick = { onBarOpenPlayer(activeHeaderScreen) },
                        isFloatingAboveBottomNav = true
                    )
                }
            }

            if (hasPlayableTrack && miniBarAlpha > 0.005f && bottomNavAlpha > 0.005f) {
                Spacer(modifier = Modifier.height(8.dp.sdp))
            }

            if (bottomNavAlpha > 0.005f) {
                val dockGlassMode = com.echo.musicplayer.ui.theme.LocalAppGlassSurface.current.appStyleMode
                val isAmbientDockActive = (dockGlassMode == AppStyleMode.AMBIENT_THEME || dockGlassMode == AppStyleMode.FROST_GLASS_THEME) &&
                    currentTrack.id != "none"
                val dockAmbientColors = if (isAmbientDockActive) {
                    com.echo.musicplayer.ui.components.rememberAnimatedMediaAmbientColors(
                        artworkUri = currentTrack.artworkUri,
                        fallbackPrimary = currentTrack.primaryColor,
                        fallbackSecondary = currentTrack.secondaryColor,
                        isVideoActive = false,
                        enableLiveVideoSampling = false
                    )
                } else {
                    null
                }
                Box(
                    modifier = Modifier.graphicsLayer {
                        alpha = bottomNavAlpha
                        translationY = (1f - bottomNavAlpha) * hideTranslatePx
                    }
                ) {
                    GrapheneBottomNavBarWithSearch(
                        currentScreen = activeHeaderScreen,
                        pagerProgress = if (isPagerScreen) {
                            pagerState.currentPage + pagerState.currentPageOffsetFraction
                        } else null,
                        searchIconPosition = searchIconPosition,
                        ambientEdgeColor = dockAmbientColors?.dominant,
                        onNavigate = onNavigate,
                        onSearchClick = onSearchClick
                    )
                }
            }
        }
    }
}

@Composable
private fun BoxScope.EchoHeaderContainer(
    isPagerScreen: Boolean,
    currentScreen: EchoScreen,
    originatingScreen: EchoScreen,
    pagerState: PagerState,
    pagerScreens: List<EchoScreen>,
    isMenuOpen: Boolean,
    showSearchIcon: Boolean,
    onToggleExpanded: () -> Unit,
    onNavigate: (EchoScreen) -> Unit,
    onSearchClick: () -> Unit,
    initialMenuScrollToBottom: Boolean,
    repository: MusicRepository
) {
    val activeHeaderScreen by remember(isPagerScreen, currentScreen, pagerScreens) {
        derivedStateOf {
            if (isPagerScreen) pagerScreens[pagerState.currentPage] else currentScreen
        }
    }
    val activePlaylistDetailId by repository.activePlaylistDetailId.collectAsState()
    val isViewingPlaylistDetail = activeHeaderScreen == EchoScreen.Playlist && activePlaylistDetailId != null
    val isFullBleedHeroScreen = isViewingPlaylistDetail ||
        activeHeaderScreen == EchoScreen.MostListened ||
        activeHeaderScreen == EchoScreen.Profile

    if (!isFullBleedHeroScreen) {
        EchoExpandingHeader(
            currentScreen = activeHeaderScreen,
            originatingScreen = originatingScreen,
            isExpanded = isMenuOpen,
            onToggleExpanded = onToggleExpanded,
            onNavigate = onNavigate,
            onSearchClick = onSearchClick,
            showSearchIcon = showSearchIcon,
            initialScrollToBottom = initialMenuScrollToBottom,
            modifier = Modifier.align(Alignment.TopCenter)
        )
    }
}
