package com.echo.musicplayer.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DownloadDone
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.echo.musicplayer.model.Track
import com.echo.musicplayer.ui.theme.EchoBorder
import com.echo.musicplayer.ui.theme.EchoSurface
import com.echo.musicplayer.ui.theme.EchoSurfaceVariant
import com.echo.musicplayer.ui.theme.EchoTextPrimary
import com.echo.musicplayer.ui.theme.EchoTextSecondary
import com.echo.musicplayer.ui.theme.LocalAppGlassSurface
import com.echo.musicplayer.ui.theme.getFontFamilyFor

/**
 * Canonical SONGS-page row dimensions shared across all song lists and queues in ECHO.
 */
object EchoSongRowDefaults {
    val ThumbnailSize: Dp = 78.dp
    val ThumbnailCornerRadius: Dp = 12.dp
    val HorizontalPadding: Dp = 16.dp
    val VerticalPadding: Dp = 9.dp
    val TitleFontSize: TextUnit = 20.sp
    val ArtistFontSize: TextUnit = 15.sp
    val DurationFontSize: TextUnit = 14.5.sp
    val MoreIconSize: Dp = 26.dp
}

/**
 * Reusable Song Row component shared across Songs, Library, Playlist, Artist, Search, and History pages.
 */
@Composable
fun SongRow(
    track: Track,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isPlaying: Boolean = false,
    showAlbum: Boolean = false,
    showDivider: Boolean = true,
    onMoreClick: () -> Unit = {},
    onDeleteClick: (() -> Unit)? = null,
    thumbnailSize: Dp = EchoSongRowDefaults.ThumbnailSize.sdp,
    thumbnailCornerRadius: Dp = EchoSongRowDefaults.ThumbnailCornerRadius.sdp,
    horizontalPadding: Dp = EchoSongRowDefaults.HorizontalPadding.sdp,
    verticalPadding: Dp = EchoSongRowDefaults.VerticalPadding.sdp,
    titleFontSize: TextUnit = EchoSongRowDefaults.TitleFontSize.ssp,
    artistFontSize: TextUnit = EchoSongRowDefaults.ArtistFontSize.ssp,
    durationFontSize: TextUnit = EchoSongRowDefaults.DurationFontSize.ssp,
    moreIconSize: Dp = EchoSongRowDefaults.MoreIconSize.sdp,
    alignToThumbnail: Boolean = true,
    titleColor: androidx.compose.ui.graphics.Color = EchoTextPrimary,
    subtitleColor: androidx.compose.ui.graphics.Color = EchoTextSecondary,
    controlTint: androidx.compose.ui.graphics.Color = EchoTextPrimary,
    dividerColor: androidx.compose.ui.graphics.Color = EchoBorder.copy(alpha = 0.15f),
    dividerThickness: Dp = 0.8.dp
) {
    val glassSurface = LocalAppGlassSurface.current
    val contentSpacer = if (alignToThumbnail) 14.dp.sdp else 12.dp.sdp
    val rowInteraction = remember { MutableInteractionSource() }
    val moreInteraction = remember { MutableInteractionSource() }
    val pickUpState = rememberSongPickUpState(rowInteraction)
    val rowBackgroundState = animateColorAsState(
        targetValue = if (isPlaying) {
            glassSurface.resolveVariantColor(EchoSurfaceVariant)
        } else {
            androidx.compose.ui.graphics.Color.Transparent
        },
        animationSpec = tween(durationMillis = 155, easing = FastOutSlowInEasing),
        label = "songRowBackground"
    )
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .echoSongPickUpContainer(
                    pickUpState = pickUpState,
                    highlightColor = controlTint
                )
                .drawBehind {
                    val c = rowBackgroundState.value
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
                .padding(horizontal = horizontalPadding, vertical = verticalPadding),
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

            Spacer(modifier = Modifier.width(contentSpacer))

            // Title & Artist / Album subtitle
            Column(
                modifier = if (alignToThumbnail) {
                    Modifier.weight(1f).height(thumbnailSize)
                } else {
                    Modifier.weight(1f)
                },
                verticalArrangement = if (alignToThumbnail) Arrangement.SpaceEvenly else Arrangement.Center
            ) {
                Text(
                    text = track.title,
                    fontFamily = getFontFamilyFor(track.title),
                    fontSize = titleFontSize,
                    fontWeight = FontWeight.Bold,
                    color = titleColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                if (!alignToThumbnail) {
                    Spacer(modifier = Modifier.height(3.dp))
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (track.isExplicit) {
                        ExplicitBadge(tint = subtitleColor)
                        Spacer(modifier = Modifier.width(6.dp))
                    }
                    val subtitle = if (showAlbum && track.album.isNotEmpty()) {
                        "${track.artist} • ${track.album}"
                    } else {
                        track.artist
                    }
                    Text(
                        text = subtitle,
                        fontFamily = getFontFamilyFor(subtitle),
                        fontSize = artistFontSize,
                        fontWeight = FontWeight.Medium,
                        color = subtitleColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                }
            }

            Spacer(modifier = Modifier.width(10.dp))

            val isDownloadedTrack = track.artworkType == "downloaded" ||
                track.id.startsWith("dl_") ||
                track.filePath.contains("Graphene Zero", ignoreCase = true)

            // Right side: Downloaded minimal icon, Favorite indicator, More-options button & duration
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (isDownloadedTrack) {
                    Icon(
                        imageVector = Icons.Rounded.DownloadDone,
                        contentDescription = "Downloaded",
                        tint = controlTint.copy(alpha = 0.85f),
                        modifier = Modifier.size(15.dp.sdp)
                    )
                }
                AnimatedVisibility(
                    visible = track.isFavorite,
                    enter = fadeIn(tween(145, easing = FastOutSlowInEasing)) + scaleIn(initialScale = 0.7f, animationSpec = tween(145, easing = FastOutSlowInEasing)),
                    exit = fadeOut(tween(115, easing = FastOutSlowInEasing)) + scaleOut(targetScale = 0.7f, animationSpec = tween(115, easing = FastOutSlowInEasing))
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Star,
                        contentDescription = "Favorited",
                        tint = controlTint,
                        modifier = Modifier.size((if (alignToThumbnail) 18.dp else 16.dp).sdp)
                    )
                }

                if (onDeleteClick != null) {
                    val deleteInteraction = remember { MutableInteractionSource() }
                    IconButton(
                        onClick = onDeleteClick,
                        interactionSource = deleteInteraction,
                        modifier = Modifier
                            .size((if (alignToThumbnail) 30.dp else 32.dp).sdp)
                            .echoPressScale(deleteInteraction, 0.85f)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Delete,
                            contentDescription = "Delete downloaded song",
                            tint = controlTint.copy(alpha = 0.82f),
                            modifier = Modifier.size((if (alignToThumbnail) 19.dp else 18.dp).sdp)
                        )
                    }
                }

                Column(
                    modifier = if (alignToThumbnail) Modifier.height(thumbnailSize) else Modifier,
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = if (alignToThumbnail) Arrangement.SpaceBetween else Arrangement.Center
                ) {
                    IconButton(
                        onClick = onMoreClick,
                        interactionSource = moreInteraction,
                        modifier = Modifier
                            .size((if (alignToThumbnail) 30.dp else 32.dp).sdp)
                            .echoPressScale(moreInteraction, 0.85f)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MoreHoriz,
                            contentDescription = "Song options",
                            tint = controlTint,
                            modifier = Modifier.size(moreIconSize)
                        )
                    }

                    if (!alignToThumbnail) {
                        Spacer(modifier = Modifier.height(2.dp))
                    }

                    Text(
                        text = track.durationFormatted,
                        fontSize = durationFontSize,
                        fontWeight = if (alignToThumbnail) FontWeight.Bold else FontWeight.SemiBold,
                        color = if (alignToThumbnail) controlTint else subtitleColor
                    )
                }
            }
        }

        if (showDivider) {
            HorizontalDivider(
                modifier = Modifier.padding(
                    start = horizontalPadding + thumbnailSize + contentSpacer,
                    end = horizontalPadding
                ),
                thickness = dividerThickness,
                color = dividerColor
            )
        }
    }
}

/**
 * Emits a virtualized rounded [EchoSurface] container box around arbitrary list rows inside a LazyColumn,
 * matching the History / Songs list container aesthetic (`RoundedCornerShape(22.dp)` caps + 1dp side borders).
 */
fun <T> LazyListScope.echoRoundedContainerItems(
    itemsList: List<T>,
    keyPrefix: String,
    horizontalMargin: Dp = 0.dp,
    cornerRadius: Dp = 22.dp,
    itemKey: (Int, T) -> Any = { index, _ -> "${keyPrefix}_row_$index" },
    contentType: String = "song_container_row",
    rowContent: @Composable LazyItemScope.(index: Int, item: T) -> Unit
) {
    if (itemsList.isEmpty()) return

    item(key = "${keyPrefix}_cap_top", contentType = "song_container_cap") {
        val glassSurface = LocalAppGlassSurface.current
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = horizontalMargin)
                .height(10.dp)
                .clip(RoundedCornerShape(topStart = cornerRadius, topEnd = cornerRadius))
                .background(glassSurface.resolveSurfaceColor(EchoSurface))
        )
    }

    itemsIndexed(
        items = itemsList,
        key = itemKey,
        contentType = { _, _ -> contentType }
    ) { index, item ->
        val glassSurface = LocalAppGlassSurface.current
        val borderColor = glassSurface.resolveBorderColor(EchoBorder.copy(alpha = 0.4f))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = horizontalMargin)
                .background(glassSurface.resolveSurfaceColor(EchoSurface))
                .drawBehind {
                    val strokePx = 1.dp.toPx()
                    drawLine(
                        color = borderColor,
                        start = Offset(0f, 0f),
                        end = Offset(0f, size.height),
                        strokeWidth = strokePx
                    )
                    drawLine(
                        color = borderColor,
                        start = Offset(size.width, 0f),
                        end = Offset(size.width, size.height),
                        strokeWidth = strokePx
                    )
                }
        ) {
            rowContent(index, item)
        }
    }

    item(key = "${keyPrefix}_cap_bottom", contentType = "song_container_cap") {
        val glassSurface = LocalAppGlassSurface.current
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = horizontalMargin)
                .height(10.dp)
                .clip(RoundedCornerShape(bottomStart = cornerRadius, bottomEnd = cornerRadius))
                .background(glassSurface.resolveSurfaceColor(EchoSurface))
        )
    }
}

/**
 * Emits a virtualized rounded [EchoSurface] container box around song rows inside a LazyColumn,
 * matching the History list container aesthetic (`RoundedCornerShape(22.dp)` caps + 1dp side borders).
 */
fun LazyListScope.echoRoundedSongContainer(
    tracks: List<Track>,
    keyPrefix: String,
    horizontalMargin: Dp = 0.dp,
    cornerRadius: Dp = 22.dp,
    itemKey: (Int, Track) -> Any = { _, track -> "${keyPrefix}_row_${track.id}" },
    rowContent: @Composable LazyItemScope.(index: Int, track: Track) -> Unit
) {
    echoRoundedContainerItems(
        itemsList = tracks,
        keyPrefix = keyPrefix,
        horizontalMargin = horizontalMargin,
        cornerRadius = cornerRadius,
        itemKey = itemKey,
        rowContent = rowContent
    )
}

