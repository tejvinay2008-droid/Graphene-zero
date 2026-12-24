package com.echo.musicplayer.ui.components

import androidx.compose.foundation.background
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SmartDisplay
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.echo.musicplayer.core.AppResult
import com.echo.musicplayer.di.GrapheneServices
import com.echo.musicplayer.domain.model.PlaybackSource
import com.echo.musicplayer.domain.model.TrackItem
import com.echo.musicplayer.domain.model.toTrackItem
import com.echo.musicplayer.model.Track
import com.echo.musicplayer.music.domain.OnlineTrack
import com.echo.musicplayer.music.domain.ProviderSource
import com.echo.musicplayer.music.download.DownloadHelpers
import com.echo.musicplayer.music.download.DownloadStatus
import com.echo.musicplayer.music.download.findMatchingDownloadRecord
import com.echo.musicplayer.music.download.isTrackDownloaded
import com.echo.musicplayer.music.playback.GRAPHENE_STREAM_SCHEME
import com.echo.musicplayer.music.playback.buildGrapheneStreamUri
import com.echo.musicplayer.music.playback.parseGrapheneStreamUri
import com.echo.musicplayer.music.playback.toPlayableTrack
import com.echo.musicplayer.ui.theme.EchoBorder
import com.echo.musicplayer.ui.theme.EchoSurfaceVariant
import com.echo.musicplayer.ui.theme.EchoTextPrimary
import com.echo.musicplayer.ui.theme.EchoTextSecondary
import com.echo.musicplayer.ui.theme.LocalEchoStrings
import com.echo.musicplayer.ui.theme.getFontFamilyFor
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

/**
 * Focused bottom sheet for essential track actions:
 * - Play / Play Next / Add to Queue (or Remove from Queue)
 * - Video / Audio with Cover toggle
 * - Download Song / Video (with live progress/pause/resume/retry)
 * - Add to Playlist
 * - Toggle Favorite
 */
@Composable
fun MoreOptionsMenu(
    track: Track,
    onDismiss: () -> Unit,
    onPlayNext: () -> Unit,
    onAddToQueue: (() -> Unit)? = null,
    onRemoveFromQueue: (() -> Unit)? = null,
    onRemoveFromHistory: (() -> Unit)? = null,
    onAddToPlaylist: () -> Unit,
    onToggleFavorite: () -> Unit,
    onWatchVideo: (() -> Unit)? = null,
    onAudioWithCover: (() -> Unit)? = null,
    onDeleteDownload: (() -> Unit)? = null,
    onlineTrack: TrackItem? = null,
    showModeSwitchOptions: Boolean = true,
    useActiveToggleDownloadMode: Boolean = false,
    showLosslessOption: Boolean = false
) {
    val s = LocalEchoStrings.current
    val repository = remember { com.echo.musicplayer.data.MusicRepository.instance }
    val allTracks by repository.tracks.collectAsState()
    val favoriteIds by repository.favoriteIds.collectAsState()
    val baseTrack = allTracks.firstOrNull { it.id == track.id } ?: track
    val isLiveFav = remember(favoriteIds, baseTrack) {
        repository.isFavorite(baseTrack) || baseTrack.isFavorite
    }
    val liveTrack = remember(baseTrack, isLiveFav) { baseTrack.copy(isFavorite = isLiveFav) }
    val musicDownloadManager = remember { GrapheneServices.musicDownloadManager }
    val musicDownloads by (musicDownloadManager?.downloads ?: remember { flowOf(emptyList()) })
        .collectAsState(initial = emptyList())
    val domainTrack = remember(onlineTrack, liveTrack) {
        onlineTrack ?: liveTrack.toTrackItem()
    }
    val onlineCandidate = remember(onlineTrack, liveTrack, domainTrack) {
        resolveOnlineTrackForDownload(liveTrack, domainTrack)
    }
    val videoInPlayer by com.echo.musicplayer.settings.EchoPreferencesManager.instance.videoInPlayer.collectAsState()
    val wantVideoDownload = useActiveToggleDownloadMode &&
        videoInPlayer &&
        onlineCandidate?.provider == ProviderSource.YOUTUBE_MUSIC
    val effectiveCandidateId = if (onlineCandidate != null && useActiveToggleDownloadMode) {
        GrapheneServices.activePlaybackController().resolveDownloadTrackIdForPlayerMode(
            onlineCandidate.id,
            preferVideo = wantVideoDownload
        )
    } else {
        onlineCandidate?.id
    }
    val completedRecordsSnapshot = remember(musicDownloads) {
        musicDownloads.filter { it.status == DownloadStatus.COMPLETED }
    }
    val matchedRecord = remember(musicDownloads, onlineCandidate, effectiveCandidateId, liveTrack, domainTrack, useActiveToggleDownloadMode, wantVideoDownload) {
        val expectedId = if (onlineCandidate != null && effectiveCandidateId != null) {
            DownloadHelpers.buildDownloadId(onlineCandidate.provider, effectiveCandidateId)
        } else null
        musicDownloads.firstOrNull { rec ->
            val modeMatches = !useActiveToggleDownloadMode || (rec.audioFormat.isVideo == wantVideoDownload)
            modeMatches && (
                (expectedId != null && rec.downloadId == expectedId) ||
                    (effectiveCandidateId != null && rec.remoteTrackId == effectiveCandidateId) ||
                    (onlineCandidate != null && rec.remoteTrackId == onlineCandidate.id) ||
                    "dl_${rec.downloadId}" == liveTrack.id ||
                    rec.downloadId == domainTrack.id ||
                    (rec.originalTitle.equals(liveTrack.title, ignoreCase = true) &&
                        rec.artist.equals(liveTrack.artist, ignoreCase = true))
                )
        } ?: if (!useActiveToggleDownloadMode) {
            findMatchingDownloadRecord(liveTrack, completedRecordsSnapshot)
        } else null
    }
    val isMarkedDownloaded = if (useActiveToggleDownloadMode) {
        matchedRecord?.status == DownloadStatus.COMPLETED ||
            (isTrackDownloaded(liveTrack, completedRecordsSnapshot) &&
                (matchedRecord != null ||
                    liveTrack.mimeType.startsWith("video/", ignoreCase = true) == wantVideoDownload ||
                    onlineCandidate == null))
    } else {
        matchedRecord?.status == DownloadStatus.COMPLETED ||
            isTrackDownloaded(liveTrack, completedRecordsSnapshot)
    }
    val canShowDownloadOption = musicDownloadManager != null &&
        (onlineCandidate != null || isMarkedDownloaded || matchedRecord != null)
    val actionScope = rememberCoroutineScope()
    var pendingDownloadTarget by remember(liveTrack.id) { mutableStateOf<OnlineTrack?>(null) }

    fun triggerDownload(target: OnlineTrack) {
        val mgr = musicDownloadManager ?: return
        val prefs = com.echo.musicplayer.settings.EchoPreferencesManager.instance
        if (prefs.downloadFolderTreeUri.value.isBlank() && !prefs.hasPromptedDownloadFolder.value) {
            pendingDownloadTarget = target
        } else {
            onDismiss()
            GrapheneServices.uiPlaybackScope.launch {
                val res = mgr.enqueueDownload(target)
                if (res is AppResult.Error) {
                    com.echo.musicplayer.platform.PlatformStorage.showToast(res.error.userMessage)
                } else {
                    com.echo.musicplayer.platform.PlatformStorage.showToast("Downloading \"${target.title}\"")
                }
            }
        }
    }

    MobileBottomSheet(
        onDismiss = onDismiss,
        maxHeightFraction = 0.70f
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
        ) {
            // Track Preview Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                MusicArtwork(
                    track = liveTrack,
                    modifier = Modifier.size(54.dp),
                    cornerRadius = 12.dp
                )

                Spacer(modifier = Modifier.width(14.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.title,
                        fontFamily = getFontFamilyFor(track.title),
                        fontSize = 17.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = EchoTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    val trackSub = "${track.artist} • ${track.durationFormatted} • ${track.audioFormat}"
                    Text(
                        text = trackSub,
                        fontFamily = getFontFamilyFor(trackSub),
                        fontSize = 13.sp,
                        color = EchoTextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            HorizontalDivider(color = EchoBorder.copy(alpha = 0.35f), thickness = 1.dp)
            Spacer(modifier = Modifier.height(8.dp))

            // 1. Play / Play Next
            MenuActionRow(
                icon = Icons.Rounded.PlayArrow,
                title = s.playNext,
                subtitle = s.playNextSub,
                onClick = {
                    onPlayNext()
                    onDismiss()
                }
            )

            // 2. Add to Queue / Remove from Queue
            if (onAddToQueue != null) {
                MenuActionRow(
                    icon = Icons.AutoMirrored.Rounded.PlaylistAdd,
                    title = "Add to Queue",
                    subtitle = "Append to the end of the active queue",
                    onClick = {
                        onAddToQueue()
                        onDismiss()
                    }
                )
            } else if (onRemoveFromQueue == null) {
                MenuActionRow(
                    icon = Icons.AutoMirrored.Rounded.PlaylistAdd,
                    title = "Add to Queue",
                    subtitle = "Append to the end of the active queue",
                    onClick = {
                        GrapheneServices.activePlaybackController().addToQueue(domainTrack.toPlayableTrack())
                        com.echo.musicplayer.platform.PlatformStorage.showToast("Added \"${track.title}\" to queue")
                        onDismiss()
                    }
                )
            }

            if (onRemoveFromQueue != null) {
                MenuActionRow(
                    icon = Icons.Rounded.Close,
                    title = "Remove from Queue",
                    subtitle = "Drop this track from the active queue",
                    onClick = {
                        onRemoveFromQueue()
                        onDismiss()
                    }
                )
            }

            if (onRemoveFromHistory != null) {
                MenuActionRow(
                    icon = Icons.Rounded.DeleteOutline,
                    title = "Remove from History",
                    subtitle = "Remove this track from listening history",
                    onClick = {
                        onRemoveFromHistory()
                        onDismiss()
                    }
                )
            }

            // 3. Video / Audio with Cover Mode Toggle (hidden inside Player options where top AUDIO|VIDEO pill handles switching)
            val canSwitchMode = showModeSwitchOptions &&
                ((onlineCandidate != null && onlineCandidate.isFullTrackStreamAllowed) ||
                    domainTrack.playbackSource != PlaybackSource.LOCAL)
            if (canSwitchMode) {
                val baseModeItem = onlineCandidate?.toTrackItem() ?: domainTrack
                MenuActionRow(
                    icon = Icons.Rounded.SmartDisplay,
                    title = "Video",
                    subtitle = "Play in rectangular video mode",
                    hintBadge = "Video",
                    onClick = {
                        com.echo.musicplayer.settings.EchoPreferencesManager.instance.setVideoInPlayer(true)
                        val effectiveItem = onlineCandidate?.copy(isVideo = true)?.toTrackItem() ?: baseModeItem
                        val videoUri = onlineCandidate?.let {
                            buildGrapheneStreamUri(
                                provider = it.provider,
                                trackId = it.id,
                                preferVideo = true
                            )
                        } ?: effectiveItem.playableUri
                        val videoItem = effectiveItem.copy(
                            mimeType = "video/mp4",
                            contentUri = videoUri,
                            streamUrl = if (effectiveItem.playbackSource == PlaybackSource.AUTHORIZED_ONLINE) videoUri else ""
                        )
                        GrapheneServices.activePlaybackController().switchVideoMode(
                            track = videoItem,
                            enableVideo = true,
                            preserveCurrentPosition = true
                        )
                        onDismiss()
                        onWatchVideo?.invoke()
                    }
                )

                MenuActionRow(
                    icon = Icons.Rounded.MusicNote,
                    title = "Audio with Cover",
                    subtitle = "Switch to audio mode with album cover",
                    hintBadge = "Cover",
                    onClick = {
                        com.echo.musicplayer.settings.EchoPreferencesManager.instance.setVideoInPlayer(false)
                        val audioUri = onlineCandidate?.let {
                            "$GRAPHENE_STREAM_SCHEME${it.provider.name}/${it.id}?video=0"
                        } ?: baseModeItem.playableUri
                        val audioItem = baseModeItem.copy(
                            mimeType = "audio/*",
                            contentUri = audioUri,
                            streamUrl = if (baseModeItem.playbackSource == PlaybackSource.AUTHORIZED_ONLINE) audioUri else ""
                        )
                        val controller = GrapheneServices.activePlaybackController()
                        controller.switchVideoMode(
                            track = audioItem,
                            enableVideo = false,
                            preserveCurrentPosition = true
                        )
                        onDismiss()
                        (onAudioWithCover ?: onWatchVideo)?.invoke()
                    }
                )
            }

            // 4. Download Song / Video (SAF / Downloads)
            if (canShowDownloadOption && musicDownloadManager != null) {
                val record = matchedRecord
                when {
                    record?.status == DownloadStatus.QUEUED -> {
                        MenuActionRow(
                            icon = Icons.Rounded.HourglassTop,
                            title = "Queued for Download",
                            subtitle = "Waiting in download queue • Tap to cancel",
                            hintBadge = "Cancel",
                            onClick = {
                                actionScope.launch { musicDownloadManager.cancelDownload(record.downloadId) }
                            }
                        )
                    }

                    record?.status == DownloadStatus.DOWNLOADING -> {
                        val pct = record.progressPercent
                        val speedSuffix = record.formattedSpeed.takeIf { it.isNotBlank() }?.let { " • $it" }.orEmpty()
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp.sdp))
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                        onClick = {
                                            actionScope.launch { musicDownloadManager.pauseDownload(record.downloadId) }
                                        }
                                    )
                                    .padding(horizontal = 10.dp.sdp, vertical = 10.dp.sdp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(42.dp.sdp)
                                        .clip(RoundedCornerShape(12.dp.sdp))
                                        .background(EchoSurfaceVariant),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp.sdp),
                                        strokeWidth = 2.dp.sdp,
                                        color = EchoTextPrimary
                                    )
                                }
                                Spacer(modifier = Modifier.width(14.dp.sdp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Downloading...",
                                            fontSize = 15.sp.ssp,
                                            fontWeight = FontWeight.Bold,
                                            color = EchoTextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "$pct%",
                                            fontSize = 10.sp.ssp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = EchoTextSecondary,
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(6.dp.sdp))
                                                .background(EchoSurfaceVariant)
                                                .padding(horizontal = 6.dp.sdp, vertical = 2.dp.sdp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(2.dp.sdp))
                                    Text(
                                        text = "Saving offline$speedSuffix • Tap to pause",
                                        fontSize = 12.sp.ssp,
                                        color = EchoTextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            LinearProgressIndicator(
                                progress = { (pct / 100f).coerceIn(0f, 1f) },
                                color = EchoTextPrimary,
                                trackColor = EchoSurfaceVariant,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp.sdp)
                                    .padding(bottom = 6.dp.sdp)
                                    .height(3.dp.sdp)
                                    .clip(RoundedCornerShape(2.dp.sdp))
                            )
                        }
                    }

                    record?.status == DownloadStatus.PAUSED -> {
                        MenuActionRow(
                            icon = Icons.Rounded.PlayArrow,
                            title = "Download Paused",
                            subtitle = "Resume download • Tap to continue",
                            hintBadge = "Resume",
                            onClick = {
                                GrapheneServices.uiPlaybackScope.launch {
                                    val res = musicDownloadManager.resumeDownload(record.downloadId)
                                    if (res is AppResult.Error) {
                                        com.echo.musicplayer.platform.PlatformStorage.showToast(res.error.userMessage)
                                    }
                                }
                            }
                        )
                    }

                    record?.status == DownloadStatus.COMPLETED || isMarkedDownloaded -> {
                        MenuActionRow(
                            icon = Icons.Rounded.DeleteOutline,
                            title = "Delete from Downloads",
                            subtitle = "Delete file from storage, Songs & Download playlist",
                            hintBadge = "Delete",
                            iconTint = Color(0xFFFF8A80),
                            titleColor = Color(0xFFFF8A80),
                            onClick = {
                                onDismiss()
                                if (onDeleteDownload != null) {
                                    onDeleteDownload()
                                } else {
                                    val completedSnapshot = musicDownloads.filter { it.status == DownloadStatus.COMPLETED }
                                    GrapheneServices.uiPlaybackScope.launch {
                                        com.echo.musicplayer.music.download.deleteDownloadedTrack(
                                            track = liveTrack,
                                            completedRecords = completedSnapshot,
                                            downloadManager = musicDownloadManager,
                                            repository = repository
                                        )
                                        com.echo.musicplayer.platform.PlatformStorage.showToast("Deleted \"${liveTrack.title}\"")
                                    }
                                }
                            }
                        )
                    }

                    record?.status == DownloadStatus.FAILED -> {
                        MenuActionRow(
                            icon = Icons.Rounded.Refresh,
                            title = "Download Failed",
                            subtitle = "${record.errorMessage ?: "Network error"} • Tap to retry",
                            hintBadge = "Retry",
                            onClick = {
                                GrapheneServices.uiPlaybackScope.launch {
                                    val res = musicDownloadManager.retryDownload(record.downloadId)
                                    if (res is AppResult.Error) {
                                        com.echo.musicplayer.platform.PlatformStorage.showToast(res.error.userMessage)
                                    }
                                }
                            }
                        )
                    }

                    onlineCandidate != null -> {
                        val prefs = com.echo.musicplayer.settings.EchoPreferencesManager.instance
                        val folderHint = prefs.downloadFolderLabel.collectAsState().value
                        if (useActiveToggleDownloadMode) {
                            val dlTitle = if (wantVideoDownload) "Download Video" else "Download Song"
                            val dlSub = if (wantVideoDownload) {
                                "Save video (MP4 / MKV) to $folderHint"
                            } else {
                                "Save audio (MP3) to $folderHint"
                            }
                            val dlBadge = if (wantVideoDownload) "MP4 / MKV" else "MP3"
                            val resolvedTargetId = effectiveCandidateId ?: onlineCandidate.id
                            MenuActionRow(
                                icon = Icons.Rounded.Download,
                                title = dlTitle,
                                subtitle = dlSub,
                                hintBadge = dlBadge,
                                onClick = {
                                    triggerDownload(
                                        onlineCandidate.copy(
                                            id = resolvedTargetId,
                                            isVideo = wantVideoDownload
                                        )
                                    )
                                }
                            )
                        } else {
                            MenuActionRow(
                                icon = Icons.Rounded.Download,
                                title = "Download Song (MP3)",
                                subtitle = "Save offline to $folderHint",
                                onClick = {
                                    triggerDownload(onlineCandidate.copy(isVideo = false))
                                }
                            )
                            if (onlineCandidate.provider == ProviderSource.YOUTUBE_MUSIC) {
                                MenuActionRow(
                                    icon = Icons.Rounded.Download,
                                    title = "Download Video (MP4 / MKV)",
                                    subtitle = "Save video song to $folderHint",
                                    onClick = {
                                        triggerDownload(onlineCandidate.copy(isVideo = true))
                                    }
                                )
                            }
                        }
                    }
                }
            }

            // 4B. Lossless Audio Engine Toggle (shown in Player Three Dots menu)
            if (showLosslessOption) {
                val prefs = com.echo.musicplayer.settings.EchoPreferencesManager.instance
                val losslessEnabled by prefs.losslessAudioEnabled.collectAsState()
                val losslessInteraction = remember { MutableInteractionSource() }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp.sdp))
                        .clickable(
                            interactionSource = losslessInteraction,
                            indication = null,
                            onClick = {
                                val next = !losslessEnabled
                                prefs.setLosslessAudioEnabled(next)
                                com.echo.musicplayer.platform.PlatformStorage.showToast(
                                    if (next) "Lossless Audio Enabled" else "Lossless Audio Disabled"
                                )
                            }
                        )
                        .padding(horizontal = 10.dp.sdp, vertical = 10.dp.sdp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp.sdp)
                            .clip(RoundedCornerShape(12.dp.sdp))
                            .background(EchoSurfaceVariant),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.HighQuality,
                            contentDescription = "Lossless Audio",
                            tint = if (losslessEnabled) Color.White else EchoTextSecondary,
                            modifier = Modifier.size(22.dp.sdp)
                        )
                    }

                    Spacer(modifier = Modifier.width(14.dp.sdp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Lossless Audio",
                            fontSize = 15.sp.ssp,
                            fontWeight = FontWeight.Bold,
                            color = EchoTextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(2.dp.sdp))
                        Text(
                            text = if (losslessEnabled) "On • 24-bit / High Bitrate" else "Off",
                            fontSize = 12.sp.ssp,
                            color = EchoTextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Spacer(modifier = Modifier.width(8.dp.sdp))

                    Switch(
                        checked = losslessEnabled,
                        onCheckedChange = { next ->
                            prefs.setLosslessAudioEnabled(next)
                            com.echo.musicplayer.platform.PlatformStorage.showToast(
                                if (next) "Lossless Audio Enabled" else "Lossless Audio Disabled"
                            )
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color(0xFF2D2328),
                            checkedTrackColor = Color.White,
                            uncheckedThumbColor = Color(0xFFADA5A9),
                            uncheckedTrackColor = EchoSurfaceVariant,
                            uncheckedBorderColor = EchoBorder
                        )
                    )
                }
            }

            // 5. Add to Playlist
            MenuActionRow(
                icon = Icons.AutoMirrored.Rounded.PlaylistAdd,
                title = s.addToPlaylist,
                subtitle = s.addToPlaylistSub,
                onClick = {
                    onAddToPlaylist()
                }
            )

            // 6. Toggle Favorite
            MenuActionRow(
                icon = if (liveTrack.isFavorite) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                title = if (liveTrack.isFavorite) s.removeFromLikedSongs else s.addToLikedSongs,
                subtitle = if (liveTrack.isFavorite) s.inFavoriteCollection else s.saveToFavorites,
                onClick = {
                    repository.ensureKnownTrack(liveTrack)
                    onToggleFavorite()
                    onDismiss()
                }
            )

            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    pendingDownloadTarget?.let { target ->
        com.echo.musicplayer.music.ui.downloads.DownloadDestinationPromptDialog(
            trackTitle = target.title,
            isVideo = target.isVideo,
            onProceedWithDownload = {
                val mgr = musicDownloadManager ?: return@DownloadDestinationPromptDialog
                pendingDownloadTarget = null
                onDismiss()
                GrapheneServices.uiPlaybackScope.launch {
                    val res = mgr.enqueueDownload(target)
                    if (res is AppResult.Error) {
                        com.echo.musicplayer.platform.PlatformStorage.showToast(res.error.userMessage)
                    } else {
                        com.echo.musicplayer.platform.PlatformStorage.showToast("Downloading \"${target.title}\"")
                    }
                }
            },
            onDismiss = { pendingDownloadTarget = null }
        )
    }
}

@Composable
private fun MenuActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    hintBadge: String? = null,
    iconTint: Color = EchoTextPrimary,
    titleColor: Color = EchoTextPrimary,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp.sdp))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 10.dp.sdp, vertical = 10.dp.sdp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(42.dp.sdp)
                .clip(RoundedCornerShape(12.dp.sdp))
                .background(EchoSurfaceVariant),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(22.dp.sdp)
            )
        }

        Spacer(modifier = Modifier.width(14.dp.sdp))

        Column(modifier = Modifier.weight(1f)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    fontSize = 15.sp.ssp,
                    fontWeight = FontWeight.Bold,
                    color = titleColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (!hintBadge.isNullOrBlank()) {
                    Spacer(modifier = Modifier.width(8.dp.sdp))
                    Text(
                        text = hintBadge,
                        fontSize = 10.sp.ssp,
                        fontWeight = FontWeight.SemiBold,
                        color = EchoTextSecondary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp.sdp))
                            .background(EchoSurfaceVariant)
                            .padding(horizontal = 6.dp.sdp, vertical = 2.dp.sdp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(2.dp.sdp))
            Text(
                text = subtitle,
                fontSize = 12.sp.ssp,
                color = EchoTextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

internal fun resolveOnlineTrackForDownload(
    liveTrack: Track,
    domainTrack: TrackItem
): OnlineTrack? {
    val parsedStream = parseGrapheneStreamUri(liveTrack.contentUri)
        ?: parseGrapheneStreamUri(domainTrack.contentUri)
        ?: parseGrapheneStreamUri(domainTrack.streamUrl)
    if (parsedStream != null) {
        val (provider, rawId) = parsedStream
        return OnlineTrack(
            id = rawId,
            provider = provider,
            title = liveTrack.title.ifBlank { domainTrack.title },
            artistName = liveTrack.artist.ifBlank { domainTrack.artist },
            albumName = liveTrack.album.ifBlank { domainTrack.album }.ifBlank { null },
            artworkUrl = liveTrack.artworkUri.ifBlank { domainTrack.artworkUrl }.ifBlank { null },
            durationMs = (liveTrack.durationSeconds.toLong() * 1000L).coerceAtLeast(domainTrack.durationMs),
            isFullTrackStreamAllowed = true,
            streamUrl = domainTrack.contentUri.ifBlank { liveTrack.contentUri },
            isDownloadAuthorized = true,
            downloadUrl = domainTrack.streamUrl.ifBlank { domainTrack.contentUri }
        )
    }

    val ytId = when {
        liveTrack.id.startsWith("yt_") -> liveTrack.id.removePrefix("yt_").trim()
        domainTrack.id.startsWith("yt_") -> domainTrack.id.removePrefix("yt_").trim()
        liveTrack.id.startsWith("dl_youtube_music:") -> liveTrack.id.removePrefix("dl_youtube_music:").trim()
        liveTrack.id.startsWith("dl_youtube_music_") -> liveTrack.id.removePrefix("dl_youtube_music_").trim()
        liveTrack.id.startsWith("youtube_music:") -> liveTrack.id.removePrefix("youtube_music:").trim()
        domainTrack.id.startsWith("youtube_music:") -> domainTrack.id.removePrefix("youtube_music:").trim()
        domainTrack.legacyTrackId?.startsWith("yt_") == true -> domainTrack.legacyTrackId.removePrefix("yt_").trim()
        else -> ""
    }
    if (ytId.isNotBlank()) {
        val streamUri = "graphene-stream://YOUTUBE_MUSIC/$ytId"
        return OnlineTrack(
            id = ytId,
            provider = ProviderSource.YOUTUBE_MUSIC,
            title = liveTrack.title.ifBlank { domainTrack.title },
            artistName = liveTrack.artist.ifBlank { domainTrack.artist },
            albumName = liveTrack.album.ifBlank { domainTrack.album }.ifBlank { null },
            artworkUrl = liveTrack.artworkUri.ifBlank { domainTrack.artworkUrl }.ifBlank { null },
            durationMs = (liveTrack.durationSeconds.toLong() * 1000L).coerceAtLeast(domainTrack.durationMs),
            isFullTrackStreamAllowed = true,
            streamUrl = streamUri,
            isDownloadAuthorized = true,
            downloadUrl = streamUri
        )
    }

    val httpSource = listOf(domainTrack.streamUrl, domainTrack.contentUri, liveTrack.contentUri)
        .firstOrNull { it.startsWith("http://") || it.startsWith("https://") }
        ?: return null
    val colonIdx = domainTrack.id.indexOf(':')
    val parsedProvider = if (colonIdx > 0) {
        runCatching { ProviderSource.valueOf(domainTrack.id.substring(0, colonIdx).uppercase()) }.getOrNull()
    } else null
    val provider = parsedProvider ?: ProviderSource.AUDIUS
    val rawId = if (parsedProvider != null) {
        domainTrack.id.substring(colonIdx + 1).ifBlank { domainTrack.id }
    } else {
        domainTrack.id
    }
    return OnlineTrack(
        id = rawId,
        provider = provider,
        title = liveTrack.title.ifBlank { domainTrack.title },
        artistName = liveTrack.artist.ifBlank { domainTrack.artist },
        albumName = liveTrack.album.ifBlank { domainTrack.album }.ifBlank { null },
        artworkUrl = liveTrack.artworkUri.ifBlank { domainTrack.artworkUrl }.ifBlank { null },
        durationMs = (liveTrack.durationSeconds.toLong() * 1000L).coerceAtLeast(domainTrack.durationMs),
        isFullTrackStreamAllowed = true,
        streamUrl = httpSource,
        isDownloadAuthorized = true,
        downloadUrl = httpSource
    )
}
