package com.echo.musicplayer.settings

import com.echo.musicplayer.platform.PlatformStorage
import com.echo.musicplayer.platform.echoIoDispatcher
import com.echo.musicplayer.ui.theme.echoStringsFor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

enum class ThemeMode(val displayName: String) {
    DARK_MESH("Dark Mode (#4C4B4D)"),
    LIGHT_MODE("Light Mode (#EFEEED)"),
    AMOLED_BLACK("AMOLED Black (#000000)")
}

enum class PlayerStyleMode(val displayName: String, val subtitle: String) {
    CLASSIC_GRID("Default", "Default grid background"),
    AMBIENT_LIGHT("Ambient Theme", "Dynamic artwork glow"),
    FROST_BLUR("Frost Blur", "Frosted glass backdrop")
}

enum class AppStyleMode(val displayName: String, val subtitle: String) {
    DEFAULT_THEME("Default", "Standard theme surface"),
    AMBIENT_THEME("Ambient Theme", "Dynamic artwork glow"),
    FROST_GLASS_THEME("Frost Blur", "Frosted glass UI")
}

enum class SearchIconPosition(val displayName: String, val subtitle: String) {
    HEADER("Header", "Top expanding header"),
    BOTTOM("Bottom", "Beside bottom nav bar")
}

enum class SleepTimerDefault(val minutes: Int, val label: String) {
    OFF(0, "Off"),
    M15(15, "15 Minutes"),
    M30(30, "30 Minutes"),
    M45(45, "45 Minutes"),
    M60(60, "60 Minutes")
}

enum class AutoBackupInterval(val hours: Long, val label: String) {
    H5(5L, "5 hr"),
    H12(12L, "12 hr"),
    D1(24L, "1 day"),
    W1(168L, "1 week")
}

/**
 * Supported display languages in ECHO.
 */
enum class AppLanguage(val code: String, val displayName: String, val nativeName: String) {
    SYSTEM("system", "System Default", "System Default"),
    ENGLISH("en", "English", "English"),
    JAPANESE("ja", "Japanese", "日本語"),
    HINDI("hi", "Hindi", "हिन्दी"),
    TAMIL("ta", "Tamil", "தமிழ்"),
    TELUGU("te", "Telugu", "తెలుగు"),
    CHINESE("zh", "Chinese", "中文 (简体/繁體)"),
    RUSSIAN("ru", "Russian", "Русский"),
    KOREAN("ko", "Korean", "한국어"),
    ARABIC("ar", "Arabic", "العربية")
}

/**
 * Central Preferences Manager for ECHO.
 * Manages reactive preference state flows across UI, playback, scanner, and AI layers.
 * Survives across screens and runtime restarts.
 */
class EchoPreferencesManager private constructor() {

    // --- Appearance Preferences (hydrated off Main thread in init for fast Frame-0 startup) ---
    private val _themeMode = MutableStateFlow(ThemeMode.DARK_MESH)
    val themeMode: StateFlow<ThemeMode> = _themeMode.asStateFlow()

    private val _showGridOverlay = MutableStateFlow(true)
    val showGridOverlay: StateFlow<Boolean> = _showGridOverlay.asStateFlow()
    val showBackgroundGrid: StateFlow<Boolean> get() = showGridOverlay

    private val _highContrastText = MutableStateFlow(false)
    val highContrastText: StateFlow<Boolean> = _highContrastText.asStateFlow()

    private val _playerStyleMode = MutableStateFlow(PlayerStyleMode.CLASSIC_GRID)
    val playerStyleMode: StateFlow<PlayerStyleMode> = _playerStyleMode.asStateFlow()

    private val _appStyleMode = MutableStateFlow(AppStyleMode.DEFAULT_THEME)
    val appStyleMode: StateFlow<AppStyleMode> = _appStyleMode.asStateFlow()

    private val _searchIconPosition = MutableStateFlow(SearchIconPosition.HEADER)
    val searchIconPosition: StateFlow<SearchIconPosition> = _searchIconPosition.asStateFlow()

    // --- Playback Preferences ---
    private val _defaultShuffle = MutableStateFlow(false)
    val defaultShuffle: StateFlow<Boolean> = _defaultShuffle.asStateFlow()

    private val _defaultRepeatMode = MutableStateFlow(0) // 0=Off, 1=One, 2=All
    val defaultRepeatMode: StateFlow<Int> = _defaultRepeatMode.asStateFlow()

    private val _gaplessPlayback = MutableStateFlow(true)
    val gaplessPlayback: StateFlow<Boolean> = _gaplessPlayback.asStateFlow()

    private val _replayGainNormalization = MutableStateFlow(true)
    val replayGainNormalization: StateFlow<Boolean> = _replayGainNormalization.asStateFlow()

    private val _sleepTimerDefault = MutableStateFlow(SleepTimerDefault.M30)
    val sleepTimerDefault: StateFlow<SleepTimerDefault> = _sleepTimerDefault.asStateFlow()

    private val _playbackSpeed = MutableStateFlow(1.0f)
    val playbackSpeed: StateFlow<Float> = _playbackSpeed.asStateFlow()

    private val _pauseOnAudioFocusLoss = MutableStateFlow(true)
    val pauseOnAudioFocusLoss: StateFlow<Boolean> = _pauseOnAudioFocusLoss.asStateFlow()

    private val _loudnessBoostMb = MutableStateFlow(0)
    val loudnessBoostMb: StateFlow<Int> = _loudnessBoostMb.asStateFlow()

    private val _keepScreenOn = MutableStateFlow(false)
    val keepScreenOn: StateFlow<Boolean> = _keepScreenOn.asStateFlow()

    private val _videoInPlayer = MutableStateFlow(false)
    val videoInPlayer: StateFlow<Boolean> = _videoInPlayer.asStateFlow()

    private val _dolbyAtmosEnabled = MutableStateFlow(false)
    val dolbyAtmosEnabled: StateFlow<Boolean> = _dolbyAtmosEnabled.asStateFlow()

    private val _eightDAudioEnabled = MutableStateFlow(false)
    val eightDAudioEnabled: StateFlow<Boolean> = _eightDAudioEnabled.asStateFlow()

    private val _losslessAudioEnabled = MutableStateFlow(false)
    val losslessAudioEnabled: StateFlow<Boolean> = _losslessAudioEnabled.asStateFlow()

    // --- Music Library Preferences ---
    private val _filterShortTracks = MutableStateFlow(true) // Skip tracks < 30s
    val filterShortTracks: StateFlow<Boolean> = _filterShortTracks.asStateFlow()

    private val _scanHiddenFolders = MutableStateFlow(false)
    val scanHiddenFolders: StateFlow<Boolean> = _scanHiddenFolders.asStateFlow()

    private val _excludedFolders = MutableStateFlow(listOf("WhatsApp Audio", "Android/data", "Voice Recorder"))
    val excludedFolders: StateFlow<List<String>> = _excludedFolders.asStateFlow()

    // --- AI Helper Preferences ---
    private val _aiAutoEnrichOnScan = MutableStateFlow(true)
    val aiAutoEnrichOnScan: StateFlow<Boolean> = _aiAutoEnrichOnScan.asStateFlow()

    private val _aiAutoApplyHighConfidence = MutableStateFlow(false)
    val aiAutoApplyHighConfidence: StateFlow<Boolean> = _aiAutoApplyHighConfidence.asStateFlow()

    private val _networkWifiOnly = MutableStateFlow(true)
    val networkWifiOnly: StateFlow<Boolean> = _networkWifiOnly.asStateFlow()

    private val _streamResolverBaseUrl = MutableStateFlow("")
    val streamResolverBaseUrl: StateFlow<String> = _streamResolverBaseUrl.asStateFlow()

    private val _updateManifestUrl = MutableStateFlow("")
    val updateManifestUrl: StateFlow<String> = _updateManifestUrl.asStateFlow()

    private val _providerHealthNotificationsEnabled = MutableStateFlow(true)
    val providerHealthNotificationsEnabled: StateFlow<Boolean> = _providerHealthNotificationsEnabled.asStateFlow()

    private val _publicRepoUpdateCheckEnabled = MutableStateFlow(false)
    val publicRepoUpdateCheckEnabled: StateFlow<Boolean> = _publicRepoUpdateCheckEnabled.asStateFlow()

    // --- Download Destination Preferences (SAF + MediaStore Fallback) ---
    private val _downloadFolderTreeUri = MutableStateFlow("")
    val downloadFolderTreeUri: StateFlow<String> = _downloadFolderTreeUri.asStateFlow()

    private val _downloadFolderLabel = MutableStateFlow("Default (MediaStore)")
    val downloadFolderLabel: StateFlow<String> = _downloadFolderLabel.asStateFlow()

    private val _hasPromptedDownloadFolder = MutableStateFlow(false)
    val hasPromptedDownloadFolder: StateFlow<Boolean> = _hasPromptedDownloadFolder.asStateFlow()

    // --- Backup & Auto-Save Preferences (SAF Drive / Storage Folder) ---
    private val _backupFolderTreeUri = MutableStateFlow("")
    val backupFolderTreeUri: StateFlow<String> = _backupFolderTreeUri.asStateFlow()

    private val _backupFolderLabel = MutableStateFlow("No folder selected")
    val backupFolderLabel: StateFlow<String> = _backupFolderLabel.asStateFlow()

    private val _autoBackupEnabled = MutableStateFlow(false)
    val autoBackupEnabled: StateFlow<Boolean> = _autoBackupEnabled.asStateFlow()

    private val _autoBackupInterval = MutableStateFlow(AutoBackupInterval.D1)
    val autoBackupInterval: StateFlow<AutoBackupInterval> = _autoBackupInterval.asStateFlow()

    private val _lastBackupTimestampMs = MutableStateFlow(0L)
    val lastBackupTimestampMs: StateFlow<Long> = _lastBackupTimestampMs.asStateFlow()

    // --- Taste Onboarding Preferences ---
    private val _hasCompletedTasteOnboarding = MutableStateFlow(false)
    val hasCompletedTasteOnboarding: StateFlow<Boolean> = _hasCompletedTasteOnboarding.asStateFlow()

    private val _preferredMusicLanguages = MutableStateFlow<List<String>>(emptyList())
    val preferredMusicLanguages: StateFlow<List<String>> = _preferredMusicLanguages.asStateFlow()

    private val _seedArtistNames = MutableStateFlow<List<String>>(emptyList())
    val seedArtistNames: StateFlow<List<String>> = _seedArtistNames.asStateFlow()

    // --- User Profile Preferences ---
    private val _userDisplayName = MutableStateFlow("Graphene User")
    val userDisplayName: StateFlow<String> = _userDisplayName.asStateFlow()

    private val _userHandle = MutableStateFlow("@graphene")
    val userHandle: StateFlow<String> = _userHandle.asStateFlow()

    private val _userBio = MutableStateFlow("Music & Spatial Audio Enthusiast")
    val userBio: StateFlow<String> = _userBio.asStateFlow()

    private val _userAvatarUri = MutableStateFlow<String?>(null)
    val userAvatarUri: StateFlow<String?> = _userAvatarUri.asStateFlow()

    private val _userBannerUri = MutableStateFlow<String?>(null)
    val userBannerUri: StateFlow<String?> = _userBannerUri.asStateFlow()

    @kotlin.concurrent.Volatile
    private var hasLoadedStorageOnce = false

    private val ioScope = CoroutineScope(echoIoDispatcher + SupervisorJob())

    // --- Language & Text Preferences (hydrated off Main thread in init to avoid blocking Frame 0) ---
    private val _appLanguage = MutableStateFlow(AppLanguage.SYSTEM)
    val appLanguage: StateFlow<AppLanguage> = _appLanguage.asStateFlow()

    private val _preserveOriginalTitles = MutableStateFlow(true)
    val preserveOriginalTitles: StateFlow<Boolean> = _preserveOriginalTitles.asStateFlow()

    private val _preserveOriginalArtists = MutableStateFlow(true)
    val preserveOriginalArtists: StateFlow<Boolean> = _preserveOriginalArtists.asStateFlow()

    private val _originalLyricsDisplay = MutableStateFlow(true)
    val originalLyricsDisplay: StateFlow<Boolean> = _originalLyricsDisplay.asStateFlow()

    private val _transliterationDisplay = MutableStateFlow(false)
    val transliterationDisplay: StateFlow<Boolean> = _transliterationDisplay.asStateFlow()

    private val _rtlTextSupport = MutableStateFlow(false)
    val rtlTextSupport: StateFlow<Boolean> = _rtlTextSupport.asStateFlow()

    init {
        ioScope.launch {
            loadFromStorageSync()
        }
    }

    fun reloadPersistedPreferences() {
        loadFromStorageSync()
    }

    fun ensureLoadedSync() {
        if (!hasLoadedStorageOnce) {
            loadFromStorageSync()
        }
    }

    fun isTasteOnboardingExplicitlyPersisted(): Boolean =
        PlatformStorage.getString(KEY_TASTE_ONBOARDING_DONE, "").isNotBlank()

    private fun loadFromStorageSync() {
        runCatching {
            val savedTheme = PlatformStorage.getString(KEY_THEME_MODE, ThemeMode.DARK_MESH.name)
            runCatching { ThemeMode.valueOf(savedTheme) }.getOrNull()?.let { _themeMode.value = it }
            val langCode = PlatformStorage.getString(KEY_APP_LANGUAGE, "system")
            val loadedLang = AppLanguage.values().firstOrNull { it.code == langCode } ?: AppLanguage.SYSTEM
            _appLanguage.value = loadedLang
            echoStringsFor(loadedLang)
            _preserveOriginalTitles.value = PlatformStorage.getString(KEY_PRESERVE_TITLES, "true") != "false"
            _preserveOriginalArtists.value = PlatformStorage.getString(KEY_PRESERVE_ARTISTS, "true") != "false"
            _originalLyricsDisplay.value = PlatformStorage.getString(KEY_ORIGINAL_LYRICS, "true") != "false"
            _transliterationDisplay.value = PlatformStorage.getString(KEY_TRANSLITERATION, "false") == "true"
            _rtlTextSupport.value = PlatformStorage.getString(KEY_RTL_SUPPORT, "false") == "true"

            _showGridOverlay.value = PlatformStorage.getString(KEY_SHOW_GRID, "true") != "false"
            _highContrastText.value = PlatformStorage.getString(KEY_HIGH_CONTRAST, "false") == "true"
            val savedPlayerStyle = PlatformStorage.getString(KEY_PLAYER_STYLE_MODE, PlayerStyleMode.CLASSIC_GRID.name)
            val resolvedPlayerStyle = when (savedPlayerStyle) {
                "CLEAN_NO_GRID" -> PlayerStyleMode.FROST_BLUR
                else -> runCatching { PlayerStyleMode.valueOf(savedPlayerStyle) }.getOrNull()
            }
            if (resolvedPlayerStyle != null) {
                _playerStyleMode.value = resolvedPlayerStyle
            }
            val savedAppStyle = PlatformStorage.getString(KEY_APP_STYLE_MODE, AppStyleMode.DEFAULT_THEME.name)
            runCatching { AppStyleMode.valueOf(savedAppStyle) }.getOrNull()?.let {
                _appStyleMode.value = it
            }
            val savedSearchPosition = PlatformStorage.getString(KEY_SEARCH_ICON_POSITION, SearchIconPosition.HEADER.name)
            runCatching { SearchIconPosition.valueOf(savedSearchPosition) }.getOrNull()?.let {
                _searchIconPosition.value = it
            }
            _defaultShuffle.value = PlatformStorage.getString(KEY_DEFAULT_SHUFFLE, "false") == "true"
            _defaultRepeatMode.value = PlatformStorage.getString(KEY_DEFAULT_REPEAT, "0").toIntOrNull()?.coerceIn(0, 2) ?: 0
            _gaplessPlayback.value = PlatformStorage.getString(KEY_GAPLESS_PLAYBACK, "true") != "false"
            _replayGainNormalization.value = PlatformStorage.getString(KEY_REPLAY_GAIN, "true") != "false"
            PlatformStorage.getString(KEY_SLEEP_TIMER_DEFAULT, "").toIntOrNull()?.let { mins ->
                SleepTimerDefault.values().firstOrNull { it.minutes == mins }?.let { _sleepTimerDefault.value = it }
            }
            _playbackSpeed.value = PlatformStorage.getString(KEY_PLAYBACK_SPEED, "1.0").toFloatOrNull()?.coerceIn(0.5f, 2.0f) ?: 1.0f
            _pauseOnAudioFocusLoss.value = PlatformStorage.getString(KEY_PAUSE_AUDIO_FOCUS, "true") != "false"
            _loudnessBoostMb.value = PlatformStorage.getString(KEY_LOUDNESS_BOOST_MB, "0").toIntOrNull()?.coerceIn(0, 1500) ?: 0
            _keepScreenOn.value = PlatformStorage.getString(KEY_KEEP_SCREEN_ON, "false") == "true"
            _videoInPlayer.value = PlatformStorage.getString(KEY_VIDEO_IN_PLAYER, "false") == "true"
            _dolbyAtmosEnabled.value = PlatformStorage.getString(KEY_DOLBY_ATMOS_SPATIAL, "false") == "true"
            _eightDAudioEnabled.value = PlatformStorage.getString(KEY_EIGHT_D_AUDIO, "false") == "true"
            _losslessAudioEnabled.value = PlatformStorage.getString(KEY_LOSSLESS_AUDIO, "false") == "true"
            _filterShortTracks.value = PlatformStorage.getString(KEY_FILTER_SHORT_TRACKS, "true") != "false"
            _scanHiddenFolders.value = PlatformStorage.getString(KEY_SCAN_HIDDEN_FOLDERS, "false") == "true"
            _aiAutoEnrichOnScan.value = PlatformStorage.getString(KEY_AI_AUTO_ENRICH, "true") != "false"
            _aiAutoApplyHighConfidence.value = PlatformStorage.getString(KEY_AI_AUTO_APPLY, "false") == "true"
            _networkWifiOnly.value = PlatformStorage.getString(KEY_WIFI_ONLY, "true") != "false"
            _streamResolverBaseUrl.value = PlatformStorage.getString(KEY_STREAM_RESOLVER_BASE_URL, "").trim()
            _updateManifestUrl.value = PlatformStorage.getString(KEY_UPDATE_MANIFEST_URL, "").trim()
            _providerHealthNotificationsEnabled.value =
                PlatformStorage.getString(KEY_PROVIDER_HEALTH_NOTIFICATIONS, "true") != "false"
            _publicRepoUpdateCheckEnabled.value =
                PlatformStorage.getString(KEY_PUBLIC_REPO_UPDATE_CHECK, "false") == "true"
            _downloadFolderTreeUri.value = PlatformStorage.getString(KEY_DOWNLOAD_TREE_URI, "")
            _downloadFolderLabel.value = PlatformStorage.getString(KEY_DOWNLOAD_FOLDER_LABEL, "Default (MediaStore)")
                .ifBlank { "Default (MediaStore)" }
            _hasPromptedDownloadFolder.value = PlatformStorage.getString(KEY_DOWNLOAD_FOLDER_PROMPTED, "false") == "true"

            val savedBackupUri = PlatformStorage.getString(KEY_BACKUP_TREE_URI, "").trim()
            _backupFolderTreeUri.value = savedBackupUri
            _backupFolderLabel.value = PlatformStorage.getString(KEY_BACKUP_FOLDER_LABEL, "No folder selected")
                .ifBlank { "No folder selected" }
            _autoBackupEnabled.value = savedBackupUri.isNotBlank() &&
                PlatformStorage.getString(KEY_AUTO_BACKUP_ENABLED, "false") == "true"
            val savedInterval = PlatformStorage.getString(KEY_AUTO_BACKUP_INTERVAL, AutoBackupInterval.D1.name)
            runCatching { AutoBackupInterval.valueOf(savedInterval) }.getOrNull()?.let {
                _autoBackupInterval.value = it
            }
            _lastBackupTimestampMs.value = PlatformStorage.getString(KEY_LAST_BACKUP_TIMESTAMP_MS, "0")
                .toLongOrNull()?.coerceAtLeast(0L) ?: 0L

            _hasCompletedTasteOnboarding.value =
                PlatformStorage.getString(KEY_TASTE_ONBOARDING_DONE, "false") == "true"
            _preferredMusicLanguages.value = PlatformStorage.getString(KEY_PREFERRED_MUSIC_LANGUAGES, "")
                .split("\n")
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .distinct()
            _seedArtistNames.value = PlatformStorage.getString(KEY_SEED_ARTIST_NAMES, "")
                .split("\n")
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .distinct()

            _userDisplayName.value = PlatformStorage.getString(KEY_USER_DISPLAY_NAME, "Graphene User")
                .ifBlank { "Graphene User" }
            _userHandle.value = PlatformStorage.getString(KEY_USER_HANDLE, "@graphene")
                .ifBlank { "@graphene" }
            _userBio.value = PlatformStorage.getString(KEY_USER_BIO, "Music & Spatial Audio Enthusiast")
                .ifBlank { "Music & Spatial Audio Enthusiast" }
            val savedAvatar = PlatformStorage.getString(KEY_USER_AVATAR_URI, "").trim()
            _userAvatarUri.value = savedAvatar.takeIf {
                it.isNotEmpty() && (!it.startsWith("/") || PlatformStorage.isLocalCoverReadable(it))
            }
            val savedBanner = PlatformStorage.getString(KEY_USER_BANNER_URI, "").trim()
            _userBannerUri.value = savedBanner.takeIf {
                it.isNotEmpty() && (!it.startsWith("/") || PlatformStorage.isLocalCoverReadable(it))
            }
            hasLoadedStorageOnce = true

            com.echo.musicplayer.audiofx.PlatformAudioEffectManager.setLoudnessGain(_loudnessBoostMb.value)
            refreshCacheStats()
        }
    }

    fun refreshCacheStats() {
        try {
            val (covCount, covMb) = PlatformStorage.getCachedSongCoverStats()
            _cachedArtworkCount.value = covCount
            _cachedArtworkSizeMb.value = ((covMb * 10f).toInt() / 10f)
            val lyricsCount = com.echo.musicplayer.lyrics.repository.LyricsRepository.instance.getCachedLyricsCount()
            _cachedLyricsCount.value = lyricsCount
        } catch (_: Throwable) {}
    }

    // --- Storage & Cache State ---
    private val _cachedArtworkSizeMb = MutableStateFlow(18.4f)
    val cachedArtworkSizeMb: StateFlow<Float> = _cachedArtworkSizeMb.asStateFlow()

    private val _cachedArtworkCount = MutableStateFlow(54)
    val cachedArtworkCount: StateFlow<Int> = _cachedArtworkCount.asStateFlow()

    private val _cachedLyricsCount = MutableStateFlow(12)
    val cachedLyricsCount: StateFlow<Int> = _cachedLyricsCount.asStateFlow()

    private val _cachedMetadataCount = MutableStateFlow(19)
    val cachedMetadataCount: StateFlow<Int> = _cachedMetadataCount.asStateFlow()

    // Actions
    fun setThemeMode(mode: ThemeMode) {
        _themeMode.value = mode
        PlatformStorage.setString(KEY_THEME_MODE, mode.name)
    }
    fun toggleGridOverlay() {
        val v = !_showGridOverlay.value
        _showGridOverlay.value = v
        PlatformStorage.setString(KEY_SHOW_GRID, v.toString())
    }
    fun toggleBackgroundGrid() = toggleGridOverlay()
    fun toggleHighContrastText() {
        val v = !_highContrastText.value
        _highContrastText.value = v
        PlatformStorage.setString(KEY_HIGH_CONTRAST, v.toString())
    }
    fun setPlayerStyleMode(mode: PlayerStyleMode) {
        if (_playerStyleMode.value == mode) return
        _playerStyleMode.value = mode
        PlatformStorage.setString(KEY_PLAYER_STYLE_MODE, mode.name)
    }

    fun setAppStyleMode(mode: AppStyleMode) {
        if (_appStyleMode.value == mode) return
        _appStyleMode.value = mode
        PlatformStorage.setString(KEY_APP_STYLE_MODE, mode.name)
    }

    fun setSearchIconPosition(position: SearchIconPosition) {
        if (_searchIconPosition.value == position) return
        _searchIconPosition.value = position
        PlatformStorage.setString(KEY_SEARCH_ICON_POSITION, position.name)
    }

    fun toggleDefaultShuffle() {
        val v = !_defaultShuffle.value
        _defaultShuffle.value = v
        PlatformStorage.setString(KEY_DEFAULT_SHUFFLE, v.toString())
    }
    fun setDefaultRepeatMode(mode: Int) {
        val m = mode % 3
        _defaultRepeatMode.value = m
        PlatformStorage.setString(KEY_DEFAULT_REPEAT, m.toString())
    }
    fun toggleGaplessPlayback() {
        val v = !_gaplessPlayback.value
        _gaplessPlayback.value = v
        PlatformStorage.setString(KEY_GAPLESS_PLAYBACK, v.toString())
    }
    fun toggleReplayGain() {
        val v = !_replayGainNormalization.value
        _replayGainNormalization.value = v
        PlatformStorage.setString(KEY_REPLAY_GAIN, v.toString())
    }
    fun setSleepTimerDefault(timer: SleepTimerDefault) {
        _sleepTimerDefault.value = timer
        PlatformStorage.setString(KEY_SLEEP_TIMER_DEFAULT, timer.minutes.toString())
    }

    fun setPlaybackSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.5f, 2.0f)
        _playbackSpeed.value = clamped
        PlatformStorage.setString(KEY_PLAYBACK_SPEED, clamped.toString())
        com.echo.musicplayer.playback.EchoPlaybackManager.instance.setPlaybackSpeed(clamped)
    }

    fun togglePauseOnAudioFocusLoss() {
        val v = !_pauseOnAudioFocusLoss.value
        _pauseOnAudioFocusLoss.value = v
        PlatformStorage.setString(KEY_PAUSE_AUDIO_FOCUS, v.toString())
    }

    fun setLoudnessBoostMb(boostMb: Int) {
        val clamped = boostMb.coerceIn(0, 1500)
        _loudnessBoostMb.value = clamped
        PlatformStorage.setString(KEY_LOUDNESS_BOOST_MB, clamped.toString())
        com.echo.musicplayer.audiofx.PlatformAudioEffectManager.setLoudnessGain(clamped)
    }

    fun toggleKeepScreenOn() {
        val v = !_keepScreenOn.value
        _keepScreenOn.value = v
        PlatformStorage.setString(KEY_KEEP_SCREEN_ON, v.toString())
    }

    fun toggleVideoInPlayer() {
        setVideoInPlayer(!_videoInPlayer.value)
    }

    fun setVideoInPlayer(enabled: Boolean) {
        if (_videoInPlayer.value == enabled) return
        _videoInPlayer.value = enabled
        PlatformStorage.setString(KEY_VIDEO_IN_PLAYER, enabled.toString())
    }

    fun toggleDolbyAtmos() {
        val v = !_dolbyAtmosEnabled.value
        _dolbyAtmosEnabled.value = v
        PlatformStorage.setString(KEY_DOLBY_ATMOS_SPATIAL, v.toString())
        com.echo.musicplayer.audiofx.PlatformAudioEffectManager.setSpatialAudioEnabled(v)
    }

    fun toggleEightDAudio() {
        val v = !_eightDAudioEnabled.value
        _eightDAudioEnabled.value = v
        PlatformStorage.setString(KEY_EIGHT_D_AUDIO, v.toString())
        com.echo.musicplayer.audiofx.PlatformAudioEffectManager.setEightDAudioEnabled(v)
    }

    fun setLosslessAudioEnabled(enabled: Boolean) {
        if (_losslessAudioEnabled.value == enabled) return
        _losslessAudioEnabled.value = enabled
        PlatformStorage.setString(KEY_LOSSLESS_AUDIO, enabled.toString())
    }

    fun toggleLosslessAudio() {
        setLosslessAudioEnabled(!_losslessAudioEnabled.value)
    }

    fun toggleFilterShortTracks() {
        val v = !_filterShortTracks.value
        _filterShortTracks.value = v
        PlatformStorage.setString(KEY_FILTER_SHORT_TRACKS, v.toString())
    }
    fun toggleScanHiddenFolders() {
        val v = !_scanHiddenFolders.value
        _scanHiddenFolders.value = v
        PlatformStorage.setString(KEY_SCAN_HIDDEN_FOLDERS, v.toString())
    }

    fun setProviderHealthNotificationsEnabled(enabled: Boolean) {
        _providerHealthNotificationsEnabled.value = enabled
        PlatformStorage.setString(KEY_PROVIDER_HEALTH_NOTIFICATIONS, enabled.toString())
    }

    fun toggleProviderHealthNotifications() {
        setProviderHealthNotificationsEnabled(!_providerHealthNotificationsEnabled.value)
    }

    fun setPublicRepoUpdateCheckEnabled(enabled: Boolean) {
        _publicRepoUpdateCheckEnabled.value = enabled
        PlatformStorage.setString(KEY_PUBLIC_REPO_UPDATE_CHECK, enabled.toString())
    }

    fun togglePublicRepoUpdateCheck() {
        setPublicRepoUpdateCheckEnabled(!_publicRepoUpdateCheckEnabled.value)
    }
    fun addExcludedFolder(folder: String) {
        if (folder.isNotBlank() && !_excludedFolders.value.contains(folder)) {
            _excludedFolders.value = _excludedFolders.value + folder
        }
    }
    fun removeExcludedFolder(folder: String) {
        _excludedFolders.value = _excludedFolders.value.filter { it != folder }
    }

    fun toggleAiAutoEnrich() {
        val v = !_aiAutoEnrichOnScan.value
        _aiAutoEnrichOnScan.value = v
        PlatformStorage.setString(KEY_AI_AUTO_ENRICH, v.toString())
    }
    fun toggleAiAutoApply() {
        val v = !_aiAutoApplyHighConfidence.value
        _aiAutoApplyHighConfidence.value = v
        PlatformStorage.setString(KEY_AI_AUTO_APPLY, v.toString())
    }
    fun toggleNetworkWifiOnly() {
        val v = !_networkWifiOnly.value
        _networkWifiOnly.value = v
        PlatformStorage.setString(KEY_WIFI_ONLY, v.toString())
    }

    fun setDownloadFolder(treeUri: String, displayLabel: String) {
        val cleanUri = treeUri.trim()
        val cleanLabel = displayLabel.trim().ifBlank { "Selected Folder" }
        _downloadFolderTreeUri.value = cleanUri
        _downloadFolderLabel.value = cleanLabel
        _hasPromptedDownloadFolder.value = true
        PlatformStorage.setString(KEY_DOWNLOAD_TREE_URI, cleanUri)
        PlatformStorage.setString(KEY_DOWNLOAD_FOLDER_LABEL, cleanLabel)
        PlatformStorage.setString(KEY_DOWNLOAD_FOLDER_PROMPTED, "true")
    }

    fun clearDownloadFolder() {
        val prev = _downloadFolderTreeUri.value
        _downloadFolderTreeUri.value = ""
        _downloadFolderLabel.value = "Default (MediaStore)"
        PlatformStorage.setString(KEY_DOWNLOAD_TREE_URI, "")
        PlatformStorage.setString(KEY_DOWNLOAD_FOLDER_LABEL, "Default (MediaStore)")
        if (prev.isNotBlank()) {
            com.echo.musicplayer.platform.PlatformDownloadFolderPicker.releasePersistedFolder(prev)
        }
    }

    fun markDownloadFolderPromptSkipped() {
        _hasPromptedDownloadFolder.value = true
        PlatformStorage.setString(KEY_DOWNLOAD_FOLDER_PROMPTED, "true")
    }

    fun setBackupFolder(treeUri: String, displayLabel: String) {
        val cleanUri = treeUri.trim()
        val cleanLabel = displayLabel.trim().ifBlank { "Selected Folder" }
        _backupFolderTreeUri.value = cleanUri
        _backupFolderLabel.value = cleanLabel
        PlatformStorage.setString(KEY_BACKUP_TREE_URI, cleanUri)
        PlatformStorage.setString(KEY_BACKUP_FOLDER_LABEL, cleanLabel)
    }

    fun clearBackupFolder() {
        _backupFolderTreeUri.value = ""
        _backupFolderLabel.value = "No folder selected"
        _autoBackupEnabled.value = false
        PlatformStorage.setString(KEY_BACKUP_TREE_URI, "")
        PlatformStorage.setString(KEY_BACKUP_FOLDER_LABEL, "No folder selected")
        PlatformStorage.setString(KEY_AUTO_BACKUP_ENABLED, "false")
    }

    fun setAutoBackupEnabled(enabled: Boolean): Boolean {
        val currentFolder = _backupFolderTreeUri.value.ifBlank {
            PlatformStorage.getString(KEY_BACKUP_TREE_URI, "").trim().also {
                if (it.isNotEmpty()) _backupFolderTreeUri.value = it
            }
        }
        if (enabled && currentFolder.isBlank()) {
            _autoBackupEnabled.value = false
            PlatformStorage.setString(KEY_AUTO_BACKUP_ENABLED, "false")
            return false
        }
        _autoBackupEnabled.value = enabled
        PlatformStorage.setString(KEY_AUTO_BACKUP_ENABLED, enabled.toString())
        return true
    }

    fun setAutoBackupInterval(interval: AutoBackupInterval) {
        _autoBackupInterval.value = interval
        PlatformStorage.setString(KEY_AUTO_BACKUP_INTERVAL, interval.name)
    }

    fun setLastBackupTimestampMs(timestampMs: Long) {
        val safeTs = timestampMs.coerceAtLeast(0L)
        _lastBackupTimestampMs.value = safeTs
        PlatformStorage.setString(KEY_LAST_BACKUP_TIMESTAMP_MS, safeTs.toString())
    }

    fun clearArtworkCache() {
        ioScope.launch {
            PlatformStorage.clearAllCachedSongCovers()
            com.echo.musicplayer.ui.image.ArtworkCache.clearAll()
            _cachedArtworkSizeMb.value = 0.0f
            _cachedArtworkCount.value = 0
        }
    }

    fun clearLyricsCache() {
        _cachedLyricsCount.value = 0
    }

    fun clearMetadataCache() {
        _cachedMetadataCount.value = 0
    }

    fun setAppLanguage(lang: AppLanguage) {
        _appLanguage.value = lang
        echoStringsFor(lang)
        PlatformStorage.setString(KEY_APP_LANGUAGE, lang.code)
    }

    fun togglePreserveOriginalTitles() {
        val newVal = !_preserveOriginalTitles.value
        _preserveOriginalTitles.value = newVal
        PlatformStorage.setString(KEY_PRESERVE_TITLES, newVal.toString())
    }

    fun togglePreserveOriginalArtists() {
        val newVal = !_preserveOriginalArtists.value
        _preserveOriginalArtists.value = newVal
        PlatformStorage.setString(KEY_PRESERVE_ARTISTS, newVal.toString())
    }

    fun toggleOriginalLyricsDisplay() {
        val newVal = !_originalLyricsDisplay.value
        _originalLyricsDisplay.value = newVal
        PlatformStorage.setString(KEY_ORIGINAL_LYRICS, newVal.toString())
    }

    fun toggleTransliterationDisplay() {
        val newVal = !_transliterationDisplay.value
        _transliterationDisplay.value = newVal
        PlatformStorage.setString(KEY_TRANSLITERATION, newVal.toString())
    }

    fun toggleRtlTextSupport() {
        val newVal = !_rtlTextSupport.value
        _rtlTextSupport.value = newVal
        PlatformStorage.setString(KEY_RTL_SUPPORT, newVal.toString())
    }

    fun setHasCompletedTasteOnboarding(completed: Boolean) {
        _hasCompletedTasteOnboarding.value = completed
        PlatformStorage.setString(KEY_TASTE_ONBOARDING_DONE, completed.toString())
    }

    fun setTasteOnboardingSelections(languages: List<String>, artistNames: List<String>) {
        val cleanLanguages = languages.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        val cleanArtists = artistNames.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        _preferredMusicLanguages.value = cleanLanguages
        _seedArtistNames.value = cleanArtists
        _hasCompletedTasteOnboarding.value = true
        PlatformStorage.setString(KEY_PREFERRED_MUSIC_LANGUAGES, cleanLanguages.joinToString("\n"))
        PlatformStorage.setString(KEY_SEED_ARTIST_NAMES, cleanArtists.joinToString("\n"))
        PlatformStorage.setString(KEY_TASTE_ONBOARDING_DONE, "true")
    }

    fun resetTasteOnboarding() {
        _hasCompletedTasteOnboarding.value = false
        PlatformStorage.setString(KEY_TASTE_ONBOARDING_DONE, "false")
    }

    fun setUserDisplayName(name: String) {
        val clean = name.trim().ifBlank { "Graphene User" }
        _userDisplayName.value = clean
        PlatformStorage.setString(KEY_USER_DISPLAY_NAME, clean)
    }

    fun setUserHandle(handle: String) {
        val raw = handle.trim().ifBlank { "graphene" }
        val formatted = if (raw.startsWith("@")) raw else "@$raw"
        _userHandle.value = formatted
        PlatformStorage.setString(KEY_USER_HANDLE, formatted)
    }

    fun setUserBio(bio: String) {
        val clean = bio.trim().ifBlank { "Music & Spatial Audio Enthusiast" }
        _userBio.value = clean
        PlatformStorage.setString(KEY_USER_BIO, clean)
    }

    fun setUserAvatarUri(uri: String?) {
        val clean = uri?.trim()?.takeIf { it.isNotEmpty() }
        _userAvatarUri.value = clean
        PlatformStorage.setString(KEY_USER_AVATAR_URI, clean.orEmpty())
    }

    fun setUserBannerUri(uri: String?) {
        val clean = uri?.trim()?.takeIf { it.isNotEmpty() }
        _userBannerUri.value = clean
        PlatformStorage.setString(KEY_USER_BANNER_URI, clean.orEmpty())
    }

    fun setStreamResolverBaseUrl(url: String) {
        val clean = url.trim().trimEnd('/')
        _streamResolverBaseUrl.value = clean
        PlatformStorage.setString(KEY_STREAM_RESOLVER_BASE_URL, clean)
    }

    fun setUpdateManifestUrl(url: String) {
        val clean = url.trim()
        _updateManifestUrl.value = clean
        PlatformStorage.setString(KEY_UPDATE_MANIFEST_URL, clean)
    }

    fun resetAllPreferences() {
        _themeMode.value = ThemeMode.DARK_MESH
        PlatformStorage.setString(KEY_THEME_MODE, ThemeMode.DARK_MESH.name)
        _showGridOverlay.value = true
        _highContrastText.value = false
        _playerStyleMode.value = PlayerStyleMode.CLASSIC_GRID
        _appStyleMode.value = AppStyleMode.DEFAULT_THEME
        _searchIconPosition.value = SearchIconPosition.HEADER
        _defaultShuffle.value = false
        _defaultRepeatMode.value = 0
        _gaplessPlayback.value = true
        _replayGainNormalization.value = true
        _sleepTimerDefault.value = SleepTimerDefault.M30
        _playbackSpeed.value = 1.0f
        _pauseOnAudioFocusLoss.value = true
        _loudnessBoostMb.value = 0
        _keepScreenOn.value = false
        _videoInPlayer.value = false
        _dolbyAtmosEnabled.value = false
        _eightDAudioEnabled.value = false
        _losslessAudioEnabled.value = false
        com.echo.musicplayer.playback.EchoPlaybackManager.instance.setPlaybackSpeed(1.0f)
        com.echo.musicplayer.audiofx.PlatformAudioEffectManager.setLoudnessGain(0)
        com.echo.musicplayer.audiofx.PlatformAudioEffectManager.setSpatialAudioEnabled(false)
        com.echo.musicplayer.audiofx.PlatformAudioEffectManager.setEightDAudioEnabled(false)
        _filterShortTracks.value = true
        _scanHiddenFolders.value = false
        _excludedFolders.value = listOf("WhatsApp Audio", "Android/data", "Voice Recorder")
        _aiAutoEnrichOnScan.value = true
        _aiAutoApplyHighConfidence.value = false
        _networkWifiOnly.value = true
        clearDownloadFolder()
        _hasPromptedDownloadFolder.value = false
        PlatformStorage.setString(KEY_DOWNLOAD_FOLDER_PROMPTED, "false")
        refreshCacheStats()
        _appLanguage.value = AppLanguage.SYSTEM
        echoStringsFor(AppLanguage.SYSTEM)
        _preserveOriginalTitles.value = true
        _preserveOriginalArtists.value = true
        _originalLyricsDisplay.value = true
        _transliterationDisplay.value = false
        _rtlTextSupport.value = false
        PlatformStorage.setString(KEY_SHOW_GRID, "true")
        PlatformStorage.setString(KEY_HIGH_CONTRAST, "false")
        PlatformStorage.setString(KEY_PLAYER_STYLE_MODE, PlayerStyleMode.CLASSIC_GRID.name)
        PlatformStorage.setString(KEY_APP_STYLE_MODE, AppStyleMode.DEFAULT_THEME.name)
        PlatformStorage.setString(KEY_SEARCH_ICON_POSITION, SearchIconPosition.HEADER.name)
        PlatformStorage.setString(KEY_DEFAULT_SHUFFLE, "false")
        PlatformStorage.setString(KEY_DEFAULT_REPEAT, "0")
        PlatformStorage.setString(KEY_GAPLESS_PLAYBACK, "true")
        PlatformStorage.setString(KEY_REPLAY_GAIN, "true")
        PlatformStorage.setString(KEY_SLEEP_TIMER_DEFAULT, "30")
        PlatformStorage.setString(KEY_PLAYBACK_SPEED, "1.0")
        PlatformStorage.setString(KEY_PAUSE_AUDIO_FOCUS, "true")
        PlatformStorage.setString(KEY_LOUDNESS_BOOST_MB, "0")
        PlatformStorage.setString(KEY_KEEP_SCREEN_ON, "false")
        PlatformStorage.setString(KEY_VIDEO_IN_PLAYER, "false")
        PlatformStorage.setString(KEY_DOLBY_ATMOS_SPATIAL, "false")
        PlatformStorage.setString(KEY_EIGHT_D_AUDIO, "false")
        PlatformStorage.setString(KEY_LOSSLESS_AUDIO, "false")
        PlatformStorage.setString(KEY_FILTER_SHORT_TRACKS, "true")
        PlatformStorage.setString(KEY_SCAN_HIDDEN_FOLDERS, "false")
        PlatformStorage.setString(KEY_AI_AUTO_ENRICH, "true")
        PlatformStorage.setString(KEY_AI_AUTO_APPLY, "false")
        PlatformStorage.setString(KEY_WIFI_ONLY, "true")
        PlatformStorage.setString(KEY_APP_LANGUAGE, "system")
        PlatformStorage.setString(KEY_PRESERVE_TITLES, "true")
        PlatformStorage.setString(KEY_PRESERVE_ARTISTS, "true")
        PlatformStorage.setString(KEY_ORIGINAL_LYRICS, "true")
        PlatformStorage.setString(KEY_TRANSLITERATION, "false")
        PlatformStorage.setString(KEY_RTL_SUPPORT, "false")
    }

    companion object {
        const val KEY_THEME_MODE = "echo_pref_theme_mode"
        const val KEY_SHOW_GRID = "echo_pref_show_grid"
        const val KEY_HIGH_CONTRAST = "echo_pref_high_contrast"
        const val KEY_PLAYER_STYLE_MODE = "echo_pref_player_style_mode"
        const val KEY_APP_STYLE_MODE = "echo_pref_app_style_mode"
        const val KEY_SEARCH_ICON_POSITION = "echo_pref_search_icon_position"
        const val KEY_DEFAULT_SHUFFLE = "echo_pref_default_shuffle"
        const val KEY_DEFAULT_REPEAT = "echo_pref_default_repeat"
        const val KEY_GAPLESS_PLAYBACK = "echo_pref_gapless_playback"
        const val KEY_REPLAY_GAIN = "echo_pref_replay_gain"
        const val KEY_SLEEP_TIMER_DEFAULT = "echo_pref_sleep_timer_default"
        const val KEY_PLAYBACK_SPEED = "echo_pref_playback_speed"
        const val KEY_PAUSE_AUDIO_FOCUS = "echo_pref_pause_audio_focus"
        const val KEY_LOUDNESS_BOOST_MB = "echo_pref_loudness_boost_mb"
        const val KEY_KEEP_SCREEN_ON = "echo_pref_keep_screen_on"
        const val KEY_VIDEO_IN_PLAYER = "echo_pref_video_in_player"
        const val KEY_DOLBY_ATMOS_SPATIAL = "echo_pref_dolby_atmos_spatial"
        const val KEY_EIGHT_D_AUDIO = "echo_pref_eight_d_audio"
        const val KEY_LOSSLESS_AUDIO = "echo_pref_lossless_audio"
        const val KEY_FILTER_SHORT_TRACKS = "echo_pref_filter_short_tracks"
        const val KEY_SCAN_HIDDEN_FOLDERS = "echo_pref_scan_hidden_folders"
        const val KEY_AI_AUTO_ENRICH = "echo_pref_ai_auto_enrich"
        const val KEY_AI_AUTO_APPLY = "echo_pref_ai_auto_apply"
        const val KEY_WIFI_ONLY = "echo_pref_wifi_only"
        const val KEY_APP_LANGUAGE = "echo_pref_app_language"
        const val KEY_PRESERVE_TITLES = "echo_pref_preserve_titles"
        const val KEY_PRESERVE_ARTISTS = "echo_pref_preserve_artists"
        const val KEY_ORIGINAL_LYRICS = "echo_pref_original_lyrics"
        const val KEY_TRANSLITERATION = "echo_pref_transliteration"
        const val KEY_RTL_SUPPORT = "echo_pref_rtl_support"
        const val KEY_DOWNLOAD_TREE_URI = "echo_pref_download_tree_uri"
        const val KEY_DOWNLOAD_FOLDER_LABEL = "echo_pref_download_folder_label"
        const val KEY_DOWNLOAD_FOLDER_PROMPTED = "echo_pref_download_folder_prompted"
        const val KEY_BACKUP_TREE_URI = "echo_pref_backup_tree_uri"
        const val KEY_BACKUP_FOLDER_LABEL = "echo_pref_backup_folder_label"
        const val KEY_AUTO_BACKUP_ENABLED = "echo_pref_auto_backup_enabled"
        const val KEY_AUTO_BACKUP_INTERVAL = "echo_pref_auto_backup_interval"
        const val KEY_LAST_BACKUP_TIMESTAMP_MS = "echo_pref_last_backup_ts"
        const val KEY_TASTE_ONBOARDING_DONE = "echo_pref_taste_onboarding_done"
        const val KEY_PREFERRED_MUSIC_LANGUAGES = "echo_pref_preferred_music_languages"
        const val KEY_SEED_ARTIST_NAMES = "echo_pref_seed_artist_names"
        const val KEY_USER_DISPLAY_NAME = "echo_pref_user_display_name"
        const val KEY_USER_HANDLE = "echo_pref_user_handle"
        const val KEY_USER_BIO = "echo_pref_user_bio"
        const val KEY_USER_AVATAR_URI = "echo_pref_user_avatar_uri"
        const val KEY_USER_BANNER_URI = "echo_pref_user_banner_uri"
        const val KEY_STREAM_RESOLVER_BASE_URL = "echo_pref_stream_resolver_base_url"
        const val KEY_UPDATE_MANIFEST_URL = "echo_pref_update_manifest_url"
        const val KEY_PROVIDER_HEALTH_NOTIFICATIONS = "echo_pref_provider_health_notifications"
        const val KEY_PUBLIC_REPO_UPDATE_CHECK = "echo_pref_public_repo_update_check"

        val instance: EchoPreferencesManager by lazy { EchoPreferencesManager() }
    }
}
