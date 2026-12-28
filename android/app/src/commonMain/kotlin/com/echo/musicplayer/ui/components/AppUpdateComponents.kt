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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.echo.musicplayer.music.domain.AppUpdateUiState
import com.echo.musicplayer.music.domain.UpdateAvailability
import com.echo.musicplayer.ui.theme.EchoBorder
import com.echo.musicplayer.ui.theme.EchoSurface
import com.echo.musicplayer.ui.theme.EchoSurfaceVariant
import com.echo.musicplayer.ui.theme.EchoTextMuted
import com.echo.musicplayer.ui.theme.EchoTextPrimary
import com.echo.musicplayer.ui.theme.EchoTextSecondary

@Composable
fun GrapheneStartupUpdateBanner(
    state: AppUpdateUiState,
    onDownloadUpdate: (UpdateAvailability) -> Unit,
    onInstallApk: (filePath: String, releasePageUrl: String) -> Unit,
    onOpenReleaseNotes: (UpdateAvailability) -> Unit,
    onDismiss: (versionTag: String) -> Unit,
    modifier: Modifier = Modifier
) {
    val availability = when (state) {
        is AppUpdateUiState.UpdateAvailable -> state.availability
        is AppUpdateUiState.Downloading -> state.availability
        is AppUpdateUiState.ReadyToInstall -> state.availability
        else -> return
    }

    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .clip(shape)
            .background(EchoSurface.copy(alpha = 0.96f))
            .border(1.dp, Color(0xFF7DD3FC).copy(alpha = 0.45f), shape)
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF7DD3FC).copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.SystemUpdate,
                    contentDescription = "Update Available",
                    tint = Color(0xFF7DD3FC),
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = when (state) {
                        is AppUpdateUiState.Downloading ->
                            "Downloading ${availability.versionTag} (${state.progressPercent}%)"
                        is AppUpdateUiState.ReadyToInstall ->
                            "Update ${availability.versionTag} ready"
                        else ->
                            "Update available: ${availability.versionTag}"
                    },
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = EchoTextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = availability.notes.lineSequence().firstOrNull { it.isNotBlank() }
                        ?.trim()
                        ?.trimStart('#', '-', '*', ' ')
                        ?: "A newer Graphene-0 release is ready on GitHub.",
                    fontSize = 11.sp,
                    color = EchoTextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .clickable { onDismiss(availability.versionTag) },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Dismiss update banner",
                    tint = EchoTextMuted,
                    modifier = Modifier.size(16.dp)
                )
            }
        }

        if (state is AppUpdateUiState.Downloading) {
            Spacer(modifier = Modifier.height(8.dp))
            LinearProgressIndicator(
                progress = { (state.progressPercent / 100f).coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp)),
                color = Color(0xFF7DD3FC),
                trackColor = EchoSurfaceVariant
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            when (state) {
                is AppUpdateUiState.UpdateAvailable -> {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(EchoTextPrimary)
                            .clickable { onDownloadUpdate(availability) }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Download Update",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = EchoSurface
                        )
                    }
                }
                is AppUpdateUiState.ReadyToInstall -> {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF4ADE80))
                            .clickable { onInstallApk(state.filePath, availability.releasePageUrl) }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Install APK",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF0A0A0C)
                        )
                    }
                }
                else -> Unit
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(EchoSurfaceVariant)
                    .border(1.dp, EchoBorder.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                    .clickable { onOpenReleaseNotes(availability) }
                    .padding(vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Release Notes",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = EchoTextPrimary
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GrapheneReleaseNotesDialog(
    availability: UpdateAvailability,
    isDownloading: Boolean,
    readyApkPath: String?,
    onDownloadUpdate: () -> Unit,
    onInstallApk: (String) -> Unit,
    onOpenGitHubRelease: () -> Unit,
    onDismiss: () -> Unit
) {
    val shape = RoundedCornerShape(20.dp)
    BasicAlertDialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .echoDialogEntrance()
                .clip(shape)
                .background(EchoSurface)
                .border(1.dp, EchoBorder, shape)
                .padding(20.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Release ${availability.versionTag}",
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        color = EchoTextPrimary
                    )
                    Text(
                        text = "Graphene-0 GitHub Release Notes",
                        fontSize = 11.5.sp,
                        color = EchoTextSecondary
                    )
                }
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(EchoSurfaceVariant)
                        .clickable { onDismiss() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close",
                        tint = EchoTextPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 60.dp, max = 260.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(EchoSurfaceVariant.copy(alpha = 0.45f))
                    .verticalScroll(rememberScrollState())
                    .padding(12.dp)
            ) {
                Text(
                    text = availability.notes.ifBlank { "No release notes provided." },
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                    color = EchoTextPrimary
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(EchoSurfaceVariant)
                        .border(1.dp, EchoBorder.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                        .clickable { onOpenGitHubRelease() }
                        .padding(vertical = 10.dp, horizontal = 8.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.OpenInNew,
                        contentDescription = null,
                        tint = EchoTextPrimary,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = "GitHub Page",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = EchoTextPrimary
                    )
                }

                if (readyApkPath != null) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF4ADE80))
                            .clickable {
                                onInstallApk(readyApkPath)
                                onDismiss()
                            }
                            .padding(vertical = 10.dp, horizontal = 8.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Install APK",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF0A0A0C)
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(EchoTextPrimary.copy(alpha = if (isDownloading) 0.5f else 1f))
                            .clickable(enabled = !isDownloading) {
                                onDownloadUpdate()
                                onDismiss()
                            }
                            .padding(vertical = 10.dp, horizontal = 8.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Download,
                            contentDescription = null,
                            tint = EchoSurface,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = if (isDownloading) "Downloading..." else "Download Update",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = EchoSurface
                        )
                    }
                }
            }
        }
    }
}
