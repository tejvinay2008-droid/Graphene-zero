package com.echo.musicplayer.ui.components

import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.zIndex
import kotlinx.coroutines.delay

/**
 * Coordinates long-press drag-and-drop reordering within a [LazyListState],
 * supporting edge auto-scroll so any item can be dragged smoothly to the very top,
 * very bottom, or any index in between without disturbing normal scrolling or taps.
 */
class EchoDragReorderState(
    val listState: LazyListState,
    private val headerItemsCountProvider: () -> Int,
    private val movableItemsCountProvider: () -> Int,
    private val onSwap: (fromMovableIndex: Int, toMovableIndex: Int) -> Unit,
    private val onDragComplete: () -> Unit
) {
    var draggedItemKey by mutableStateOf<Any?>(null)
        private set
    var draggedOffsetY by mutableFloatStateOf(0f)
        private set

    internal fun onDragStart(key: Any) {
        draggedItemKey = key
        draggedOffsetY = 0f
    }

    internal fun onDragDelta(deltaY: Float): Boolean {
        val activeKey = draggedItemKey ?: return false
        draggedOffsetY += deltaY
        return trySwapWithNeighbor(activeKey)
    }

    internal fun onDragEndOrCancel() {
        if (draggedItemKey != null) {
            draggedItemKey = null
            draggedOffsetY = 0f
            onDragComplete()
        }
    }

    internal suspend fun autoScrollStep(): Boolean {
        val activeKey = draggedItemKey ?: return false
        val layoutInfo = listState.layoutInfo
        val itemInfo = layoutInfo.visibleItemsInfo.firstOrNull { it.key == activeKey } ?: return false
        val itemTop = itemInfo.offset + draggedOffsetY
        val itemBottom = itemTop + itemInfo.size
        val viewportTop = layoutInfo.viewportStartOffset.toFloat()
        val viewportBottom = layoutInfo.viewportEndOffset.toFloat()
        val edgeZonePx = (itemInfo.size * 0.85f).coerceIn(72f, 150f)

        val scrollDelta = when {
            itemTop < viewportTop + edgeZonePx && listState.canScrollBackward -> {
                val factor = ((viewportTop + edgeZonePx - itemTop) / edgeZonePx).coerceIn(0.15f, 1.5f)
                -18f * factor
            }
            itemBottom > viewportBottom - edgeZonePx && listState.canScrollForward -> {
                val factor = ((itemBottom - (viewportBottom - edgeZonePx)) / edgeZonePx).coerceIn(0.15f, 1.5f)
                18f * factor
            }
            else -> 0f
        }

        if (scrollDelta != 0f) {
            val consumed = listState.scrollBy(scrollDelta)
            if (consumed != 0f) {
                draggedOffsetY += consumed
                trySwapWithNeighbor(activeKey)
                return true
            }
        }
        return false
    }

    private fun trySwapWithNeighbor(activeKey: Any): Boolean {
        val headerOffset = headerItemsCountProvider()
        val movableCount = movableItemsCountProvider()
        if (movableCount <= 1) return false

        val visible = listState.layoutInfo.visibleItemsInfo
        val currentInfo = visible.firstOrNull { it.key == activeKey } ?: return false
        val currentListIndex = currentInfo.index
        val currentMovableIndex = currentListIndex - headerOffset
        if (currentMovableIndex !in 0 until movableCount) return false

        val draggedCenterY = currentInfo.offset + draggedOffsetY + currentInfo.size / 2f
        val minListIndex = headerOffset
        val maxListIndex = headerOffset + movableCount - 1

        var swappedAny = false
        val candidateDown = visible.firstOrNull {
            it.index == currentListIndex + 1 && it.index <= maxListIndex
        }
        if (candidateDown != null) {
            val downMid = candidateDown.offset + candidateDown.size / 2f
            if (draggedCenterY > downMid) {
                val newItemOffsetAfterSwap = candidateDown.offset + candidateDown.size - currentInfo.size
                draggedOffsetY -= (newItemOffsetAfterSwap - currentInfo.offset)
                onSwap(currentMovableIndex, currentMovableIndex + 1)
                swappedAny = true
            }
        }

        if (!swappedAny) {
            val candidateUp = visible.firstOrNull {
                it.index == currentListIndex - 1 && it.index >= minListIndex
            }
            if (candidateUp != null) {
                val upMid = candidateUp.offset + candidateUp.size / 2f
                if (draggedCenterY < upMid) {
                    val newItemOffsetAfterSwap = candidateUp.offset
                    draggedOffsetY -= (newItemOffsetAfterSwap - currentInfo.offset)
                    onSwap(currentMovableIndex, currentMovableIndex - 1)
                    swappedAny = true
                }
            }
        }
        return swappedAny
    }
}

@Composable
fun rememberEchoDragReorderState(
    listState: LazyListState,
    headerItemsCount: Int = 0,
    movableItemsCount: Int,
    onSwap: (fromIndex: Int, toIndex: Int) -> Unit,
    onDragComplete: () -> Unit
): EchoDragReorderState {
    val latestHeaderCount by rememberUpdatedState(headerItemsCount)
    val latestMovableCount by rememberUpdatedState(movableItemsCount)
    val latestOnSwap by rememberUpdatedState(onSwap)
    val latestOnComplete by rememberUpdatedState(onDragComplete)

    val state = remember(listState) {
        EchoDragReorderState(
            listState = listState,
            headerItemsCountProvider = { latestHeaderCount },
            movableItemsCountProvider = { latestMovableCount },
            onSwap = { from, to -> latestOnSwap(from, to) },
            onDragComplete = { latestOnComplete() }
        )
    }

    val isDragging = state.draggedItemKey != null
    LaunchedEffect(isDragging, listState) {
        while (isDragging && state.draggedItemKey != null) {
            state.autoScrollStep()
            delay(16L)
        }
    }

    return state
}

fun Modifier.echoDragReorderItem(
    state: EchoDragReorderState,
    itemKey: Any,
    enabled: Boolean = true
): Modifier = composed {
    val haptics = LocalHapticFeedback.current
    val isDragging = state.draggedItemKey == itemKey
    val latestEnabled by rememberUpdatedState(enabled)

    this
        .zIndex(if (isDragging) 1f else 0f)
        .graphicsLayer {
            if (isDragging) {
                translationY = state.draggedOffsetY
                scaleX = 1.025f
                scaleY = 1.025f
                shadowElevation = 24f
            }
        }
        .pointerInput(state, itemKey) {
            detectDragGesturesAfterLongPress(
                onDragStart = {
                    if (!latestEnabled) return@detectDragGesturesAfterLongPress
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    state.onDragStart(itemKey)
                },
                onDrag = { change, dragAmount ->
                    if (!latestEnabled) return@detectDragGesturesAfterLongPress
                    change.consume()
                    val swapped = state.onDragDelta(dragAmount.y)
                    if (swapped) {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                },
                onDragEnd = { state.onDragEndOrCancel() },
                onDragCancel = { state.onDragEndOrCancel() }
            )
        }
}

/**
 * Coordinates 2D long-press drag-and-drop reordering within a [LazyGridState] (e.g., Playlist grid).
 */
class EchoGridDragReorderState(
    val gridState: LazyGridState,
    private val headerItemsCountProvider: () -> Int,
    private val movableItemsCountProvider: () -> Int,
    private val onSwap: (fromMovableIndex: Int, toMovableIndex: Int) -> Unit,
    private val onDragComplete: () -> Unit
) {
    var draggedItemKey by mutableStateOf<Any?>(null)
        private set
    var draggedOffsetX by mutableFloatStateOf(0f)
        private set
    var draggedOffsetY by mutableFloatStateOf(0f)
        private set

    internal fun onDragStart(key: Any) {
        draggedItemKey = key
        draggedOffsetX = 0f
        draggedOffsetY = 0f
    }

    internal fun onDragDelta(dx: Float, dy: Float): Boolean {
        val activeKey = draggedItemKey ?: return false
        draggedOffsetX += dx
        draggedOffsetY += dy
        return trySwapWithTarget(activeKey)
    }

    internal fun onDragEndOrCancel() {
        if (draggedItemKey != null) {
            draggedItemKey = null
            draggedOffsetX = 0f
            draggedOffsetY = 0f
            onDragComplete()
        }
    }

    internal suspend fun autoScrollStep(): Boolean {
        val activeKey = draggedItemKey ?: return false
        val layoutInfo = gridState.layoutInfo
        val itemInfo = layoutInfo.visibleItemsInfo.firstOrNull { it.key == activeKey } ?: return false
        val itemTop = itemInfo.offset.y + draggedOffsetY
        val itemBottom = itemTop + itemInfo.size.height
        val viewportTop = layoutInfo.viewportStartOffset.toFloat()
        val viewportBottom = layoutInfo.viewportEndOffset.toFloat()
        val edgeZonePx = (itemInfo.size.height * 0.55f).coerceIn(72f, 150f)

        val scrollDelta = when {
            itemTop < viewportTop + edgeZonePx && gridState.canScrollBackward -> -16f
            itemBottom > viewportBottom - edgeZonePx && gridState.canScrollForward -> 16f
            else -> 0f
        }
        if (scrollDelta != 0f) {
            val consumed = gridState.scrollBy(scrollDelta)
            if (consumed != 0f) {
                draggedOffsetY += consumed
                trySwapWithTarget(activeKey)
                return true
            }
        }
        return false
    }

    private fun trySwapWithTarget(activeKey: Any): Boolean {
        val headerOffset = headerItemsCountProvider()
        val movableCount = movableItemsCountProvider()
        if (movableCount <= 1) return false

        val visible = gridState.layoutInfo.visibleItemsInfo
        val currentInfo = visible.firstOrNull { it.key == activeKey } ?: return false
        val currentMovable = currentInfo.index - headerOffset
        if (currentMovable !in 0 until movableCount) return false

        val centerX = currentInfo.offset.x + draggedOffsetX + currentInfo.size.width / 2f
        val centerY = currentInfo.offset.y + draggedOffsetY + currentInfo.size.height / 2f

        val targetInfo = visible.firstOrNull { item ->
            val targetMovable = item.index - headerOffset
            item.key != activeKey &&
                targetMovable in 0 until movableCount &&
                centerX in item.offset.x.toFloat()..(item.offset.x + item.size.width).toFloat() &&
                centerY in item.offset.y.toFloat()..(item.offset.y + item.size.height).toFloat()
        } ?: return false

        val targetMovable = targetInfo.index - headerOffset
        draggedOffsetX -= (targetInfo.offset.x - currentInfo.offset.x)
        draggedOffsetY -= (targetInfo.offset.y - currentInfo.offset.y)
        onSwap(currentMovable, targetMovable)
        return true
    }
}

@Composable
fun rememberEchoGridDragReorderState(
    gridState: LazyGridState,
    headerItemsCount: Int = 0,
    movableItemsCount: Int,
    onSwap: (fromIndex: Int, toIndex: Int) -> Unit,
    onDragComplete: () -> Unit
): EchoGridDragReorderState {
    val latestHeaderCount by rememberUpdatedState(headerItemsCount)
    val latestMovableCount by rememberUpdatedState(movableItemsCount)
    val latestOnSwap by rememberUpdatedState(onSwap)
    val latestOnComplete by rememberUpdatedState(onDragComplete)

    val state = remember(gridState) {
        EchoGridDragReorderState(
            gridState = gridState,
            headerItemsCountProvider = { latestHeaderCount },
            movableItemsCountProvider = { latestMovableCount },
            onSwap = { from, to -> latestOnSwap(from, to) },
            onDragComplete = { latestOnComplete() }
        )
    }

    val isDragging = state.draggedItemKey != null
    LaunchedEffect(isDragging, gridState) {
        while (isDragging && state.draggedItemKey != null) {
            state.autoScrollStep()
            delay(16L)
        }
    }

    return state
}

fun Modifier.echoGridDragReorderItem(
    state: EchoGridDragReorderState,
    itemKey: Any,
    enabled: Boolean = true
): Modifier = composed {
    val haptics = LocalHapticFeedback.current
    val isDragging = state.draggedItemKey == itemKey
    val latestEnabled by rememberUpdatedState(enabled)

    this
        .zIndex(if (isDragging) 1f else 0f)
        .graphicsLayer {
            if (isDragging) {
                translationX = state.draggedOffsetX
                translationY = state.draggedOffsetY
                scaleX = 1.04f
                scaleY = 1.04f
                shadowElevation = 24f
            }
        }
        .pointerInput(state, itemKey) {
            detectDragGesturesAfterLongPress(
                onDragStart = {
                    if (!latestEnabled) return@detectDragGesturesAfterLongPress
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    state.onDragStart(itemKey)
                },
                onDrag = { change, dragAmount ->
                    if (!latestEnabled) return@detectDragGesturesAfterLongPress
                    change.consume()
                    val swapped = state.onDragDelta(dragAmount.x, dragAmount.y)
                    if (swapped) {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                },
                onDragEnd = { state.onDragEndOrCancel() },
                onDragCancel = { state.onDragEndOrCancel() }
            )
        }
}
