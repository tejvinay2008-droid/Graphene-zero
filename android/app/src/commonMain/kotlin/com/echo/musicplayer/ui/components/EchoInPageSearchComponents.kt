package com.echo.musicplayer.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.echo.musicplayer.core.AppResult
import com.echo.musicplayer.data.MusicRepository
import com.echo.musicplayer.di.GrapheneServices
import com.echo.musicplayer.domain.model.TrackItem
import com.echo.musicplayer.domain.model.toTrackItem
import com.echo.musicplayer.model.Track
import com.echo.musicplayer.music.domain.OnlineTrack
import com.echo.musicplayer.music.domain.SearchFilterType
import com.echo.musicplayer.music.download.DownloadHelpers
import com.echo.musicplayer.music.download.DownloadStatus
import com.echo.musicplayer.music.download.DownloadedTrackRecord
import com.echo.musicplayer.music.playback.buildGrapheneStreamUri
import com.echo.musicplayer.music.playback.toPlayableTrack
import com.echo.musicplayer.music.ui.downloads.DownloadDestinationPromptDialog
import com.echo.musicplayer.music.ui.search.OnlineSongDetailsSheet
import com.echo.musicplayer.platform.PlatformStorage
import com.echo.musicplayer.settings.EchoPreferencesManager
import com.echo.musicplayer.ui.navigation.rememberEchoLazyListState
import com.echo.musicplayer.ui.screens.OnlineSearchStatusCard
import com.echo.musicplayer.ui.screens.OnlineSongRow
import com.echo.musicplayer.ui.theme.EchoBorder
import com.echo.musicplayer.ui.theme.EchoSurface
import com.echo.musicplayer.ui.theme.EchoSurfaceVariant
import com.echo.musicplayer.ui.theme.EchoTextPrimary
import com.echo.musicplayer.ui.theme.EchoTextSecondary
import com.echo.musicplayer.ui.theme.LocalEchoColors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

/**
 * Shared inline search bar rendered directly inside Home, Library/Downloads, Artist, Album,
 * and Playlist pages when search is activated in that page's context.
 */
@Composable
fun EchoInPageSearchBar(
    query: String,
    placeholder: String,
    onQueryChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val focusRequester = remember { FocusRequester() }
    var isTextFieldAttached by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val dismissKeyboard: () -> Unit = {
        focusManager.clearFocus(force = true)
        keyboard?.hide()
    }

    LaunchedEffect(isTextFieldAttached) {
        if (isTextFieldAttached) {
            kotlinx.coroutines.yield()
            runCatching { focusRequester.requestFocus() }
            runCatching { keyboard?.show() }
        }
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            textStyle = TextStyle(
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                color = EchoTextPrimary
            ),
            placeholder = {
                Text(
                    text = placeholder,
                    fontSize = 14.sp,
                    color = EchoTextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = "Search",
                    tint = EchoTextSecondary,
                    modifier = Modifier.size(20.dp)
                )
            },
            trailingIcon = {
                IconButton(
                    onClick = {
                        if (query.isNotEmpty()) {
                            onQueryChange("")
                        } else {
                            dismissKeyboard()
                            onClose()
                        }
                    },
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = if (query.isNotEmpty()) "Clear" else "Close search",
                        tint = EchoTextSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(
                onSearch = {
                    dismissKeyboard()
                    onSubmit()
                },
                onDone = {
                    dismissKeyboard()
                    onSubmit()
                }
            ),
            shape = RoundedCornerShape(22.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = EchoSurface,
                unfocusedContainerColor = EchoSurface,
                focusedBorderColor = EchoTextPrimary,
                unfocusedBorderColor = EchoBorder,
                focusedTextColor = EchoTextPrimary,
                unfocusedTextColor = EchoTextPrimary,
                cursorColor = EchoTextPrimary
            ),
            modifier = Modifier
                .weight(1f)
                .height(52.dp)
                .onGloballyPositioned { isTextFieldAttached = true }
                .focusRequester(focusRequester)
        )
    }
}

@Composable
fun EchoLoadMoreButton(
    isLoadingMore: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(14.dp))
                .background(EchoSurface)
                .border(1.dp, EchoBorder, RoundedCornerShape(14.dp))
                .clickable(enabled = !isLoadingMore, onClick = onClick)
                .padding(horizontal = 18.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (isLoadingMore) {
                CircularProgressIndicator(
                    modifier = Modifier.size(15.dp),
                    strokeWidth = 2.dp,
                    color = EchoTextPrimary
                )
                Spacer(modifier = Modifier.width(8.dp))
            }
            Text(
                text = if (isLoadingMore) "Loading more..." else "Load more results",
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Bold,
                color = EchoTextPrimary
            )
        }
    }
}

/**
 * Shared state holder for online search track playback, download controls, details sheet,
 * SAF folder prompt, and overflow menu across all context-scoped in-page search views.
 */
@Stable
class EchoOnlineActionState(
    private val coroutineScope: CoroutineScope,
    private val repository: MusicRepository,
    private val onOpenNowPlaying: () -> Unit,
    val downloadsByDownloadId: Map<String, DownloadedTrackRecord>,
    val resolvingTrackId: String?,
    private val isPlaybackBusy: Boolean,
    private val onDismissKeyboard: (() -> Unit)? = null
) {
    var selectedDetailsTrack by mutableStateOf<OnlineTrack?>(null)
    var selectedMoreTrack by mutableStateOf<Track?>(null)
    var selectedMoreOnlineTrack by mutableStateOf<OnlineTrack?>(null)
    var showAddToPlaylist by mutableStateOf(false)
    var selectedTrackForPlaylist by mutableStateOf<Track?>(null)
    var pendingDownloadFolderTarget by mutableStateOf<OnlineTrack?>(null)
    var allDetailQueueTracks by mutableStateOf<List<OnlineTrack>>(emptyList())

    fun downloadRecordFor(track: OnlineTrack): DownloadedTrackRecord? =
        downloadsByDownloadId[DownloadHelpers.buildDownloadId(track.provider, track.id)]

    fun isResolving(trackId: String): Boolean =
        isPlaybackBusy && resolvingTrackId == trackId

    fun playOnline(track: OnlineTrack, queue: List<OnlineTrack>, forceVideo: Boolean = false) {
        onDismissKeyboard?.invoke()
        if (!track.isFullTrackStreamAllowed) {
            PlatformStorage.showToast("Full-track streaming is unavailable for this track")
            return
        }
        val playbackController = GrapheneServices.activePlaybackController()
        val asVideo = forceVideo || track.isVideo
        val targetTrack = if (asVideo) {
            track.copy(
                isVideo = true,
                streamUrl = buildGrapheneStreamUri(track.provider, track.id, preferVideo = true)
            )
        } else track
        val updatedQueue = if (queue.isEmpty()) {
            listOf(targetTrack)
        } else {
            queue.map { if (it.stableCompositeId == targetTrack.stableCompositeId) targetTrack else it }
        }
        playbackController.playOnlineTrack(targetTrack, updatedQueue)
        if (asVideo) {
            EchoPreferencesManager.instance.setVideoInPlayer(true)
        }
        onOpenNowPlaying()
    }

    fun watchAsVideo(track: OnlineTrack, queue: List<OnlineTrack>) {
        onDismissKeyboard?.invoke()
        if (!track.isFullTrackStreamAllowed) {
            PlatformStorage.showToast("Full-track streaming is unavailable for this track")
            return
        }
        val videoTrack = track.copy(
            isVideo = true,
            streamUrl = buildGrapheneStreamUri(track.provider, track.id, preferVideo = true)
        )
        val updatedQueue = if (queue.isEmpty()) {
            listOf(videoTrack)
        } else {
            queue.map { if (it.stableCompositeId == videoTrack.stableCompositeId) videoTrack else it }
        }
        GrapheneServices.activePlaybackController().playOnlineTrack(videoTrack, updatedQueue)
        EchoPreferencesManager.instance.setVideoInPlayer(true)
        onOpenNowPlaying()
    }

    fun openPlayerFromMenu() {
        onDismissKeyboard?.invoke()
        onOpenNowPlaying()
    }

    fun triggerDownload(track: OnlineTrack) {
        onDismissKeyboard?.invoke()
        val mgr = GrapheneServices.musicDownloadManager ?: return
        if (!track.isDownloadAuthorized) {
            PlatformStorage.showToast("Stream Only — downloads unavailable (${track.licenseLabel})")
            return
        }
        val dlRecord = downloadRecordFor(track)
        coroutineScope.launch {
            when (dlRecord?.status) {
                null, DownloadStatus.CANCELLED -> {
                    val prefs = EchoPreferencesManager.instance
                    if (prefs.downloadFolderTreeUri.value.isBlank() &&
                        !prefs.hasPromptedDownloadFolder.value
                    ) {
                        pendingDownloadFolderTarget = track
                    } else {
                        val res = mgr.enqueueDownload(track)
                        if (res is AppResult.Error) {
                            PlatformStorage.showToast(res.error.userMessage)
                        }
                    }
                }
                DownloadStatus.QUEUED -> mgr.cancelDownload(dlRecord.downloadId)
                DownloadStatus.DOWNLOADING -> mgr.pauseDownload(dlRecord.downloadId)
                DownloadStatus.PAUSED -> mgr.resumeDownload(dlRecord.downloadId)
                DownloadStatus.FAILED -> mgr.retryDownload(dlRecord.downloadId)
                DownloadStatus.COMPLETED -> PlatformStorage.showToast("Saved offline")
            }
        }
    }

    fun openDetailsOrMore(track: OnlineTrack, queue: List<OnlineTrack>) {
        onDismissKeyboard?.invoke()
        allDetailQueueTracks = queue
        selectedDetailsTrack = track
    }
}

@Composable
fun rememberEchoOnlineActionState(
    onOpenNowPlaying: () -> Unit,
    repository: MusicRepository = MusicRepository.instance,
    onDismissKeyboard: (() -> Unit)? = null
): EchoOnlineActionState {
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val dismissAction: () -> Unit = onDismissKeyboard ?: {
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
    }
    val servicesReady by GrapheneServices.servicesReady.collectAsState()
    val downloadMgr = remember(servicesReady) { GrapheneServices.musicDownloadManager }
    val playbackController = remember(servicesReady) { GrapheneServices.activePlaybackController() }
    val downloads by (downloadMgr?.downloads ?: remember { flowOf(emptyList()) })
        .collectAsState(initial = emptyList())
    val playbackUiState by playbackController.playbackUiState.collectAsState()
    val downloadsMap = remember(downloads) { downloads.associateBy { it.downloadId } }
    val isBusy = playbackUiState.isResolvingStream || playbackUiState.isBuffering
    val resolvingId = playbackUiState.currentTrack?.id

    return remember(scope, repository, onOpenNowPlaying, downloadsMap, resolvingId, isBusy, dismissAction) {
        EchoOnlineActionState(
            coroutineScope = scope,
            repository = repository,
            onOpenNowPlaying = onOpenNowPlaying,
            downloadsByDownloadId = downloadsMap,
            resolvingTrackId = resolvingId,
            isPlaybackBusy = isBusy,
            onDismissKeyboard = dismissAction
        )
    }
}

@Composable
fun EchoOnlineActionDialogs(
    state: EchoOnlineActionState,
    repository: MusicRepository = MusicRepository.instance
) {
    val coroutineScope = rememberCoroutineScope()
    val musicDownloadManager = remember { GrapheneServices.musicDownloadManager }
    val playbackController = remember { GrapheneServices.activePlaybackController() }

    state.selectedDetailsTrack?.let { detailTrack ->
        OnlineSongDetailsSheet(
            track = detailTrack,
            downloadRecord = state.downloadRecordFor(detailTrack),
            onPlay = { state.playOnline(detailTrack, state.allDetailQueueTracks) },
            onAddToQueue = {
                if (detailTrack.isFullTrackStreamAllowed) {
                    playbackController.addToQueue(detailTrack.toPlayableTrack())
                    PlatformStorage.showToast("Added \"${detailTrack.title}\" to queue")
                } else {
                    PlatformStorage.showToast("Full-track streaming unavailable")
                }
            },
            onDownloadAction = { state.triggerDownload(detailTrack) },
            onOpenMoreActions = {
                val cachedCover = PlatformStorage.getCachedSongCoverPath(detailTrack.stableCompositeId, "")
                state.selectedMoreOnlineTrack = detailTrack
                state.selectedMoreTrack = detailTrack.toTrackItem().toLegacyTrack().let { legacy ->
                    if (!cachedCover.isNullOrBlank()) legacy.copy(artworkUri = cachedCover) else legacy
                }
            },
            onDismiss = { state.selectedDetailsTrack = null }
        )
    }

    state.selectedMoreTrack?.let { track ->
        MoreOptionsMenu(
            track = track,
            onlineTrack = state.selectedMoreOnlineTrack?.toTrackItem(),
            onDismiss = {
                state.selectedMoreTrack = null
                state.selectedMoreOnlineTrack = null
            },
            onPlayNext = {
                val online = state.selectedMoreOnlineTrack
                if (online != null) {
                    state.playOnline(online, listOf(online))
                }
            },
            onAddToPlaylist = {
                val target = track
                state.selectedMoreTrack = null
                state.selectedMoreOnlineTrack = null
                state.selectedTrackForPlaylist = target
                state.showAddToPlaylist = true
            },
            onWatchVideo = {
                state.selectedDetailsTrack = null
                state.openPlayerFromMenu()
            },
            onToggleFavorite = { repository.toggleFavorite(track.id, track) }
        )
    }

    if (state.showAddToPlaylist && state.selectedTrackForPlaylist != null) {
        AddToPlaylistSheet(
            track = state.selectedTrackForPlaylist!!,
            onDismiss = {
                state.showAddToPlaylist = false
                state.selectedTrackForPlaylist = null
            }
        )
    }

    state.pendingDownloadFolderTarget?.let { target ->
        DownloadDestinationPromptDialog(
            trackTitle = target.title,
            isVideo = EchoPreferencesManager.instance.videoInPlayer.value,
            onProceedWithDownload = {
                val pending = state.pendingDownloadFolderTarget
                state.pendingDownloadFolderTarget = null
                if (pending != null && musicDownloadManager != null) {
                    coroutineScope.launch {
                        val res = musicDownloadManager.enqueueDownload(pending)
                        if (res is AppResult.Error) {
                            PlatformStorage.showToast(res.error.userMessage)
                        }
                    }
                }
            },
            onDismiss = { state.pendingDownloadFolderTarget = null }
        )
    }
}

@Composable
fun EchoSearchFilterPillsRow(
    selectedFilter: SearchFilterType,
    onSelectFilter: (SearchFilterType) -> Unit,
    horizontalPadding: Dp = 14.dp.sdp,
    modifier: Modifier = Modifier
) {
    val isLightTheme = LocalEchoColors.current.isLight
    val selectedBg = if (isLightTheme) androidx.compose.ui.graphics.Color(0xFF2D2328) else androidx.compose.ui.graphics.Color(0xFFADA5A9)
    val selectedText = if (isLightTheme) androidx.compose.ui.graphics.Color(0xFFFBFBFB) else androidx.compose.ui.graphics.Color(0xFF2D2328)
    val unselectedBg = if (isLightTheme) androidx.compose.ui.graphics.Color(0xFFFBFBFB) else androidx.compose.ui.graphics.Color(0xFF2D2328)
    val unselectedText = if (isLightTheme) androidx.compose.ui.graphics.Color(0xFF2D2328) else androidx.compose.ui.graphics.Color(0xFFADA5A9)
    val unselectedBorder = if (isLightTheme) EchoBorder else androidx.compose.ui.graphics.Color(0xFFADA5A9).copy(alpha = 0.45f)

    LazyRow(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = horizontalPadding),
        horizontalArrangement = Arrangement.spacedBy(6.dp.sdp)
    ) {
        items(SearchFilterType.SEARCH_TABS) { filter ->
            val isSelected = selectedFilter == filter
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(if (isSelected) selectedBg else unselectedBg)
                    .border(
                        width = 1.dp,
                        color = if (isSelected) selectedBg else unselectedBorder,
                        shape = CircleShape
                    )
                    .clickable { onSelectFilter(filter) }
                    .padding(horizontal = 12.dp.sdp, vertical = 6.dp.sdp)
            ) {
                Text(
                    text = filter.label,
                    fontSize = 12.sp.ssp,
                    fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
                    color = if (isSelected) selectedText else unselectedText,
                    maxLines = 1
                )
            }
        }
    }
}

fun LazyListScope.echoOnlineTrackRows(
    onlineTracks: List<OnlineTrack>,
    currentTrackId: String,
    keyPrefix: String,
    horizontalMargin: Dp = 14.dp,
    actionState: EchoOnlineActionState,
    forceVideoMode: Boolean = false,
    columns: Int = 1
) {
    if (onlineTracks.isEmpty()) return
    val trackItems = onlineTracks.map { it.toTrackItem() }
    if (columns <= 1) {
        echoRoundedContainerItems(
            itemsList = onlineTracks,
            keyPrefix = keyPrefix,
            horizontalMargin = horizontalMargin,
            itemKey = { index, t -> "${keyPrefix}_${index}_${t.stableCompositeId}" },
            contentType = "online_song_row"
        ) { index, providerTrack ->
            val trackItem = trackItems[index]
            OnlineSongRow(
                track = trackItem,
                providerTrack = providerTrack,
                isPlaying = currentTrackId == trackItem.id || currentTrackId == providerTrack.id,
                isResolvingStream = actionState.isResolving(trackItem.id),
                downloadRecord = actionState.downloadRecordFor(providerTrack),
                showDivider = index < onlineTracks.lastIndex,
                onClick = { actionState.playOnline(providerTrack, onlineTracks, forceVideo = forceVideoMode) },
                onDownloadAction = { actionState.triggerDownload(providerTrack) },
                onMoreClick = { actionState.openDetailsOrMore(providerTrack, onlineTracks) },
                onWatchVideoClick = if (providerTrack.isFullTrackStreamAllowed) {
                    { actionState.watchAsVideo(providerTrack, onlineTracks) }
                } else null
            )
        }
    } else {
        val indexedPairs = onlineTracks.mapIndexed { idx, providerTrack -> idx to providerTrack }
        val chunkedRows = indexedPairs.chunked(columns)
        itemsIndexed(
            items = chunkedRows,
            key = { rowIdx, row -> "${keyPrefix}_grid_${rowIdx}_${row.firstOrNull()?.second?.stableCompositeId.orEmpty()}" },
            contentType = { _, _ -> "online_song_grid_row" }
        ) { _, rowItems ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = horizontalMargin, vertical = 5.dp.sdp),
                horizontalArrangement = Arrangement.spacedBy(12.dp.sdp)
            ) {
                rowItems.forEach { (idx, providerTrack) ->
                    val trackItem = trackItems[idx]
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(16.dp.sdp))
                            .background(EchoSurface)
                            .border(1.dp, EchoBorder.copy(alpha = 0.35f), RoundedCornerShape(16.dp.sdp))
                    ) {
                        OnlineSongRow(
                            track = trackItem,
                            providerTrack = providerTrack,
                            isPlaying = currentTrackId == trackItem.id || currentTrackId == providerTrack.id,
                            isResolvingStream = actionState.isResolving(trackItem.id),
                            downloadRecord = actionState.downloadRecordFor(providerTrack),
                            showDivider = false,
                            onClick = { actionState.playOnline(providerTrack, onlineTracks, forceVideo = forceVideoMode) },
                            onDownloadAction = { actionState.triggerDownload(providerTrack) },
                            onMoreClick = { actionState.openDetailsOrMore(providerTrack, onlineTracks) },
                            onWatchVideoClick = if (providerTrack.isFullTrackStreamAllowed) {
                                { actionState.watchAsVideo(providerTrack, onlineTracks) }
                            } else null
                        )
                    }
                }
                repeat((columns - rowItems.size).coerceAtLeast(0)) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

internal suspend fun resolveBestMusicVideoTrack(track: com.echo.musicplayer.music.domain.OnlineTrack): com.echo.musicplayer.music.domain.OnlineTrack {
    val exactVideoUri = buildGrapheneStreamUri(track.provider, track.id, preferVideo = true)
    return if (track.isVideo && track.streamUrl == exactVideoUri) {
        track
    } else {
        track.copy(isVideo = true, streamUrl = exactVideoUri)
    }
}

@Composable
fun EchoContextTrackDetailView(
    title: String,
    subtitle: String,
    isLoading: Boolean,
    errorMessage: String?,
    tracks: List<OnlineTrack>,
    currentTrackId: String,
    actionState: EchoOnlineActionState,
    onBack: () -> Unit,
    isFollowed: Boolean? = null,
    onToggleFollow: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.size(40.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    tint = EchoTextPrimary,
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(modifier = Modifier.width(4.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = EchoTextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (subtitle.isNotBlank()) {
                    Text(
                        text = subtitle,
                        fontSize = 12.sp,
                        color = EchoTextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (isFollowed != null && onToggleFollow != null) {
                Spacer(modifier = Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (isFollowed) EchoSurfaceVariant else EchoSurface)
                        .border(1.dp, EchoBorder.copy(alpha = 0.6f), RoundedCornerShape(14.dp))
                        .clickable(onClick = onToggleFollow)
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = if (isFollowed) "Following" else "+ Follow",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = EchoTextPrimary
                    )
                }
            }
        }

        val listState = rememberEchoLazyListState(
            scrollKey = "ctx_tracks_$title",
            itemCount = tracks.size + 4
        )
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = 6.dp, bottom = 92.dp)
        ) {
            if (isLoading) {
                item {
                    OnlineSearchStatusCard(
                        isLoading = true,
                        isOffline = false,
                        message = "Loading tracks for \"$title\"...",
                        onRetry = null,
                        modifier = Modifier.padding(horizontal = 14.dp)
                    )
                }
            } else if (!errorMessage.isNullOrBlank()) {
                item {
                    OnlineSearchStatusCard(
                        isLoading = false,
                        isOffline = errorMessage.contains("offline", ignoreCase = true),
                        message = errorMessage,
                        onRetry = null,
                        modifier = Modifier.padding(horizontal = 14.dp)
                    )
                }
            } else {
                echoOnlineTrackRows(
                    onlineTracks = tracks,
                    currentTrackId = currentTrackId,
                    keyPrefix = "ctx_detail_songs",
                    horizontalMargin = 14.dp,
                    actionState = actionState
                )
            }
        }
    }
}
