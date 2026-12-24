package com.echo.musicplayer.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.echo.musicplayer.model.Track
import com.echo.musicplayer.ui.theme.EchoOriginalBorder
import com.echo.musicplayer.ui.theme.EchoOriginalControlTint
import com.echo.musicplayer.ui.theme.EchoOriginalTextPrimary
import com.echo.musicplayer.ui.theme.EchoOriginalTextSecondary
import com.echo.musicplayer.ui.theme.EchoFontFamily
import com.echo.musicplayer.ui.theme.EchoSurfaceVariant
import com.echo.musicplayer.ui.theme.LocalAppGlassSurface
import com.echo.musicplayer.ui.theme.getFontFamilyFor

/**
 * Reusable Song List Item matching the Figma reference:
 * - Album artwork thumbnail (54-58dp, rounded corners 12dp).
 * - Song title in bold text.
 * - Subtitle row with ExplicitBadge (if explicit) and Artist name.
 * - Right side: More-options button and duration text ("3:06").
 * - Subtle horizontal divider below.
 */
@Composable
fun SongListItem(
    track: Track,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isPlaying: Boolean = false,
    onMoreClick: () -> Unit = {},
    showDivider: Boolean = true,
    thumbnailSize: Dp = 54.dp.sdp,
    thumbnailCornerRadius: Dp = 12.dp.sdp,
    titleFontSize: TextUnit = 18.5.sp.ssp,
    artistFontSize: TextUnit = 14.sp.ssp,
    durationFontSize: TextUnit = 13.5.sp.ssp,
    moreIconSize: Dp = 24.dp.sdp,
    titleColor: Color = EchoOriginalTextPrimary,
    subtitleColor: Color = EchoOriginalTextSecondary,
    controlTint: Color = EchoOriginalControlTint,
    dividerColor: Color = Color(0xFFADA5A9).copy(alpha = 0.28f),
    dividerStartPadding: Dp = 0.dp,
    alignRightToThumbnail: Boolean = false,
    fillRowHeight: Boolean = false
) {
    val glassSurface = LocalAppGlassSurface.current
    val rowInteraction = remember { MutableInteractionSource() }
    val moreInteraction = remember { MutableInteractionSource() }
    val pickUpState = rememberSongPickUpState(rowInteraction)
    val activeRowBgState = animateColorAsState(
        targetValue = if (isPlaying) {
            glassSurface.resolveVariantColor(EchoSurfaceVariant.copy(alpha = 0.72f))
        } else {
            Color.Transparent
        },
        animationSpec = tween(durationMillis = 155, easing = FastOutSlowInEasing),
        label = "songListItemBg"
    )
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.Center
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .echoSongPickUpContainer(
                    pickUpState = pickUpState,
                    highlightColor = controlTint
                )
                .then(if (fillRowHeight) Modifier.weight(1f, fill = true) else Modifier)
                .drawBehind {
                    val c = activeRowBgState.value
                    if (c.alpha > 0.005f) drawRect(c)
                }
                .clickable(
                    interactionSource = rowInteraction,
                    indication = ripple(),
                    onClick = {
                        pickUpState.triggerPickUp()
                        onClick()
                    }
                )
                .padding(vertical = if (fillRowHeight) 2.dp.sdp else EchoSongRowDefaults.VerticalPadding.sdp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Album artwork thumbnail
            MusicArtwork(
                track = track,
                modifier = Modifier
                    .size(thumbnailSize)
                    .echoSongPickUpArtwork(pickUpState),
                cornerRadius = thumbnailCornerRadius
            )

            Spacer(modifier = Modifier.width(14.dp.sdp))

            // Title and Artist with Explicit badge
            Column(
                modifier = if (alignRightToThumbnail) {
                    Modifier.weight(1f).height(thumbnailSize)
                } else {
                    Modifier.weight(1f)
                },
                verticalArrangement = if (alignRightToThumbnail) Arrangement.SpaceEvenly else Arrangement.Center
            ) {
                Text(
                    text = track.title,
                    fontFamily = getFontFamilyFor(track.title),
                    fontSize = titleFontSize,
                    lineHeight = titleFontSize * 1.28f,
                    fontWeight = FontWeight.Bold,
                    color = titleColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                if (!alignRightToThumbnail) {
                    Spacer(modifier = Modifier.height(3.dp))
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (track.isExplicit) {
                        ExplicitBadge(tint = subtitleColor)
                        Spacer(modifier = Modifier.width(6.dp))
                    }
                    Text(
                        text = track.artist,
                        fontFamily = getFontFamilyFor(track.artist),
                        fontSize = artistFontSize,
                        fontWeight = FontWeight.Medium,
                        color = subtitleColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.width(10.dp))

            // Right-aligned: Stacked Three-dots menu on top and track duration directly beneath
            Column(
                modifier = if (alignRightToThumbnail) Modifier.height(thumbnailSize) else Modifier,
                horizontalAlignment = Alignment.End,
                verticalArrangement = if (alignRightToThumbnail) Arrangement.SpaceBetween else Arrangement.Center
            ) {
                IconButton(
                    onClick = onMoreClick,
                    interactionSource = moreInteraction,
                    modifier = Modifier
                        .size(30.dp)
                        .echoPressScale(moreInteraction, 0.85f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MoreHoriz,
                        contentDescription = "Options",
                        tint = controlTint,
                        modifier = Modifier.size(moreIconSize)
                    )
                }

                val formattedDuration = formatDuration(track.durationSeconds)
                Text(
                    text = formattedDuration,
                    style = TextStyle(fontFamily = EchoFontFamily, fontFeatureSettings = "tnum"),
                    fontSize = durationFontSize,
                    fontWeight = FontWeight.Bold,
                    color = controlTint
                )
            }
        }

        // Subtle divider matching Figma reference
        if (showDivider) {
            HorizontalDivider(
                modifier = Modifier.padding(start = dividerStartPadding),
                color = dividerColor,
                thickness = 0.9.dp
            )
        }
    }
}

private fun formatDuration(seconds: Int): String {
    val mins = seconds / 60
    val secs = seconds % 60
    return "$mins:${secs.toString().padStart(2, '0')}"
}
