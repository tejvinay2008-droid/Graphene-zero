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
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Lyrics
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.echo.musicplayer.lyrics.model.TrackLyrics
import com.echo.musicplayer.lyrics.repository.LyricsRepository
import com.echo.musicplayer.model.Track
import com.echo.musicplayer.ui.theme.EchoBorder
import com.echo.musicplayer.ui.theme.EchoSurface
import com.echo.musicplayer.ui.theme.EchoSurfaceVariant
import com.echo.musicplayer.ui.theme.EchoTextPrimary
import com.echo.musicplayer.ui.theme.EchoTextSecondary
import com.echo.musicplayer.ui.theme.LocalEchoStrings
import com.echo.musicplayer.ui.theme.ex

/**
 * Mobile-Friendly Bottom Sheet for adding or editing custom lyrics manually.
 * - Supports synchronized LRC timestamp format: [mm:ss.xx] Lyric text
 * - Supports plain line-by-line lyrics without timestamps
 * - Saves directly to local persistent storage (offline access across app restarts)
 * - Immediately updates lyrics view without restarting the application.
 */
@Composable
fun ManualLyricsSheet(
    track: Track,
    onDismiss: () -> Unit,
    onLyricsSaved: (TrackLyrics) -> Unit = {}
) {
    val s = LocalEchoStrings.current
    val lyricsRepo = remember { LyricsRepository.instance }
    val existingLyrics = remember(track.id) { lyricsRepo.getLyricsForTrack(track) }

    val initialText = remember(existingLyrics) {
        if (existingLyrics != null && existingLyrics.lines.isNotEmpty()) {
            if (existingLyrics.isSynchronized) {
                existingLyrics.lines.joinToString("\n") { line ->
                    val totalSec = line.timestampSeconds
                    val min = totalSec / 60
                    val sec = totalSec % 60
                    val msFraction = ((line.timestampMs % 1000) / 10).toInt()
                    val minStr = min.toString().padStart(2, '0')
                    val secStr = sec.toString().padStart(2, '0')
                    val msStr = msFraction.toString().padStart(2, '0')
                    val timeTag = "[$minStr:$secStr.$msStr]"
                    "$timeTag ${line.text}"
                }
            } else {
                existingLyrics.lines.joinToString("\n") { it.text }
            }
        } else {
            ""
        }
    }

    var lyricsInput by remember { mutableStateOf(initialText) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    MobileBottomSheet(
        onDismiss = onDismiss,
        maxHeightFraction = 0.88f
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
                            imageVector = Icons.Rounded.Lyrics,
                            contentDescription = null,
                            tint = EchoTextPrimary,
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    Column {
                        Text(
                            text = if (existingLyrics != null) s.ex.editLyricsUpper else s.ex.addLyricsUpper,
                            fontSize = 16.5.sp,
                            fontWeight = FontWeight.Black,
                            color = EchoTextPrimary,
                            letterSpacing = 0.5.sp
                        )
                        Text(
                            text = "${track.title} • ${track.artist}",
                            fontSize = 12.5.sp,
                            color = EchoTextSecondary,
                            maxLines = 1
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

            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(color = EchoBorder.copy(alpha = 0.35f), thickness = 1.dp)
            Spacer(modifier = Modifier.height(12.dp))

            // Guidance Banner
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(EchoSurfaceVariant.copy(alpha = 0.55f))
                    .padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                Column {
                    Text(
                        text = s.syncedPlainSupported,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = EchoTextPrimary
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = s.manualLyricsHint,
                        fontSize = 12.sp,
                        color = EchoTextSecondary,
                        lineHeight = 16.sp
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Multi-line Lyrics Input Field
            Text(
                text = s.lyricsTextRequired,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = EchoTextSecondary,
                letterSpacing = 0.5.sp
            )
            Spacer(modifier = Modifier.height(6.dp))

            OutlinedTextField(
                value = lyricsInput,
                onValueChange = {
                    lyricsInput = it
                    errorMessage = null
                },
                placeholder = {
                    Text(
                        text = s.manualLyricsPlaceholder,
                        fontSize = 12.5.sp,
                        color = EchoTextSecondary.copy(alpha = 0.6f)
                    )
                },
                minLines = 9,
                maxLines = 15,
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
                Text(text = err, fontSize = 11.5.sp, color = Color(0xFFEF4444))
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Action Buttons: Save & Optional Clear
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (existingLyrics != null) {
                    Box(
                        modifier = Modifier
                            .weight(0.35f)
                            .height(46.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(EchoSurfaceVariant.copy(alpha = 0.4f))
                            .border(1.dp, EchoBorder, RoundedCornerShape(12.dp))
                            .clickable {
                                lyricsRepo.removeLyrics(track.id)
                                onDismiss()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = s.remove,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFFEF4444)
                        )
                    }
                }

                Button(
                    onClick = {
                        val trimmed = lyricsInput.trim()
                        if (trimmed.isEmpty()) {
                            errorMessage = s.pleaseEnterLyrics
                        } else {
                            val parsed = lyricsRepo.parseLrc(
                                content = trimmed,
                                trackId = track.id,
                                title = track.title,
                                artist = track.artist
                            )
                            val finalLyrics = parsed.copy(
                                source = if (parsed.isSynchronized) "User Added (Synced)" else "User Added (Plain)"
                            )
                            lyricsRepo.saveLyrics(track.id, finalLyrics)
                            onLyricsSaved(finalLyrics)
                            onDismiss()
                        }
                    },
                    modifier = Modifier
                        .weight(if (existingLyrics != null) 0.65f else 1f)
                        .height(46.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = EchoSurfaceVariant)
                ) {
                    Text(
                        text = s.saveLyrics,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))
        }
    }
}
