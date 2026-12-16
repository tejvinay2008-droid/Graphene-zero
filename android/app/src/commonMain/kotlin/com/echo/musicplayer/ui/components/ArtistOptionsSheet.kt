package com.echo.musicplayer.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.echo.musicplayer.ai.artist.ArtistImageRetrievalEngine
import com.echo.musicplayer.model.Artist
import com.echo.musicplayer.platform.PlatformImagePicker
import com.echo.musicplayer.platform.PlatformStorage
import com.echo.musicplayer.ui.image.ArtworkCache
import com.echo.musicplayer.ui.image.ArtworkImageDecoder
import com.echo.musicplayer.ui.theme.EchoBackground
import com.echo.musicplayer.ui.theme.EchoBorder
import com.echo.musicplayer.ui.theme.EchoSurface
import com.echo.musicplayer.ui.theme.EchoSurfaceVariant
import com.echo.musicplayer.ui.theme.EchoTextPrimary
import com.echo.musicplayer.ui.theme.EchoTextSecondary
import com.echo.musicplayer.ui.theme.LocalEchoStrings
import kotlinx.coroutines.launch

/**
 * Mobile-optimized bottom sheet for Artist Details editing and restoration.
 * Matches ECHO visual identity.
 */
@Composable
fun ArtistOptionsSheet(
    artist: Artist,
    onDismiss: () -> Unit,
    onEditName: () -> Unit,
    onChangePhoto: () -> Unit,
    onRestoreName: () -> Unit,
    onRestorePhoto: () -> Unit,
    onUnfollow: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val s = LocalEchoStrings.current
    Dialog(onDismissRequest = onDismiss) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(EchoSurface)
                .border(1.dp, EchoBorder, RoundedCornerShape(24.dp))
                .padding(20.dp)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Header with Artist Portrait and Name
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        ArtistArtwork(
                            name = artist.name,
                            photoUri = artist.photoUri,
                            modifier = Modifier.size(48.dp),
                            cornerRadius = 12.dp
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = artist.name,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = EchoTextPrimary
                            )
                            Text(
                                text = s.artistOptionsManagement,
                                fontSize = 11.sp,
                                color = EchoTextSecondary
                            )
                        }
                    }

                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close",
                            tint = EchoTextSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                // Option 1: Edit Artist Name
                ArtistMenuActionItem(
                    icon = Icons.Rounded.Edit,
                    title = s.editArtistName,
                    subtitle = s.editArtistNameSub,
                    onClick = {
                        onDismiss()
                        onEditName()
                    }
                )

                Spacer(modifier = Modifier.height(10.dp))

                // Option 2: Change Artist Photo
                ArtistMenuActionItem(
                    icon = Icons.Rounded.Image,
                    title = s.changeArtistPhoto,
                    subtitle = s.changeArtistPhotoSub,
                    onClick = {
                        onDismiss()
                        onChangePhoto()
                    }
                )

                Spacer(modifier = Modifier.height(10.dp))

                // Option 3: Restore Original Artist Name
                ArtistMenuActionItem(
                    icon = Icons.Rounded.Restore,
                    title = s.restoreOriginalArtistName,
                    subtitle = if (artist.originalName.isNotEmpty()) "${s.revertBackToPrefix} '${artist.originalName}'" else s.keepOriginalMetadataName,
                    enabled = artist.originalName.isNotEmpty() && artist.originalName != artist.name,
                    onClick = {
                        onDismiss()
                        onRestoreName()
                    }
                )

                Spacer(modifier = Modifier.height(10.dp))

                // Option 4: Restore Retrieved Artist Photo
                ArtistMenuActionItem(
                    icon = Icons.Rounded.Refresh,
                    title = s.restoreRetrievedArtistPhoto,
                    subtitle = s.revertOfficialOnlinePhoto,
                    onClick = {
                        onDismiss()
                        onRestorePhoto()
                    }
                )

                if (onUnfollow != null) {
                    Spacer(modifier = Modifier.height(10.dp))
                    ArtistMenuActionItem(
                        icon = Icons.Rounded.Close,
                        title = "Unfollow Artist",
                        subtitle = "Remove this artist from your followed list",
                        onClick = {
                            onDismiss()
                            onUnfollow()
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun ArtistMenuActionItem(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(EchoSurfaceVariant.copy(alpha = if (enabled) 0.5f else 0.2f))
            .clickable(enabled = enabled) { onClick() }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(EchoSurface),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (enabled) EchoTextPrimary else EchoTextSecondary.copy(alpha = 0.5f),
                modifier = Modifier.size(18.dp)
            )
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Bold,
                color = if (enabled) EchoTextPrimary else EchoTextSecondary.copy(alpha = 0.5f)
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                fontSize = 11.sp,
                color = EchoTextSecondary
            )
        }
    }
}

/**
 * Edit Artist Name Dialog with real-time preview before applying.
 */
@Composable
fun EditArtistNameDialog(
    currentName: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val s = LocalEchoStrings.current
    var editedName by remember { mutableStateOf(currentName) }

    Dialog(onDismissRequest = onDismiss) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(EchoSurface)
                .border(1.dp, EchoBorder, RoundedCornerShape(24.dp))
                .padding(20.dp)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = s.editArtistNameUpper,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Black,
                    color = EchoTextPrimary,
                    letterSpacing = 1.sp
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = s.editArtistNameDesc,
                    fontSize = 11.5.sp,
                    color = EchoTextSecondary
                )

                Spacer(modifier = Modifier.height(16.dp))

                // Preview Card
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(EchoSurfaceVariant)
                        .padding(12.dp)
                ) {
                    Column {
                        Text(text = s.previewUpper, fontSize = 9.sp, fontWeight = FontWeight.Bold, color = EchoTextSecondary)
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = editedName.ifEmpty { s.artistNameLabel },
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Black,
                            color = EchoTextPrimary
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                OutlinedTextField(
                    value = editedName,
                    onValueChange = { editedName = it },
                    label = { Text(s.artistNameLabel, color = EchoTextSecondary) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = EchoTextPrimary,
                        unfocusedTextColor = EchoTextPrimary,
                        focusedBorderColor = EchoTextPrimary,
                        unfocusedBorderColor = EchoBorder
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(20.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) {
                        Text(s.cancel, color = EchoTextSecondary)
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = {
                            if (editedName.isNotBlank()) {
                                onConfirm(editedName.trim())
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = EchoTextPrimary,
                            contentColor = EchoSurface
                        )
                    ) {
                        Text(s.saveChanges, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

/**
 * Change Artist Photo Dialog with Online Refresh & Local selection preview.
 */
@Composable
fun ChangeArtistPhotoDialog(
    artist: Artist,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val s = LocalEchoStrings.current
    var previewPhotoUri by remember { mutableStateOf(artist.photoUri) }
    var isSearchingOnline by remember { mutableStateOf(false) }
    var onlineStatus by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()

    Dialog(onDismissRequest = onDismiss) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(EchoSurface)
                .border(1.dp, EchoBorder, RoundedCornerShape(24.dp))
                .padding(20.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = s.changeArtistPhotoUpper,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Black,
                    color = EchoTextPrimary,
                    letterSpacing = 1.sp
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = s.changeArtistPhotoDesc,
                    fontSize = 11.5.sp,
                    color = EchoTextSecondary
                )

                Spacer(modifier = Modifier.height(16.dp))

                val onPickGalleryPhoto = {
                    PlatformImagePicker.pickImage { bytes, err ->
                        if (bytes != null && ArtworkCache.isValidImageBytes(bytes)) {
                            val decoded = ArtworkImageDecoder.decode(bytes)
                            if (decoded != null) {
                                val savedPath = PlatformStorage.saveArtistCoverFile(
                                    artistName = artist.name,
                                    bytes = bytes,
                                    previousCoverPath = previewPhotoUri
                                )
                                val resolvedKey = if (!savedPath.isNullOrBlank()) {
                                    savedPath
                                } else {
                                    val key = "artist_photo_${artist.name.lowercase().trim()}"
                                    PlatformStorage.setBytes(key, bytes)
                                    key
                                }
                                ArtworkCache.putBitmap(resolvedKey, decoded)
                                previewPhotoUri = resolvedKey
                                onlineStatus = s.photoSelectedGallery
                            } else {
                                onlineStatus = s.couldNotDecodeImage
                            }
                        } else if (err != null) {
                            onlineStatus = err
                        }
                    }
                }

                // Live Preview Portrait (clickable to pick from gallery)
                Box(
                    modifier = Modifier
                        .size(120.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .border(1.dp, EchoBorder, RoundedCornerShape(20.dp))
                        .clickable { onPickGalleryPhoto() },
                    contentAlignment = Alignment.BottomEnd
                ) {
                    ArtistArtwork(
                        name = artist.name,
                        photoUri = previewPhotoUri,
                        modifier = Modifier.fillMaxWidth(),
                        cornerRadius = 20.dp
                    )
                    Box(
                        modifier = Modifier
                            .padding(6.dp)
                            .size(24.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color(0xCC000000)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = "Change Photo",
                            tint = Color.White,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }

                if (onlineStatus.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = onlineStatus,
                        fontSize = 10.5.sp,
                        color = EchoTextSecondary,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Spacer(modifier = Modifier.height(18.dp))

                // Action 1: Choose Photo from Device Gallery
                Button(
                    onClick = { onPickGalleryPhoto() },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = EchoSurfaceVariant,
                        contentColor = EchoTextPrimary
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AddPhotoAlternate,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(s.choosePhotoGallery, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Action 2: Online Refresh from Deezer / Wikipedia
                Button(
                    onClick = {
                        isSearchingOnline = true
                        onlineStatus = s.searchingDeezerWiki
                        scope.launch {
                            val onlinePhoto = ArtistImageRetrievalEngine.searchArtistPhoto(artist.name)
                            if (onlinePhoto != null && onlinePhoto.isNotEmpty()) {
                                previewPhotoUri = onlinePhoto
                                onlineStatus = ""
                            } else {
                                onlineStatus = s.noPhotoFoundOnline
                            }
                            isSearchingOnline = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = EchoSurfaceVariant,
                        contentColor = EchoTextPrimary
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (isSearchingOnline) s.searching else s.onlineRefreshDeezerWiki,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Action 3: Use Verified Local Press Photograph
                Button(
                    onClick = {
                        val known = ArtistImageRetrievalEngine.getKnownArtistPhoto(artist.name)
                        if (known.isNotEmpty()) {
                            previewPhotoUri = known
                        }
                        onlineStatus = ""
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = EchoSurfaceVariant,
                        contentColor = EchoTextPrimary
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Image,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(s.selectLocalOfflinePhoto, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }

                Spacer(modifier = Modifier.height(20.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) {
                        Text(s.cancel, color = EchoTextSecondary)
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = {
                            onConfirm(previewPhotoUri)
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = EchoTextPrimary,
                            contentColor = EchoSurface
                        )
                    ) {
                        Text(s.applyPhoto, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
