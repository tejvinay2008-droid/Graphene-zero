package com.echo.musicplayer.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.echo.musicplayer.ui.theme.EchoBorder
import com.echo.musicplayer.ui.theme.EchoSurface
import com.echo.musicplayer.ui.theme.EchoTextSecondary

/** Bottom clearance provided by parent screen when a persistent mini-player bar is visible. */
val LocalEchoBottomBarPadding = compositionLocalOf { 0.dp }

/**
 * Android-Friendly Mobile Bottom Sheet Container.
 * Replaces centered floating desktop dialogs with mobile-optimized bottom-anchored sheets:
 * - Anchored at the bottom of the display frame above system navigation.
 * - Rounded top corners (28dp).
 * - Full available mobile width with responsive padding.
 * - Dimmed backdrop scrim (65% black).
 * - Dismissal via tap-outside or downward swipe gesture on drag handle.
 */
@Composable
fun MobileBottomSheet(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    maxHeightFraction: Float = 0.88f,
    content: @Composable () -> Unit
) {
    val shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    var dragAccumulator by remember { mutableFloatStateOf(0f) }
    var visible by remember { mutableStateOf(false) }
    val dismissScope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        visible = true
    }

    val animateDismiss: () -> Unit = {
        dismissScope.launch {
            visible = false
            delay(150)
            onDismiss()
        }
    }

    val extraBottom = LocalEchoBottomBarPadding.current
    BoxWithConstraints(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.BottomCenter
    ) {
        val maxSheetHeight = maxHeight * maxHeightFraction
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(tween(EchoAnimSpecs.SHEET_MS, easing = LinearOutSlowInEasing)),
            exit = fadeOut(tween(140, easing = FastOutSlowInEasing)),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.65f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { animateDismiss() }
            )
        }

        AnimatedVisibility(
            visible = visible,
            enter = slideInVertically(EchoAnimSpecs.snappyOffsetSpring) { it } +
                    scaleIn(
                        initialScale = 0.97f,
                        transformOrigin = TransformOrigin(0.5f, 1f),
                        animationSpec = EchoAnimSpecs.snappyFloatSpring
                    ) +
                    fadeIn(tween(165, easing = LinearOutSlowInEasing)),
            exit = slideOutVertically(tween(155, easing = FastOutSlowInEasing)) { it } +
                   scaleOut(
                       targetScale = 0.97f,
                       transformOrigin = TransformOrigin(0.5f, 1f),
                       animationSpec = tween(150, easing = FastOutSlowInEasing)
                   ) +
                   fadeOut(tween(140, easing = FastOutSlowInEasing))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = maxSheetHeight)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { /* Consume clicks to prevent dismissing when clicking sheet */ }
                    .clip(shape)
                    .background(EchoSurface)
                    .border(1.dp, EchoBorder, shape)
                    .windowInsetsPadding(
                        WindowInsets.navigationBars
                            .union(WindowInsets.displayCutout)
                            .only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)
                    )
                    .padding(horizontal = 18.dp, vertical = 10.dp)
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // Drag Handle Bar at top
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .pointerInput(Unit) {
                                detectVerticalDragGestures(
                                    onDragStart = { dragAccumulator = 0f },
                                    onDragEnd = {
                                        if (dragAccumulator > 60f) {
                                            animateDismiss()
                                        }
                                        dragAccumulator = 0f
                                    },
                                    onDragCancel = { dragAccumulator = 0f },
                                    onVerticalDrag = { change, dragAmount ->
                                        if (dragAmount > 0 || dragAccumulator > 0) {
                                            dragAccumulator += dragAmount
                                            if (dragAccumulator > 60f) {
                                                change.consume()
                                            }
                                        }
                                    }
                                )
                            }
                            .padding(bottom = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(width = 38.dp, height = 4.5.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(EchoTextSecondary.copy(alpha = 0.40f))
                        )
                    }

                    content()
                    if (extraBottom > 0.dp) {
                        Spacer(modifier = Modifier.height(extraBottom))
                    }
                }
            }
        }
    }
}
