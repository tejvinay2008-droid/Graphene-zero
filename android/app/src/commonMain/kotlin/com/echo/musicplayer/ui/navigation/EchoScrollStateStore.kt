package com.echo.musicplayer.ui.navigation

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow

/**
 * Surviving scroll position snapshot for a list or grid screen/tab.
 */
data class EchoSavedScroll(
    val index: Int = 0,
    val offset: Int = 0
)

/**
 * Process-scoped scroll state holder so pager page eviction, AnimatedContent swaps
 * (Artist <-> Sub-Artist, Playlist <-> Sub-Playlist), Library tab changes, and
 * full-player overlays never lose list/grid scroll positions.
 */
object EchoScrollStateStore {
    private val listPositions = mutableMapOf<String, EchoSavedScroll>()
    private val gridPositions = mutableMapOf<String, EchoSavedScroll>()

    fun getListPosition(key: String): EchoSavedScroll =
        listPositions[key] ?: EchoSavedScroll()

    fun saveListPosition(key: String, index: Int, offset: Int) {
        listPositions[key] = EchoSavedScroll(index = index, offset = offset)
    }

    fun getGridPosition(key: String): EchoSavedScroll =
        gridPositions[key] ?: EchoSavedScroll()

    fun saveGridPosition(key: String, index: Int, offset: Int) {
        gridPositions[key] = EchoSavedScroll(index = index, offset = offset)
    }
}

/**
 * Remembers a [LazyListState] initialized and continuously synced to [EchoScrollStateStore].
 * Guards against temporary empty-list emissions (totalItemsCount == 0) so saved scroll offsets
 * are never overwritten or reset to 0 during transitions.
 */
@Composable
fun rememberEchoLazyListState(
    scrollKey: String,
    itemCount: Int
): LazyListState {
    val initial = remember(scrollKey) { EchoScrollStateStore.getListPosition(scrollKey) }
    val clampedInitialIndex = if (itemCount > 0) initial.index.coerceIn(0, itemCount - 1) else 0
    val state = rememberLazyListState(
        initialFirstVisibleItemIndex = clampedInitialIndex,
        initialFirstVisibleItemScrollOffset = if (itemCount > 0) initial.offset else 0
    )

    var restoredAfterEmpty by remember(scrollKey) { mutableStateOf(itemCount > 0) }
    LaunchedEffect(scrollKey, itemCount) {
        if (itemCount > 0 && !restoredAfterEmpty) {
            val saved = EchoScrollStateStore.getListPosition(scrollKey)
            if (saved.index > 0 || saved.offset > 0) {
                state.scrollToItem(saved.index.coerceIn(0, itemCount - 1), saved.offset)
            }
            restoredAfterEmpty = true
        }
    }

    LaunchedEffect(scrollKey, state) {
        snapshotFlow {
            Triple(
                state.layoutInfo.totalItemsCount,
                state.firstVisibleItemIndex,
                state.firstVisibleItemScrollOffset
            )
        }.collect { (totalCount, idx, off) ->
            if (restoredAfterEmpty && totalCount > 0) {
                EchoScrollStateStore.saveListPosition(scrollKey, idx, off)
            }
        }
    }

    return state
}

/**
 * Remembers a [LazyGridState] initialized and continuously synced to [EchoScrollStateStore].
 * Guards against temporary empty-list emissions so saved grid positions survive detail/player roundtrips.
 */
@Composable
fun rememberEchoLazyGridState(
    scrollKey: String,
    itemCount: Int
): LazyGridState {
    val initial = remember(scrollKey) { EchoScrollStateStore.getGridPosition(scrollKey) }
    val clampedInitialIndex = if (itemCount > 0) initial.index.coerceIn(0, itemCount - 1) else 0
    val state = rememberLazyGridState(
        initialFirstVisibleItemIndex = clampedInitialIndex,
        initialFirstVisibleItemScrollOffset = if (itemCount > 0) initial.offset else 0
    )

    var restoredAfterEmpty by remember(scrollKey) { mutableStateOf(itemCount > 0) }
    LaunchedEffect(scrollKey, itemCount) {
        if (itemCount > 0 && !restoredAfterEmpty) {
            val saved = EchoScrollStateStore.getGridPosition(scrollKey)
            if (saved.index > 0 || saved.offset > 0) {
                state.scrollToItem(saved.index.coerceIn(0, itemCount - 1), saved.offset)
            }
            restoredAfterEmpty = true
        }
    }

    LaunchedEffect(scrollKey, state) {
        snapshotFlow {
            Triple(
                state.layoutInfo.totalItemsCount,
                state.firstVisibleItemIndex,
                state.firstVisibleItemScrollOffset
            )
        }.collect { (totalCount, idx, off) ->
            if (restoredAfterEmpty && totalCount > 0) {
                EchoScrollStateStore.saveGridPosition(scrollKey, idx, off)
            }
        }
    }

    return state
}
