package com.echo.musicplayer.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.echo.musicplayer.lyrics.repository.LyricsRepository
import com.echo.musicplayer.di.GrapheneBuildConfig
import com.echo.musicplayer.di.GrapheneServices
import com.echo.musicplayer.music.domain.AppUpdateBridge
import com.echo.musicplayer.music.domain.AppUpdateUiState
import com.echo.musicplayer.music.domain.PlaylistImportResult
import com.echo.musicplayer.music.domain.PlaylistImportSource
import com.echo.musicplayer.music.domain.ProviderCapabilityStatus
import com.echo.musicplayer.music.domain.ProviderErrorCategory
import com.echo.musicplayer.music.domain.ProviderHealthStatus
import com.echo.musicplayer.platform.BackupActionResult
import com.echo.musicplayer.platform.formatBackupTimestamp
import com.echo.musicplayer.platform.rememberBackupUiBridge
import com.echo.musicplayer.settings.AppLanguage
import com.echo.musicplayer.settings.AutoBackupInterval
import kotlinx.coroutines.launch
import com.echo.musicplayer.settings.EchoPreferencesManager
import com.echo.musicplayer.settings.PlayerStyleMode
import com.echo.musicplayer.settings.SleepTimerDefault
import com.echo.musicplayer.settings.ThemeMode
import com.echo.musicplayer.ui.components.AppThemeCustomizationSelector
import com.echo.musicplayer.ui.components.GridMeshBackground
import com.echo.musicplayer.ui.components.GrapheneLoadingAnimation
import com.echo.musicplayer.ui.components.LocalEchoAdaptiveMetrics
import com.echo.musicplayer.ui.components.LocalGrapheneWindowInfo
import com.echo.musicplayer.ui.components.PlayerCustomizationSelector
import com.echo.musicplayer.ui.components.SearchIconPositionSelector
import com.echo.musicplayer.ui.components.echoHorizontalCutoutPadding
import com.echo.musicplayer.ui.components.sdp
import com.echo.musicplayer.ui.components.ssp
import com.echo.musicplayer.ui.theme.EchoBackground
import com.echo.musicplayer.ui.theme.EchoBorder
import com.echo.musicplayer.ui.theme.ex
import com.echo.musicplayer.ui.theme.EchoSurface
import com.echo.musicplayer.ui.theme.EchoSurfaceVariant
import com.echo.musicplayer.ui.theme.EchoTextMuted
import com.echo.musicplayer.ui.theme.EchoTextPrimary
import com.echo.musicplayer.ui.theme.EchoTextSecondary
import com.echo.musicplayer.ui.theme.LocalAppGlassSurface
import com.echo.musicplayer.ui.theme.LocalEchoStrings
import com.echo.musicplayer.ui.theme.echoScreenBackgroundColor

/**
 * Settings Screen matching Phase 8 requirements:
 * 1. Appearance (Theme preferences, Grid overlay texture, High contrast)
 * 2. Playback (Default shuffle, Repeat mode, Gapless playback, ReplayGain normalization, Sleep timer default)
 * 3. Music Library (Rescan library button, Filter short tracks, Scan hidden folders, Excluded folders, Library stats)
 * 4. AI Helper (Auto-enrich on scan, Auto-apply high confidence, Refresh artwork, Wi-Fi only policy)
 * 5. Storage (Cached artwork info, Cached lyrics info, Cached metadata info, Clear cache actions)
 * 6. About ECHO (App version, Open-source acknowledgements, Licenses dialog, Offline-first badge)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onRescanClick: () -> Unit = {},
    onOpenDownloads: () -> Unit = {},
    onOpenTasteOnboarding: () -> Unit = {},
    isMenuOpen: Boolean = false,
    onToggleMenu: () -> Unit = {},
    showBackgroundGrid: Boolean = false,
    modifier: Modifier = Modifier
) {
    val s = LocalEchoStrings.current
    val prefs = remember { EchoPreferencesManager.instance }
    val lyricsRepo = remember { LyricsRepository.instance }
    val repository = remember { com.echo.musicplayer.data.MusicRepository.instance }
    val tracks by repository.tracks.collectAsState()
    val isScannedLibrary by repository.isScannedLibrary.collectAsState()

    // Appearance State
    val themeMode by prefs.themeMode.collectAsState()
    val showGridOverlay by prefs.showGridOverlay.collectAsState()
    val highContrastText by prefs.highContrastText.collectAsState()
    val playerStyleMode by prefs.playerStyleMode.collectAsState()
    val appStyleMode by prefs.appStyleMode.collectAsState()
    val searchIconPosition by prefs.searchIconPosition.collectAsState()

    // Playback State
    val defaultShuffle by prefs.defaultShuffle.collectAsState()
    val defaultRepeatMode by prefs.defaultRepeatMode.collectAsState()
    val gaplessPlayback by prefs.gaplessPlayback.collectAsState()
    val replayGain by prefs.replayGainNormalization.collectAsState()
    val sleepTimerDefault by prefs.sleepTimerDefault.collectAsState()
    val playbackSpeed by prefs.playbackSpeed.collectAsState()
    val pauseOnAudioFocusLoss by prefs.pauseOnAudioFocusLoss.collectAsState()
    val loudnessBoostMb by prefs.loudnessBoostMb.collectAsState()
    val keepScreenOn by prefs.keepScreenOn.collectAsState()
    val videoInPlayer by prefs.videoInPlayer.collectAsState()
    val losslessAudioEnabled by prefs.losslessAudioEnabled.collectAsState()
    val eightDAudioEnabled by prefs.eightDAudioEnabled.collectAsState()
    val downloadFolderTreeUri by prefs.downloadFolderTreeUri.collectAsState()
    val downloadFolderLabel by prefs.downloadFolderLabel.collectAsState()
    var downloadFolderError by remember { mutableStateOf<String?>(null) }

    // Backup & Auto-Save State
    val backupFolderTreeUri by prefs.backupFolderTreeUri.collectAsState()
    val backupFolderLabel by prefs.backupFolderLabel.collectAsState()
    val autoBackupEnabled by prefs.autoBackupEnabled.collectAsState()
    val autoBackupInterval by prefs.autoBackupInterval.collectAsState()
    val lastBackupTimestampMs by prefs.lastBackupTimestampMs.collectAsState()
    var isBackupBusy by remember { mutableStateOf(false) }
    var backupStatusFeedback by remember { mutableStateOf<BackupActionResult?>(null) }
    val backupBridge = rememberBackupUiBridge { result ->
        isBackupBusy = false
        backupStatusFeedback = result.takeIf { it.message.isNotBlank() }
    }

    LaunchedEffect(Unit) {
        prefs.refreshCacheStats()
    }

    // Library State
    val filterShortTracks by prefs.filterShortTracks.collectAsState()
    val scanHiddenFolders by prefs.scanHiddenFolders.collectAsState()
    val excludedFolders by prefs.excludedFolders.collectAsState()

    // AI Helper State
    val aiAutoEnrich by prefs.aiAutoEnrichOnScan.collectAsState()
    val aiAutoApply by prefs.aiAutoApplyHighConfidence.collectAsState()
    val networkWifiOnly by prefs.networkWifiOnly.collectAsState()

    // Storage State
    val cachedArtworkSizeMb by prefs.cachedArtworkSizeMb.collectAsState()
    val cachedArtworkCount by prefs.cachedArtworkCount.collectAsState()
    val cachedLyricsCount by prefs.cachedLyricsCount.collectAsState()
    val cachedMetadataCount by prefs.cachedMetadataCount.collectAsState()
    val musicDownloadMgr = remember { com.echo.musicplayer.di.GrapheneServices.musicDownloadManager }
    val allDownloads by (musicDownloadMgr?.downloads ?: remember { kotlinx.coroutines.flow.flowOf(emptyList()) })
        .collectAsState(initial = emptyList())
    val activeDownloadCount = allDownloads.count {
        it.status == com.echo.musicplayer.music.download.DownloadStatus.QUEUED ||
            it.status == com.echo.musicplayer.music.download.DownloadStatus.DOWNLOADING ||
            it.status == com.echo.musicplayer.music.download.DownloadStatus.PAUSED
    }
    val completedDownloadCount = allDownloads.count {
        it.status == com.echo.musicplayer.music.download.DownloadStatus.COMPLETED
    }

    // Language & Text State
    val appLanguage by prefs.appLanguage.collectAsState()
    val preserveOriginalTitles by prefs.preserveOriginalTitles.collectAsState()
    val preserveOriginalArtists by prefs.preserveOriginalArtists.collectAsState()
    val originalLyricsDisplay by prefs.originalLyricsDisplay.collectAsState()
    val transliterationDisplay by prefs.transliterationDisplay.collectAsState()
    val rtlTextSupport by prefs.rtlTextSupport.collectAsState()

    // Provider Diagnostics State (visible only in Developer builds)
    val isDeveloperBuild by GrapheneBuildConfig.isDeveloperBuildFlow.collectAsState()
    val providerHealthNotifications by prefs.providerHealthNotificationsEnabled.collectAsState()
    val publicRepoUpdatesEnabled by prefs.publicRepoUpdateCheckEnabled.collectAsState()
    val servicesReady by GrapheneServices.servicesReady.collectAsState()
    val diagnosticsBridge = remember(servicesReady) { GrapheneServices.providerDiagnosticsBridge }
    val providerStatuses by (diagnosticsBridge?.providerStatuses
        ?: remember { kotlinx.coroutines.flow.MutableStateFlow<List<ProviderCapabilityStatus>>(emptyList()) })
        .collectAsState()
    val appUpdateBridge: AppUpdateBridge? = remember(servicesReady) { GrapheneServices.appUpdateBridge }
    val updateUiState by (appUpdateBridge?.updateState
        ?: remember { kotlinx.coroutines.flow.MutableStateFlow<AppUpdateUiState>(AppUpdateUiState.Idle) })
        .collectAsState()
    val savedManifestUrl by prefs.updateManifestUrl.collectAsState()
    var manifestUrlInput by remember(savedManifestUrl) { mutableStateOf(savedManifestUrl) }
    val diagnosticLogs by (diagnosticsBridge?.diagnosticLogs
        ?: remember { kotlinx.coroutines.flow.MutableStateFlow<List<com.echo.musicplayer.music.domain.ProviderDiagnosticLogEntry>>(emptyList()) })
        .collectAsState()
    val isRunningDiagnostics by (diagnosticsBridge?.isRunningDiagnostics
        ?: remember { kotlinx.coroutines.flow.MutableStateFlow(false) })
        .collectAsState()
    val lastDiagnosticRunMs by (diagnosticsBridge?.lastDiagnosticRunMs
        ?: remember { kotlinx.coroutines.flow.MutableStateFlow(0L) })
        .collectAsState()
    val publicNotices by (diagnosticsBridge?.publicNotices
        ?: remember { kotlinx.coroutines.flow.MutableStateFlow<List<com.echo.musicplayer.music.domain.PublicProviderReleaseNotice>>(emptyList()) })
        .collectAsState()
    val isCheckingPublicNotices by (diagnosticsBridge?.isCheckingPublicNotices
        ?: remember { kotlinx.coroutines.flow.MutableStateFlow(false) })
        .collectAsState()
    val clipboardManager = LocalClipboardManager.current

    var showLanguageDialog by remember { mutableStateOf(false) }
    var releaseNotesDialogAvailability by remember { mutableStateOf<com.echo.musicplayer.music.domain.UpdateAvailability?>(null) }
    var showLicensesDialog by remember { mutableStateOf(false) }
    var showAddFolderDialog by remember { mutableStateOf(false) }
    var showImportPlaylistDialog by remember { mutableStateOf(false) }
    var showProviderDiagnosticsDialog by remember { mutableStateOf(false) }
    var pendingConfirmTitle by remember { mutableStateOf<String?>(null) }
    var pendingConfirmMessage by remember { mutableStateOf<String?>(null) }
    var pendingConfirmAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    val settingsScope = rememberCoroutineScope()
    val playlistImporter = remember(servicesReady) { GrapheneServices.playlistImporter }

    val adaptive = LocalEchoAdaptiveMetrics.current
    val navBottomPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(echoScreenBackgroundColor())
    ) {
        if (showBackgroundGrid) {
            GridMeshBackground(modifier = Modifier.fillMaxSize())
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .echoHorizontalCutoutPadding(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Space reserved for the top expanding header
            Spacer(modifier = Modifier.statusBarsPadding().height(76.dp.sdp))

        val extraBottomBar = com.echo.musicplayer.ui.components.LocalEchoBottomBarPadding.current
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = adaptive.horizontalPadding),
            horizontalAlignment = Alignment.CenterHorizontally,
            contentPadding = PaddingValues(top = 4.dp.sdp, bottom = maxOf(84.dp.sdp, extraBottomBar) + navBottomPadding)
        ) {
            // ==========================================
            // 1. APPEARANCE
            // ==========================================
            item(key = "sec_appearance", contentType = "settings_card") {
                Spacer(modifier = Modifier.height(8.dp))
                SettingsCardContainer(
                    title = s.secAppearance,
                    icon = Icons.Rounded.Palette
                ) {
                    Text(
                        text = s.themeLabel,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = EchoTextPrimary
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ThemeMode.values().forEach { mode ->
                            val isSelected = themeMode == mode
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (isSelected) EchoSurfaceVariant else EchoSurface.copy(alpha = 0.6f))
                                    .border(
                                        1.dp,
                                        if (isSelected) EchoTextPrimary.copy(alpha = 0.5f) else EchoBorder,
                                        RoundedCornerShape(10.dp)
                                    )
                                    .clickable { prefs.setThemeMode(mode) }
                                    .padding(vertical = 8.dp, horizontal = 6.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = when (mode) {
                                        ThemeMode.DARK_MESH -> s.themeDarkMesh
                                        ThemeMode.LIGHT_MODE -> s.themeLight
                                        ThemeMode.AMOLED_BLACK -> s.themeAmoled
                                    },
                                    fontSize = 11.5.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isSelected) EchoTextPrimary else EchoTextSecondary
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    SettingsToggleRow(
                        label = s.highContrastText,
                        subtitle = s.highContrastTextSub,
                        checked = highContrastText,
                        onCheckedChange = { prefs.toggleHighContrastText() }
                    )
                }
            }

            // ==========================================
            // 1B. CUSTOMIZATION (BACKGROUND GRID & PLAYER PAGE STYLE)
            // ==========================================
            item(key = "sec_customization", contentType = "settings_card") {
                Spacer(modifier = Modifier.height(8.dp))
                SettingsCardContainer(
                    title = "Customization",
                    icon = Icons.Rounded.AutoAwesome
                ) {
                    SettingsToggleRow(
                        label = "Background Grid Lines",
                        subtitle = "Show or completely hide the grid on grid-enabled pages",
                        checked = showGridOverlay,
                        onCheckedChange = { prefs.toggleBackgroundGrid() }
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    Text(
                        text = "Player Page Customization",
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = EchoTextPrimary
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "Preview and select the Now Playing background style",
                        fontSize = 11.5.sp,
                        color = EchoTextSecondary
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    PlayerCustomizationSelector(
                        selectedMode = playerStyleMode,
                        onSelectMode = { prefs.setPlayerStyleMode(it) }
                    )
                }

                Spacer(modifier = Modifier.height(10.dp.sdp))

                SettingsCardContainer(
                    title = "App Theme",
                    icon = Icons.Rounded.Palette
                ) {
                    Text(
                        text = "App Theme Style",
                        fontSize = 13.5.sp.ssp,
                        fontWeight = FontWeight.Bold,
                        color = EchoTextPrimary
                    )
                    Spacer(modifier = Modifier.height(2.dp.sdp))
                    Text(
                        text = "Preview and select the app-wide theme backdrop and glass finish",
                        fontSize = 11.5.sp.ssp,
                        color = EchoTextSecondary
                    )
                    Spacer(modifier = Modifier.height(10.dp.sdp))
                    AppThemeCustomizationSelector(
                        selectedMode = appStyleMode,
                        onSelectMode = { prefs.setAppStyleMode(it) }
                    )
                }

                Spacer(modifier = Modifier.height(10.dp.sdp))

                SettingsCardContainer(
                    title = "Search Icon Position",
                    icon = Icons.Rounded.Search
                ) {
                    Text(
                        text = "Search Bar Placement",
                        fontSize = 13.5.sp.ssp,
                        fontWeight = FontWeight.Bold,
                        color = EchoTextPrimary
                    )
                    Spacer(modifier = Modifier.height(2.dp.sdp))
                    Text(
                        text = "Choose whether Search appears in the top header or beside the bottom nav bar",
                        fontSize = 11.5.sp.ssp,
                        color = EchoTextSecondary
                    )
                    Spacer(modifier = Modifier.height(10.dp.sdp))
                    SearchIconPositionSelector(
                        selectedPosition = searchIconPosition,
                        onSelectPosition = { prefs.setSearchIconPosition(it) }
                    )
                }
            }

            // ==========================================
            // 2. PLAYBACK
            // ==========================================
            item(key = "sec_playback_audio", contentType = "settings_card") {
                Spacer(modifier = Modifier.height(8.dp))
                SettingsCardContainer(
                    title = s.secPlaybackAudio,
                    icon = Icons.Rounded.GraphicEq
                ) {
                    SettingsToggleRow(
                        label = s.defaultShuffle,
                        subtitle = s.defaultShuffleSub,
                        checked = defaultShuffle,
                        onCheckedChange = { prefs.toggleDefaultShuffle() }
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    Text(
                        text = s.defaultRepeatMode,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = EchoTextPrimary
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(s.repeatOff, s.repeatOne, s.repeatAll).forEachIndexed { index, name ->
                            val isSelected = defaultRepeatMode == index
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (isSelected) EchoSurfaceVariant else EchoSurface.copy(alpha = 0.6f))
                                    .border(
                                        1.dp,
                                        if (isSelected) EchoTextPrimary.copy(alpha = 0.5f) else EchoBorder,
                                        RoundedCornerShape(10.dp)
                                    )
                                    .clickable { prefs.setDefaultRepeatMode(index) }
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = name,
                                    fontSize = 11.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isSelected) Color.White else EchoTextSecondary
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    SettingsToggleRow(
                        label = s.gaplessPlayback,
                        subtitle = s.gaplessPlaybackSub,
                        checked = gaplessPlayback,
                        onCheckedChange = { prefs.toggleGaplessPlayback() }
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    SettingsToggleRow(
                        label = s.replayGain,
                        subtitle = s.replayGainSub,
                        checked = replayGain,
                        onCheckedChange = { prefs.toggleReplayGain() }
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    // Playback Speed (0.75x, 1.0x, 1.25x, 1.5x)
                    Text(
                        text = s.ex.playbackSpeedLabel,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = EchoTextPrimary
                    )
                    Text(
                        text = s.ex.playbackSpeedSub,
                        fontSize = 11.5.sp,
                        color = EchoTextSecondary
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(0.75f to "0.75x", 1.0f to "1.0x", 1.25f to "1.25x", 1.5f to "1.5x").forEach { (speedVal, label) ->
                            val isSelected = kotlin.math.abs(playbackSpeed - speedVal) < 0.05f
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (isSelected) EchoSurfaceVariant else EchoSurface.copy(alpha = 0.6f))
                                    .border(
                                        1.dp,
                                        if (isSelected) EchoTextPrimary.copy(alpha = 0.5f) else EchoBorder,
                                        RoundedCornerShape(8.dp)
                                    )
                                    .clickable { prefs.setPlaybackSpeed(speedVal) }
                                    .padding(vertical = 7.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    fontSize = 11.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isSelected) Color.White else EchoTextSecondary
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Volume Boost / Loudness Enhancement (LoudnessEnhancer on ExoPlayer session)
                    Text(
                        text = s.ex.volumeBoostLabel,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = EchoTextPrimary
                    )
                    Text(
                        text = s.ex.volumeBoostSub,
                        fontSize = 11.5.sp,
                        color = EchoTextSecondary
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(0 to s.sleepOff, 300 to "+3dB", 600 to "+6dB", 900 to "+9dB").forEach { (mb, label) ->
                            val isSelected = loudnessBoostMb == mb
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (isSelected) EchoSurfaceVariant else EchoSurface.copy(alpha = 0.6f))
                                    .border(
                                        1.dp,
                                        if (isSelected) EchoTextPrimary.copy(alpha = 0.5f) else EchoBorder,
                                        RoundedCornerShape(8.dp)
                                    )
                                    .clickable { prefs.setLoudnessBoostMb(mb) }
                                    .padding(vertical = 7.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    fontSize = 11.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isSelected) Color.White else EchoTextSecondary
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    SettingsToggleRow(
                        label = s.ex.pauseAudioFocusLabel,
                        subtitle = s.ex.pauseAudioFocusSub,
                        checked = pauseOnAudioFocusLoss,
                        onCheckedChange = { prefs.togglePauseOnAudioFocusLoss() }
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    SettingsToggleRow(
                        label = s.ex.keepScreenOnLabel,
                        subtitle = s.ex.keepScreenOnSub,
                        checked = keepScreenOn,
                        onCheckedChange = { prefs.toggleKeepScreenOn() }
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    SettingsToggleRow(
                        label = "Video in Player",
                        subtitle = "Play online music videos in a 16:9 rectangle inside the Player",
                        checked = videoInPlayer,
                        onCheckedChange = { prefs.toggleVideoInPlayer() }
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    SettingsToggleRow(
                        label = "Lossless Audio",
                        subtitle = if (losslessAudioEnabled) {
                            "High-clarity bit-perfect software DSP (Active)"
                        } else {
                            "Bit-perfect PCM float/16-bit clarity (Off)"
                        },
                        checked = losslessAudioEnabled,
                        onCheckedChange = { prefs.toggleLosslessAudio() }
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    SettingsToggleRow(
                        label = "Spatial Audio",
                        subtitle = "Smooth 360° binaural orbit & spatial room ambience",
                        checked = eightDAudioEnabled,
                        onCheckedChange = { prefs.toggleEightDAudio() }
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    Text(
                        text = s.sleepTimerDefaultLabel,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = EchoTextPrimary
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        SleepTimerDefault.values().forEach { timer ->
                            val isSelected = sleepTimerDefault == timer
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (isSelected) EchoSurfaceVariant else EchoSurface.copy(alpha = 0.6f))
                                    .border(
                                        1.dp,
                                        if (isSelected) EchoTextPrimary.copy(alpha = 0.5f) else EchoBorder,
                                        RoundedCornerShape(8.dp)
                                    )
                                    .clickable { prefs.setSleepTimerDefault(timer) }
                                    .padding(vertical = 6.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (timer.minutes == 0) s.sleepOff else "${timer.minutes}${s.ex.minutesShort}",
                                    fontSize = 11.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                    color = if (isSelected) Color.White else EchoTextSecondary
                                )
                            }
                        }
                    }
                }
            }

            // ==========================================
            // 3. ONLINE STREAMING & DOWNLOADS
            // ==========================================
            item(key = "sec_downloads_library", contentType = "settings_card") {
                Spacer(modifier = Modifier.height(8.dp))
                SettingsCardContainer(
                    title = "Downloads & Online Library",
                    icon = Icons.Rounded.Download
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(EchoSurfaceVariant)
                            .border(1.dp, EchoBorder.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                            .clickable { onOpenDownloads() }
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Download,
                                    contentDescription = "Downloads",
                                    tint = EchoTextPrimary,
                                    modifier = Modifier.size(22.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text(
                                        text = "Downloaded Songs ($completedDownloadCount Saved)",
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = EchoTextPrimary
                                    )
                                    Text(
                                        text = "$downloadFolderLabel • $activeDownloadCount active • Open Download playlist",
                                        fontSize = 11.5.sp,
                                        color = EchoTextSecondary
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(EchoSurface)
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = "OPEN",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = EchoTextPrimary
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // SAF Local Download Folder Picker Row
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(EchoSurface.copy(alpha = 0.65f))
                            .border(1.dp, EchoBorder.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Folder,
                                    contentDescription = "Download Folder",
                                    tint = EchoTextPrimary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text(
                                        text = "Download Folder",
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = EchoTextPrimary
                                    )
                                    Text(
                                        text = if (downloadFolderTreeUri.isNotBlank()) {
                                            "Custom SAF: $downloadFolderLabel"
                                        } else {
                                            "Default MediaStore (Music/ & Movies/Graphene Zero)"
                                        },
                                        fontSize = 11.sp,
                                        color = EchoTextSecondary
                                    )
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                if (downloadFolderTreeUri.isNotBlank()) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(EchoSurfaceVariant)
                                            .clickable {
                                                downloadFolderError = null
                                                prefs.clearDownloadFolder()
                                            }
                                            .padding(horizontal = 8.dp, vertical = 6.dp)
                                    ) {
                                        Text(
                                            text = "Reset",
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = EchoTextSecondary
                                        )
                                    }
                                }
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(EchoTextPrimary)
                                        .clickable {
                                            com.echo.musicplayer.platform.PlatformDownloadFolderPicker.pickFolder { res ->
                                                if (res.isRestrictedError) {
                                                    downloadFolderError = res.message
                                                } else if (res.treeUri.isNotBlank()) {
                                                    downloadFolderError = null
                                                    com.echo.musicplayer.platform.PlatformStorage.showToast(
                                                        "Download folder: ${res.displayLabel}"
                                                    )
                                                } else if (!res.message.isNullOrBlank()) {
                                                    downloadFolderError = res.message
                                                }
                                            }
                                        }
                                        .padding(horizontal = 10.dp, vertical = 6.dp)
                                ) {
                                    Text(
                                        text = if (downloadFolderTreeUri.isNotBlank()) "Change" else "Choose",
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = EchoSurface
                                    )
                                }
                            }
                        }

                        if (!downloadFolderError.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = downloadFolderError!!,
                                fontSize = 11.sp,
                                color = Color(0xFFFFB4B4),
                                lineHeight = 15.sp
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Downloaded Library Stats Row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(EchoSurface.copy(alpha = 0.5f))
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "DOWNLOADED TRACKS",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = EchoTextSecondary
                        )
                        Text(
                            text = "${tracks.size} ${s.trackPlural}",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = EchoTextPrimary
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Personalize Taste / Reset Recommendations Entry
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(EchoSurface.copy(alpha = 0.6f))
                            .clickable(onClick = onOpenTasteOnboarding)
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Personalize Taste / Reset Recommendations",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = EchoTextPrimary
                            )
                            Text(
                                text = "Pick music languages & favorite artists for your Home mixes",
                                fontSize = 10.5.sp,
                                color = EchoTextSecondary
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(EchoTextPrimary)
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = "Open",
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = EchoSurface
                            )
                        }
                    }
                }
            }

            // ==========================================
            // 4. AI HELPER & METADATA
            // ==========================================
            item(key = "sec_ai_helper", contentType = "settings_card") {
                Spacer(modifier = Modifier.height(8.dp))
                SettingsCardContainer(
                    title = s.secAiHelperMetadata,
                    icon = Icons.Rounded.Psychology
                ) {
                    SettingsToggleRow(
                        label = s.aiAutoEnrich,
                        subtitle = s.aiAutoEnrichSub,
                        checked = aiAutoEnrich,
                        onCheckedChange = { prefs.toggleAiAutoEnrich() }
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    SettingsToggleRow(
                        label = s.aiAutoApply,
                        subtitle = s.aiAutoApplySub,
                        checked = aiAutoApply,
                        onCheckedChange = { prefs.toggleAiAutoApply() }
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    SettingsToggleRow(
                        label = s.wifiOnly,
                        subtitle = s.wifiOnlySub,
                        checked = networkWifiOnly,
                        onCheckedChange = { prefs.toggleNetworkWifiOnly() }
                    )
                }
            }

            // ==========================================
            // 5. STORAGE & CACHE
            // ==========================================
            item(key = "sec_import_playlist", contentType = "settings_card") {
                Spacer(modifier = Modifier.height(8.dp))
                SettingsCardContainer(
                    title = "IMPORT PLAYLIST",
                    icon = Icons.Rounded.PlaylistAdd
                ) {
                    SettingsActionRow(
                        label = "YouTube Music & Spotify",
                        value = "Import public playlists by link or playlist ID",
                        actionText = "Import",
                        onAction = { showImportPlaylistDialog = true }
                    )
                }
            }

            // ==========================================
            // 5. STORAGE & CACHE
            // ==========================================
            item(key = "sec_storage_cache", contentType = "settings_card") {
                Spacer(modifier = Modifier.height(8.dp))
                SettingsCardContainer(
                    title = s.secStorageCache,
                    icon = Icons.Rounded.Storage
                ) {
                    SettingsActionRow(
                        label = "Download Sub-Playlist",
                        value = "$downloadFolderLabel • $activeDownloadCount active • $completedDownloadCount saved",
                        actionText = "Open",
                        onAction = onOpenDownloads
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    // Cached Artwork
                    SettingsActionRow(
                        label = s.clearArtworkCache,
                        value = "$cachedArtworkCount ${s.ex.itemsLabel} • ${cachedArtworkSizeMb} MB",
                        actionText = s.clear,
                        onAction = {
                            pendingConfirmTitle = s.clearArtworkCache
                            pendingConfirmMessage = s.ex.confirmActionTitle
                            pendingConfirmAction = {
                                prefs.clearArtworkCache()
                                com.echo.musicplayer.platform.PlatformStorage.showToast(s.clearArtworkCache)
                            }
                        }
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    // Cached Lyrics
                    SettingsActionRow(
                        label = s.clearLyricsCache,
                        value = "$cachedLyricsCount ${s.ex.cachedSongsLabel}",
                        actionText = s.clear,
                        onAction = {
                            pendingConfirmTitle = s.clearLyricsCache
                            pendingConfirmMessage = s.ex.confirmActionTitle
                            pendingConfirmAction = {
                                lyricsRepo.clearCache()
                                prefs.clearLyricsCache()
                                com.echo.musicplayer.platform.PlatformStorage.showToast(s.clearLyricsCache)
                            }
                        }
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    // Cached Metadata
                    SettingsActionRow(
                        label = s.clearMetadataCache,
                        value = "$cachedMetadataCount ${s.ex.tracksIndexedSuffix}",
                        actionText = s.clear,
                        onAction = {
                            pendingConfirmTitle = s.clearMetadataCache
                            pendingConfirmMessage = s.ex.confirmActionTitle
                            pendingConfirmAction = {
                                prefs.clearMetadataCache()
                            }
                        }
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    // Reset Play Counts
                    SettingsActionRow(
                        label = s.ex.resetPlayCountsLabel,
                        value = s.ex.resetPlayCountsDesc,
                        actionText = s.clear,
                        onAction = {
                            pendingConfirmTitle = s.ex.resetPlayCountsLabel
                            pendingConfirmMessage = s.ex.resetPlayCountsDesc
                            pendingConfirmAction = {
                                repository.resetPlayCounts()
                                com.echo.musicplayer.platform.PlatformStorage.showToast(s.ex.resetPlayCountsLabel)
                            }
                        }
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    // Reset All
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(EchoSurfaceVariant.copy(alpha = 0.5f))
                            .clickable {
                                pendingConfirmTitle = s.resetPreferences
                                pendingConfirmMessage = s.resetPreferencesSub
                                pendingConfirmAction = {
                                    prefs.resetAllPreferences()
                                }
                            }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = s.resetPreferencesBtn,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = EchoTextSecondary
                        )
                    }
                }
            }

            // ==========================================
            // 6. LANGUAGE & TEXT
            // ==========================================
            item(key = "sec_language", contentType = "settings_card") {
                Spacer(modifier = Modifier.height(8.dp))
                SettingsCardContainer(
                    title = s.secLanguageText,
                    icon = Icons.Rounded.Language
                ) {
                    // App Language Selector
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(EchoSurfaceVariant)
                            .clickable { showLanguageDialog = true }
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = s.appLanguageLabel,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                                Text(
                                    text = if (appLanguage == AppLanguage.SYSTEM) s.systemDefaultOption else "${appLanguage.displayName} (${appLanguage.nativeName})",
                                    fontSize = 11.sp,
                                    color = EchoTextSecondary
                                )
                            }
                            Text(
                                text = s.changeBtn,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = EchoTextPrimary
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    SettingsToggleRow(
                        label = s.preserveOriginalTitles,
                        subtitle = s.preserveOriginalTitlesSub,
                        checked = preserveOriginalTitles,
                        onCheckedChange = { prefs.togglePreserveOriginalTitles() }
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    SettingsToggleRow(
                        label = s.preserveOriginalArtists,
                        subtitle = s.preserveOriginalArtistsSub,
                        checked = preserveOriginalArtists,
                        onCheckedChange = { prefs.togglePreserveOriginalArtists() }
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    SettingsToggleRow(
                        label = s.originalLyricsDisplay,
                        subtitle = s.originalLyricsDisplaySub,
                        checked = originalLyricsDisplay,
                        onCheckedChange = { prefs.toggleOriginalLyricsDisplay() }
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    SettingsToggleRow(
                        label = s.transliterationDisplay,
                        subtitle = s.transliterationDisplaySub,
                        checked = transliterationDisplay,
                        onCheckedChange = { prefs.toggleTransliterationDisplay() }
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    SettingsToggleRow(
                        label = s.rtlTextSupport,
                        subtitle = s.rtlTextSupportSub,
                        checked = rtlTextSupport,
                        onCheckedChange = { prefs.toggleRtlTextSupport() }
                    )
                }
            }

            // ==========================================
            // 7. IMPORT & EXPORT DATA + SCHEDULED AUTO-SAVE
            // ==========================================
            item(key = "sec_backup_restore", contentType = "settings_card") {
                Spacer(modifier = Modifier.height(8.dp))
                SettingsCardContainer(
                    title = "Import & Export Data",
                    icon = Icons.Rounded.Backup
                ) {
                    // Backup Folder Row (Drive / SAF Storage Folder)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(EchoSurface.copy(alpha = 0.65f))
                            .border(1.dp, EchoBorder.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Folder,
                                    contentDescription = "Backup Location",
                                    tint = EchoTextPrimary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text(
                                        text = "Backup Location",
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = EchoTextPrimary
                                    )
                                    Text(
                                        text = if (backupFolderTreeUri.isNotBlank()) {
                                            backupFolderLabel
                                        } else {
                                            "No folder selected"
                                        },
                                        fontSize = 11.sp,
                                        color = EchoTextSecondary
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(EchoSurfaceVariant)
                                    .clickable(enabled = !isBackupBusy) {
                                        backupStatusFeedback = null
                                        backupBridge.pickBackupFolder()
                                    }
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = if (backupFolderTreeUri.isNotBlank()) "Change" else "Choose",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = EchoTextPrimary
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Manual Export & Import Action Buttons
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
                                .clickable(enabled = !isBackupBusy) {
                                    isBackupBusy = true
                                    backupStatusFeedback = null
                                    backupBridge.exportManualBackup()
                                }
                                .padding(horizontal = 10.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Upload,
                                contentDescription = "Export Data",
                                tint = EchoTextPrimary,
                                modifier = Modifier.size(17.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Export Data",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = EchoTextPrimary
                            )
                        }

                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(EchoSurface.copy(alpha = 0.72f))
                                .border(1.dp, EchoBorder.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                                .clickable(enabled = !isBackupBusy) {
                                    isBackupBusy = true
                                    backupStatusFeedback = null
                                    backupBridge.importManualBackup()
                                }
                                .padding(horizontal = 10.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Download,
                                contentDescription = "Import Data",
                                tint = EchoTextPrimary,
                                modifier = Modifier.size(17.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Import Data",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = EchoTextPrimary
                            )
                        }
                    }

                    if (isBackupBusy) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(14.dp),
                                strokeWidth = 2.dp,
                                color = EchoTextPrimary
                            )
                            Text(
                                text = "Working on backup...",
                                fontSize = 11.5.sp,
                                color = EchoTextSecondary
                            )
                        }
                    } else {
                        backupStatusFeedback?.let { status ->
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = status.message,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = if (status.success) Color(0xFF4ADE80) else Color(0xFFF87171)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // Auto-Save Toggle (whole row clickable; launches SAF folder picker if folder is unset/expired)
                    SettingsToggleRow(
                        label = "Auto-Save",
                        subtitle = if (backupFolderTreeUri.isNotBlank()) {
                            if (autoBackupEnabled) {
                                "Scheduled every ${autoBackupInterval.label} to $backupFolderLabel"
                            } else {
                                "Tap to turn ON scheduled Auto-Save ($backupFolderLabel)"
                            }
                        } else {
                            "Tap to choose a backup folder and enable Auto-Save"
                        },
                        checked = autoBackupEnabled,
                        enabled = !isBackupBusy,
                        onCheckedChange = { enable ->
                            backupStatusFeedback = null
                            if (enable) {
                                backupBridge.requestEnableAutoSave(autoBackupInterval)
                            } else {
                                backupBridge.disableAutoSave()
                            }
                        }
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Schedule,
                            contentDescription = "Auto-Save Interval",
                            tint = EchoTextSecondary,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Auto-Save Frequency",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = EchoTextPrimary
                        )
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        AutoBackupInterval.values().forEach { interval ->
                            val isSelected = autoBackupInterval == interval && (autoBackupEnabled || backupFolderTreeUri.isNotBlank())
                            val isActiveChip = autoBackupInterval == interval && autoBackupEnabled
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(
                                        when {
                                            isActiveChip -> EchoSurfaceVariant
                                            isSelected -> EchoSurfaceVariant.copy(alpha = 0.65f)
                                            else -> EchoSurface.copy(alpha = 0.6f)
                                        }
                                    )
                                    .border(
                                        1.dp,
                                        if (isActiveChip) EchoTextPrimary.copy(alpha = 0.7f) else EchoBorder,
                                        RoundedCornerShape(8.dp)
                                    )
                                    .clickable(enabled = !isBackupBusy) {
                                        backupStatusFeedback = null
                                        backupBridge.selectAutoSaveInterval(interval)
                                    }
                                    .padding(vertical = 7.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = interval.label,
                                    fontSize = 11.sp,
                                    fontWeight = if (isActiveChip || isSelected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isActiveChip) Color.White else EchoTextSecondary
                                )
                            }
                        }
                    }

                    if (lastBackupTimestampMs > 0L) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "Last saved: ${formatBackupTimestamp(lastBackupTimestampMs)}",
                            fontSize = 11.sp,
                            color = EchoTextSecondary
                        )
                    }
                }
            }

            // ==========================================
            // 7B. APP UPDATES (GITHUB RELEASES & APK INSTALLER)
            // ==========================================
            item(key = "sec_app_updates", contentType = "settings_card") {
                Spacer(modifier = Modifier.height(8.dp))
                SettingsCardContainer(
                    title = "App Updates",
                    icon = Icons.Rounded.Download
                ) {
                    val installedVerName = appUpdateBridge?.installedVersionName ?: "1.0.0"
                    val installedVerCode = appUpdateBridge?.installedVersionCode ?: 1
                    val variantLabel = appUpdateBridge?.variantLabel ?: "zeroPublic"
                    Text(
                        text = "Installed: v$installedVerName ($installedVerCode) • $variantLabel",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = EchoTextPrimary
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Checks GitHub Releases (tejvinay2008-droid/Graphene-zero) for $variantLabel APKs, or enter a custom manifest URL below.",
                        fontSize = 11.5.sp,
                        color = EchoTextSecondary
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    OutlinedTextField(
                        value = manifestUrlInput,
                        onValueChange = { manifestUrlInput = it },
                        singleLine = true,
                        label = { Text("Custom Update Manifest URL (Optional)", fontSize = 11.5.sp, color = EchoTextSecondary) },
                        placeholder = {
                            Text(
                                "Leave blank for GitHub Releases",
                                fontSize = 11.sp,
                                color = EchoTextMuted
                            )
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = EchoTextPrimary,
                            unfocusedBorderColor = EchoBorder,
                            focusedTextColor = EchoTextPrimary,
                            unfocusedTextColor = EchoTextPrimary
                        )
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    val isBusy = updateUiState is AppUpdateUiState.Checking ||
                        updateUiState is AppUpdateUiState.Downloading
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
                                .clickable(enabled = !isBusy && appUpdateBridge != null) {
                                    val cleanUrl = manifestUrlInput.trim()
                                    prefs.setUpdateManifestUrl(cleanUrl)
                                    appUpdateBridge?.checkForUpdates(cleanUrl.ifBlank { null })
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (updateUiState is AppUpdateUiState.Checking) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(14.dp),
                                    strokeWidth = 2.dp,
                                    color = EchoTextPrimary
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = "Check for Updates",
                                    tint = EchoTextPrimary,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                            }
                            Text(
                                text = if (updateUiState is AppUpdateUiState.Checking) "Checking..." else "Check for Updates",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = EchoTextPrimary
                            )
                        }
                    }

                    when (val st = updateUiState) {
                        AppUpdateUiState.Idle -> Unit
                        AppUpdateUiState.Checking -> Unit
                        is AppUpdateUiState.UpToDate -> {
                            Spacer(modifier = Modifier.height(10.dp))
                            val latestNote = if (st.latestVersionTag.isNotBlank()) {
                                " • Latest release: ${st.latestVersionTag}"
                            } else ""
                            Text(
                                text = "You are up to date (v${st.installedVersionName} • build ${st.installedVersionCode}$latestNote).",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = Color(0xFF4ADE80)
                            )
                        }
                        is AppUpdateUiState.UpdateAvailable -> {
                            Spacer(modifier = Modifier.height(10.dp))
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(EchoSurface.copy(alpha = 0.72f))
                                    .border(1.dp, Color(0xFF7DD3FC).copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                                    .padding(12.dp)
                            ) {
                                Text(
                                    text = "Update available: ${st.availability.versionTag}",
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF7DD3FC)
                                )
                                if (st.availability.notes.isNotBlank()) {
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = st.availability.notes,
                                        fontSize = 11.5.sp,
                                        color = EchoTextSecondary,
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(modifier = Modifier.height(10.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(EchoTextPrimary)
                                            .clickable { appUpdateBridge?.downloadUpdate(st.availability) }
                                            .padding(vertical = 10.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "Download Update",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = EchoSurface
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(EchoSurfaceVariant)
                                            .border(1.dp, EchoBorder.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                                            .clickable { releaseNotesDialogAvailability = st.availability }
                                            .padding(vertical = 10.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "Release Notes",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = EchoTextPrimary
                                        )
                                    }
                                }
                            }
                        }
                        is AppUpdateUiState.Downloading -> {
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = "Downloading ${st.availability.versionTag}... ${st.progressPercent}%",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = EchoTextPrimary
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            LinearProgressIndicator(
                                progress = { (st.progressPercent / 100f).coerceIn(0f, 1f) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(4.dp)
                                    .clip(RoundedCornerShape(2.dp)),
                                color = EchoTextPrimary,
                                trackColor = EchoSurfaceVariant
                            )
                        }
                        is AppUpdateUiState.ReadyToInstall -> {
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = "${st.availability.versionTag} downloaded and ready to install.",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = Color(0xFF4ADE80)
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(EchoTextPrimary)
                                        .clickable {
                                            appUpdateBridge?.launchApkInstaller(
                                                st.filePath,
                                                st.availability.releasePageUrl
                                            )
                                        }
                                        .padding(vertical = 10.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "Install APK",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = EchoSurface
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(EchoSurfaceVariant)
                                        .border(1.dp, EchoBorder.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                                        .clickable { releaseNotesDialogAvailability = st.availability }
                                        .padding(vertical = 10.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "Release Notes",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = EchoTextPrimary
                                    )
                                }
                            }
                        }
                        is AppUpdateUiState.Error -> {
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = st.message,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = Color(0xFFF87171)
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(EchoSurfaceVariant)
                                    .border(1.dp, EchoBorder.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                                    .clickable { appUpdateBridge?.openReleasePage(st.releasePageUrl) }
                                    .padding(vertical = 9.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "Open GitHub Releases",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = EchoTextPrimary
                                )
                            }
                        }
                    }
                }
            }

            // ==========================================
            // 8. PROVIDER HEALTH & DIAGNOSTICS (DEV BUILD ONLY)
            // ==========================================
            if (isDeveloperBuild) {
                item(key = "sec_provider_diagnostics", contentType = "settings_card") {
                Spacer(modifier = Modifier.height(8.dp))
                val coreProviders = providerStatuses.filter { !it.providerId.startsWith("YTM_CLIENT_") }
                val operationalCount = coreProviders.count { it.status == ProviderHealthStatus.Operational }
                val issueCount = coreProviders.count {
                    it.status == ProviderHealthStatus.Degraded ||
                        it.status == ProviderHealthStatus.RateLimited ||
                        it.status == ProviderHealthStatus.TemporarilyUnavailable ||
                        it.status == ProviderHealthStatus.AuthenticationRequired ||
                        it.status == ProviderHealthStatus.Incompatible
                }
                SettingsCardContainer(
                    title = "Provider Diagnostics",
                    icon = Icons.Rounded.Wifi
                ) {
                    Text(
                        text = when {
                            isRunningDiagnostics -> "Checking online music & metadata providers..."
                            coreProviders.isEmpty() -> "Monitor online providers, cooldowns, and sanitized logs locally."
                            issueCount == 0 -> "$operationalCount/${coreProviders.size} providers operational"
                            else -> "$operationalCount operational • $issueCount degraded or cooling down"
                        },
                        fontSize = 12.sp,
                        color = EchoTextSecondary
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    @OptIn(ExperimentalLayoutApi::class)
                    if (coreProviders.isNotEmpty()) {
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            coreProviders.forEach { st ->
                                val pillColor = when (st.status) {
                                    ProviderHealthStatus.Operational -> Color(0xFF22C55E).copy(alpha = 0.22f)
                                    ProviderHealthStatus.Checking -> Color(0xFF38BDF8).copy(alpha = 0.22f)
                                    ProviderHealthStatus.Degraded -> Color(0xFFF59E0B).copy(alpha = 0.22f)
                                    ProviderHealthStatus.Disabled -> EchoSurfaceVariant.copy(alpha = 0.45f)
                                    else -> Color(0xFFEF4444).copy(alpha = 0.22f)
                                }
                                val pillTextColor = when (st.status) {
                                    ProviderHealthStatus.Operational -> Color(0xFF4ADE80)
                                    ProviderHealthStatus.Checking -> Color(0xFF7DD3FC)
                                    ProviderHealthStatus.Degraded -> Color(0xFFFBBF24)
                                    ProviderHealthStatus.Disabled -> EchoTextMuted
                                    else -> Color(0xFFF87171)
                                }
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(pillColor)
                                        .border(1.dp, pillTextColor.copy(alpha = 0.4f), RoundedCornerShape(8.dp))
                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        text = "${st.displayName}: ${st.status.displayName}",
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = pillTextColor
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                    }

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
                                .clickable(enabled = !isRunningDiagnostics) {
                                    diagnosticsBridge?.runDiagnostics()
                                }
                                .padding(horizontal = 10.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (isRunningDiagnostics) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(14.dp),
                                    strokeWidth = 2.dp,
                                    color = EchoTextPrimary
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = "Run Diagnostics",
                                    tint = EchoTextPrimary,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isRunningDiagnostics) "Checking..." else "Run Diagnostics",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = EchoTextPrimary
                            )
                        }

                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(EchoSurfaceVariant.copy(alpha = 0.72f))
                                .border(1.dp, EchoBorder.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                                .clickable { showProviderDiagnosticsDialog = true }
                                .padding(horizontal = 10.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Details & Logs (${diagnosticLogs.size})",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = EchoTextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    SettingsToggleRow(
                        label = "Health Alert Notifications",
                        subtitle = "Notify on repeated provider failures (throttled, non-spammy)",
                        checked = providerHealthNotifications,
                        onCheckedChange = { prefs.toggleProviderHealthNotifications() }
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    SettingsToggleRow(
                        label = "Public Release Notices",
                        subtitle = "Optionally fetch public GitHub release notes during diagnostics",
                        checked = publicRepoUpdatesEnabled,
                        onCheckedChange = { prefs.togglePublicRepoUpdateCheck() }
                    )

                    if (lastDiagnosticRunMs > 0L) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Last checked: ${formatBackupTimestamp(lastDiagnosticRunMs)}",
                            fontSize = 11.sp,
                            color = EchoTextSecondary
                        )
                    }
                }
            }
            }

            item(key = "sec_bottom_spacer", contentType = "settings_spacer") {
                Spacer(modifier = Modifier.height(16.dp))
            }
        }

        val dialogAvail = releaseNotesDialogAvailability
        if (dialogAvail != null) {
            val readyPath = (updateUiState as? AppUpdateUiState.ReadyToInstall)
                ?.takeIf { it.availability.versionTag == dialogAvail.versionTag }
                ?.filePath
            val isDl = updateUiState is AppUpdateUiState.Downloading
            com.echo.musicplayer.ui.components.GrapheneReleaseNotesDialog(
                availability = dialogAvail,
                isDownloading = isDl,
                readyApkPath = readyPath,
                onDownloadUpdate = { appUpdateBridge?.downloadUpdate(dialogAvail) },
                onInstallApk = { path -> appUpdateBridge?.launchApkInstaller(path, dialogAvail.releasePageUrl) },
                onOpenGitHubRelease = { appUpdateBridge?.openReleasePage(dialogAvail.releasePageUrl) },
                onDismiss = { releaseNotesDialogAvailability = null }
            )
        }
    }
}

    // Import Playlist Dialog (Spotify & YouTube Music)
    if (showImportPlaylistDialog) {
        var importUrlInput by remember { mutableStateOf("") }
        var selectedSource by remember { mutableStateOf(PlaylistImportSource.AUTO) }
        var isImporting by remember { mutableStateOf(false) }
        var progressText by remember { mutableStateOf<String?>(null) }
        var progressFraction by remember { mutableStateOf<Float?>(null) }
        var importErrorText by remember { mutableStateOf<String?>(null) }
        var importSuccessText by remember { mutableStateOf<String?>(null) }

        BasicAlertDialog(
            onDismissRequest = {
                if (!isImporting) showImportPlaylistDialog = false
            }
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.92f)
                    .clip(RoundedCornerShape(22.dp))
                    .background(EchoSurface)
                    .border(1.dp, EchoBorder, RoundedCornerShape(22.dp))
                    .padding(20.dp)
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "IMPORT PLAYLIST",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Black,
                            color = EchoTextPrimary,
                            letterSpacing = 0.5.sp
                        )
                        IconButton(
                            onClick = { if (!isImporting) showImportPlaylistDialog = false },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Close",
                                tint = EchoTextPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Text(
                        text = "Paste a public YouTube Music or Spotify playlist URL.",
                        fontSize = 12.sp,
                        color = EchoTextSecondary
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    // Source selector pills
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PlaylistImportSource.values().forEach { src ->
                            val selected = selectedSource == src
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(50))
                                    .background(if (selected) EchoTextPrimary else EchoSurfaceVariant)
                                    .border(
                                        1.dp,
                                        if (selected) EchoTextPrimary else EchoBorder,
                                        RoundedCornerShape(50)
                                    )
                                    .clickable(enabled = !isImporting) { selectedSource = src }
                                    .padding(vertical = 7.dp, horizontal = 6.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = src.label,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (selected) EchoSurface else EchoTextPrimary,
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    OutlinedTextField(
                        value = importUrlInput,
                        onValueChange = {
                            importUrlInput = it
                            importErrorText = null
                            importSuccessText = null
                        },
                        enabled = !isImporting,
                        singleLine = true,
                        label = { Text("Playlist URL or ID", color = EchoTextSecondary, fontSize = 12.sp) },
                        placeholder = {
                            Text(
                                "https://open.spotify.com/playlist/... or music.youtube.com/playlist?list=...",
                                fontSize = 11.sp,
                                color = EchoTextMuted
                            )
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = EchoTextPrimary,
                            unfocusedBorderColor = EchoBorder,
                            focusedTextColor = EchoTextPrimary,
                            unfocusedTextColor = EchoTextPrimary
                        )
                    )

                    if (isImporting) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            GrapheneLoadingAnimation(
                                size = 34.dp,
                                cornerRadius = 9.dp
                            )
                            Text(
                                text = progressText ?: "Importing playlist...",
                                fontSize = 12.sp,
                                color = EchoTextSecondary
                            )
                        }
                        val frac = progressFraction
                        if (frac != null) {
                            Spacer(modifier = Modifier.height(8.dp))
                            LinearProgressIndicator(
                                progress = { frac.coerceIn(0f, 1f) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(4.dp)
                                    .clip(RoundedCornerShape(2.dp)),
                                color = EchoTextPrimary,
                                trackColor = EchoSurfaceVariant
                            )
                        }
                    }

                    if (!importErrorText.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = importErrorText!!,
                            fontSize = 12.sp,
                            color = Color(0xFFFFB4B4),
                            lineHeight = 16.sp
                        )
                    }

                    if (!importSuccessText.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = importSuccessText!!,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF4ADE80),
                            lineHeight = 16.sp
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(EchoSurfaceVariant.copy(alpha = 0.6f))
                                .clickable(enabled = !isImporting) { showImportPlaylistDialog = false }
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (importSuccessText != null) "Done" else s.cancel,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = EchoTextSecondary
                            )
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(EchoTextPrimary)
                                .clickable(enabled = !isImporting) {
                                    val importer = playlistImporter
                                    if (importer == null) {
                                        importErrorText = "Playlist importer is still initializing. Try again in a moment."
                                        return@clickable
                                    }
                                    isImporting = true
                                    importErrorText = null
                                    importSuccessText = null
                                    progressText = "Starting import..."
                                    progressFraction = null
                                    settingsScope.launch {
                                        val res = importer.importFromUrl(
                                            urlOrId = importUrlInput,
                                            sourceHint = selectedSource
                                        ) { prog ->
                                            progressText = prog.message
                                            progressFraction = if (prog.total > 0) {
                                                prog.completed.toFloat() / prog.total.toFloat()
                                            } else null
                                        }
                                        isImporting = false
                                        when (res) {
                                            is PlaylistImportResult.Success -> {
                                                val skippedNote = if (res.skippedCount > 0) {
                                                    " (${res.skippedCount} unmatched skipped)"
                                                } else ""
                                                importSuccessText =
                                                    "Imported \"${res.playlistTitle}\" (${res.importedCount} tracks$skippedNote). Check Playlists!"
                                                com.echo.musicplayer.platform.PlatformStorage.showToast(
                                                    "Imported ${res.importedCount} tracks"
                                                )
                                            }
                                            is PlaylistImportResult.Failure -> {
                                                importErrorText = res.message
                                            }
                                        }
                                    }
                                }
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (isImporting) "Importing..." else "Import",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = EchoSurface
                            )
                        }
                    }
                }
            }
        }
    }

    if (isDeveloperBuild && showProviderDiagnosticsDialog) {
        var copiedBanner by remember { mutableStateOf<String?>(null) }
        BasicAlertDialog(
            onDismissRequest = { showProviderDiagnosticsDialog = false }
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.95f)
                    .clip(RoundedCornerShape(22.dp))
                    .background(EchoSurface)
                    .border(1.dp, EchoBorder, RoundedCornerShape(22.dp))
                    .padding(18.dp)
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "PROVIDER DIAGNOSTICS",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Black,
                            color = EchoTextPrimary,
                            letterSpacing = 0.6.sp
                        )
                        IconButton(
                            onClick = { showProviderDiagnosticsDialog = false },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Close",
                                tint = EchoTextPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(340.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(providerStatuses, key = { it.providerId }) { st ->
                            ProviderStatusDetailCard(st)
                        }

                        if (publicNotices.isNotEmpty()) {
                            item {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "PUBLIC REPOSITORY NOTICES (OPTIONAL)",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = EchoTextSecondary
                                )
                            }
                            items(publicNotices, key = { it.repoSlug }) { notice ->
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(EchoBackground.copy(alpha = 0.45f))
                                        .padding(10.dp)
                                ) {
                                    Text(
                                        text = "${notice.repoSlug} • ${notice.latestTag}",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = EchoTextPrimary
                                    )
                                    if (notice.summary.isNotBlank()) {
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = notice.summary,
                                            fontSize = 11.sp,
                                            color = EchoTextSecondary
                                        )
                                    }
                                }
                            }
                        }

                        item {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "RECENT SANITIZED DIAGNOSTIC LOGS",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = EchoTextSecondary
                            )
                        }

                        if (diagnosticLogs.isEmpty()) {
                            item {
                                Text(
                                    text = "No failures logged.",
                                    fontSize = 11.5.sp,
                                    color = EchoTextMuted
                                )
                            }
                        } else {
                            items(diagnosticLogs.take(40), key = { "${it.id}_${it.timestampMs}" }) { log ->
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(EchoBackground.copy(alpha = 0.45f))
                                        .padding(8.dp)
                                ) {
                                    val codeLabel = log.httpStatusCode?.let { " (HTTP $it)" }.orEmpty()
                                    val fbLabel = if (log.fallbackSucceeded) " • Fallback OK" else ""
                                    Text(
                                        text = "${log.providerId} • ${log.operation}$codeLabel$fbLabel",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = EchoTextPrimary
                                    )
                                    Text(
                                        text = "${log.errorCategory.displayName}: ${log.sanitizedMessage}",
                                        fontSize = 10.5.sp,
                                        color = EchoTextSecondary
                                    )
                                    Text(
                                        text = formatBackupTimestamp(log.timestampMs),
                                        fontSize = 9.5.sp,
                                        color = EchoTextMuted
                                    )
                                }
                            }
                        }
                    }

                    copiedBanner?.let { msg ->
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = msg,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF4ADE80)
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(EchoSurfaceVariant)
                                .clickable(enabled = !isRunningDiagnostics) {
                                    diagnosticsBridge?.runDiagnostics()
                                }
                                .padding(vertical = 9.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (isRunningDiagnostics) "Checking..." else "Run Check",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(EchoSurfaceVariant.copy(alpha = 0.8f))
                                .clickable {
                                    val report = diagnosticsBridge?.exportSanitizedLogs()
                                        ?: "No diagnostic data available."
                                    clipboardManager.setText(AnnotatedString(report))
                                    copiedBanner = "Sanitized diagnostics copied to clipboard"
                                }
                                .padding(vertical = 9.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Copy Logs",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = EchoTextPrimary
                            )
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(EchoSurfaceVariant.copy(alpha = 0.55f))
                                .clickable(enabled = !isCheckingPublicNotices) {
                                    diagnosticsBridge?.checkPublicUpdates()
                                }
                                .padding(vertical = 9.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (isCheckingPublicNotices) "..." else "Notices",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = EchoTextPrimary
                            )
                        }
                    }

                    if (diagnosticLogs.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(EchoBackground.copy(alpha = 0.55f))
                                .clickable {
                                    diagnosticsBridge?.clearDiagnosticLogs()
                                    copiedBanner = "Diagnostic logs cleared"
                                }
                                .padding(vertical = 7.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Clear Diagnostic Logs",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = EchoTextSecondary
                            )
                        }
                    }
                }
            }
        }
    }

    // Confirmation Dialog for Cache & Play-Count Actions
    if (pendingConfirmAction != null && pendingConfirmTitle != null) {
        BasicAlertDialog(
            onDismissRequest = {
                pendingConfirmTitle = null
                pendingConfirmMessage = null
                pendingConfirmAction = null
            }
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.9f)
                    .clip(RoundedCornerShape(22.dp))
                    .background(EchoSurface)
                    .border(1.dp, EchoBorder, RoundedCornerShape(22.dp))
                    .padding(20.dp)
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = pendingConfirmTitle ?: s.ex.confirmActionTitle,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Black,
                        color = EchoTextPrimary
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = pendingConfirmMessage ?: "",
                        fontSize = 13.sp,
                        color = EchoTextSecondary
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(EchoSurfaceVariant.copy(alpha = 0.6f))
                                .clickable {
                                    pendingConfirmTitle = null
                                    pendingConfirmMessage = null
                                    pendingConfirmAction = null
                                }
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(s.cancel, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = EchoTextSecondary)
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0xFFEF4444).copy(alpha = 0.85f))
                                .clickable {
                                    val act = pendingConfirmAction
                                    pendingConfirmTitle = null
                                    pendingConfirmMessage = null
                                    pendingConfirmAction = null
                                    act?.invoke()
                                }
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(s.ex.confirmBtn, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        }
                    }
                }
            }
        }
    }

    // App Language Selection Dialog
    if (showLanguageDialog) {
        BasicAlertDialog(
            onDismissRequest = { showLanguageDialog = false }
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.92f)
                    .clip(RoundedCornerShape(22.dp))
                    .background(EchoSurface)
                    .border(1.dp, EchoBorder, RoundedCornerShape(22.dp))
                    .padding(20.dp)
            ) {
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = s.selectAppLanguage,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Black,
                            color = EchoTextPrimary,
                            letterSpacing = 0.5.sp
                        )
                        IconButton(
                            onClick = { showLanguageDialog = false },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Close",
                                tint = EchoTextPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(280.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(AppLanguage.values().size) { idx ->
                            val lang = AppLanguage.values()[idx]
                            val isSelected = appLanguage == lang
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (isSelected) EchoSurfaceVariant else EchoBackground.copy(alpha = 0.5f))
                                    .clickable {
                                        prefs.setAppLanguage(lang)
                                        showLanguageDialog = false
                                    }
                                    .padding(horizontal = 14.dp, vertical = 10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text(
                                            text = lang.displayName,
                                            fontSize = 13.sp,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                            color = if (isSelected) Color.White else EchoTextPrimary
                                        )
                                        Text(
                                            text = lang.nativeName,
                                            fontSize = 11.sp,
                                            color = if (isSelected) EchoTextPrimary.copy(alpha = 0.8f) else EchoTextSecondary
                                        )
                                    }
                                    if (isSelected) {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = "Selected",
                                            tint = Color(0xFF4ADE80),
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(EchoSurfaceVariant)
                            .clickable { showLanguageDialog = false }
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = s.cancel,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = EchoTextSecondary
                        )
                    }
                }
            }
        }
    }

    // Open Source Licenses Dialog
    if (showLicensesDialog) {
        BasicAlertDialog(
            onDismissRequest = { showLicensesDialog = false }
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.92f)
                    .clip(RoundedCornerShape(22.dp))
                    .background(EchoSurface)
                    .border(1.dp, EchoBorder, RoundedCornerShape(22.dp))
                    .padding(20.dp)
            ) {
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = s.openSourceLicenses,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Black,
                            color = EchoTextPrimary,
                            letterSpacing = 0.5.sp
                        )
                        IconButton(
                            onClick = { showLicensesDialog = false },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Close",
                                tint = EchoTextPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(260.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item {
                            LicenseItem(
                                name = "Kotlin Multiplatform & Coroutines",
                                copyright = "Copyright 2010-2026 JetBrains s.r.o.",
                                license = "Apache License 2.0"
                            )
                        }
                        item {
                            LicenseItem(
                                name = "Jetpack Compose & AndroidX Media3",
                                copyright = "Copyright 2026 The Android Open Source Project",
                                license = "Apache License 2.0"
                            )
                        }
                        item {
                            LicenseItem(
                                name = "MusicBrainz Open API",
                                copyright = "MetaBrainz Foundation Community",
                                license = "CC0 1.0 Universal / Open Database License"
                            )
                        }
                        item {
                            LicenseItem(
                                name = "Cover Art Archive",
                                copyright = "Internet Archive & MetaBrainz",
                                license = "Creative Commons CC0"
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(EchoSurfaceVariant)
                            .clickable { showLicensesDialog = false }
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = s.doneBtn,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsCardContainer(
    title: String,
    icon: ImageVector,
    content: @Composable () -> Unit
) {
    val glassSurface = LocalAppGlassSurface.current
    val windowInfo = LocalGrapheneWindowInfo.current
    Box(
        modifier = Modifier
            .then(
                if (windowInfo.isTablet) {
                    Modifier.widthIn(max = if (windowInfo.isExpanded) 860.dp else 740.dp)
                } else {
                    Modifier
                }
            )
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(glassSurface.resolveSurfaceColor(EchoSurface))
            .border(1.dp, glassSurface.resolveBorderColor(EchoBorder), RoundedCornerShape(22.dp))
            .padding(18.dp)
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = EchoTextPrimary,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = title,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Black,
                    color = EchoTextPrimary,
                    letterSpacing = 0.8.sp
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            content()
        }
    }
}

@Composable
private fun SettingsToggleRow(
    label: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(enabled = enabled) { onCheckedChange(!checked) }
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = label,
                fontSize = 14.5.sp,
                fontWeight = FontWeight.Bold,
                color = EchoTextPrimary
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                fontSize = 12.sp,
                color = EchoTextSecondary,
                lineHeight = 16.sp
            )
        }

        Switch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = EchoSurfaceVariant,
                uncheckedThumbColor = EchoTextSecondary,
                uncheckedTrackColor = EchoBackground
            )
        )
    }
}

@Composable
private fun SettingsActionRow(
    label: String,
    value: String,
    actionText: String,
    onAction: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                fontSize = 14.5.sp,
                fontWeight = FontWeight.Bold,
                color = EchoTextPrimary
            )
            Text(
                text = value,
                fontSize = 12.sp,
                color = EchoTextSecondary
            )
        }

        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .background(EchoSurfaceVariant)
                .clickable { onAction() }
                .padding(horizontal = 14.dp, vertical = 7.dp)
        ) {
            Text(
                text = actionText,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
        }
    }
}

@Composable
private fun SettingsInfoRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = EchoTextPrimary
        )
        Text(
            text = value,
            fontSize = 12.sp,
            color = EchoTextSecondary
        )
    }
}

@Composable
private fun ProviderStatusDetailCard(st: ProviderCapabilityStatus) {
    val badgeColor = when (st.status) {
        ProviderHealthStatus.Operational -> Color(0xFF4ADE80)
        ProviderHealthStatus.Checking -> Color(0xFF7DD3FC)
        ProviderHealthStatus.Degraded -> Color(0xFFFBBF24)
        ProviderHealthStatus.Disabled -> EchoTextMuted
        else -> Color(0xFFF87171)
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(EchoBackground.copy(alpha = 0.5f))
            .padding(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = st.displayName,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Bold,
                color = EchoTextPrimary
            )
            Text(
                text = st.status.displayName,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = badgeColor
            )
        }
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = "Search: ${if (st.searchAvailable) "OK" else "Limited"} • " +
                "Stream: ${if (st.streamAvailable) "OK" else "No"} • " +
                "Download: ${if (st.downloadAvailable) "OK" else "No"} • " +
                "Rate: ${st.successRatePercent}%",
            fontSize = 10.5.sp,
            color = EchoTextSecondary
        )
        if (st.consecutiveFailures > 0 || st.lastErrorCategory != ProviderErrorCategory.None) {
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "Failures: ${st.consecutiveFailures} • Last Error: ${st.lastErrorCategory.displayName}" +
                    if (st.lastErrorMessage.isNotBlank()) " (${st.lastErrorMessage})" else "",
                fontSize = 10.sp,
                color = EchoTextMuted,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (st.lastSuccessMs > 0L) {
            Text(
                text = "Last OK: ${formatBackupTimestamp(st.lastSuccessMs)}",
                fontSize = 9.5.sp,
                color = EchoTextMuted
            )
        }
        if (st.statusNote.isNotBlank()) {
            Text(
                text = st.statusNote,
                fontSize = 10.sp,
                color = EchoTextSecondary
            )
        }
    }
}

@Composable
private fun LicenseItem(name: String, copyright: String, license: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(EchoBackground.copy(alpha = 0.5f))
            .padding(8.dp)
    ) {
        Text(
            text = name,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = EchoTextPrimary
        )
        Text(
            text = copyright,
            fontSize = 10.sp,
            color = EchoTextSecondary
        )
        Text(
            text = license,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            color = EchoTextMuted
        )
    }
}
