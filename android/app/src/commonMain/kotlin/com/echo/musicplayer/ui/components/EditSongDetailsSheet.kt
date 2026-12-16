package com.echo.musicplayer.ui.components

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.echo.musicplayer.data.MusicRepository
import com.echo.musicplayer.model.Track
import com.echo.musicplayer.platform.PlatformImagePicker
import com.echo.musicplayer.platform.PlatformStorage
import com.echo.musicplayer.platform.echoIoDispatcher
import com.echo.musicplayer.ui.image.ArtworkCache
import com.echo.musicplayer.ui.image.ArtworkImageDecoder
import com.echo.musicplayer.ui.image.CoverMediaType
import com.echo.musicplayer.ui.image.isGifCoverBytes
import com.echo.musicplayer.ui.theme.EchoBorder
import com.echo.musicplayer.ui.theme.EchoSurface
import com.echo.musicplayer.ui.theme.EchoSurfaceVariant
import com.echo.musicplayer.ui.theme.EchoTextPrimary
import com.echo.musicplayer.ui.theme.EchoTextSecondary
import com.echo.musicplayer.ui.theme.LocalEchoStrings
import com.echo.musicplayer.ui.theme.ex
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Mobile-Friendly Song Details Editing Bottom Sheet.
 * Allows editing:
 * 1. Album Cover Art (switch artwork / restore original)
 * 2. Song Title (with validation)
 * 3. Artist Name
 * 4. Genre (with selection chips and custom entry)
 * 5. Album Name
 * 6. Release Year
 *
 * Saves changes strictly via local database override mechanism without corrupting device files.
 */
@Composable
fun EditSongDetailsSheet(
    track: Track,
    onDismiss: () -> Unit,
    onSaveSuccess: (Track) -> Unit
) {
    val s = LocalEchoStrings.current
    val repository = remember { MusicRepository.instance }

    var title by remember { mutableStateOf(track.title) }
    var artist by remember { mutableStateOf(track.artist) }
    var album by remember { mutableStateOf(track.album) }
    var genre by remember { mutableStateOf(track.genre) }
    var yearStr by remember { mutableStateOf(if (track.year > 0) track.year.toString() else "2023") }
    var artworkType by remember { mutableStateOf(track.artworkType) }
    var artworkUri by remember { mutableStateOf(track.artworkUri) }
    var customUriInput by remember { mutableStateOf(track.artworkUri) }
    var artworkError by remember { mutableStateOf<String?>(null) }
    val coroutineScope = rememberCoroutineScope()
    var titleError by remember { mutableStateOf<String?>(null) }

    val sampleArtworks = listOf("shootout", "rave", "metamorphosis", "scopin", "manu_chao", "chill", "metal", "phonk")
    val popularGenres = listOf("Electronic", "Phonk", "Hip-Hop", "Lo-Fi", "J-Pop", "Rock", "Latin", "Ambient")

    val onPickCustomImage = {
        PlatformImagePicker.pickCoverMedia { media, err ->
            if (media == null) {
                artworkError = err ?: "No cover selected"
                return@pickCoverMedia
            }
            coroutineScope.launch {
                val previous = artworkUri.takeIf { it.contains("custom_covers") || it.contains("song_covers") }
                val savedPath = withContext(echoIoDispatcher) {
                    when {
                        media.stagedFilePath != null -> {
                            val copied = PlatformStorage.copyCustomCoverFromFile(
                                category = "songs",
                                entityId = track.id,
                                sourcePath = media.stagedFilePath,
                                extension = media.extension,
                                previousCoverPath = previous
                            )
                            if (copied != null) {
                                ArtworkCache.loadArtwork(copied)
                            }
                            copied
                        }
                        media.bytes != null -> {
                            val bytes = media.bytes
                            val isGif = media.mediaType == CoverMediaType.GIF || isGifCoverBytes(bytes)
                            val decoded = ArtworkImageDecoder.decode(bytes)
                            if (decoded == null && !isGif) return@withContext null
                            val saved = PlatformStorage.saveCustomCoverBytes(
                                category = "songs",
                                entityId = track.id,
                                bytes = bytes,
                                extension = if (isGif) "gif" else media.extension,
                                previousCoverPath = previous
                            )
                            if (saved != null && decoded != null) {
                                ArtworkCache.putBitmap(saved, decoded)
                            }
                            saved
                        }
                        else -> null
                    }
                }
                if (savedPath != null) {
                    artworkUri = savedPath
                    customUriInput = savedPath
                    artworkError = null
                } else {
                    artworkError = err ?: "Could not save selected cover media"
                }
            }
        }
    }

    MobileBottomSheet(
        onDismiss = onDismiss,
        maxHeightFraction = 0.85f
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(EchoSurfaceVariant),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = null,
                            tint = EchoTextPrimary,
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    Column {
                        Text(
                            text = s.editSongDetailsUpper,
                            fontSize = 16.5.sp,
                            fontWeight = FontWeight.Black,
                            color = EchoTextPrimary,
                            letterSpacing = 0.5.sp
                        )
                        Text(
                            text = s.ex.modifyMetadataLocal,
                            fontSize = 12.5.sp,
                            color = EchoTextSecondary
                        )
                    }
                }

                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close",
                        tint = EchoTextSecondary,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            HorizontalDivider(color = EchoBorder.copy(alpha = 0.35f), thickness = 1.dp)
            Spacer(modifier = Modifier.height(14.dp))

            // 1. Album Cover Art Section
            Text(
                text = s.albumCoverArtUpper,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = EchoTextSecondary,
                letterSpacing = 0.5.sp
            )

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Live Artwork Preview (tap to pick image)
                Box(
                    modifier = Modifier
                        .size(68.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onPickCustomImage() },
                    contentAlignment = Alignment.BottomEnd
                ) {
                    MusicArtwork(
                        track = track.copy(artworkType = artworkType, artworkUri = artworkUri),
                        modifier = Modifier.fillMaxSize(),
                        cornerRadius = 14.dp,
                        enableVideoPlayback = true
                    )
                    Box(
                        modifier = Modifier
                            .padding(4.dp)
                            .size(20.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color(0xCC000000)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = "Change Cover",
                            tint = Color.White,
                            modifier = Modifier.size(12.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.width(14.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = s.customizeCoverArtwork,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = EchoTextPrimary
                    )
                    Spacer(modifier = Modifier.height(6.dp))

                    // Choose Image from Device Button
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(EchoSurfaceVariant)
                            .clickable { onPickCustomImage() }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.Image,
                                contentDescription = "Pick Image",
                                tint = Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = s.chooseImageDevice,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        sampleArtworks.take(4).forEach { artKey ->
                            val isSel = artworkType == artKey && artworkUri.isEmpty()
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(if (isSel) EchoSurfaceVariant else EchoSurface.copy(alpha = 0.6f))
                                    .border(1.dp, if (isSel) EchoTextPrimary else EchoBorder, RoundedCornerShape(6.dp))
                                    .clickable {
                                        artworkType = artKey
                                        artworkUri = ""
                                        customUriInput = ""
                                    }
                                    .padding(horizontal = 6.dp, vertical = 3.dp)
                            ) {
                                Text(
                                    text = artKey.replaceFirstChar { it.uppercase() },
                                    fontSize = 10.sp,
                                    color = if (isSel) Color.White else EchoTextSecondary
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    Row(
                        modifier = Modifier.clickable {
                            artworkType = track.artworkType
                            artworkUri = ""
                            customUriInput = ""
                            artworkError = null
                        },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Restore,
                            contentDescription = "Restore",
                            tint = EchoTextSecondary,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = s.restoreOriginal,
                            fontSize = 11.sp,
                            color = EchoTextSecondary
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Custom Artwork URL or local path field
            OutlinedTextField(
                value = customUriInput,
                onValueChange = { input ->
                    customUriInput = input
                    artworkError = null
                    val trimmed = input.trim()
                    if (trimmed.isNotEmpty()) {
                        artworkUri = trimmed
                        coroutineScope.launch {
                            ArtworkCache.loadArtwork(trimmed, forceReload = true)
                        }
                    }
                },
                placeholder = {
                    Text(
                        text = s.orEnterUrlPath,
                        fontSize = 11.5.sp,
                        color = EchoTextSecondary.copy(alpha = 0.5f)
                    )
                },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = EchoTextPrimary,
                    unfocusedBorderColor = EchoBorder,
                    focusedTextColor = EchoTextPrimary,
                    unfocusedTextColor = EchoTextPrimary
                )
            )

            artworkError?.let { err ->
                Spacer(modifier = Modifier.height(3.dp))
                Text(text = err, fontSize = 11.sp, color = Color(0xFFEF4444))
            }

            Spacer(modifier = Modifier.height(16.dp))

            // 2. Song Title Field
            Text(
                text = s.songTitleRequired,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = EchoTextSecondary,
                letterSpacing = 0.5.sp
            )
            Spacer(modifier = Modifier.height(6.dp))
            OutlinedTextField(
                value = title,
                onValueChange = {
                    title = it
                    titleError = null
                },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = EchoTextPrimary,
                    unfocusedBorderColor = EchoBorder,
                    focusedTextColor = EchoTextPrimary,
                    unfocusedTextColor = EchoTextPrimary
                )
            )
            titleError?.let { err ->
                Spacer(modifier = Modifier.height(3.dp))
                Text(text = err, fontSize = 11.sp, color = Color(0xFFEF4444))
            }

            Spacer(modifier = Modifier.height(14.dp))

            // 3. Artist Field
            Text(
                text = s.artistNameUpper,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = EchoTextSecondary,
                letterSpacing = 0.5.sp
            )
            Spacer(modifier = Modifier.height(6.dp))
            OutlinedTextField(
                value = artist,
                onValueChange = { artist = it },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = EchoTextPrimary,
                    unfocusedBorderColor = EchoBorder,
                    focusedTextColor = EchoTextPrimary,
                    unfocusedTextColor = EchoTextPrimary
                )
            )

            Spacer(modifier = Modifier.height(14.dp))

            // 4. Genre Field with quick selection pills
            Text(
                text = s.genreUpper,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = EchoTextSecondary,
                letterSpacing = 0.5.sp
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                popularGenres.take(4).forEach { g ->
                    val isSel = genre.equals(g, ignoreCase = true)
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (isSel) EchoSurfaceVariant else EchoSurface.copy(alpha = 0.6f))
                            .border(1.dp, if (isSel) EchoTextPrimary else EchoBorder, RoundedCornerShape(8.dp))
                            .clickable { genre = g }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = g,
                            fontSize = 11.sp,
                            fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal,
                            color = if (isSel) Color.White else EchoTextSecondary
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            OutlinedTextField(
                value = genre,
                onValueChange = { genre = it },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = EchoTextPrimary,
                    unfocusedBorderColor = EchoBorder,
                    focusedTextColor = EchoTextPrimary,
                    unfocusedTextColor = EchoTextPrimary
                )
            )

            Spacer(modifier = Modifier.height(14.dp))

            // 5. Album Field & Release Year Field in Row
            Row(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.weight(0.65f)) {
                    Text(
                        text = s.albumNameUpper,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = EchoTextSecondary,
                        letterSpacing = 0.5.sp
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedTextField(
                        value = album,
                        onValueChange = { album = it },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = EchoTextPrimary,
                            unfocusedBorderColor = EchoBorder,
                            focusedTextColor = EchoTextPrimary,
                            unfocusedTextColor = EchoTextPrimary
                        )
                    )
                }

                Spacer(modifier = Modifier.width(10.dp))

                Column(modifier = Modifier.weight(0.35f)) {
                    Text(
                        text = s.yearUpper,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = EchoTextSecondary,
                        letterSpacing = 0.5.sp
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedTextField(
                        value = yearStr,
                        onValueChange = { yearStr = it },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = EchoTextPrimary,
                            unfocusedBorderColor = EchoBorder,
                            focusedTextColor = EchoTextPrimary,
                            unfocusedTextColor = EchoTextPrimary
                        )
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Save Action Button
            Button(
                onClick = {
                    if (title.trim().isEmpty()) {
                        titleError = s.ex.titleCannotBeEmpty
                    } else {
                        val parsedYear = yearStr.toIntOrNull() ?: track.year
                        val updated = track.copy(
                            title = title.trim(),
                            artist = artist.trim(),
                            album = album.trim(),
                            genre = genre.trim(),
                            year = parsedYear,
                            artworkType = artworkType,
                            artworkUri = artworkUri
                        )
                        repository.applyMetadataCorrection(track.id, updated)
                        onSaveSuccess(updated)
                        onDismiss()
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = EchoSurfaceVariant)
            ) {
                Text(
                    text = s.saveChanges,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}
