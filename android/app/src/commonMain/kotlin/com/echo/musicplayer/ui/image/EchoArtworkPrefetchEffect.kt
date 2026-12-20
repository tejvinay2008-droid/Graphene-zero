package com.echo.musicplayer.ui.image

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import com.echo.musicplayer.model.Track
import com.echo.musicplayer.ui.components.LocalEchoTransitionBusy
import kotlinx.coroutines.flow.distinctUntilChanged

/**
 * Proactively prefetches upcoming track covers [lookaheadCount] items ahead of the current
 * [LazyListState] scroll viewport so fast scrolling never hits uncached blank slots.
 */
@Composable
fun LaunchedTrackScrollPrefetch(
    listState: LazyListState,
    tracks: List<Track>,
    headerItemsCount: Int = 0,
    lookaheadCount: Int = 15,
    targetSizePx: Int = ArtworkCache.DEFAULT_THUMBNAIL_SIZE_PX
) {
    val isTransitionBusyState = rememberUpdatedState(LocalEchoTransitionBusy.current)
    LaunchedEffect(listState, tracks.size, headerItemsCount) {
        if (tracks.isEmpty()) return@LaunchedEffect
        snapshotFlow {
            if (listState.isScrollInProgress || isTransitionBusyState.value) {
                null
            } else {
                val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index
                    ?: (listState.firstVisibleItemIndex + 8)
                (lastVisible - headerItemsCount).coerceAtLeast(-1)
            }
        }
            .distinctUntilChanged()
            .collect { lastTrackIndex ->
                if (lastTrackIndex == null) return@collect
                val startIdx = (lastTrackIndex + 1).coerceIn(0, tracks.size)
                val endIdx = (startIdx + lookaheadCount).coerceAtMost(tracks.size)
                if (startIdx < endIdx) {
                    ArtworkCache.prefetch(
                        tracks = tracks.subList(startIdx, endIdx),
                        targetSizePx = targetSizePx,
                        maxItems = lookaheadCount
                    )
                }
            }
    }
}

/**
 * Proactively prefetches upcoming cover URIs [lookaheadCount] items ahead of a [LazyGridState] viewport.
 */
@Composable
fun LaunchedUriGridScrollPrefetch(
    gridState: LazyGridState,
    uris: List<String>,
    headerItemsCount: Int = 0,
    lookaheadCount: Int = 15,
    targetSizePx: Int = ArtworkCache.HERO_ARTWORK_SIZE_PX
) {
    val isTransitionBusyState = rememberUpdatedState(LocalEchoTransitionBusy.current)
    LaunchedEffect(gridState, uris.size, headerItemsCount) {
        if (uris.isEmpty()) return@LaunchedEffect
        snapshotFlow {
            if (gridState.isScrollInProgress || isTransitionBusyState.value) {
                null
            } else {
                val lastVisible = gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index
                    ?: (gridState.firstVisibleItemIndex + 6)
                (lastVisible - headerItemsCount).coerceAtLeast(-1)
            }
        }
            .distinctUntilChanged()
            .collect { lastItemIndex ->
                if (lastItemIndex == null) return@collect
                val startIdx = (lastItemIndex + 1).coerceIn(0, uris.size)
                val endIdx = (startIdx + lookaheadCount).coerceAtMost(uris.size)
                if (startIdx < endIdx) {
                    ArtworkCache.prefetchUris(
                        uris = uris.subList(startIdx, endIdx),
                        targetSizePx = targetSizePx,
                        maxItems = lookaheadCount
                    )
                }
            }
    }
}
