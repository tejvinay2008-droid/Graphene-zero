package com.echo.musicplayer.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.echo.musicplayer.data.MusicRepository
import com.echo.musicplayer.di.GrapheneServices
import com.echo.musicplayer.domain.model.toTrackItem
import com.echo.musicplayer.model.Track
import com.echo.musicplayer.music.download.rememberDownloadedTracks
import com.echo.musicplayer.platform.PlatformImagePicker
import com.echo.musicplayer.platform.PlatformStorage
import com.echo.musicplayer.platform.echoIoDispatcher
import com.echo.musicplayer.ui.components.AddToPlaylistSheet
import com.echo.musicplayer.ui.components.EchoHeroFadeGridScaffold
import com.echo.musicplayer.ui.components.EchoInPageSearchBar
import com.echo.musicplayer.ui.components.EmptyLibraryState
import com.echo.musicplayer.ui.components.MobileBottomSheet
import com.echo.musicplayer.ui.components.MoreOptionsMenu
import com.echo.musicplayer.ui.components.SongRow
import com.echo.musicplayer.ui.components.sdp
import com.echo.musicplayer.ui.image.ArtworkCache
import com.echo.musicplayer.ui.image.ArtworkImageDecoder
import com.echo.musicplayer.ui.image.CoverMediaType
import com.echo.musicplayer.ui.image.isGifCoverBytes
import com.echo.musicplayer.ui.navigation.rememberEchoLazyListState
import com.echo.musicplayer.ui.theme.EchoBackground
import com.echo.musicplayer.ui.theme.EchoBorder
import com.echo.musicplayer.ui.theme.EchoSurface
import com.echo.musicplayer.ui.theme.EchoSurfaceVariant
import com.echo.musicplayer.ui.theme.EchoTextPrimary
import com.echo.musicplayer.ui.theme.EchoTextSecondary
import com.echo.musicplayer.ui.theme.LocalEchoStrings
import com.echo.musicplayer.ui.theme.echoScreenBackgroundColor
import com.echo.musicplayer.ui.theme.ex
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Most Listened Songs screen styled cleanly after the sub-playlist detail layout (image_1a7685.jpg):
 * flush-top hero cover with bottom fade, floating back/search/menu controls, centered metadata &
 * shuffle/play controls, sort bar, GridMeshBackground, and ranked SongRows.
 */
@Composable
fun MostListenedScreen(
    currentTrack: Track,
    onBackClick: () -> Unit,
    onTrackSelect: (Track) -> Unit,
    onOpenNowPlaying: () -> Unit,
    onCustomizeCoverClick: () -> Unit,
    isScreenActive: Boolean = true,
    modifier: Modifier = Modifier,
    repository: MusicRepository = MusicRepository.instance
) {
    val s = LocalEchoStrings.current
    val entries by repository.mostListenedTracks.collectAsState()
    val customCoverUri by repository.mostListenedCover.collectAsState()
    val downloadedTracks = rememberDownloadedTracks(repository)
    val downloadedTrackIds = remember(downloadedTracks) {
        downloadedTracks.map { it.id }.toSet()
    }

    var showInListSearch by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var sortModeOrdinal by remember { mutableIntStateOf(0) } // 0=Play count, 1=Title, 2=Artist, 3=Duration
    var showSortSheet by remember { mutableStateOf(false) }
    var selectedMoreTrack by remember { mutableStateOf<Track?>(null) }
    var showAddToPlaylist by remember { mutableStateOf(false) }
    var selectedTrackForPlaylist by remember { mutableStateOf<Track?>(null) }

    val filteredEntries = remember(entries, showInListSearch, searchQuery, sortModeOrdinal) {
        val q = if (showInListSearch) searchQuery.trim() else ""
        val filtered = if (q.isBlank()) {
            entries
        } else {
            entries.filter {
                it.track.title.contains(q, ignoreCase = true) ||
                    it.track.artist.contains(q, ignoreCase = true) ||
                    it.track.album.contains(q, ignoreCase = true)
            }
        }
        when (sortModeOrdinal) {
            1 -> filtered.sortedBy { it.track.title.lowercase() }
            2 -> filtered.sortedBy { it.track.artist.lowercase() }
            3 -> filtered.sortedByDescending { it.track.durationSeconds }
            else -> filtered
        }
    }

    val totalDurationSec = remember(filteredEntries) { filteredEntries.sumOf { it.track.durationSeconds } }
    val totalDurationLabel = remember(totalDurationSec) {
        val hrs = totalDurationSec / 3600
        val mins = (totalDurationSec % 3600) / 60
        val secs = totalDurationSec % 60
        when {
            hrs > 0 -> "${hrs}h ${mins}m"
            mins > 0 -> "${mins}m ${secs}s"
            else -> "${secs}s"
        }
    }

    val topTrackArtwork = entries.firstOrNull()?.track?.artworkUri?.takeIf { it.isNotBlank() }.orEmpty()
    val heroArtworkKey = customCoverUri.ifBlank { topTrackArtwork }

    val queueTracks = remember(filteredEntries) { filteredEntries.map { it.track } }
    val playEntry: (Track) -> Unit = { selected ->
        val items = if (queueTracks.isNotEmpty()) queueTracks.map { it.toTrackItem() } else listOf(selected.toTrackItem())
        GrapheneServices.activePlaybackController().playTrack(selected.toTrackItem(), items)
        onOpenNowPlaying()
    }

    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val listState = rememberEchoLazyListState(
        scrollKey = "most_listened_detail",
        itemCount = filteredEntries.size + 3
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(echoScreenBackgroundColor())
    ) {
        EchoHeroFadeGridScaffold(
            coverArtworkKey = heroArtworkKey,
            isScreenActive = isScreenActive,
            listState = listState,
            contentPadding = PaddingValues(bottom = 88.dp.sdp + navBottom),
            heroForeground = {
                // Floating Top Controls: Back (left), In-List Search + Cover Menu (right)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .displayCutoutPadding()
                        .statusBarsPadding()
                        .padding(start = 16.dp.sdp, end = 16.dp.sdp, top = 12.dp.sdp, bottom = 10.dp.sdp)
                        .align(Alignment.TopCenter),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onBackClick,
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.48f))
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back",
                            tint = Color.White,
                            modifier = Modifier.size(24.dp)
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        IconButton(
                            onClick = {
                                if (showInListSearch) searchQuery = ""
                                showInListSearch = !showInListSearch
                            },
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(
                                    if (showInListSearch) Color(0xCCADA5A9)
                                    else Color.Black.copy(alpha = 0.48f)
                                )
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = "Search Most Listened Songs",
                                tint = if (showInListSearch) Color(0xFF2D2328) else Color.White,
                                modifier = Modifier.size(21.dp)
                            )
                        }

                        IconButton(
                            onClick = onCustomizeCoverClick,
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.48f))
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MoreVert,
                                contentDescription = "Most Listened Options",
                                tint = Color.White,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }

                // Lower Centered Title, Description, Summary & Shuffle / Play Controls
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 20.dp)
                        .padding(bottom = 14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "Most Listened",
                        fontSize = 30.sp,
                        fontWeight = FontWeight.Black,
                        color = Color.White,
                        letterSpacing = 0.3.sp,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )

                    Spacer(modifier = Modifier.height(4.dp))

                    Text(
                        text = "Your most played songs",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White.copy(alpha = 0.90f)
                    )

                    Spacer(modifier = Modifier.height(3.dp))

                    Text(
                        text = "${filteredEntries.size} ${if (filteredEntries.size == 1) s.trackSingular else s.trackPlural} • $totalDurationLabel",
                        fontSize = 12.5.sp,
                        color = Color.White.copy(alpha = 0.72f)
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = {
                                if (queueTracks.isNotEmpty()) {
                                    val shuffled = queueTracks.shuffled()
                                    GrapheneServices.activePlaybackController().playTrack(
                                        shuffled.first().toTrackItem(),
                                        shuffled.map { it.toTrackItem() }
                                    )
                                    onOpenNowPlaying()
                                }
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.22f))
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Shuffle,
                                contentDescription = "Shuffle",
                                tint = Color.White,
                                modifier = Modifier.size(24.dp)
                            )
                        }

                        Spacer(modifier = Modifier.width(18.dp))

                        Row(
                            modifier = Modifier
                                .height(48.dp)
                                .clip(RoundedCornerShape(24.dp))
                                .background(Color.White)
                                .clickable {
                                    queueTracks.firstOrNull()?.let { playEntry(it) }
                                }
                                .padding(horizontal = 30.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = "Play",
                                tint = Color.Black,
                                modifier = Modifier.size(26.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = s.play,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.Black
                            )
                        }
                    }
                }
            },
            listContent = {

            if (showInListSearch) {
                item(key = "ml_inlist_search") {
                    EchoInPageSearchBar(
                        query = searchQuery,
                        placeholder = "Search most listened songs...",
                        onQueryChange = { searchQuery = it },
                        onSubmit = {},
                        onClose = {
                            searchQuery = ""
                            showInListSearch = false
                        }
                    )
                }
            }

            // Track count & Sort bar matching Sub-Playlist layout (image_1a7685.jpg)
            item(key = "ml_sort_header") {
                val activeSortLabel = when (sortModeOrdinal) {
                    1 -> "${s.sortByPrefix}: ${s.ex.sortByTitle}"
                    2 -> "${s.sortByPrefix}: ${s.ex.sortByArtist}"
                    3 -> "${s.sortByPrefix}: ${s.ex.sortByDuration}"
                    else -> "${s.sortByPrefix}: Play count"
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "${filteredEntries.size} ${if (filteredEntries.size == 1) s.trackSingular else s.trackPlural}",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = EchoTextPrimary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(16.dp))
                                .background(EchoSurfaceVariant.copy(alpha = 0.78f))
                                .clickable { showSortSheet = true }
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Sort,
                                contentDescription = null,
                                tint = EchoTextSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = activeSortLabel,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = EchoTextSecondary
                            )
                        }
                    }
                }
            }

            if (filteredEntries.isEmpty()) {
                item(key = "ml_empty") {
                    EmptyLibraryState(
                        title = if (showInListSearch && searchQuery.isNotBlank()) "No Matching Songs" else "No Most Listened Songs Yet",
                        description = if (showInListSearch && searchQuery.isNotBlank()) {
                            "No songs in Most Listened matched \"${searchQuery.trim()}\"."
                        } else {
                            "Play songs across Home, Search, or Playlists to see your most-played tracks ranked here."
                        },
                        actionLabel = null,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            } else {
                itemsIndexed(
                    items = filteredEntries,
                    key = { idx, item -> "ml_row_${idx}_${item.track.id}" },
                    contentType = { _, _ -> "most_listened_song" }
                ) { _, entry ->
                    val rawTrack = entry.track
                    val isDownloaded = rawTrack.id in downloadedTrackIds ||
                        rawTrack.artworkType == "downloaded" ||
                        rawTrack.id.startsWith("dl_")
                    val playLabel = "${entry.playCount} ${if (entry.playCount == 1) "play" else "plays"}"
                    val displayTrack = remember(rawTrack, entry.playCount, isDownloaded) {
                        rawTrack.copy(
                            album = playLabel,
                            artworkType = if (isDownloaded) "downloaded" else rawTrack.artworkType
                        )
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                    ) {
                        SongRow(
                            track = displayTrack,
                            showAlbum = true,
                            isPlaying = rawTrack.id == currentTrack.id,
                            onClick = { playEntry(rawTrack) },
                            onMoreClick = { selectedMoreTrack = rawTrack },
                            showDivider = false
                        )
                    }
                }
            }
            }
        )

        if (showSortSheet) {
            MobileBottomSheet(onDismiss = { showSortSheet = false }) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = s.sortByPrefix.uppercase(),
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Black,
                        color = EchoTextPrimary,
                        modifier = Modifier.padding(bottom = 12.dp)
                    )
                    listOf(
                        0 to "Play count",
                        1 to s.ex.sortByTitle,
                        2 to s.ex.sortByArtist,
                        3 to s.ex.sortByDuration
                    ).forEach { (ordinal, label) ->
                        val selected = sortModeOrdinal == ordinal
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    sortModeOrdinal = ordinal
                                    showSortSheet = false
                                }
                                .padding(horizontal = 8.dp, vertical = 14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = label,
                                fontSize = 15.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) EchoTextPrimary else EchoTextSecondary
                            )
                            if (selected) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = "Selected",
                                    tint = EchoTextPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        selectedMoreTrack?.let { target ->
            MoreOptionsMenu(
                track = target,
                onDismiss = { selectedMoreTrack = null },
                onPlayNext = { playEntry(target) },
                onAddToPlaylist = {
                    val chosen = target
                    selectedMoreTrack = null
                    selectedTrackForPlaylist = chosen
                    showAddToPlaylist = true
                },
                onWatchVideo = onOpenNowPlaying,
                onAudioWithCover = onOpenNowPlaying,
                onToggleFavorite = { repository.toggleFavorite(target.id, target) }
            )
        }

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

/**
 * Shared cover customizer sheet for the Most Listened collection.
 * Supports photos (static), GIFs (animated looping), and videos (muted looping playback).
 */
@Composable
fun MostListenedCoverSheet(
    currentCoverUri: String,
    onDismiss: () -> Unit,
    repository: MusicRepository = MusicRepository.instance
) {
    MobileBottomSheet(
        onDismiss = onDismiss,
        maxHeightFraction = 0.44f
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "MOST LISTENED COVER",
                fontSize = 16.sp,
                fontWeight = FontWeight.Black,
                color = EchoTextPrimary
            )
            Text(
                text = "Choose a photo, animated GIF, or muted looping video.",
                fontSize = 12.5.sp,
                color = EchoTextSecondary
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(EchoSurfaceVariant)
                    .clickable {
                        onDismiss()
                        launchMostListenedCoverPicker(repository = repository)
                    }
                    .padding(horizontal = 14.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.AddPhotoAlternate,
                    contentDescription = "Choose Photo, GIF or Video",
                    tint = EchoTextPrimary,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (currentCoverUri.isBlank()) "Add Custom Cover Art" else "Change Cover Art",
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = EchoTextPrimary
                    )
                    Text(
                        text = "Photo, GIF, or Video",
                        fontSize = 11.5.sp,
                        color = EchoTextSecondary
                    )
                }
            }

            if (currentCoverUri.isNotBlank()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(EchoSurface)
                        .border(1.dp, EchoBorder.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                        .clickable {
                            repository.updateMostListenedCover("")
                            onDismiss()
                        }
                        .padding(horizontal = 14.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Reset Cover",
                        tint = EchoTextSecondary,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = "Reset to Top Song Artwork",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = EchoTextPrimary
                    )
                }
            }
        }
    }
}

private val mostListenedCoverSaveScope = CoroutineScope(SupervisorJob() + echoIoDispatcher)

private fun launchMostListenedCoverPicker(
    repository: MusicRepository
) {
    PlatformImagePicker.pickCoverMedia { media, _ ->
        val picked = media ?: return@pickCoverMedia
        mostListenedCoverSaveScope.launch {
            runCatching {
                val previousCover = repository.mostListenedCover.value
                val savedResult = withContext(echoIoDispatcher) {
                    when {
                        picked.stagedFilePath != null -> {
                            val savedPath = PlatformStorage.copyCustomCoverFromFile(
                                category = "most_listened",
                                entityId = "most_listened",
                                sourcePath = picked.stagedFilePath,
                                extension = picked.extension,
                                previousCoverPath = previousCover
                            ) ?: return@withContext null
                            ArtworkCache.loadArtwork(savedPath)
                            savedPath to null
                        }
                        picked.bytes != null -> {
                            val bytes = picked.bytes
                            val isGif = picked.mediaType == CoverMediaType.GIF || isGifCoverBytes(bytes)
                            val isVideo = picked.mediaType == CoverMediaType.VIDEO
                            if (!isGif && !isVideo && !ArtworkCache.isValidImageBytes(bytes)) {
                                return@withContext null
                            }
                            val decoded = if (!isVideo) ArtworkImageDecoder.decode(bytes) else null
                            if (decoded == null && !isGif && !isVideo) return@withContext null
                            val savedPath = PlatformStorage.saveCustomCoverBytes(
                                category = "most_listened",
                                entityId = "most_listened",
                                bytes = bytes,
                                extension = picked.extension,
                                previousCoverPath = previousCover
                            ) ?: return@withContext null
                            savedPath to decoded
                        }
                        else -> null
                    }
                } ?: return@launch

                val (savedPath, decoded) = savedResult
                if (previousCover.isNotBlank()) {
                    ArtworkCache.invalidate(previousCover)
                }
                if (decoded != null) {
                    ArtworkCache.putBitmap(savedPath, decoded)
                }
                repository.updateMostListenedCover(savedPath)
            }
        }
    }
}
