package com.echo.musicplayer.ui.components

import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.echo.musicplayer.lyrics.repository.LyricsRepository
import com.echo.musicplayer.lyrics.model.TrackLyrics
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.echo.musicplayer.model.Track
import com.echo.musicplayer.ui.theme.EchoBorder
import com.echo.musicplayer.ui.theme.EchoSurfaceVariant
import com.echo.musicplayer.ui.theme.EchoTextPrimary
import com.echo.musicplayer.ui.theme.EchoTextSecondary
import com.echo.musicplayer.ui.theme.LocalEchoStrings
import com.echo.musicplayer.ui.theme.ex

/**
 * Mobile-Friendly Track Information Bottom Sheet.
 */
@Composable
fun TrackInfoSheet(
    track: Track,
    onDismiss: () -> Unit
) {
    val s = LocalEchoStrings.current
    MobileBottomSheet(
        onDismiss = onDismiss,
        maxHeightFraction = 0.55f
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(EchoSurfaceVariant),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = null,
                            tint = EchoTextPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    Column {
                        Text(
                            text = s.trackInformationUpper,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Black,
                            color = EchoTextPrimary,
                            letterSpacing = 0.5.sp
                        )
                        Text(
                            text = "${track.title} - ${track.artist}",
                            fontSize = 11.5.sp,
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

            Spacer(modifier = Modifier.height(14.dp))
            HorizontalDivider(color = EchoBorder.copy(alpha = 0.35f), thickness = 1.dp)
            Spacer(modifier = Modifier.height(12.dp))

            InfoItemRow(s.ex.audioCodecContainer, track.audioFormat)
            InfoItemRow(s.ex.sampleRateBitDepth, "24-bit • 96kHz / 192kHz")
            InfoItemRow(s.ex.channelsLabel, s.ex.channelsStereo)
            InfoItemRow(s.durationLabel, track.durationFormatted)
            InfoItemRow(s.genreUpper, track.genre)
            InfoItemRow(s.ex.storageLocation, track.filePath)
            InfoItemRow(s.ex.mimeTypeLabel, track.mimeType)

            val lyricsRepo = remember { com.echo.musicplayer.lyrics.repository.LyricsRepository.instance }
            val cachedLyrics = remember(track.id) { lyricsRepo.getLyricsForTrack(track) }
            val lyricsStatusText = when {
                cachedLyrics == null -> s.unavailable
                cachedLyrics.isSynchronized -> "${s.ex.synchronizedPrefix} (${cachedLyrics.source})"
                else -> "${s.ex.plainTextPrefix} (${cachedLyrics.source})"
            }
            InfoItemRow(s.ex.lyricsStatusLabel, lyricsStatusText)
        }
    }
}

@Composable
private fun InfoItemRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = EchoTextSecondary)
        Text(text = value, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = EchoTextPrimary)
    }
}
