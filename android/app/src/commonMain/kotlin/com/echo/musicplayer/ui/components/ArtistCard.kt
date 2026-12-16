package com.echo.musicplayer.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.echo.musicplayer.model.Artist
import com.echo.musicplayer.ui.theme.EchoBorder
import com.echo.musicplayer.ui.theme.EchoSurface
import com.echo.musicplayer.ui.theme.EchoSurfaceVariant
import com.echo.musicplayer.ui.theme.EchoTextPrimary
import com.echo.musicplayer.ui.theme.EchoTextSecondary
import com.echo.musicplayer.ui.theme.LocalAppGlassSurface
import com.echo.musicplayer.ui.theme.getFontFamilyFor

/**
 * Reusable Artist Card matching Figma Screen 10.
 * Displays artist portrait with rounded corners and centered name.
 */
@Composable
fun ArtistCard(
    artist: Artist,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isFollowed: Boolean = true,
    onToggleFollow: (() -> Unit)? = null
) {
    val interactionSource = remember { MutableInteractionSource() }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .echoPressScale(interactionSource, 0.96f)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(),
                onClick = onClick
            ),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        ArtistArtwork(
            name = artist.name,
            photoUri = artist.photoUri,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f),
            cornerRadius = 20.dp.sdp
        )

        Spacer(modifier = Modifier.height(8.dp.sdp))

        Text(
            text = artist.name,
            fontFamily = getFontFamilyFor(artist.name),
            fontSize = 18.sp.ssp,
            fontWeight = FontWeight.Black,
            color = EchoTextPrimary,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        if (onToggleFollow != null) {
            Spacer(modifier = Modifier.height(6.dp.sdp))
            val glassSurface = LocalAppGlassSurface.current
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp.sdp))
                    .background(
                        if (isFollowed) {
                            glassSurface.resolveVariantColor(EchoSurfaceVariant)
                        } else {
                            glassSurface.resolveSurfaceColor(EchoSurface)
                        }
                    )
                    .border(
                        1.dp,
                        glassSurface.resolveBorderColor(EchoBorder.copy(alpha = 0.55f)),
                        RoundedCornerShape(12.dp.sdp)
                    )
                    .clickable(onClick = onToggleFollow)
                    .padding(horizontal = 12.dp.sdp, vertical = 4.dp.sdp)
            ) {
                Text(
                    text = if (isFollowed) "Following" else "+ Follow",
                    fontSize = 11.5.sp.ssp,
                    fontWeight = FontWeight.Bold,
                    color = EchoTextPrimary
                )
            }
        }
    }
}

