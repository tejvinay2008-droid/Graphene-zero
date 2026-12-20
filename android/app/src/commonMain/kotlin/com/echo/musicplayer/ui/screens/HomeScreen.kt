package com.echo.musicplayer.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.echo.musicplayer.data.HomeRecommendationShelf
import com.echo.musicplayer.data.MusicRepository
import com.echo.musicplayer.di.GrapheneServices
import com.echo.musicplayer.domain.model.AlbumItem
import com.echo.musicplayer.domain.model.ArtistItem
import com.echo.musicplayer.domain.model.toTrackItem
import com.echo.musicplayer.model.Artist
import com.echo.musicplayer.model.Playlist
import com.echo.musicplayer.model.Track
import com.echo.musicplayer.music.domain.SearchFilterType
import com.echo.musicplayer.music.search.SearchContextScope
import com.echo.musicplayer.music.search.rememberScopedOnlineSearchController
import com.echo.musicplayer.platform.PlatformStorage
import com.echo.musicplayer.ui.components.AddToPlaylistSheet
import com.echo.musicplayer.ui.components.ArtistArtwork
import com.echo.musicplayer.ui.components.EchoContextTrackDetailView
import com.echo.musicplayer.ui.components.EchoInPageSearchBar
import com.echo.musicplayer.ui.components.EchoLoadMoreButton
import com.echo.musicplayer.ui.components.EchoHomeSearchContent
import com.echo.musicplayer.ui.components.EchoOnlineActionDialogs
import com.echo.musicplayer.ui.components.EchoSearchFilterPillsRow
import com.echo.musicplayer.ui.components.EchoSongRowDefaults
import com.echo.musicplayer.ui.components.EqualizerDialog
import com.echo.musicplayer.ui.components.LocalEchoAdaptiveMetrics
import com.echo.musicplayer.ui.components.LocalGrapheneWindowInfo
import com.echo.musicplayer.ui.components.echoHorizontalCutoutPadding
import com.echo.musicplayer.ui.components.MusicArtwork
import com.echo.musicplayer.ui.components.sdp
import com.echo.musicplayer.ui.components.ssp
import com.echo.musicplayer.ui.components.FeaturedSongCard
import com.echo.musicplayer.ui.components.GridMeshBackground
import com.echo.musicplayer.ui.components.HomeMiniPlayer
import com.echo.musicplayer.ui.components.HomeTopBar
import com.echo.musicplayer.ui.components.MoreOptionsMenu
import com.echo.musicplayer.ui.components.RecommendationCardsRow
import com.echo.musicplayer.ui.components.SongListItem
import com.echo.musicplayer.ui.components.echoDragReorderItem
import com.echo.musicplayer.ui.components.echoOnlineTrackRows
import com.echo.musicplayer.ui.components.echoPressScale
import com.echo.musicplayer.ui.components.rememberEchoDragReorderState
import com.echo.musicplayer.ui.components.rememberEchoOnlineActionState
import com.echo.musicplayer.ui.navigation.rememberEchoLazyListState
import com.echo.musicplayer.ui.image.LaunchedTrackScrollPrefetch
import com.echo.musicplayer.ui.theme.EchoBackground
import com.echo.musicplayer.ui.theme.EchoBorder
import com.echo.musicplayer.ui.theme.EchoOriginalTextSecondary
import com.echo.musicplayer.ui.theme.EchoSurface
import com.echo.musicplayer.ui.theme.EchoSurfaceVariant
import com.echo.musicplayer.ui.theme.EchoTextPrimary
import com.echo.musicplayer.ui.theme.EchoTextSecondary
import com.echo.musicplayer.ui.theme.EchoTypography
import com.echo.musicplayer.ui.theme.LocalEchoStrings
import com.echo.musicplayer.ui.theme.echoScreenBackgroundColor
import com.echo.musicplayer.ui.theme.ex
import com.echo.musicplayer.ui.theme.getFontFamilyFor
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow

/**
 * ECHO Home Screen implementing Figma reference driven strictly by real user listening data:
 * 1. Home header: Compact rounded rectangular bar with HOME title and search icon.
 * 2. Top featured card: Dynamically displays user's #1 most-listened song based on real listening play count.
 * 3. Second card row: User's #2 most-listened song of the month + Active Equalizer Visualizer card.
 * 4. Section header: RECOMMENDATIONS.
 * 5. Song list: User's most-listened songs ranked by persisted listening play counts.
 * 6. Mini-player: Fixed near bottom with real playing track state.
 */
@Composable
fun HomeScreen(
    currentTrack: Track,
    isPlaying: Boolean,
    onTrackSelect: (Track) -> Unit,
    onPlayPauseClick: () -> Unit,
    onPreviousClick: () -> Unit = {},
    onNextClick: () -> Unit = {},
    isScreenActive: Boolean = true,
    isMenuOpen: Boolean = false,
    onToggleMenu: () -> Unit = {},
    onSearchClick: () -> Unit = {},
    onMiniPlayerClick: () -> Unit = {},
    progress: Float? = null,
    isSearchActive: Boolean = false,
    onCloseSearch: () -> Unit = {},
    onOpenNowPlaying: () -> Unit = {},
    onOpenMostListened: () -> Unit = {},
    showBackgroundGrid: Boolean = false,
    modifier: Modifier = Modifier
) {
    val repository = remember { MusicRepository.instance }
    val playbackManager = remember { com.echo.musicplayer.playback.EchoPlaybackManager.instance }
    val allTracks by repository.tracks.collectAsState()
    val historyItems by repository.history.collectAsState()
    val repoTopPlayed by repository.topPlayedTrack.collectAsState()
    val repoTopPlayedCount by repository.topPlayedCount.collectAsState()
    val mostListenedCover by repository.mostListenedCover.collectAsState()

    // 2. Recommendations: dynamic 5-song rolling shelves with recent-song exclusion
    val repoRecommendedTracks by repository.recommendedTracks.collectAsState()
    val similarPlayTracks by repository.similarPlayTracks.collectAsState()
    val artistMixTracks by repository.artistMixTracks.collectAsState()
    val onboardingSimilarLabel by repository.onboardingSimilarShelfLabel.collectAsState()
    val onboardingArtistMixLabel by repository.onboardingArtistMixShelfLabel.collectAsState()

    // 1. Square card below top player: displays user's #1 most-played song (with history / online fallback)
    val fallbackTrack = remember(historyItems, repoRecommendedTracks, allTracks, currentTrack) {
        historyItems.firstOrNull()?.track
            ?: repoRecommendedTracks.firstOrNull()
            ?: allTracks.firstOrNull()
            ?: currentTrack
    }
    val topPlayedTrack = repoTopPlayed ?: fallbackTrack
    val favoriteIds by repository.favoriteIds.collectAsState()
    var selectedShelf by remember { mutableStateOf(HomeRecommendationShelf.FOR_YOU) }
    val effectiveCurrentTrack = remember(currentTrack, favoriteIds) {
        currentTrack.copy(isFavorite = repository.isFavorite(currentTrack) || currentTrack.isFavorite)
    }
    val recommendedTracks = remember(
        selectedShelf,
        repoRecommendedTracks,
        similarPlayTracks,
        artistMixTracks
    ) {
        when (selectedShelf) {
            HomeRecommendationShelf.FOR_YOU -> repoRecommendedTracks
            HomeRecommendationShelf.SIMILAR ->
                if (similarPlayTracks.isNotEmpty()) similarPlayTracks else repoRecommendedTracks
            HomeRecommendationShelf.ARTIST_MIXES ->
                if (artistMixTracks.isNotEmpty()) artistMixTracks else repoRecommendedTracks
        }
            .filter { repository.isStrictOnlineRecommendationTrack(it) }
            .distinctBy { it.id }
    }

    var showEqualizer by remember { mutableStateOf(false) }
    var selectedMoreTrack by remember { mutableStateOf<Track?>(null) }
    var showAddToPlaylist by remember { mutableStateOf(false) }
    var selectedTrackForPlaylist by remember { mutableStateOf<Track?>(null) }

    val homeSearchController = rememberScopedOnlineSearchController(SearchContextScope.ALL)
    val onlineActionState = rememberEchoOnlineActionState(
        onOpenNowPlaying = onOpenNowPlaying,
        repository = repository
    )
    LaunchedEffect(isSearchActive) {
        if (!isSearchActive) {
            homeSearchController.clear()
        }
    }

    val adaptive = LocalEchoAdaptiveMetrics.current
    val windowInfo = LocalGrapheneWindowInfo.current
    val navBottomPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val recoColumns = when {
        windowInfo.windowWidthDp >= 1080.dp -> 3
        windowInfo.isTablet -> 2
        else -> 1
    }
    val topHeaderCount = if (windowInfo.isExpanded) 2 else 3

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(echoScreenBackgroundColor())
    ) {
        if (showBackgroundGrid) {
            GridMeshBackground(modifier = Modifier.fillMaxSize())
        }

        // Main Screen Content Container (menu blur handled once by EchoApp root to avoid double RenderEffect pass)
        Box(modifier = Modifier.fillMaxSize()) {
            val workingRecommended = remember { mutableStateListOf<Track>() }
            val recoRowCount = remember(workingRecommended.size, recoColumns) {
                if (recoColumns == 1) workingRecommended.size
                else (workingRecommended.size + recoColumns - 1) / recoColumns
            }
            val homeListState = rememberEchoLazyListState(
                scrollKey = "home_feed",
                itemCount = topHeaderCount + recoRowCount
            )
            val homeDragState = rememberEchoDragReorderState(
                listState = homeListState,
                headerItemsCount = topHeaderCount,
                movableItemsCount = workingRecommended.size,
                onSwap = { from, to ->
                    if (from in workingRecommended.indices && to in workingRecommended.indices && from != to) {
                        workingRecommended.add(to, workingRecommended.removeAt(from))
                    }
                },
                onDragComplete = {
                    if (selectedShelf == HomeRecommendationShelf.FOR_YOU) {
                        repository.reorderHomeRecommendedTracks(workingRecommended.toList())
                    }
                }
            )
            LaunchedEffect(recommendedTracks, selectedShelf, homeDragState.draggedItemKey) {
                if (homeDragState.draggedItemKey == null) {
                    workingRecommended.clear()
                    workingRecommended.addAll(recommendedTracks)
                }
            }
            LaunchedTrackScrollPrefetch(
                listState = homeListState,
                tracks = workingRecommended,
                headerItemsCount = topHeaderCount
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .echoHorizontalCutoutPadding(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Space reserved for the compact top expanding header
                Spacer(modifier = Modifier.statusBarsPadding().height(if (windowInfo.isCompactHeight) 68.dp.sdp else 76.dp.sdp))

                val sectionGap = if (windowInfo.isCompactHeight) 6.dp.sdp else 10.dp.sdp

                // 2. Scrollable Body: Top Dashboard + Recommendations
                LazyColumn(
                    state = homeListState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = adaptive.horizontalPadding)
                ) {
                    if (windowInfo.isExpanded) {
                        // Landscape / Wide Tablets (>= 840dp): 2-column balanced top dashboard
                        item(key = "home_tablet_dashboard", contentType = "tablet_dashboard") {
                            Spacer(modifier = Modifier.height(8.dp.sdp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(16.dp.sdp),
                                verticalAlignment = Alignment.Top
                            ) {
                                FeaturedSongCard(
                                    track = effectiveCurrentTrack,
                                    isPlaying = isPlaying,
                                    onPlayPauseClick = onPlayPauseClick,
                                    onPreviousClick = onPreviousClick,
                                    onNextClick = onNextClick,
                                    onSeek = { fraction ->
                                        val targetMs = (fraction * playbackManager.durationMs.value.coerceAtLeast(1L)).toLong()
                                        playbackManager.seekTo(targetMs)
                                    },
                                    onTrackClick = onMiniPlayerClick,
                                    onFavoriteClick = { repository.toggleFavorite(effectiveCurrentTrack.id, effectiveCurrentTrack) },
                                    onMoreClick = { selectedMoreTrack = effectiveCurrentTrack },
                                    modifier = Modifier.weight(1.05f)
                                )
                                RecommendationCardsRow(
                                    topPlayedTrack = topPlayedTrack,
                                    topPlayedCount = repoTopPlayedCount,
                                    customCoverUri = mostListenedCover,
                                    enableCoverVideoPlayback = isScreenActive && !isSearchActive && !showEqualizer,
                                    onTrackClick = onOpenMostListened,
                                    isPlaying = isPlaying,
                                    onEqualizerClick = { showEqualizer = true },
                                    modifier = Modifier.weight(0.95f)
                                )
                            }
                        }
                    } else {
                        item(key = "home_featured", contentType = "featured_card") {
                            Spacer(modifier = Modifier.height(if (windowInfo.isCompactHeight) 4.dp.sdp else 8.dp.sdp))
                            // 1. Top Card: Live Current-Song Mini-Player Card (progress scoped inside leaf)
                            FeaturedSongCard(
                                track = effectiveCurrentTrack,
                                isPlaying = isPlaying,
                                onPlayPauseClick = onPlayPauseClick,
                                onPreviousClick = onPreviousClick,
                                onNextClick = onNextClick,
                                onSeek = { fraction ->
                                    val targetMs = (fraction * playbackManager.durationMs.value.coerceAtLeast(1L)).toLong()
                                    playbackManager.seekTo(targetMs)
                                },
                                onTrackClick = onMiniPlayerClick,
                                onFavoriteClick = { repository.toggleFavorite(effectiveCurrentTrack.id, effectiveCurrentTrack) },
                                onMoreClick = { selectedMoreTrack = effectiveCurrentTrack }
                            )
                        }

                        item(key = "home_reco_row", contentType = "reco_row") {
                            Spacer(modifier = Modifier.height(sectionGap))
                            // 2. Square Card: Most Listened + Interactive Equalizer
                            RecommendationCardsRow(
                                topPlayedTrack = topPlayedTrack,
                                topPlayedCount = repoTopPlayedCount,
                                customCoverUri = mostListenedCover,
                                enableCoverVideoPlayback = isScreenActive && !isSearchActive && !showEqualizer,
                                onTrackClick = onOpenMostListened,
                                isPlaying = isPlaying,
                                onEqualizerClick = { showEqualizer = true }
                            )
                        }
                    }

                    item(key = "home_recommendations_header", contentType = "section_header") {
                        val s = LocalEchoStrings.current
                        Spacer(modifier = Modifier.height(sectionGap))
                        // 4. Section Heading: RECOMMENDATIONS + Dynamic Shelf Pills
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = s.ex.recommendationsHeader,
                                fontSize = if (windowInfo.isCompactHeight) 19.sp.ssp else 22.sp.ssp,
                                fontWeight = FontWeight.Black,
                                letterSpacing = 0.5.sp.ssp,
                                color = Color(0xFFADA5A9),
                                modifier = Modifier.padding(bottom = if (windowInfo.isCompactHeight) 6.dp.sdp else 8.dp.sdp)
                            )
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp.sdp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = if (windowInfo.isCompactHeight) 6.dp.sdp else 8.dp.sdp)
                            ) {
                                itemsIndexed(
                                    items = HomeRecommendationShelf.entries,
                                    key = { _, shelf -> "home_shelf_${shelf.name}" },
                                    contentType = { _, _ -> "home_shelf_pill" }
                                ) { _, shelf ->
                                    val isSelected = selectedShelf == shelf
                                    val pillInteraction = remember { MutableInteractionSource() }
                                    val shelfLabel = when (shelf) {
                                        HomeRecommendationShelf.FOR_YOU -> shelf.label
                                        HomeRecommendationShelf.SIMILAR -> onboardingSimilarLabel ?: shelf.label
                                        HomeRecommendationShelf.ARTIST_MIXES -> onboardingArtistMixLabel ?: shelf.label
                                    }
                                    Box(
                                        modifier = Modifier
                                            .echoPressScale(pillInteraction, 0.96f)
                                            .clip(RoundedCornerShape(50))
                                            .background(if (isSelected) Color(0xFFADA5A9) else Color(0xFF2D2328))
                                            .border(
                                                width = 1.dp,
                                                color = Color(0xFFADA5A9).copy(alpha = if (isSelected) 0f else 0.45f),
                                                shape = RoundedCornerShape(50)
                                            )
                                            .clickable(
                                                interactionSource = pillInteraction,
                                                indication = null
                                            ) { selectedShelf = shelf }
                                            .padding(horizontal = 14.dp.sdp, vertical = 6.dp.sdp)
                                    ) {
                                        Text(
                                            text = shelfLabel,
                                            fontSize = 12.sp.ssp,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                            color = if (isSelected) Color(0xFF2D2328) else Color(0xFFADA5A9),
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // 5. Recommendations: 2-3 column adaptive grid on tablets, drag-reorderable list on phones
                    if (recoColumns > 1) {
                        val recoRows = workingRecommended.chunked(recoColumns)
                        itemsIndexed(
                            items = recoRows,
                            key = { idx, row -> "home_rec_grid_${idx}_${row.firstOrNull()?.id.orEmpty()}" },
                            contentType = { _, _ -> "recommended_song_grid_row" }
                        ) { _, rowTracks ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 10.dp.sdp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp.sdp)
                            ) {
                                rowTracks.forEach { track ->
                                    val tileGlass = com.echo.musicplayer.ui.theme.LocalAppGlassSurface.current
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(16.dp.sdp))
                                            .background(tileGlass.resolveSurfaceColor(Color(0xFF2D2328).copy(alpha = 0.72f)))
                                            .border(
                                                1.dp,
                                                tileGlass.resolveBorderColor(Color(0xFFADA5A9).copy(alpha = 0.16f)),
                                                RoundedCornerShape(16.dp.sdp)
                                            )
                                            .padding(horizontal = 8.dp.sdp, vertical = 2.dp.sdp)
                                    ) {
                                        SongListItem(
                                            track = track,
                                            isPlaying = track.id == currentTrack.id,
                                            onClick = {
                                                GrapheneServices.activePlaybackController().playTrack(
                                                    track.toTrackItem(),
                                                    workingRecommended.map { it.toTrackItem() }
                                                )
                                                onOpenNowPlaying()
                                            },
                                            onMoreClick = { selectedMoreTrack = track },
                                            showDivider = false,
                                            thumbnailSize = EchoSongRowDefaults.ThumbnailSize.sdp,
                                            thumbnailCornerRadius = EchoSongRowDefaults.ThumbnailCornerRadius.sdp,
                                            titleFontSize = EchoSongRowDefaults.TitleFontSize.ssp,
                                            artistFontSize = EchoSongRowDefaults.ArtistFontSize.ssp,
                                            durationFontSize = EchoSongRowDefaults.DurationFontSize.ssp,
                                            moreIconSize = EchoSongRowDefaults.MoreIconSize.sdp,
                                            titleColor = Color(0xFFADA5A9),
                                            subtitleColor = Color(0xFFADA5A9).copy(alpha = 0.85f),
                                            controlTint = Color(0xFFADA5A9),
                                            alignRightToThumbnail = true
                                        )
                                    }
                                }
                                repeat((recoColumns - rowTracks.size).coerceAtLeast(0)) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    } else {
                        itemsIndexed(
                            items = workingRecommended,
                            key = { _, track -> "home_rec_${track.id}" },
                            contentType = { _, _ -> "recommended_song" }
                        ) { index, track ->
                            val itemKey = "home_rec_${track.id}"
                            val isDragging = homeDragState.draggedItemKey == itemKey
                            SongListItem(
                                track = track,
                                isPlaying = track.id == currentTrack.id,
                                onClick = {
                                    GrapheneServices.activePlaybackController().playTrack(
                                        track.toTrackItem(),
                                        workingRecommended.map { it.toTrackItem() }
                                    )
                                    onOpenNowPlaying()
                                },
                                onMoreClick = { selectedMoreTrack = track },
                                showDivider = index < workingRecommended.lastIndex,
                                thumbnailSize = EchoSongRowDefaults.ThumbnailSize.sdp,
                                thumbnailCornerRadius = EchoSongRowDefaults.ThumbnailCornerRadius.sdp,
                                titleFontSize = EchoSongRowDefaults.TitleFontSize.ssp,
                                artistFontSize = EchoSongRowDefaults.ArtistFontSize.ssp,
                                durationFontSize = EchoSongRowDefaults.DurationFontSize.ssp,
                                moreIconSize = EchoSongRowDefaults.MoreIconSize.sdp,
                                titleColor = Color(0xFFADA5A9),
                                subtitleColor = Color(0xFFADA5A9).copy(alpha = 0.85f),
                                controlTint = Color(0xFFADA5A9),
                                dividerColor = Color(0xFFADA5A9).copy(alpha = 0.34f),
                                dividerStartPadding = EchoSongRowDefaults.ThumbnailSize.sdp + 14.dp.sdp,
                                alignRightToThumbnail = true,
                                modifier = Modifier
                                    .echoDragReorderItem(state = homeDragState, itemKey = itemKey)
                                    .then(if (isDragging) Modifier else Modifier.animateItem())
                            )
                        }
                    }

                    item(key = "home_bottom_spacer", contentType = "home_spacer") {
                        // Bottom spacing to ensure song list clears persistent floating mini-player + bottom nav bar
                        val extraBottomBar = com.echo.musicplayer.ui.components.LocalEchoBottomBarPadding.current
                        Spacer(modifier = Modifier.height(maxOf(84.dp.sdp, extraBottomBar) + navBottomPadding))
                    }
                }
            }

            androidx.compose.animation.AnimatedVisibility(
                visible = isSearchActive,
                enter = androidx.compose.animation.fadeIn(
                    androidx.compose.animation.core.tween(200, easing = androidx.compose.animation.core.FastOutSlowInEasing)
                ) + androidx.compose.animation.scaleIn(
                    initialScale = 0.98f,
                    animationSpec = androidx.compose.animation.core.spring(0.88f, 480f)
                ),
                exit = androidx.compose.animation.fadeOut(
                    androidx.compose.animation.core.tween(170, easing = androidx.compose.animation.core.FastOutSlowInEasing)
                ) + androidx.compose.animation.scaleOut(
                    targetScale = 0.98f,
                    animationSpec = androidx.compose.animation.core.tween(170)
                ),
                modifier = Modifier.fillMaxSize()
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    com.echo.musicplayer.ui.components.EchoSearchFrostBlurBackdrop(
                        currentTrack = currentTrack,
                        modifier = Modifier.matchParentSize()
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .echoHorizontalCutoutPadding(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Spacer(modifier = Modifier.statusBarsPadding().height(76.dp.sdp))
                        EchoHomeSearchContent(
                            currentTrack = currentTrack,
                            onOpenNowPlaying = onOpenNowPlaying,
                            onCloseSearch = onCloseSearch,
                            searchController = homeSearchController,
                            onlineActionState = onlineActionState,
                            repository = repository,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        EchoOnlineActionDialogs(
            state = onlineActionState,
            repository = repository
        )

        // 7. Interactive Graphic Equalizer Bottom Sheet
        if (showEqualizer) {
            EqualizerDialog(
                onDismiss = { showEqualizer = false }
            )
        }

        // 8. Track More Options Menu
        selectedMoreTrack?.let { track ->
            MoreOptionsMenu(
                track = track,
                onDismiss = { selectedMoreTrack = null },
                onPlayNext = {
                    val scoped = recommendedTracks.ifEmpty { listOf(track) }
                    GrapheneServices.activePlaybackController().playTrack(
                        track.toTrackItem(),
                        scoped.map { it.toTrackItem() }
                    )
                    onOpenNowPlaying()
                },
                onAddToPlaylist = {
                    val target = track
                    selectedMoreTrack = null
                    selectedTrackForPlaylist = target
                    showAddToPlaylist = true
                },
                onWatchVideo = onOpenNowPlaying,
                onAudioWithCover = onOpenNowPlaying,
                onToggleFavorite = { repository.toggleFavorite(track.id, track) }
            )
        }

        // 9. Add To Playlist Sheet
        if (showAddToPlaylist && selectedTrackForPlaylist != null) {
            AddToPlaylistSheet(
                track = selectedTrackForPlaylist!!,
                onDismiss = {
                    showAddToPlaylist = false
                    selectedTrackForPlaylist = null
                }
            )
        }
    }
}
