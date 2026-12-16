package com.echo.musicplayer.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.echo.musicplayer.data.ScanningStatus
import com.echo.musicplayer.ui.theme.EchoBorder
import com.echo.musicplayer.ui.theme.EchoSurface
import com.echo.musicplayer.ui.theme.EchoSurfaceVariant
import com.echo.musicplayer.ui.theme.EchoTextPrimary
import com.echo.musicplayer.ui.theme.EchoTextSecondary
import com.echo.musicplayer.ui.theme.LocalEchoStrings
import com.echo.musicplayer.ui.theme.ex

/**
 * Scanning Progress Dialog showing live indexing progress, found track count, and completion state.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScanningProgressDialog(
    status: ScanningStatus,
    onDismiss: () -> Unit
) {
    val s = LocalEchoStrings.current
    val shape = RoundedCornerShape(22.dp)
    BasicAlertDialog(onDismissRequest = {
        if (status !is ScanningStatus.Scanning) onDismiss()
    }) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .echoDialogEntrance()
                .clip(shape)
                .background(EchoSurface)
                .border(1.dp, EchoBorder, shape)
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            when (status) {
                is ScanningStatus.Scanning -> {
                    GrapheneLoadingAnimation(
                        size = 64.dp,
                        cornerRadius = 16.dp
                    )

                    Spacer(modifier = Modifier.height(18.dp))

                    Text(
                        text = s.ex.scanningMediaLibrary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Black,
                        color = EchoTextPrimary
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    Text(
                        text = "${s.ex.indexingDiscoverPrefix} (${status.foundCount} ${s.ex.tracksDiscoveredSuffix})",
                        fontSize = 13.sp,
                        color = EchoTextSecondary,
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    LinearProgressIndicator(
                        progress = { status.progress },
                        color = EchoTextPrimary,
                        trackColor = EchoSurfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp))
                    )
                }

                is ScanningStatus.Success -> {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = EchoTextPrimary,
                        modifier = Modifier.size(48.dp)
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    Text(
                        text = s.ex.scanCompleted,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Black,
                        color = EchoTextPrimary
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    Text(
                        text = "${s.ex.loadedSongsPrefix} ${status.totalScanned} ${s.ex.loadedSongsSuffix}".trim(),
                        fontSize = 13.sp,
                        color = EchoTextSecondary,
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(18.dp))

                    FilledTonalButton(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = EchoTextPrimary,
                            contentColor = EchoSurface
                        )
                    ) {
                        Text(s.doneBtn, fontWeight = FontWeight.Bold)
                    }
                }

                is ScanningStatus.Error -> {
                    Icon(
                        imageVector = Icons.Rounded.ErrorOutline,
                        contentDescription = null,
                        tint = EchoBorder,
                        modifier = Modifier.size(48.dp)
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    Text(
                        text = s.ex.scanFailed,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Black,
                        color = EchoTextPrimary
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    Text(
                        text = status.message,
                        fontSize = 13.sp,
                        color = EchoTextSecondary,
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(18.dp))

                    FilledTonalButton(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = EchoSurfaceVariant,
                            contentColor = EchoTextPrimary
                        )
                    ) {
                        Text(s.ex.closeBtn)
                    }
                }

                else -> {}
            }
        }
    }
}
