package com.echo.musicplayer.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.echo.musicplayer.data.MusicRepository
import com.echo.musicplayer.model.Track
import com.echo.musicplayer.ui.components.ExplicitBadge
import com.echo.musicplayer.ui.components.GridMeshBackground
import com.echo.musicplayer.ui.components.MusicArtwork
import com.echo.musicplayer.ui.navigation.rememberEchoLazyListState
import com.echo.musicplayer.ui.theme.EchoBackground
import com.echo.musicplayer.ui.theme.EchoBorder
import com.echo.musicplayer.ui.theme.EchoHeaderSurface
import com.echo.musicplayer.ui.theme.EchoHeaderText
import com.echo.musicplayer.ui.theme.EchoSurface
import com.echo.musicplayer.ui.theme.EchoSurfaceVariant
import com.echo.musicplayer.ui.theme.EchoTextMuted
import com.echo.musicplayer.ui.theme.EchoTextPrimary
import com.echo.musicplayer.ui.theme.EchoTextSecondary
import com.echo.musicplayer.ui.theme.LocalEchoStrings
import com.echo.musicplayer.ui.theme.echoScreenBackgroundColor
import com.echo.musicplayer.ui.theme.ex
import com.echo.musicplayer.ui.theme.getFontFamilyFor

/**
 * Music Directory Screen matching Figma Screen 6 ('ALL').
 * Follows strict mobile portrait form factor with top bar 'ALL' trigger,
 * 3 action cards (Music scan, Music constraint, Music info), and compact track list.
 */
@Composable
fun DirectoryScreen(
    currentTrack: Track,
    onTrackSelect: (Track) -> Unit,
    isMenuOpen: Boolean = false,
    onToggleMenu: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val s = LocalEchoStrings.current
    var selectedFilterIndex by remember { mutableIntStateOf(0) }
    val allTracks by MusicRepository.instance.tracks.collectAsState()
    val tracks = when (selectedFilterIndex) {
        1 -> allTracks.filter { it.audioFormat.contains("FLAC", ignoreCase = true) || it.audioFormat.contains("WAV", ignoreCase = true) }
        2 -> allTracks.filter { it.filePath.contains("Downloads", ignoreCase = true) }
        else -> allTracks
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(echoScreenBackgroundColor())
    ) {
        GridMeshBackground(modifier = Modifier.fillMaxSize())

        Column(modifier = Modifier.fillMaxSize()) {
        // Top Bar: 'ALL' menu trigger and Search
        DirectoryTopBar(
            isMenuOpen = isMenuOpen,
            onToggleMenu = onToggleMenu
        )

        val dirListState = rememberEchoLazyListState(
            scrollKey = "directory_filter_$selectedFilterIndex",
            itemCount = 3 + tracks.size
        )

        LazyColumn(
            state = dirListState,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(horizontal = 14.dp)
        ) {
            item {
                Spacer(modifier = Modifier.height(14.dp))
                // 3 Action Cards matching Figma Screen 6
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    DirectoryActionCard(
                        title = s.ex.musicScan,
                        icon = Icons.Rounded.Refresh,
                        isSelected = selectedFilterIndex == 0,
                        onClick = { selectedFilterIndex = 0 },
                        modifier = Modifier.weight(1f)
                    )

                    DirectoryActionCard(
                        title = s.ex.musicConstraint,
                        icon = Icons.Rounded.FilterList,
                        isSelected = selectedFilterIndex == 1,
                        onClick = { selectedFilterIndex = 1 },
                        modifier = Modifier.weight(1f)
                    )

                    DirectoryActionCard(
                        title = s.ex.musicInfo,
                        icon = Icons.Rounded.Info,
                        isSelected = selectedFilterIndex == 2,
                        onClick = { selectedFilterIndex = 2 },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            item {
                Spacer(modifier = Modifier.height(14.dp))
                // Section Title & Counter
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = s.ex.localDirectory,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Black,
                        color = EchoTextPrimary,
                        letterSpacing = 0.5.sp
                    )

                    Text(
                        text = "${tracks.size} ${s.ex.tracksIndexedSuffix}",
                        fontSize = 12.sp,
                        color = EchoTextMuted,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
            }

            // Compact Vertical Track List
            items(tracks) { track ->
                CompactTrackRow(
                    track = track,
                    isPlaying = track.id == currentTrack.id,
                    onClick = { onTrackSelect(track) }
                )
            }

            item {
                // Bottom spacing for persistent now playing bar
                Spacer(modifier = Modifier.height(96.dp))
            }
        }
    }
}
}

@Composable
fun DirectoryTopBar(
    isMenuOpen: Boolean,
    onToggleMenu: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(bottomStart = 22.dp, bottomEnd = 22.dp))
            .background(EchoHeaderSurface)
            .padding(horizontal = 20.dp, vertical = 14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { onToggleMenu() }
                    .padding(horizontal = 4.dp, vertical = 2.dp)
            ) {
                Text(
                    text = LocalEchoStrings.current.tabAll.uppercase(),
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Black,
                    color = EchoHeaderText,
                    letterSpacing = 1.sp
                )
                Spacer(modifier = Modifier.width(6.dp))
                Icon(
                    imageVector = if (isMenuOpen) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                    contentDescription = "Menu Toggle",
                    tint = EchoHeaderText,
                    modifier = Modifier.size(22.dp)
                )
            }

            IconButton(
                onClick = { },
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

@Composable
private fun DirectoryActionCard(
    title: String,
    icon: ImageVector,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(if (isSelected) EchoSurfaceVariant else EchoSurface)
            .border(1.dp, if (isSelected) EchoTextPrimary else EchoBorder, RoundedCornerShape(14.dp))
            .clickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = EchoTextPrimary,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = title,
                fontSize = 11.sp,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                color = EchoTextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun CompactTrackRow(
    track: Track,
    isPlaying: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        MusicArtwork(
            track = track,
            modifier = Modifier.size(46.dp),
            cornerRadius = 8.dp
        )

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.title,
                fontFamily = getFontFamilyFor(track.title),
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = EchoTextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(3.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                if (track.isExplicit) {
                    ExplicitBadge()
                    Spacer(modifier = Modifier.width(5.dp))
                }
                val dirSubtitle = "${track.artist} • ${track.audioFormat}"
                Text(
                    text = dirSubtitle,
                    fontFamily = getFontFamilyFor(dirSubtitle),
                    fontSize = 12.sp,
                    color = EchoTextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(modifier = Modifier.width(8.dp))

        Column(
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.MoreHoriz,
                contentDescription = "Options",
                tint = EchoTextPrimary,
                modifier = Modifier.size(20.dp)
            )

            Spacer(modifier = Modifier.height(2.dp))

            Text(
                text = track.durationFormatted,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = EchoTextPrimary
            )
        }
    }
}
