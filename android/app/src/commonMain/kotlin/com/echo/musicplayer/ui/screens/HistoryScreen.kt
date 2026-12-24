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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.withContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.echo.musicplayer.data.MusicRepository
import com.echo.musicplayer.platform.EchoBackHandler
import com.echo.musicplayer.platform.echoIoDispatcher
import com.echo.musicplayer.recap.MonthlyRecapSummary
import com.echo.musicplayer.recap.RecapAnalyticsEngine
import com.echo.musicplayer.recap.WrappedRecapSummary
import com.echo.musicplayer.di.GrapheneServices
import com.echo.musicplayer.domain.model.PlaybackSource
import com.echo.musicplayer.domain.model.toTrackItem
import com.echo.musicplayer.model.HistoryItem
import com.echo.musicplayer.model.Track
import com.echo.musicplayer.platform.PlatformSongStorage
import com.echo.musicplayer.platform.PlatformStorage
import com.echo.musicplayer.platform.currentTimeMillis
import com.echo.musicplayer.ui.components.AddToPlaylistSheet
import com.echo.musicplayer.ui.components.EmptyLibraryState
import com.echo.musicplayer.ui.components.GridMeshBackground
import com.echo.musicplayer.ui.components.LocalEchoAdaptiveMetrics
import com.echo.musicplayer.ui.components.LocalEchoBottomBarPadding
import com.echo.musicplayer.ui.components.LocalGrapheneWindowInfo
import com.echo.musicplayer.ui.components.MoreOptionsMenu
import com.echo.musicplayer.ui.components.SongRow
import com.echo.musicplayer.ui.components.echoHorizontalCutoutPadding
import com.echo.musicplayer.ui.components.sdp
import com.echo.musicplayer.ui.components.ssp
import com.echo.musicplayer.ui.image.LaunchedTrackScrollPrefetch
import com.echo.musicplayer.ui.navigation.rememberEchoLazyListState
import com.echo.musicplayer.ui.theme.EchoBorder
import com.echo.musicplayer.ui.theme.EchoSurface
import com.echo.musicplayer.ui.theme.EchoSurfaceVariant
import com.echo.musicplayer.ui.theme.EchoTextMuted
import com.echo.musicplayer.ui.theme.EchoTextPrimary
import com.echo.musicplayer.ui.theme.EchoTextSecondary
import com.echo.musicplayer.ui.theme.LocalAppGlassSurface
import com.echo.musicplayer.ui.theme.LocalEchoStrings
import com.echo.musicplayer.ui.theme.echoScreenBackgroundColor

private enum class HistoryTabMode(val label: String) {
    HISTORY("History"),
    RECAP("Recap")
}

private enum class HistoryQuickFilter(val label: String) {
    ALL("All"),
    OFFLINE("Offline"),
    VIDEO("Video")
}

private data class HistorySectionGroup(
    val title: String,
    val items: List<HistoryItem>
)

private val HISTORY_GROUP_ORDER = listOf("Today", "Yesterday", "This Week", "Earlier")

/**
 * Screen 9 ('HISTORY') featuring chronological grouping (Today, Yesterday, This Week, Earlier),
 * in-page search & offline/video quick filters, Play Next / Queue / Favorite / Remove actions,
 * confirmed Clear History dialog, and adaptive phone/tablet layout.
 */
@Composable
fun HistoryScreen(
    currentTrack: Track,
    onTrackSelect: (Track) -> Unit,
    isMenuOpen: Boolean = false,
    onToggleMenu: () -> Unit = {},
    onOpenNowPlaying: () -> Unit = {},
    onOpenHome: () -> Unit = {},
    onOpenSearch: () -> Unit = {},
    onStoryVisibilityChanged: (Boolean) -> Unit = {},
    showBackgroundGrid: Boolean = false,
    modifier: Modifier = Modifier,
    repository: MusicRepository = MusicRepository.instance
) {
    val s = LocalEchoStrings.current
    val historyItems by repository.history.collectAsState()
    val recapEvents by repository.recapEvents.collectAsState()
    val mostListenedEntries by repository.mostListenedTracks.collectAsState()
    val libraryTracks by repository.tracks.collectAsState()

    var activeTab by remember { mutableStateOf(HistoryTabMode.HISTORY) }
    var selectedMonthRecap by remember { mutableStateOf<MonthlyRecapSummary?>(null) }
    var isStoryOpen by remember { mutableStateOf(false) }

    LaunchedEffect(isStoryOpen) {
        onStoryVisibilityChanged(isStoryOpen)
    }
    DisposableEffect(Unit) {
        onDispose { onStoryVisibilityChanged(false) }
    }
    EchoBackHandler(enabled = !isStoryOpen && activeTab == HistoryTabMode.RECAP && selectedMonthRecap == null) {
        activeTab = HistoryTabMode.HISTORY
    }

    val recapSummary by produceState<WrappedRecapSummary?>(
        initialValue = null,
        key1 = activeTab,
        key2 = isStoryOpen,
        key3 = historyItems
    ) {
        if (activeTab == HistoryTabMode.RECAP || isStoryOpen) {
            value = withContext(echoIoDispatcher) {
                RecapAnalyticsEngine.buildSummary(
                    events = recapEvents,
                    historyItems = historyItems,
                    mostListened = mostListenedEntries,
                    libraryTracks = libraryTracks
                )
            }
        }
    }
    val liveSelectedMonth = remember(selectedMonthRecap, recapSummary) {
        selectedMonthRecap?.let { cur ->
            recapSummary?.monthlyRecaps?.firstOrNull { it.year == cur.year && it.month == cur.month } ?: cur
        }
    }
    var filterQuery by remember { mutableStateOf("") }
    var activeQuickFilter by remember { mutableStateOf(HistoryQuickFilter.ALL) }
    var showClearConfirmDialog by remember { mutableStateOf(false) }
    var selectedMoreTrack by remember { mutableStateOf<Track?>(null) }
    var showAddToPlaylist by remember { mutableStateOf(false) }
    var selectedTrackForPlaylist by remember { mutableStateOf<Track?>(null) }

    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val adaptive = LocalEchoAdaptiveMetrics.current
    val windowInfo = LocalGrapheneWindowInfo.current
    val glassSurface = LocalAppGlassSurface.current
    val historyCardFill = glassSurface.resolveSurfaceColor(EchoSurface)
    val historyVariantFill = glassSurface.resolveVariantColor(EchoSurfaceVariant)
    val cardBorderColor = glassSurface.resolveBorderColor(EchoBorder.copy(alpha = 0.42f))
    val navBottomPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val extraBottomBar = LocalEchoBottomBarPadding.current

    val filteredHistory = remember(historyItems, filterQuery, activeQuickFilter) {
        val q = filterQuery.trim().lowercase()
        historyItems.filter { item ->
            val t = item.track
            val matchesQuery = q.isEmpty() ||
                t.title.contains(q, ignoreCase = true) ||
                t.artist.contains(q, ignoreCase = true) ||
                t.album.contains(q, ignoreCase = true)
            val isVideoTrack = t.mimeType.startsWith("video/", ignoreCase = true) ||
                t.contentUri.contains("video=1", ignoreCase = true) ||
                t.audioFormat.contains("video", ignoreCase = true) ||
                t.filePath.endsWith(".mp4", ignoreCase = true) ||
                t.filePath.endsWith(".mkv", ignoreCase = true)
            val isOfflineTrack = t.toTrackItem().playbackSource != PlaybackSource.AUTHORIZED_ONLINE ||
                (t.filePath.isNotBlank() && PlatformSongStorage.isSavedAudioReadable(t.filePath))
            val matchesFilter = when (activeQuickFilter) {
                HistoryQuickFilter.ALL -> true
                HistoryQuickFilter.OFFLINE -> isOfflineTrack
                HistoryQuickFilter.VIDEO -> isVideoTrack
            }
            matchesQuery && matchesFilter
        }
    }

    val groupedSections = remember(filteredHistory) {
        val nowMs = currentTimeMillis()
        val buckets = linkedMapOf<String, MutableList<HistoryItem>>()
        HISTORY_GROUP_ORDER.forEach { buckets[it] = mutableListOf() }
        filteredHistory.forEach { item ->
            val groupName = when {
                item.playedAtMs > 0L -> repository.classifyHistoryGroup(item.playedAtMs, nowMs)
                item.dateCategory in HISTORY_GROUP_ORDER -> item.dateCategory
                item.dateCategory.equals("Just now", ignoreCase = true) -> "Today"
                else -> "Earlier"
            }
            buckets.getOrPut(groupName) { mutableListOf() }.add(item)
        }
        buckets.entries
            .filter { it.value.isNotEmpty() }
            .map { HistorySectionGroup(title = it.key, items = it.value) }
    }

    val scopedPlayTracks = remember(filteredHistory) {
        filteredHistory.map { it.track.toTrackItem() }
    }

    val contentWidthModifier = if (windowInfo.isTablet) {
        Modifier.widthIn(max = if (windowInfo.isExpanded) 920.dp else 740.dp)
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(echoScreenBackgroundColor())
    ) {
        if (showBackgroundGrid) {
            GridMeshBackground(modifier = Modifier.fillMaxSize())
        }

        if (activeTab == HistoryTabMode.RECAP && liveSelectedMonth != null) {
            MonthlyRecapDetailView(
                monthSummary = liveSelectedMonth,
                currentTrack = currentTrack,
                onBackClick = { selectedMonthRecap = null },
                onOpenNowPlaying = onOpenNowPlaying
            )
        } else {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .echoHorizontalCutoutPadding(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.statusBarsPadding().height(76.dp.sdp))

            // Mode Switcher Segmented Pill Row: History List vs. Wrapped / Monthly Recap
            Box(
                modifier = Modifier
                    .then(contentWidthModifier)
                    .fillMaxWidth()
                    .padding(horizontal = adaptive.horizontalPadding, vertical = 4.dp.sdp),
                contentAlignment = Alignment.CenterStart
            ) {
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(historyCardFill)
                        .border(1.dp, cardBorderColor, CircleShape)
                        .padding(3.dp.sdp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp.sdp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    HistoryTabMode.values().forEach { tab ->
                        val isSelected = activeTab == tab
                        val tabInteraction = remember { MutableInteractionSource() }
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(if (isSelected) Color.White else Color.Transparent)
                                .clickable(
                                    interactionSource = tabInteraction,
                                    indication = null
                                ) {
                                    focusManager.clearFocus(force = true)
                                    keyboardController?.hide()
                                    activeTab = tab
                                    if (tab == HistoryTabMode.HISTORY) {
                                        selectedMonthRecap = null
                                    }
                                }
                                .padding(horizontal = 16.dp.sdp, vertical = 6.dp.sdp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = tab.label,
                                fontSize = 12.5.sp.ssp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                                color = if (isSelected) Color(0xFF1A1418) else EchoTextSecondary
                            )
                        }
                    }
                }
            }

            if (activeTab == HistoryTabMode.RECAP) {
                recapSummary?.let { summary ->
                    RecapHubContent(
                        summary = summary,
                        onLaunchStory = { isStoryOpen = true },
                        onOpenMonthRecap = { month -> selectedMonthRecap = month },
                        modifier = Modifier.weight(1f)
                    )
                } ?: Box(modifier = Modifier.weight(1f))
            } else {
            if (historyItems.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .then(contentWidthModifier)
                        .fillMaxWidth()
                        .padding(horizontal = adaptive.horizontalPadding, vertical = 4.dp.sdp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp.sdp)
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp.sdp)
                                .clip(RoundedCornerShape(15.dp.sdp))
                                .background(historyCardFill)
                                .border(1.dp, cardBorderColor, RoundedCornerShape(15.dp.sdp))
                                .padding(horizontal = 12.dp.sdp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = "Filter history",
                                tint = EchoTextSecondary,
                                modifier = Modifier.size(19.dp.sdp)
                            )
                            Spacer(modifier = Modifier.width(8.dp.sdp))
                            Box(
                                modifier = Modifier.weight(1f),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                if (filterQuery.isEmpty()) {
                                    Text(
                                        text = "Filter songs or artists...",
                                        fontSize = 14.sp.ssp,
                                        lineHeight = 18.sp.ssp,
                                        color = EchoTextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                BasicTextField(
                                    value = filterQuery,
                                    onValueChange = { filterQuery = it },
                                    singleLine = true,
                                    textStyle = TextStyle(
                                        fontSize = 14.sp.ssp,
                                        lineHeight = 18.sp.ssp,
                                        fontWeight = FontWeight.Medium,
                                        color = EchoTextPrimary
                                    ),
                                    cursorBrush = SolidColor(EchoTextPrimary),
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                    keyboardActions = KeyboardActions(
                                        onSearch = {
                                            focusManager.clearFocus(force = true)
                                            keyboardController?.hide()
                                        }
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            if (filterQuery.isNotEmpty()) {
                                IconButton(
                                    onClick = { filterQuery = "" },
                                    modifier = Modifier.size(28.dp.sdp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Clear filter",
                                        tint = EchoTextSecondary,
                                        modifier = Modifier.size(17.dp.sdp)
                                    )
                                }
                            }
                        }

                        val clearInteraction = remember { MutableInteractionSource() }
                        Row(
                            modifier = Modifier
                                .height(50.dp.sdp)
                                .clip(RoundedCornerShape(15.dp.sdp))
                                .background(historyCardFill)
                                .border(1.dp, cardBorderColor, RoundedCornerShape(15.dp.sdp))
                                .clickable(
                                    interactionSource = clearInteraction,
                                    indication = null
                                ) {
                                    focusManager.clearFocus(force = true)
                                    keyboardController?.hide()
                                    showClearConfirmDialog = true
                                }
                                .padding(horizontal = 12.dp.sdp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp.sdp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteSweep,
                                contentDescription = "Clear History",
                                tint = EchoTextPrimary,
                                modifier = Modifier.size(18.dp.sdp)
                            )
                            Text(
                                text = "Clear",
                                fontSize = 12.5.sp.ssp,
                                fontWeight = FontWeight.SemiBold,
                                color = EchoTextPrimary
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp.sdp))

                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp.sdp)
                    ) {
                        itemsIndexed(
                            items = HistoryQuickFilter.values().toList(),
                            key = { _, f -> "hist_filter_${f.name}" }
                        ) { _, filter ->
                            val selected = activeQuickFilter == filter
                            val chipInteraction = remember { MutableInteractionSource() }
                            Text(
                                text = filter.label,
                                fontSize = 12.sp.ssp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) Color(0xFF1A1418) else EchoTextPrimary,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(if (selected) Color.White else historyCardFill)
                                    .border(
                                        width = 1.dp,
                                        color = if (selected) Color.White else cardBorderColor,
                                        shape = CircleShape
                                    )
                                    .clickable(
                                        interactionSource = chipInteraction,
                                        indication = null
                                    ) {
                                        activeQuickFilter = filter
                                    }
                                    .padding(horizontal = 14.dp.sdp, vertical = 6.dp.sdp)
                            )
                        }
                    }
                }
            }

            val historyListState = rememberEchoLazyListState(
                scrollKey = "history_feed_${activeQuickFilter.name}_${filterQuery.trim()}",
                itemCount = groupedSections.sumOf { it.items.size + 3 }.coerceAtLeast(1)
            )
            LaunchedTrackScrollPrefetch(
                listState = historyListState,
                tracks = filteredHistory.map { it.track },
                headerItemsCount = 1
            )

            LazyColumn(
                state = historyListState,
                modifier = Modifier
                    .then(contentWidthModifier)
                    .fillMaxSize()
                    .padding(horizontal = adaptive.horizontalPadding),
                contentPadding = PaddingValues(top = 6.dp.sdp, bottom = maxOf(88.dp.sdp, extraBottomBar) + navBottomPadding)
            ) {
                if (historyItems.isEmpty()) {
                    item(key = "history_empty", contentType = "history_empty") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(22.dp))
                                .background(historyCardFill)
                                .border(1.dp, cardBorderColor, RoundedCornerShape(22.dp))
                                .padding(vertical = 10.dp)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                EmptyLibraryState(
                                    title = s.noListeningHistory,
                                    description = s.noListeningHistorySubtitle,
                                    icon = Icons.Rounded.History,
                                    actionLabel = null
                                )
                                Spacer(modifier = Modifier.height(6.dp.sdp))
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(10.dp.sdp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    FilledTonalButton(
                                        onClick = onOpenSearch,
                                        colors = ButtonDefaults.filledTonalButtonColors(
                                            containerColor = Color.White,
                                            contentColor = Color(0xFF1A1418)
                                        )
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Search,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp.sdp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp.sdp))
                                        Text(
                                            text = "Search Music",
                                            fontSize = 13.sp.ssp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    FilledTonalButton(
                                        onClick = onOpenHome,
                                        colors = ButtonDefaults.filledTonalButtonColors(
                                            containerColor = historyVariantFill,
                                            contentColor = EchoTextPrimary
                                        )
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Home,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp.sdp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp.sdp))
                                        Text(
                                            text = "Go to Home",
                                            fontSize = 13.sp.ssp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else if (groupedSections.isEmpty()) {
                    item(key = "history_filtered_empty", contentType = "history_empty") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(22.dp))
                                .background(historyCardFill)
                                .border(1.dp, cardBorderColor, RoundedCornerShape(22.dp))
                                .padding(16.dp)
                        ) {
                            EmptyLibraryState(
                                title = "No matching history",
                                description = "No tracks match \"${filterQuery.trim().ifEmpty { activeQuickFilter.label }}\".",
                                icon = Icons.Rounded.History,
                                actionLabel = "Reset Filters",
                                onActionClick = {
                                    filterQuery = ""
                                    activeQuickFilter = HistoryQuickFilter.ALL
                                }
                            )
                        }
                    }
                } else {
                    groupedSections.forEachIndexed { sectionIndex, section ->
                        item(key = "hist_hdr_${section.title}", contentType = "history_section_header") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(
                                        top = if (sectionIndex == 0) 4.dp.sdp else 14.dp.sdp,
                                        bottom = 6.dp.sdp,
                                        start = 6.dp.sdp,
                                        end = 6.dp.sdp
                                    ),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = section.title.uppercase(),
                                    fontSize = 12.5.sp.ssp,
                                    fontWeight = FontWeight.Black,
                                    letterSpacing = 0.9.sp,
                                    color = EchoTextPrimary
                                )
                                Text(
                                    text = if (section.items.size == 1) "1 track" else "${section.items.size} tracks",
                                    fontSize = 11.5.sp.ssp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = EchoTextSecondary
                                )
                            }
                        }

                        item(key = "hist_cap_top_${section.title}", contentType = "history_cap") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
                                    .background(historyCardFill)
                                    .drawBehind {
                                        val sw = 1.dp.toPx()
                                        drawLine(cardBorderColor, Offset(0f, 0f), Offset(size.width, 0f), sw)
                                        drawLine(cardBorderColor, Offset(0f, 0f), Offset(0f, size.height), sw)
                                        drawLine(cardBorderColor, Offset(size.width, 0f), Offset(size.width, size.height), sw)
                                    }
                            )
                        }

                        itemsIndexed(
                            items = section.items,
                            key = { _, item -> "hist_row_${section.title}_${item.track.id}" },
                            contentType = { _, _ -> "history_song" }
                        ) { index, item ->
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(historyCardFill)
                                    .drawBehind {
                                        val strokePx = 1.dp.toPx()
                                        drawLine(
                                            color = cardBorderColor,
                                            start = Offset(0f, 0f),
                                            end = Offset(0f, size.height),
                                            strokeWidth = strokePx
                                        )
                                        drawLine(
                                            color = cardBorderColor,
                                            start = Offset(size.width, 0f),
                                            end = Offset(size.width, size.height),
                                            strokeWidth = strokePx
                                        )
                                    }
                            ) {
                                val rowOnClick = remember(item.track.id, scopedPlayTracks, onOpenNowPlaying) {
                                    {
                                        focusManager.clearFocus(force = true)
                                        keyboardController?.hide()
                                        val clickedItem = item.track.toTrackItem()
                                        GrapheneServices.activePlaybackController().playTrack(
                                            clickedItem,
                                            scopedPlayTracks.ifEmpty { listOf(clickedItem) }
                                        )
                                        onOpenNowPlaying()
                                    }
                                }
                                val rowOnMoreClick = remember(item.track.id) { { selectedMoreTrack = item.track } }
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    SongRow(
                                        track = item.track,
                                        isPlaying = item.track.id == currentTrack.id,
                                        onClick = rowOnClick,
                                        onMoreClick = rowOnMoreClick,
                                        showDivider = false,
                                        thumbnailSize = 56.dp.sdp,
                                        thumbnailCornerRadius = 12.dp.sdp,
                                        horizontalPadding = 12.dp.sdp,
                                        verticalPadding = 7.dp.sdp,
                                        titleFontSize = 16.5.sp.ssp,
                                        artistFontSize = 13.5.sp.ssp,
                                        durationFontSize = 13.sp.ssp
                                    )
                                    val playMetaText = buildString {
                                        append(if (item.playCount == 1) "1 play" else "${item.playCount} plays")
                                        if (item.timeLabel.isNotBlank()) {
                                            append(" • ")
                                            append(item.timeLabel)
                                        }
                                    }
                                    Text(
                                        text = playMetaText,
                                        style = TextStyle(fontFeatureSettings = "tnum"),
                                        fontSize = 11.sp.ssp,
                                        fontWeight = FontWeight.Medium,
                                        color = EchoTextMuted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(
                                            start = 82.dp.sdp,
                                            end = 16.dp.sdp,
                                            bottom = 6.dp.sdp
                                        )
                                    )
                                    if (index < section.items.lastIndex) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 16.dp.sdp)
                                                .height(0.8.dp)
                                                .background(EchoBorder.copy(alpha = 0.16f))
                                        )
                                    }
                                }
                            }
                        }

                        item(key = "hist_cap_btm_${section.title}", contentType = "history_cap") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(bottomStart = 20.dp, bottomEnd = 20.dp))
                                    .background(historyCardFill)
                                    .drawBehind {
                                        val sw = 1.dp.toPx()
                                        drawLine(cardBorderColor, Offset(0f, 0f), Offset(0f, size.height), sw)
                                        drawLine(cardBorderColor, Offset(size.width, 0f), Offset(size.width, size.height), sw)
                                        drawLine(cardBorderColor, Offset(0f, size.height), Offset(size.width, size.height), sw)
                                    }
                            )
                        }
                    }
                }
            }
            }
        }
        }

        if (isStoryOpen) {
            recapSummary?.let { summary ->
                WrappedStoryOverlay(
                    summary = summary,
                    onClose = { isStoryOpen = false },
                    modifier = Modifier
                        .fillMaxSize()
                        .zIndex(30f)
                )
            }
        }

        if (showClearConfirmDialog) {
            AlertDialog(
                onDismissRequest = { showClearConfirmDialog = false },
                containerColor = EchoSurface,
                titleContentColor = EchoTextPrimary,
                textContentColor = EchoTextSecondary,
                title = {
                    Text(
                        text = "Clear listening history?",
                        fontWeight = FontWeight.Bold,
                        color = EchoTextPrimary
                    )
                },
                text = {
                    Text(
                        text = "This removes all tracks from your History list. Your playlists and saved favorites will not be affected.",
                        color = EchoTextSecondary
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            repository.clearHistory()
                            filterQuery = ""
                            activeQuickFilter = HistoryQuickFilter.ALL
                            showClearConfirmDialog = false
                        }
                    ) {
                        Text("Clear", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showClearConfirmDialog = false }) {
                        Text("Cancel", color = EchoTextSecondary)
                    }
                }
            )
        }

        // More Options Menu
        selectedMoreTrack?.let { track ->
            MoreOptionsMenu(
                track = track,
                onDismiss = { selectedMoreTrack = null },
                onPlayNext = {
                    val controller = GrapheneServices.activePlaybackController()
                    val targetItem = track.toTrackItem()
                    val activeQueue = controller.queue.value.toMutableList()
                    val activeCurrentId = controller.currentTrack.value?.id
                    if (activeQueue.isEmpty() || activeCurrentId == null) {
                        controller.playTrack(targetItem, listOf(targetItem))
                        onOpenNowPlaying()
                    } else if (activeCurrentId == targetItem.id) {
                        PlatformStorage.showToast("\"${track.title}\" is already playing")
                    } else {
                        activeQueue.removeAll { it.id == targetItem.id }
                        val curIdx = activeQueue.indexOfFirst { it.id == activeCurrentId }.coerceAtLeast(0)
                        val insertIdx = (curIdx + 1).coerceAtMost(activeQueue.size)
                        activeQueue.add(insertIdx, targetItem)
                        controller.reorderQueue(activeQueue)
                        PlatformStorage.showToast("Playing \"${track.title}\" next")
                    }
                },
                onRemoveFromHistory = {
                    repository.removeFromHistory(track.id)
                    PlatformStorage.showToast("Removed from History")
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

        // Add to Playlist Sheet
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
