package com.echo.musicplayer.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.echo.musicplayer.ui.theme.EchoHeaderSurface
import com.echo.musicplayer.ui.theme.EchoHeaderText
import kotlin.math.abs

/**
 * Compact rounded rectangular Header matching Figma reference.
 * - Entire surface is interactive: clicking anywhere (title, padding, surface) toggles expanding navigation.
 * - Swipe gestures: Swiping downward expands navigation; swiping upward collapses it.
 * - Search icon on right has separate click action without triggering navigation.
 */
@Composable
fun HomeTopBar(
    title: String = "HOME",
    isMenuOpen: Boolean = false,
    onToggleMenu: () -> Unit = {},
    onSearchClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(bottomStart = 20.dp, bottomEnd = 20.dp))
            .background(EchoHeaderSurface)
            .pointerInput(isMenuOpen) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    var totalDragY = 0f
                    var isDrag = false
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (change.changedToUp()) {
                            if (!isDrag) {
                                // Tap anywhere on the header surface
                                onToggleMenu()
                            } else {
                                // Vertical swipe gesture completed
                                if (!isMenuOpen && totalDragY > 25f) {
                                    onToggleMenu() // Swipe down to expand
                                } else if (isMenuOpen && totalDragY < -25f) {
                                    onToggleMenu() // Swipe up to collapse
                                }
                            }
                            break
                        } else if (change.pressed) {
                            val dragY = change.position.y - down.position.y
                            totalDragY = dragY
                            if (abs(dragY) > 12f) {
                                isDrag = true
                                change.consume()
                            }
                        } else {
                            break
                        }
                    }
                }
            }
            .padding(horizontal = 20.dp, vertical = 14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                fontSize = 26.sp,
                fontWeight = FontWeight.Black,
                color = EchoHeaderText,
                letterSpacing = 1.sp,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
            )

            IconButton(
                onClick = onSearchClick,
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = "Search",
                    tint = EchoHeaderText,
                    modifier = Modifier.size(26.dp)
                )
            }
        }
    }
}
