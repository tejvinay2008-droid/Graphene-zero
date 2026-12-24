package com.echo.musicplayer.music.ui.search

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import com.echo.musicplayer.ui.theme.EchoFontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.echo.musicplayer.model.Track
import com.echo.musicplayer.model.formatSeconds
import com.echo.musicplayer.music.domain.OnlineTrack
import com.echo.musicplayer.music.download.DownloadStatus
import com.echo.musicplayer.music.download.DownloadedTrackRecord
import com.echo.musicplayer.music.search.OnlineSearchHistoryRecord
import com.echo.musicplayer.ui.components.MobileBottomSheet
import com.echo.musicplayer.ui.components.MusicArtwork
import com.echo.musicplayer.ui.components.sdp
import com.echo.musicplayer.ui.components.ssp
import com.echo.musicplayer.ui.theme.EchoBorder
import com.echo.musicplayer.ui.theme.EchoSurface
import com.echo.musicplayer.ui.theme.EchoSurfaceVariant
import com.echo.musicplayer.ui.theme.EchoTextPrimary
import com.echo.musicplayer.ui.theme.EchoTextSecondary
import com.echo.musicplayer.ui.theme.getFontFamilyFor

/**
 * Wrapped persisted search history chips styled for Graphene Zero with per-item deletion and "Clear all".
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OnlineRecentSearchesRow(
    history: List<OnlineSearchHistoryRecord>,
    onSelectQuery: (OnlineSearchHistoryRecord) -> Unit,
    onDeleteItem: (Long) -> Unit,
    onClearAll: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (history.isEmpty()) return
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp.sdp, vertical = 4.dp.sdp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "RECENT SEARCHES",
                fontSize = 11.5.sp.ssp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp,
                color = EchoTextSecondary
            )
            Text(
                text = "Clear all",
                fontSize = 11.5.sp.ssp,
                fontWeight = FontWeight.SemiBold,
                color = EchoTextSecondary,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp.sdp))
                    .background(EchoSurfaceVariant.copy(alpha = 0.55f))
                    .clickable { onClearAll() }
                    .padding(horizontal = 9.dp.sdp, vertical = 4.dp.sdp)
            )
        }
        Spacer(modifier = Modifier.height(6.dp.sdp))
        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp.sdp),
            horizontalArrangement = Arrangement.spacedBy(8.dp.sdp),
            verticalArrangement = Arrangement.spacedBy(8.dp.sdp)
        ) {
            history.forEach { record ->
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp.sdp))
                        .background(EchoSurface)
                        .border(1.dp, EchoBorder.copy(alpha = 0.5f), RoundedCornerShape(14.dp.sdp))
                        .clickable { onSelectQuery(record) }
                        .padding(start = 11.dp.sdp, end = 6.dp.sdp, top = 7.dp.sdp, bottom = 7.dp.sdp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.History,
                        contentDescription = null,
                        tint = EchoTextSecondary,
                        modifier = Modifier.size(14.dp.sdp)
                    )
                    Spacer(modifier = Modifier.width(6.dp.sdp))
                    Text(
                        text = record.query,
                        fontSize = 12.5.sp.ssp,
                        fontWeight = FontWeight.SemiBold,
                        color = EchoTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.width(6.dp.sdp))
                    Box(
                        modifier = Modifier
                            .size(20.dp.sdp)
                            .clip(CircleShape)
                            .background(EchoSurfaceVariant.copy(alpha = 0.65f))
                            .clickable { onDeleteItem(record.id) },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Delete search item",
                            tint = EchoTextSecondary,
                            modifier = Modifier.size(13.dp.sdp)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Compact badge shown in Search result rows:
 * - If `track.isDownloadAuthorized == false`: displays a subtle `Stream Only` badge and never renders a Download button.
 * - If `track.isDownloadAuthorized == true`: renders a state-aware download control synced with Room `DownloadDao`.
 */
@Composable
fun OnlineTrackDownloadOrLicenseControl(
    track: OnlineTrack,
    record: DownloadedTrackRecord?,
    onActionClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (!track.isDownloadAuthorized) {
        Box(
            modifier = modifier
                .clip(RoundedCornerShape(10.dp))
                .background(EchoSurfaceVariant.copy(alpha = 0.55f))
                .border(1.dp, EchoBorder.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                .padding(horizontal = 8.dp, vertical = 5.dp)
        ) {
            Text(
                text = "Stream Only",
                fontSize = 10.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = EchoTextSecondary,
                maxLines = 1
            )
        }
        return
    }

    when (record?.status) {
        null,
        DownloadStatus.CANCELLED -> {
            Row(
                modifier = modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(EchoSurfaceVariant)
                    .border(1.dp, EchoBorder.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                    .clickable { onActionClick() }
                    .padding(horizontal = 9.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.Download,
                    contentDescription = "Download",
                    tint = EchoTextPrimary,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "Download",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = EchoTextPrimary
                )
            }
        }

        DownloadStatus.QUEUED -> {
            Row(
                modifier = modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(EchoSurfaceVariant)
                    .clickable { onActionClick() }
                    .padding(horizontal = 9.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.HourglassTop,
                    contentDescription = "Queued for download",
                    tint = EchoTextSecondary,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "Queued",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = EchoTextSecondary
                )
            }
        }

        DownloadStatus.DOWNLOADING -> {
            Row(
                modifier = modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(EchoSurfaceVariant)
                    .clickable { onActionClick() }
                    .padding(horizontal = 9.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CircularProgressIndicator(
                    progress = { (record.progressPercent / 100f).coerceIn(0f, 1f) },
                    modifier = Modifier.size(15.dp),
                    strokeWidth = 2.dp,
                    color = EchoTextPrimary
                )
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                    text = "${record.progressPercent}%",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = EchoTextPrimary
                )
            }
        }

        DownloadStatus.PAUSED -> {
            Row(
                modifier = modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(EchoSurfaceVariant)
                    .clickable { onActionClick() }
                    .padding(horizontal = 9.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.Pause,
                    contentDescription = "Paused — tap to resume",
                    tint = EchoTextPrimary,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "Paused ${record.progressPercent}%",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = EchoTextPrimary
                )
            }
        }

        DownloadStatus.COMPLETED -> {
            Box(
                modifier = modifier
                    .clip(CircleShape)
                    .background(EchoSurfaceVariant.copy(alpha = 0.65f))
                    .clickable { onActionClick() }
                    .padding(6.dp),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.DownloadDone,
                    contentDescription = "Downloaded",
                    tint = Color(0xFFADA5A9),
                    modifier = Modifier.size(15.dp.sdp)
                )
            }
        }

        DownloadStatus.FAILED -> {
            Row(
                modifier = modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(EchoSurfaceVariant)
                    .clickable { onActionClick() }
                    .padding(horizontal = 9.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = "Retry download",
                    tint = EchoTextPrimary,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "Retry",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = EchoTextPrimary
                )
            }
        }
    }
}

/**
 * Provider & license chip shown inside online track rows and detail sheet.
 */
@Composable
fun OnlineProviderLicenseBadge(
    providerLabel: String,
    licenseLabel: String,
    modifier: Modifier = Modifier
) {
    val combined = if (licenseLabel.isNotBlank() && !licenseLabel.equals("Unspecified", ignoreCase = true)) {
        "$providerLabel • $licenseLabel"
    } else {
        providerLabel
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(EchoSurfaceVariant.copy(alpha = 0.7f))
            .padding(horizontal = 6.dp, vertical = 2.dp)
    ) {
        Text(
            text = combined,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            color = EchoTextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * `#2D2328` Song Details Sheet displaying verified online track metadata, licensing rights,
 * Play / Add to Queue actions, and a conditional Download action strictly when `isDownloadAuthorized == true`.
 */
@Composable
fun OnlineSongDetailsSheet(
    track: OnlineTrack,
    downloadRecord: DownloadedTrackRecord?,
    onPlay: () -> Unit,
    onAddToQueue: () -> Unit,
    onDownloadAction: () -> Unit,
    onOpenMoreActions: () -> Unit,
    onDismiss: () -> Unit
) {
    val previewTrack = Track(
        id = track.stableCompositeId,
        title = track.title,
        artist = track.artistName,
        album = track.albumName.orEmpty(),
        durationSeconds = (track.durationMs / 1000L).toInt().coerceAtLeast(1),
        artworkType = "online",
        artworkUri = track.artworkUrl.orEmpty()
    )

    MobileBottomSheet(
        onDismiss = onDismiss,
        maxHeightFraction = 0.78f
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                MusicArtwork(
                    track = previewTrack,
                    modifier = Modifier.size(64.dp),
                    cornerRadius = 12.dp
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.title,
                        fontFamily = getFontFamilyFor(track.title),
                        fontSize = 18.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = EchoTextPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = track.artistName,
                        fontFamily = getFontFamilyFor(track.artistName),
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = EchoTextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    OnlineProviderLicenseBadge(
                        providerLabel = track.provider.displayName,
                        licenseLabel = track.licenseLabel
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close",
                        tint = EchoTextSecondary
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            HorizontalDivider(color = EchoBorder.copy(alpha = 0.35f), thickness = 1.dp)
            Spacer(modifier = Modifier.height(12.dp))

            // Verified metadata table
            DetailMetaRow(label = "Provider", value = track.provider.displayName)
            track.albumName?.takeIf { it.isNotBlank() }?.let {
                DetailMetaRow(label = "Album", value = it)
            }
            DetailMetaRow(
                label = "Duration",
                value = formatSeconds((track.durationMs / 1000L).toInt().coerceAtLeast(0))
            )
            track.releaseYear?.let {
                DetailMetaRow(label = "Year", value = it.toString())
            }
            track.genre?.takeIf { it.isNotBlank() }?.let {
                DetailMetaRow(label = "Genre", value = it)
            }
            DetailMetaRow(label = "License", value = track.licenseLabel)
            DetailMetaRow(
                label = "Rights",
                value = when {
                    track.isDownloadAuthorized -> "Authorized streaming & offline download"
                    track.isFullTrackStreamAllowed -> "Stream Only (artist disabled downloads)"
                    else -> "Full-track streaming restricted by provider"
                }
            )

            Spacer(modifier = Modifier.height(14.dp))
            HorizontalDivider(color = EchoBorder.copy(alpha = 0.35f), thickness = 1.dp)
            Spacer(modifier = Modifier.height(12.dp))

            // Actions
            SheetActionTile(
                icon = Icons.Rounded.PlayArrow,
                title = if (track.isFullTrackStreamAllowed) "Play Now" else "Playback Unavailable",
                subtitle = if (track.isFullTrackStreamAllowed) {
                    "Stream full track with EQ, queue & lock-screen controls"
                } else {
                    "Provider did not authorize full-track streaming"
                },
                enabled = track.isFullTrackStreamAllowed,
                onClick = {
                    onPlay()
                    onDismiss()
                }
            )

            SheetActionTile(
                icon = Icons.AutoMirrored.Rounded.PlaylistAdd,
                title = "Add to Queue",
                subtitle = "Append this online track to the active playback queue",
                enabled = track.isFullTrackStreamAllowed,
                onClick = {
                    onAddToQueue()
                    onDismiss()
                }
            )

            // STRICT RULE: Render Download action ONLY when isDownloadAuthorized == true
            if (track.isDownloadAuthorized) {
                val (dlTitle, dlSub) = when (downloadRecord?.status) {
                    null, DownloadStatus.CANCELLED ->
                        "Download to Music/Graphene Zero" to "Save permanent offline audio (${track.licenseLabel})"
                    DownloadStatus.QUEUED ->
                        "Queued for Download" to "Tap to cancel queued download"
                    DownloadStatus.DOWNLOADING ->
                        "Downloading (${downloadRecord.progressPercent}%)" to
                            "${downloadRecord.formattedSpeed.ifBlank { "In progress" }} • Tap to pause"
                    DownloadStatus.PAUSED ->
                        "Download Paused (${downloadRecord.progressPercent}%)" to "Tap to resume via HTTP Range"
                    DownloadStatus.COMPLETED ->
                        "Downloaded in Music/Graphene Zero/" to (downloadRecord.fileName.ifBlank { "Available 100% offline" })
                    DownloadStatus.FAILED ->
                        "Retry Failed Download" to (downloadRecord.errorMessage ?: "Tap to retry")
                }
                SheetActionTile(
                    icon = Icons.Rounded.Download,
                    title = dlTitle,
                    subtitle = dlSub,
                    enabled = true,
                    onClick = {
                        onDownloadAction()
                    }
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(EchoSurfaceVariant.copy(alpha = 0.45f))
                        .border(1.dp, EchoBorder.copy(alpha = 0.3f), RoundedCornerShape(14.dp))
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = "Stream Only • ${track.licenseLabel} (downloads restricted by rights holder)",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = EchoTextSecondary
                    )
                }
            }

            SheetActionTile(
                icon = Icons.Rounded.MoreHoriz,
                title = "More Track Options",
                subtitle = "Favorite, Add to Playlist, or Edit details",
                enabled = true,
                onClick = {
                    onDismiss()
                    onOpenMoreActions()
                }
            )
        }
    }
}

@Composable
private fun DetailMetaRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = EchoTextSecondary,
            modifier = Modifier.width(86.dp)
        )
        Text(
            text = value,
            style = TextStyle(fontFamily = EchoFontFamily, fontFeatureSettings = "tnum"),
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Medium,
            color = EchoTextPrimary,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun SheetActionTile(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(if (enabled) EchoSurfaceVariant.copy(alpha = 0.5f) else EchoSurfaceVariant.copy(alpha = 0.25f))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = title,
            tint = if (enabled) EchoTextPrimary else EchoTextSecondary.copy(alpha = 0.5f),
            modifier = Modifier.size(21.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = if (enabled) EchoTextPrimary else EchoTextSecondary.copy(alpha = 0.6f)
            )
            Text(
                text = subtitle,
                fontSize = 11.5.sp,
                color = EchoTextSecondary.copy(alpha = if (enabled) 0.9f else 0.5f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
