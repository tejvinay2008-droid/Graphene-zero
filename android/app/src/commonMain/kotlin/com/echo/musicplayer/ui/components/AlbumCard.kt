package com.echo.musicplayer.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.echo.musicplayer.ai.artwork.ArtworkRetrievalEngine
import com.echo.musicplayer.data.MusicRepository
import com.echo.musicplayer.model.Album
import com.echo.musicplayer.ui.image.ArtworkCache
import com.echo.musicplayer.ui.theme.EchoBorder
import com.echo.musicplayer.ui.theme.EchoSurface
import com.echo.musicplayer.ui.theme.EchoTextPrimary
import com.echo.musicplayer.ui.theme.EchoTextSecondary
import com.echo.musicplayer.ui.theme.LocalAppGlassSurface
import com.echo.musicplayer.ui.theme.getFontFamilyFor

/**
 * Reusable Album Card for 2-column grids and carousels.
 */
@Composable
fun AlbumCard(
    album: Album,
    onClick: () -> Unit,
    onMoreClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(20.dp)
    val tracks by MusicRepository.instance.tracks.collectAsState()
    val artworkKey = remember(album, tracks) {
        if (album.coverUri.isNotBlank()) {
            album.coverUri
        } else {
            val albumTracks = MusicRepository.instance.resolveTracksForAlbum(album, tracks)
            albumTracks.firstOrNull { it.artworkUri.isNotBlank() }?.artworkUri
                ?: ArtworkRetrievalEngine.getKnownArtworkUri(album.title, album.artist)
        }
    }
    var imageBitmap by remember(artworkKey) {
        mutableStateOf(ArtworkCache.getBitmap(artworkKey))
    }

    LaunchedEffect(artworkKey) {
        if (artworkKey.isNotEmpty()) {
            imageBitmap = ArtworkCache.loadArtwork(artworkKey)
        }
    }

    val glassSurface = LocalAppGlassSurface.current
    val cardInteraction = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .echoPressScale(cardInteraction, 0.96f)
            .clip(shape)
            .background(glassSurface.resolveSurfaceColor(EchoSurface))
            .border(1.dp, glassSurface.resolveBorderColor(EchoBorder.copy(alpha = 0.5f)), shape)
            .clickable(
                interactionSource = cardInteraction,
                indication = ripple(),
                onClick = onClick
            )
            .padding(12.dp)
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                val bmp = imageBitmap
                if (bmp != null) {
                    Image(
                        bitmap = bmp,
                        contentDescription = album.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    AlbumArtwork(
                        primaryColor = album.primaryColor,
                        secondaryColor = album.secondaryColor,
                        modifier = Modifier.fillMaxSize(),
                        cornerRadius = 12.dp,
                        label = album.title
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = album.title,
                        fontFamily = getFontFamilyFor(album.title),
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = EchoTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    Spacer(modifier = Modifier.height(2.dp))

                    val albumSubtitle = "${album.artist} • ${album.releaseYear}"
                    Text(
                        text = albumSubtitle,
                        fontFamily = getFontFamilyFor(albumSubtitle),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = EchoTextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (onMoreClick != null) {
                    IconButton(
                        onClick = onMoreClick,
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = "Album Options",
                            tint = EchoTextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

