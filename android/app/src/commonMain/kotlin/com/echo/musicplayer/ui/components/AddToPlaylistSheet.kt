package com.echo.musicplayer.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.echo.musicplayer.data.MusicRepository
import com.echo.musicplayer.model.Track
import com.echo.musicplayer.platform.PlatformStorage
import com.echo.musicplayer.ui.theme.EchoBorder
import com.echo.musicplayer.ui.theme.EchoSurfaceVariant
import com.echo.musicplayer.ui.theme.EchoTextPrimary
import com.echo.musicplayer.ui.theme.EchoTextSecondary
import com.echo.musicplayer.ui.theme.LocalEchoStrings
import kotlinx.coroutines.delay

/**
 * Mobile-Friendly Playlist Selection Bottom Sheet.
 * - Displays all existing playlists from single-source-of-truth MusicRepository.
 * - Displays playlist artwork/icon, playlist name, and song count.
 * - Displays prominent '+ Create New Playlist' button with validation and immediate creation.
 * - Prevents duplicates and provides instant feedback.
 */
@Composable
fun AddToPlaylistSheet(
    track: Track,
    initialCreatingNew: Boolean = false,
    initialErrorMessage: String? = null,
    onDismiss: () -> Unit
) {
    val s = LocalEchoStrings.current
    val repository = remember { MusicRepository.instance }
    val playlists by repository.playlists.collectAsState()

    var isCreatingNew by remember { mutableStateOf(initialCreatingNew) }
    var newPlaylistName by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(initialErrorMessage) }
    var justAddedPlaylistId by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(justAddedPlaylistId) {
        if (justAddedPlaylistId != null) {
            delay(240L)
            onDismiss()
        }
    }

    MobileBottomSheet(
        onDismiss = onDismiss,
        maxHeightFraction = 0.78f
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(EchoSurfaceVariant),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.PlaylistAdd,
                            contentDescription = null,
                            tint = EchoTextPrimary,
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = s.addToPlaylistUpper,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Black,
                            color = EchoTextPrimary,
                            letterSpacing = 0.5.sp
                        )
                        Text(
                            text = "${s.saveTrackPrefix} \"${track.title}\"",
                            fontSize = 11.5.sp,
                            color = EchoTextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = s.closeDesc,
                        tint = EchoTextSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(color = EchoBorder.copy(alpha = 0.35f), thickness = 1.dp)
            Spacer(modifier = Modifier.height(10.dp))

            if (isCreatingNew) {
                // In-place Create Playlist form (stays on current screen after creating & adding)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(EchoSurfaceVariant.copy(alpha = 0.6f))
                        .border(1.dp, EchoBorder, RoundedCornerShape(14.dp))
                        .padding(14.dp)
                ) {
                    Column {
                        Text(
                            text = s.newPlaylistName,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = EchoTextPrimary
                        )

                        Spacer(modifier = Modifier.height(6.dp))

                        OutlinedTextField(
                            value = newPlaylistName,
                            onValueChange = {
                                newPlaylistName = it
                                errorMessage = null
                            },
                            placeholder = { Text(s.playlistNamePlaceholder, fontSize = 13.sp, color = EchoTextSecondary) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = EchoTextPrimary,
                                unfocusedBorderColor = EchoBorder,
                                focusedTextColor = EchoTextPrimary,
                                unfocusedTextColor = EchoTextPrimary
                            )
                        )

                        errorMessage?.let { err ->
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(text = err, fontSize = 11.sp, color = Color(0xFFEF4444))
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            Button(
                                onClick = {
                                    isCreatingNew = false
                                    newPlaylistName = ""
                                    errorMessage = null
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent)
                            ) {
                                Text(s.cancel, color = EchoTextSecondary, fontSize = 12.sp)
                            }

                            Spacer(modifier = Modifier.width(8.dp))

                            Button(
                                onClick = {
                                    val trimmed = newPlaylistName.trim()
                                    if (trimmed.isEmpty()) {
                                        errorMessage = s.pleaseEnterPlaylistName
                                    } else {
                                        val created = repository.createPlaylist(trimmed)
                                        repository.addTrackToPlaylist(created.id, track)
                                        PlatformStorage.showToast("${s.added} • ${created.title}")
                                        isCreatingNew = false
                                        newPlaylistName = ""
                                        onDismiss()
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = EchoSurfaceVariant)
                            ) {
                                Text(s.createAndAdd, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
            } else {
                // 2-Column Visual Playlist Cover Grid (image_ddcff6.png) inside the slide-up sheet
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 460.dp),
                    contentPadding = PaddingValues(top = 2.dp, bottom = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(
                        items = playlists,
                        key = { pl -> "add_grid_pl_${pl.id}" }
                    ) { pl ->
                        val isAlreadyInPlaylist = pl.tracks.any { it.id == track.id }
                        val displayName = if (pl.isLikedSongs || pl.title == "Liked Song List") s.likedSongListTitle else pl.title
                        val displayPlaylist = if (displayName == pl.title) pl else pl.copy(title = displayName)

                        Box(modifier = Modifier.fillMaxWidth()) {
                            PlaylistCard(
                                playlist = displayPlaylist,
                                onClick = {
                                    repository.addTrackToPlaylist(pl.id, track)
                                    PlatformStorage.showToast("${s.added} • $displayName")
                                    justAddedPlaylistId = pl.id
                                }
                            )

                            if (isAlreadyInPlaylist || justAddedPlaylistId == pl.id) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(8.dp)
                                        .size(26.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFF166534).copy(alpha = 0.92f))
                                        .border(1.dp, Color(0xFF4ADE80), CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = s.added,
                                        tint = Color(0xFF4ADE80),
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }

                    item(key = "add_grid_create") {
                        CreatePlaylistCard(
                            onClick = { isCreatingNew = true }
                        )
                    }
                }
            }
        }
    }
}
