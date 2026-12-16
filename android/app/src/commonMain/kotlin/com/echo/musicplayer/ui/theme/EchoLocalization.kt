package com.echo.musicplayer.ui.theme

import androidx.compose.runtime.staticCompositionLocalOf
import com.echo.musicplayer.platform.systemLanguageCode
import com.echo.musicplayer.settings.AppLanguage
import com.echo.musicplayer.ui.navigation.EchoScreen

/**
 * Full-app UI string bundle for ECHO.
 * Covers navigation headers, all screens, dialogs, bottom sheets, Settings, and status messages.
 * Song titles, album names, and artist names are kept intact from local audio metadata.
 */
interface EchoStrings {
    // Navigation & Shell
    val navHome: String
    val navLibrary: String
    val navSongs: String
    val navPlaylist: String
    val navArtist: String
    val navHistory: String
    val navAi: String
    val navSettings: String
    val navSearch: String
    val navPlayer: String
    val navDirectory: String
    val navProfile: String
    val engineFooter: String
    val likedSongListTitle: String
    val likedSongs: String

    // Home & History
    val historySectionHeader: String
    val noListeningHistory: String
    val noListeningHistorySubtitle: String

    // Library, Songs, Search & Directory
    val tabAll: String
    val tabSongs: String
    val tabAlbums: String
    val tabArtists: String
    val tabPlaylists: String
    val tabFolders: String
    val sortAndRandomize: String
    val sortTitle: String
    val sortArtist: String
    val sortDuration: String
    val sortLiked: String
    val sortByPrefix: String
    val randomizeShuffleSongs: String
    val noSongsAvailable: String
    val libraryEmptySubtitle: String
    val libraryEmptyHint: String
    val scanDevice: String
    val searchPlaceholder: String
    val popularInLibrary: String
    val featuredArtists: String
    val noMatchesFoundPrefix: String
    val trySearchingSubtitle: String
    val searchSectionSongs: String
    val searchSectionArtists: String
    val searchSectionAlbums: String
    val searchSectionPlaylists: String
    val trackSingular: String
    val trackPlural: String
    val songsUnit: String
    val folderHeader: String
    val unknownFolder: String
    val scanDeviceMusic: String
    val scanningMusic: String

    // Playlist & AddToPlaylist
    val createPlaylistNewLine: String
    val createPlaylistTitle: String
    val play: String
    val sortByCustomOrder: String
    val changeOrder: String
    val addSongsToPlaylist: String
    val removeFromPlaylist: String
    val editPlaylistName: String
    val tapToChooseCoverGallery: String
    val deletePlaylist: String
    val playlistEmpty: String
    val playlistAddSongsHint: String
    val addToPlaylistUpper: String
    val saveTrackPrefix: String
    val createNewPlaylist: String
    val newPlaylistName: String
    val playlistNamePlaceholder: String
    val pleaseEnterPlaylistName: String
    val createAndAdd: String
    val added: String
    val add: String

    // Artist & Artist Options
    val artistWord: String
    val groupWord: String
    val ofWord: String
    val verifiedArtistBiography: String
    val noSongsFoundFor: String
    val artistOptionsManagement: String
    val editArtistName: String
    val editArtistNameSub: String
    val editArtistNameUpper: String
    val editArtistNameDesc: String
    val previewUpper: String
    val artistNameLabel: String
    val changeArtistPhoto: String
    val changeArtistPhotoSub: String
    val changeArtistPhotoUpper: String
    val changeArtistPhotoDesc: String
    val choosePhotoGallery: String
    val onlineRefreshDeezerWiki: String
    val searching: String
    val searchingDeezerWiki: String
    val noPhotoFoundOnline: String
    val photoSelectedGallery: String
    val couldNotDecodeImage: String
    val selectLocalOfflinePhoto: String
    val applyPhoto: String
    val restoreOriginalArtistName: String
    val revertBackToPrefix: String
    val keepOriginalMetadataName: String
    val restoreRetrievedArtistPhoto: String
    val revertOfficialOnlinePhoto: String

    // Player, Lyrics & Sheets
    val lyricsHeader: String
    val completeLyrics: String
    val partialLyrics: String
    val unavailable: String
    val offlineCached: String
    val searchingLyrics: String
    val queryingLrclibPrefix: String
    val connectionError: String
    val noLyricsAvailable: String
    val tapToAddLyricsManually: String
    val syncedTimeTags: String
    val plainLyrics: String
    val noLyricsForSong: String
    val tapEditAddLyrics: String
    val syncedPlainSupported: String
    val manualLyricsHint: String
    val lyricsTextRequired: String
    val manualLyricsPlaceholder: String
    val remove: String
    val saveLyrics: String
    val pleaseEnterLyrics: String

    // Song Options & Edit Details & Track Info & Equalizer & Sleep Timer
    val playNext: String
    val playNextSub: String
    val playRandomTrack: String
    val playRandomTrackSub: String
    val addToPlaylist: String
    val addToPlaylistSub: String
    val addToLikedSongs: String
    val removeFromLikedSongs: String
    val inFavoriteCollection: String
    val saveToFavorites: String
    val addEditLyrics: String
    val addEditLyricsSub: String
    val viewArtistPrefix: String
    val viewArtistSub: String
    val downloadCover: String
    val downloadingCover: String
    val downloadCoverHint: String
    val doubleTapYtBadge: String
    val searchingItunes: String
    val searchingItunesToast: String
    val searchingYoutube: String
    val downloadingYoutubeToast: String
    val editSongDetails: String
    val editSongDetailsSub: String
    val trackInformation: String
    val trackInformationSub: String
    val editSongDetailsUpper: String
    val albumCoverArtUpper: String
    val customizeCoverArtwork: String
    val chooseImageDevice: String
    val restoreOriginal: String
    val orEnterUrlPath: String
    val songTitleRequired: String
    val artistNameUpper: String
    val genreUpper: String
    val albumNameUpper: String
    val yearUpper: String
    val saveChanges: String
    val graphicEqualizer: String
    val dspPresets: String
    val fineTuneBands: String
    val applySoundProfile: String
    val sleepTimerUpper: String
    val trackInformationUpper: String
    val sleepOff: String
    val sleepStopAfter: String
    val codecLabel: String
    val bitrateLabel: String
    val sampleRateLabel: String
    val durationLabel: String
    val fileSizeLabel: String
    val filePathLabel: String

    // AI Hub
    val aiResolveNamesTitle: String
    val aiResolveNamesSub: String
    val aiResolveNamesBtn: String
    val aiSongCoverTitle: String
    val aiSongCoverSub: String
    val aiSongCoverBtn: String
    val aiArtistCoverTitle: String
    val aiArtistCoverSub: String
    val aiArtistCoverBtn: String
    val aiLyricsTitle: String
    val aiLyricsSub: String
    val aiLyricsBtn: String
    val whatChanged: String
    val clear: String
    val sourceWord: String
    val coverArtProviders: String
    val itunesProvider: String
    val primary: String
    val coverArtArchiveProvider: String
    val fallback: String
    val youtubeProvider: String
    val fallback2: String
    val offlineSecurityTitle: String
    val offlineSecurityDesc: String
    val statusReady: String
    val statusDownloading: String
    val statusComplete: String
    val statusError: String
    val downloadingEllipsis: String
    val cancel: String
    val redownload: String
    val undo: String
    val understood: String
    val processedWord: String
    val unavailableWord: String

    // Settings & Permissions & Scanner
    val secAppearance: String
    val secPlaybackAudio: String
    val secMusicLibraryScanner: String
    val secAiHelperMetadata: String
    val secStorageCache: String
    val secLanguageText: String
    val secAboutEcho: String
    val themeLabel: String
    val themeDarkMesh: String
    val themeLight: String
    val themeAmoled: String
    val showGridOverlay: String
    val showGridOverlaySub: String
    val highContrastText: String
    val highContrastTextSub: String
    val defaultShuffle: String
    val defaultShuffleSub: String
    val defaultRepeatMode: String
    val repeatOff: String
    val repeatOne: String
    val repeatAll: String
    val gaplessPlayback: String
    val gaplessPlaybackSub: String
    val replayGain: String
    val replayGainSub: String
    val sleepTimerDefaultLabel: String
    val rescanLibrary: String
    val rescanLibrarySub: String
    val filterShortTracks: String
    val filterShortTracksSub: String
    val scanHiddenFolders: String
    val scanHiddenFoldersSub: String
    val excludedFolders: String
    val excludedFoldersSub: String
    val aiAutoEnrich: String
    val aiAutoEnrichSub: String
    val aiAutoApply: String
    val aiAutoApplySub: String
    val wifiOnly: String
    val wifiOnlySub: String
    val clearArtworkCache: String
    val clearLyricsCache: String
    val clearMetadataCache: String
    val resetPreferences: String
    val resetPreferencesSub: String
    val resetPreferencesBtn: String
    val appLanguageLabel: String
    val changeBtn: String
    val selectAppLanguage: String
    val systemDefaultOption: String
    val preserveOriginalTitles: String
    val preserveOriginalTitlesSub: String
    val preserveOriginalArtists: String
    val preserveOriginalArtistsSub: String
    val originalLyricsDisplay: String
    val originalLyricsDisplaySub: String
    val transliterationDisplay: String
    val transliterationDisplaySub: String
    val rtlTextSupport: String
    val rtlTextSupportSub: String
    val appVersionLabel: String
    val audioEngineLabel: String
    val openSourceLicenses: String
    val licensesBtn: String
    val doneBtn: String
    val closeDesc: String
    val audioAccessRequired: String
    val permissionRequiredSettings: String
    val permissionDeniedBody: String
    val permissionRationaleBody: String
    val notNow: String
    val openSettings: String
    val grantAccess: String
    val scanningLibraryTitle: String
    val scanningSubtitle: String
}

val LocalEchoStrings = staticCompositionLocalOf { EchoStringsEn }

object EchoStringsRegistry {
    @kotlin.concurrent.Volatile
    var current: EchoStrings = EchoStringsEn
}

fun echoStringsFor(language: AppLanguage): EchoStrings {
    val resolvedCode = if (language == AppLanguage.SYSTEM) {
        systemLanguageCode()
    } else {
        language.code
    }
    val strings = when {
        resolvedCode.startsWith("ja") -> EchoStringsJa
        resolvedCode.startsWith("hi") -> EchoStringsHi
        resolvedCode.startsWith("ta") -> EchoStringsTa
        resolvedCode.startsWith("te") -> EchoStringsTe
        resolvedCode.startsWith("zh") -> EchoStringsZh
        resolvedCode.startsWith("ru") -> EchoStringsRu
        resolvedCode.startsWith("ko") -> EchoStringsKo
        resolvedCode.startsWith("ar") -> EchoStringsAr
        else -> EchoStringsEn
    }
    EchoStringsRegistry.current = strings
    return strings
}

fun localizedScreenTitle(screen: EchoScreen, strings: EchoStrings): String = when (screen) {
    EchoScreen.Home -> strings.navHome
    EchoScreen.Songs -> strings.navSongs
    EchoScreen.Playlist -> strings.navPlaylist
    EchoScreen.Artists -> strings.navArtist
    EchoScreen.History -> strings.navHistory
    EchoScreen.Settings -> strings.navSettings
    EchoScreen.Search -> strings.navSearch
    EchoScreen.NowPlaying -> strings.navPlayer
    EchoScreen.Lyrics -> strings.lyricsHeader
    EchoScreen.Directory -> strings.navDirectory
    EchoScreen.MostListened -> "MOST LISTENED"
    EchoScreen.Profile -> strings.navProfile
}

val EchoStringsEn: EchoStrings by lazy { object : EchoStrings {
    override val navHome = "HOME"
    override val navLibrary = "LIBRARY"
    override val navSongs = "SONGS"
    override val navPlaylist = "PLAYLIST"
    override val navArtist = "ARTIST"
    override val navHistory = "HISTORY"
    override val navAi = "AI"
    override val navSettings = "SETTINGS"
    override val navSearch = "SEARCH"
    override val navPlayer = "PLAYER"
    override val navDirectory = "FOLDERS"
    override val navProfile = "PROFILE"
    override val engineFooter = "${com.echo.musicplayer.platform.AppBranding.appName} Lossless Engine • Local Storage"
    override val likedSongListTitle = "Favorite"
    override val likedSongs = "Liked Songs"
    override val historySectionHeader = "HISTORY"
    override val noListeningHistory = "No Listening History"
    override val noListeningHistorySubtitle = "Songs you listen to will appear here in chronological playback order."
    override val tabAll = "All"
    override val tabSongs = "Songs"
    override val tabAlbums = "Albums"
    override val tabArtists = "Artists"
    override val tabPlaylists = "Playlists"
    override val tabFolders = "Folders"
    override val sortAndRandomize = "SORT & RANDOMIZE"
    override val sortTitle = "Title"
    override val sortArtist = "Artist"
    override val sortDuration = "Duration"
    override val sortLiked = "Liked"
    override val sortByPrefix = "Sort by"
    override val randomizeShuffleSongs = "Randomize (Shuffle Songs)"
    override val noSongsAvailable = "No Songs Available"
    override val libraryEmptySubtitle = "Your music library is currently empty."
    override val libraryEmptyHint = "Tap Scan Device to index audio files from local storage."
    override val scanDevice = "Scan Device"
    override val searchPlaceholder = "Search songs, artists, albums..."
    override val popularInLibrary = "POPULAR IN LIBRARY"
    override val featuredArtists = "FEATURED ARTISTS"
    override val noMatchesFoundPrefix = "No matches found for"
    override val trySearchingSubtitle = "Try searching by song title, artist name, album, or original Unicode characters."
    override val searchSectionSongs = "SONGS"
    override val searchSectionArtists = "ARTISTS"
    override val searchSectionAlbums = "ALBUMS"
    override val searchSectionPlaylists = "PLAYLISTS"
    override val trackSingular = "track"
    override val trackPlural = "tracks"
    override val songsUnit = "songs"
    override val folderHeader = "FOLDERS"
    override val unknownFolder = "Unknown Folder"
    override val scanDeviceMusic = "Scan Device Music"
    override val scanningMusic = "Scanning..."
    override val createPlaylistNewLine = "CREATE\nPLAYLIST"
    override val createPlaylistTitle = "CREATE PLAYLIST"
    override val play = "Play"
    override val sortByCustomOrder = "Sort by: Custom order"
    override val changeOrder = "Change order"
    override val addSongsToPlaylist = "ADD SONGS TO PLAYLIST"
    override val removeFromPlaylist = "REMOVE FROM PLAYLIST"
    override val editPlaylistName = "EDIT PLAYLIST NAME"
    override val tapToChooseCoverGallery = "Tap to choose cover art from gallery"
    override val deletePlaylist = "Delete Playlist"
    override val playlistEmpty = "No songs in this playlist"
    override val playlistAddSongsHint = "Tap + to add songs from your library."
    override val addToPlaylistUpper = "ADD TO PLAYLIST"
    override val saveTrackPrefix = "Save"
    override val createNewPlaylist = "Create New Playlist"
    override val newPlaylistName = "New Playlist Name"
    override val playlistNamePlaceholder = "e.g. Midnight Beats"
    override val pleaseEnterPlaylistName = "Please enter a playlist name"
    override val createAndAdd = "Create & Add"
    override val added = "Added"
    override val add = "Add"
    override val artistWord = "Artist"
    override val groupWord = "Group"
    override val ofWord = "of"
    override val verifiedArtistBiography = "VERIFIED ARTIST BIOGRAPHY"
    override val noSongsFoundFor = "No songs found for"
    override val artistOptionsManagement = "Artist Options & Management"
    override val editArtistName = "Edit Artist Name"
    override val editArtistNameSub = "Rename artist and sync all associated tracks"
    override val editArtistNameUpper = "EDIT ARTIST NAME"
    override val editArtistNameDesc = "Updating artist name will sync all matching tracks in your library."
    override val previewUpper = "PREVIEW"
    override val artistNameLabel = "Artist Name"
    override val changeArtistPhoto = "Change Artist Photo"
    override val changeArtistPhotoSub = "Select from local storage or refresh online"
    override val changeArtistPhotoUpper = "CHANGE ARTIST PHOTO"
    override val changeArtistPhotoDesc = "Select from local storage or fetch verified photograph online."
    override val choosePhotoGallery = "Choose Photo from Device Gallery"
    override val onlineRefreshDeezerWiki = "Online Refresh (Deezer / Wikipedia)"
    override val searching = "Searching..."
    override val searchingDeezerWiki = "Searching Deezer & Wikipedia..."
    override val noPhotoFoundOnline = "No photo found online. Preserving current."
    override val photoSelectedGallery = "Photo selected from Gallery"
    override val couldNotDecodeImage = "Could not decode selected image"
    override val selectLocalOfflinePhoto = "Select Local Offline Photograph"
    override val applyPhoto = "Apply Photo"
    override val restoreOriginalArtistName = "Restore Original Artist Name"
    override val revertBackToPrefix = "Revert back to"
    override val keepOriginalMetadataName = "Keep original metadata name"
    override val restoreRetrievedArtistPhoto = "Restore Retrieved Artist Photo"
    override val revertOfficialOnlinePhoto = "Revert to verified official online photograph"
    override val lyricsHeader = "LYRICS"
    override val completeLyrics = "Complete Lyrics"
    override val partialLyrics = "Partial Lyrics"
    override val unavailable = "Unavailable"
    override val offlineCached = "Offline Cached"
    override val searchingLyrics = "Searching Lyrics..."
    override val queryingLrclibPrefix = "Querying LRCLIB open database for"
    override val connectionError = "Connection Error"
    override val noLyricsAvailable = "No Lyrics Available"
    override val tapToAddLyricsManually = "Tap to add lyrics manually"
    override val syncedTimeTags = "SYNCED TIME-TAGS"
    override val plainLyrics = "PLAIN LYRICS"
    override val noLyricsForSong = "No lyrics available for this song"
    override val tapEditAddLyrics = "Tap the edit icon above to add lyrics manually"
    override val syncedPlainSupported = "Synchronized & Plain Text Supported"
    override val manualLyricsHint = "Include [mm:ss.xx] timestamps for synced karaoke highlighting or plain lines."
    override val lyricsTextRequired = "LYRICS TEXT *"
    override val manualLyricsPlaceholder = "Enter or paste song lyrics here...\n\n[00:05.00] Intro line\n[00:12.50] Verse line\n\nOr plain lines:\nFirst line of the song"
    override val remove = "Remove"
    override val saveLyrics = "Save Lyrics"
    override val pleaseEnterLyrics = "Please enter lyrics before saving"
    override val playNext = "Play Next"
    override val playNextSub = "Queue this song immediately after the current track"
    override val playRandomTrack = "Play Random Track"
    override val playRandomTrackSub = "Jump to a random song in your library"
    override val addToPlaylist = "Add to Playlist"
    override val addToPlaylistSub = "Save to an existing playlist or create a new one"
    override val addToLikedSongs = "Add to Liked Songs"
    override val removeFromLikedSongs = "Remove from Liked Songs"
    override val inFavoriteCollection = "In your favorite collection"
    override val saveToFavorites = "Save to your favorites"
    override val addEditLyrics = "Add / Edit Lyrics"
    override val addEditLyricsSub = "Add custom lyrics or modify text for this song"
    override val viewArtistPrefix = "View Artist"
    override val viewArtistSub = "Browse all releases, albums, and biography"
    override val downloadCover = "Download Cover"
    override val downloadingCover = "Downloading Cover..."
    override val downloadCoverHint = "Tap: iTunes • Double-tap: YouTube"
    override val doubleTapYtBadge = "2x YT"
    override val searchingItunes = "Searching Apple iTunes..."
    override val searchingItunesToast = "Searching Apple iTunes cover..."
    override val searchingYoutube = "Searching YouTube thumbnail..."
    override val downloadingYoutubeToast = "Downloading YouTube cover..."
    override val editSongDetails = "Edit Song Details"
    override val editSongDetailsSub = "Change title, artist, genre, album, and artwork"
    override val trackInformation = "Track Information"
    override val trackInformationSub = "View audio bitrate, sample rate, codec & file path"
    override val editSongDetailsUpper = "EDIT SONG DETAILS"
    override val albumCoverArtUpper = "ALBUM COVER ART"
    override val customizeCoverArtwork = "Customize Cover Artwork"
    override val chooseImageDevice = "Choose Image from Device"
    override val restoreOriginal = "Restore Original"
    override val orEnterUrlPath = "Or enter image URL / local file path"
    override val songTitleRequired = "SONG TITLE *"
    override val artistNameUpper = "ARTIST NAME"
    override val genreUpper = "GENRE"
    override val albumNameUpper = "ALBUM NAME"
    override val yearUpper = "YEAR"
    override val saveChanges = "Save Changes"
    override val graphicEqualizer = "GRAPHIC EQUALIZER"
    override val dspPresets = "DSP PRESETS"
    override val fineTuneBands = "FINE-TUNE BANDS"
    override val applySoundProfile = "Apply Sound Profile"
    override val sleepTimerUpper = "SLEEP TIMER"
    override val trackInformationUpper = "TRACK INFORMATION"
    override val sleepOff = "Off"
    override val sleepStopAfter = "Stop playback after"
    override val codecLabel = "Codec"
    override val bitrateLabel = "Bitrate"
    override val sampleRateLabel = "Sample Rate"
    override val durationLabel = "Duration"
    override val fileSizeLabel = "File Size"
    override val filePathLabel = "File Path"
    override val aiResolveNamesTitle = "Resolve Song & Artist Names"
    override val aiResolveNamesSub = "Look up accurate song titles & artists, clean filenames, and sync MediaStore"
    override val aiResolveNamesBtn = "Resolve Titles & Artists"
    override val aiSongCoverTitle = "Song Cover Downloader"
    override val aiSongCoverSub = "Keep valid art; fill missing/wrong covers via iTunes, Cover Art Archive, YouTube, or monogram"
    override val aiSongCoverBtn = "Download Song Covers"
    override val aiArtistCoverTitle = "Artist Cover Art"
    override val aiArtistCoverSub = "Fetch artist portraits & fallback artwork for artists in your library"
    override val aiArtistCoverBtn = "Download Artist Covers"
    override val aiLyricsTitle = "Lyrics Downloader"
    override val aiLyricsSub = "Download full synchronized timestamped LRC & plain lyrics"
    override val aiLyricsBtn = "Download Full Lyrics"
    override val whatChanged = "What Changed"
    override val clear = "Clear"
    override val sourceWord = "Source"
    override val coverArtProviders = "Cover Art Providers"
    override val itunesProvider = "Apple iTunes Search API"
    override val primary = "Primary"
    override val coverArtArchiveProvider = "Cover Art Archive"
    override val fallback = "Fallback"
    override val youtubeProvider = "YouTube Thumbnail Search"
    override val fallback2 = "Fallback 2"
    override val offlineSecurityTitle = "Offline Player Security & Privacy"
    override val offlineSecurityDesc = "Network access is used strictly for metadata & artwork lookup. No music is ever streamed or uploaded."
    override val statusReady = "Ready"
    override val statusDownloading = "Downloading"
    override val statusComplete = "✓ Complete"
    override val statusError = "Error"
    override val downloadingEllipsis = "Downloading..."
    override val cancel = "Cancel"
    override val redownload = "Re-download"
    override val undo = "Undo"
    override val understood = "Understood"
    override val processedWord = "processed"
    override val unavailableWord = "unavailable"
    override val secAppearance = "APPEARANCE"
    override val secPlaybackAudio = "PLAYBACK & AUDIO"
    override val secMusicLibraryScanner = "MUSIC LIBRARY & SCANNER"
    override val secAiHelperMetadata = "AI HELPER & METADATA"
    override val secStorageCache = "STORAGE & CACHE"
    override val secLanguageText = "LANGUAGE & TEXT"
    override val secAboutEcho = "ABOUT ${com.echo.musicplayer.platform.AppBranding.appNameUpper}"
    override val themeLabel = "Theme"
    override val themeDarkMesh = "Dark Mesh"
    override val themeLight = "Light"
    override val themeAmoled = "AMOLED"
    override val showGridOverlay = "Grid Overlay"
    override val showGridOverlaySub = "Subtle 24dp blueprint grid on Player, Artist & Playlist"
    override val highContrastText = "High Contrast Text"
    override val highContrastTextSub = "Boost text contrast across dark surfaces"
    override val defaultShuffle = "Default Shuffle"
    override val defaultShuffleSub = "Start new queues shuffled"
    override val defaultRepeatMode = "Default Repeat Mode"
    override val repeatOff = "Off"
    override val repeatOne = "One"
    override val repeatAll = "All"
    override val gaplessPlayback = "Gapless Playback"
    override val gaplessPlaybackSub = "Seamless transitions between consecutive tracks"
    override val replayGain = "ReplayGain Normalization"
    override val replayGainSub = "Balance perceived volume across albums"
    override val sleepTimerDefaultLabel = "Default Sleep Timer"
    override val rescanLibrary = "Rescan Local Library"
    override val rescanLibrarySub = "Refresh songs, albums, and covers from storage"
    override val filterShortTracks = "Filter Short Clips"
    override val filterShortTracksSub = "Skip audio clips shorter than 30 seconds"
    override val scanHiddenFolders = "Scan Hidden Folders"
    override val scanHiddenFoldersSub = "Include folders starting with '.' or .nomedia"
    override val excludedFolders = "Excluded Folders"
    override val excludedFoldersSub = "Folders ignored during library scans"
    override val aiAutoEnrich = "Auto Enrich on Scan"
    override val aiAutoEnrichSub = "Identify missing covers and lyrics after scans"
    override val aiAutoApply = "Auto-Apply High Confidence"
    override val aiAutoApplySub = "Apply unambiguous AI matches automatically"
    override val wifiOnly = "Wi-Fi Only Lookups"
    override val wifiOnlySub = "Restrict artwork and lyrics fetches to Wi-Fi"
    override val clearArtworkCache = "Artwork Cache"
    override val clearLyricsCache = "Lyrics Cache"
    override val clearMetadataCache = "AI Metadata Cache"
    override val resetPreferences = "Reset Preferences"
    override val resetPreferencesSub = "Restore factory default settings"
    override val resetPreferencesBtn = "Reset All Preferences to Factory Default"
    override val appLanguageLabel = "App Language"
    override val changeBtn = "Change"
    override val selectAppLanguage = "SELECT APP LANGUAGE"
    override val systemDefaultOption = "System Default"
    override val preserveOriginalTitles = "Preserve Original Titles"
    override val preserveOriginalTitlesSub = "Display song titles in original script/UTF-8 characters"
    override val preserveOriginalArtists = "Preserve Original Artists"
    override val preserveOriginalArtistsSub = "Keep artist names in original language without translation"
    override val originalLyricsDisplay = "Original Script Lyrics"
    override val originalLyricsDisplaySub = "Show lyrics in original script (Kanji, Cyrillic, Hindi, etc.)"
    override val transliterationDisplay = "Show Romanized Transliteration"
    override val transliterationDisplaySub = "Append phonetic romanization when available"
    override val rtlTextSupport = "RTL Text Alignment"
    override val rtlTextSupportSub = "Right-to-left formatting for Arabic/Hebrew lyrics & metadata"
    override val appVersionLabel = "Version"
    override val audioEngineLabel = "Audio Engine"
    override val openSourceLicenses = "Open Source Licenses"
    override val licensesBtn = "Licenses"
    override val doneBtn = "Done"
    override val closeDesc = "Close"
    override val audioAccessRequired = "Audio Access Required"
    override val permissionRequiredSettings = "Permission Required in Settings"
    override val permissionDeniedBody = "${com.echo.musicplayer.platform.AppBranding.appName} cannot scan your local music library because storage permission was denied. Please grant audio permission in Android application settings."
    override val permissionRationaleBody = "${com.echo.musicplayer.platform.AppBranding.appName} is an offline music player. It requires permission to read audio files so it can index your local songs, albums, and artists into your library."
    override val notNow = "Not Now"
    override val openSettings = "Open Settings"
    override val grantAccess = "Grant Access"
    override val scanningLibraryTitle = "Scanning Music Library"
    override val scanningSubtitle = "Indexing local audio files & artwork..."
} }

val EchoStringsJa: EchoStrings by lazy { object : EchoStrings {
    override val navHome = "ホーム"
    override val navLibrary = "ライブラリ"
    override val navSongs = "曲"
    override val navPlaylist = "プレイリスト"
    override val navArtist = "アーティスト"
    override val navHistory = "履歴"
    override val navAi = "AI"
    override val navSettings = "設定"
    override val navSearch = "検索"
    override val navPlayer = "プレイヤー"
    override val navDirectory = "フォルダ"
    override val navProfile = "プロフィール"
    override val engineFooter = "${com.echo.musicplayer.platform.AppBranding.appName} ロスレスエンジン • ローカル保存"
    override val likedSongListTitle = "お気に入り"
    override val likedSongs = "いいねした曲"
    override val historySectionHeader = "再生履歴"
    override val noListeningHistory = "再生履歴はありません"
    override val noListeningHistorySubtitle = "再生した曲が時系列でここに表示されます。"
    override val tabAll = "すべて"
    override val tabSongs = "曲"
    override val tabAlbums = "アルバム"
    override val tabArtists = "アーティスト"
    override val tabPlaylists = "プレイリスト"
    override val tabFolders = "フォルダ"
    override val sortAndRandomize = "並び替え・シャッフル"
    override val sortTitle = "タイトル"
    override val sortArtist = "アーティスト"
    override val sortDuration = "再生時間"
    override val sortLiked = "お気に入り"
    override val sortByPrefix = "並び替え:"
    override val randomizeShuffleSongs = "ランダム再生（シャッフル）"
    override val noSongsAvailable = "曲がありません"
    override val libraryEmptySubtitle = "音楽ライブラリは現在空です。"
    override val libraryEmptyHint = "端末スキャンをタップしてローカル音声を読み込みます。"
    override val scanDevice = "端末をスキャン"
    override val searchPlaceholder = "曲・アーティスト・アルバムを検索..."
    override val popularInLibrary = "ライブラリの人気曲"
    override val featuredArtists = "注目のアーティスト"
    override val noMatchesFoundPrefix = "一致する結果がありません:"
    override val trySearchingSubtitle = "曲名、アーティスト名、アルバム名などで検索してください。"
    override val searchSectionSongs = "曲"
    override val searchSectionArtists = "アーティスト"
    override val searchSectionAlbums = "アルバム"
    override val searchSectionPlaylists = "プレイリスト"
    override val trackSingular = "曲"
    override val trackPlural = "曲"
    override val songsUnit = "曲"
    override val folderHeader = "フォルダ"
    override val unknownFolder = "不明なフォルダ"
    override val scanDeviceMusic = "端末の音楽をスキャン"
    override val scanningMusic = "スキャン中..."
    override val createPlaylistNewLine = "プレイリスト\n作成"
    override val createPlaylistTitle = "プレイリスト作成"
    override val play = "再生"
    override val sortByCustomOrder = "並び順: カスタム"
    override val changeOrder = "順番を変更"
    override val addSongsToPlaylist = "曲を追加"
    override val removeFromPlaylist = "リストから削除"
    override val editPlaylistName = "プレイリスト名を編集"
    override val tapToChooseCoverGallery = "タップしてギャラリーからカバーを選択"
    override val deletePlaylist = "プレイリストを削除"
    override val playlistEmpty = "このプレイリストに曲はありません"
    override val playlistAddSongsHint = "+ をタップしてライブラリから曲を追加してください。"
    override val addToPlaylistUpper = "プレイリストに追加"
    override val saveTrackPrefix = "保存:"
    override val createNewPlaylist = "新しいプレイリストを作成"
    override val newPlaylistName = "新しいプレイリスト名"
    override val playlistNamePlaceholder = "例: 深夜のビート"
    override val pleaseEnterPlaylistName = "プレイリスト名を入力してください"
    override val createAndAdd = "作成して追加"
    override val added = "追加済み"
    override val add = "追加"
    override val artistWord = "アーティスト"
    override val groupWord = "グループ"
    override val ofWord = "/"
    override val verifiedArtistBiography = "アーティスト解説"
    override val noSongsFoundFor = "曲が見つかりません:"
    override val artistOptionsManagement = "アーティスト設定と管理"
    override val editArtistName = "アーティスト名を編集"
    override val editArtistNameSub = "名前を変更して関連トラックを同期"
    override val editArtistNameUpper = "アーティスト名を編集"
    override val editArtistNameDesc = "変更はライブラリ内の該当する曲すべてに反映されます。"
    override val previewUpper = "プレビュー"
    override val artistNameLabel = "アーティスト名"
    override val changeArtistPhoto = "アーティスト写真を変更"
    override val changeArtistPhotoSub = "端末から選択またはオンライン取得"
    override val changeArtistPhotoUpper = "アーティスト写真を変更"
    override val changeArtistPhotoDesc = "端末内の画像またはオンラインの公式写真を使用します。"
    override val choosePhotoGallery = "ギャラリーから写真を選択"
    override val onlineRefreshDeezerWiki = "オンライン更新 (Deezer / Wikipedia)"
    override val searching = "検索中..."
    override val searchingDeezerWiki = "Deezer / Wikipediaを検索中..."
    override val noPhotoFoundOnline = "写真が見つかりませんでした。現在の画像を保持します。"
    override val photoSelectedGallery = "ギャラリーから写真を選択しました"
    override val couldNotDecodeImage = "選択した画像を読み込めませんでした"
    override val selectLocalOfflinePhoto = "ローカル画像を選択"
    override val applyPhoto = "写真を適用"
    override val restoreOriginalArtistName = "元のアーティスト名に戻す"
    override val revertBackToPrefix = "元に戻す:"
    override val keepOriginalMetadataName = "元のメタデータ名を維持"
    override val restoreRetrievedArtistPhoto = "取得した写真に戻す"
    override val revertOfficialOnlinePhoto = "取得済みの公式写真へ戻す"
    override val lyricsHeader = "歌詞"
    override val completeLyrics = "完全な歌詞"
    override val partialLyrics = "一部の歌詞"
    override val unavailable = "利用不可"
    override val offlineCached = "オフライン保存済み"
    override val searchingLyrics = "歌詞を検索中..."
    override val queryingLrclibPrefix = "LRCLIBデータベースを検索中:"
    override val connectionError = "接続エラー"
    override val noLyricsAvailable = "歌詞がありません"
    override val tapToAddLyricsManually = "タップして手動で歌詞を追加"
    override val syncedTimeTags = "同期タイムタグ"
    override val plainLyrics = "通常テキスト歌詞"
    override val noLyricsForSong = "この曲の歌詞はありません"
    override val tapEditAddLyrics = "上の編集アイコンから歌詞を追加できます"
    override val syncedPlainSupported = "同期LRC・通常テキスト対応"
    override val manualLyricsHint = "同期表示には [mm:ss.xx] タイムスタンプを、通常表示にはテキストを入力してください。"
    override val lyricsTextRequired = "歌詞テキスト *"
    override val manualLyricsPlaceholder = "ここに歌詞を入力または貼り付け...\n\n[00:05.00] イントロ行\n[00:12.50] 歌詞行"
    override val remove = "削除"
    override val saveLyrics = "歌詞を保存"
    override val pleaseEnterLyrics = "保存する前に歌詞を入力してください"
    override val playNext = "次に再生"
    override val playNextSub = "現在の曲の直後にキューへ追加"
    override val playRandomTrack = "ランダム再生"
    override val playRandomTrackSub = "ライブラリからランダムな曲へジャンプ"
    override val addToPlaylist = "プレイリストに追加"
    override val addToPlaylistSub = "既存のリストまたは新規リストに保存"
    override val addToLikedSongs = "いいねした曲に追加"
    override val removeFromLikedSongs = "いいねから削除"
    override val inFavoriteCollection = "お気に入りコレクションに追加済み"
    override val saveToFavorites = "お気に入りに保存"
    override val addEditLyrics = "歌詞の追加・編集"
    override val addEditLyricsSub = "この曲の歌詞を編集または登録"
    override val viewArtistPrefix = "アーティストを表示:"
    override val viewArtistSub = "作品・アルバム・プロフィールを見る"
    override val downloadCover = "カバーを取得"
    override val downloadingCover = "カバー取得中..."
    override val downloadCoverHint = "タップ: iTunes • ダブルタップ: YouTube"
    override val doubleTapYtBadge = "2回 YT"
    override val searchingItunes = "Apple iTunesを検索中..."
    override val searchingItunesToast = "iTunesカバーを検索中..."
    override val searchingYoutube = "YouTubeサムネイル検索中..."
    override val downloadingYoutubeToast = "YouTubeカバーをダウンロード中..."
    override val editSongDetails = "曲の詳細を編集"
    override val editSongDetailsSub = "タイトル、アーティスト、ジャンル、アルバム、カバーを変更"
    override val trackInformation = "トラック情報"
    override val trackInformationSub = "ビットレート、サンプルレート、コーデック、パスを表示"
    override val editSongDetailsUpper = "曲の詳細を編集"
    override val albumCoverArtUpper = "アルバムカバー"
    override val customizeCoverArtwork = "カバー画像をカスタマイズ"
    override val chooseImageDevice = "端末から画像を選択"
    override val restoreOriginal = "元に戻す"
    override val orEnterUrlPath = "画像URLまたはローカルパスを入力"
    override val songTitleRequired = "曲名 *"
    override val artistNameUpper = "アーティスト名"
    override val genreUpper = "ジャンル"
    override val albumNameUpper = "アルバム名"
    override val yearUpper = "年"
    override val saveChanges = "変更を保存"
    override val graphicEqualizer = "イコライザー"
    override val dspPresets = "DSPプリセット"
    override val fineTuneBands = "バンド微調整"
    override val applySoundProfile = "サウンド設定を適用"
    override val sleepTimerUpper = "スリープタイマー"
    override val trackInformationUpper = "トラック情報"
    override val sleepOff = "オフ"
    override val sleepStopAfter = "再生停止タイマー"
    override val codecLabel = "コーデック"
    override val bitrateLabel = "ビットレート"
    override val sampleRateLabel = "サンプルレート"
    override val durationLabel = "長さ"
    override val fileSizeLabel = "ファイルサイズ"
    override val filePathLabel = "ファイルパス"
    override val aiResolveNamesTitle = "曲名とアーティスト名を修正"
    override val aiResolveNamesSub = "正確なタイトル・アーティストを取得し、ファイル名を整理して同期します"
    override val aiResolveNamesBtn = "曲名・アーティストを取得"
    override val aiSongCoverTitle = "曲カバーダウンローダー"
    override val aiSongCoverSub = "正しい画像を保持し、不足分をiTunes/Archive/YouTubeから補完します"
    override val aiSongCoverBtn = "曲カバーをダウンロード"
    override val aiArtistCoverTitle = "アーティストカバーアート"
    override val aiArtistCoverSub = "ライブラリ内のアーティスト写真を一括取得します"
    override val aiArtistCoverBtn = "アーティスト画像を取得"
    override val aiLyricsTitle = "歌詞ダウンローダー"
    override val aiLyricsSub = "同期タイムスタンプ付きLRC・通常歌詞をすべてダウンロード"
    override val aiLyricsBtn = "全曲の歌詞を取得"
    override val whatChanged = "変更履歴"
    override val clear = "消去"
    override val sourceWord = "取得元"
    override val coverArtProviders = "カバーアート取得元"
    override val itunesProvider = "Apple iTunes Search API"
    override val primary = "優先"
    override val coverArtArchiveProvider = "Cover Art Archive"
    override val fallback = "予備"
    override val youtubeProvider = "YouTube サムネイル検索"
    override val fallback2 = "予備 2"
    override val offlineSecurityTitle = "オフライン保護とプライバシー"
    override val offlineSecurityDesc = "通信はメタデータとカバー取得にのみ使用されます。音楽データの配信や送信は行われません。"
    override val statusReady = "待機中"
    override val statusDownloading = "取得中"
    override val statusComplete = "✓ 完了"
    override val statusError = "エラー"
    override val downloadingEllipsis = "ダウンロード中..."
    override val cancel = "キャンセル"
    override val redownload = "再取得"
    override val undo = "元に戻す"
    override val understood = "了解"
    override val processedWord = "件処理"
    override val unavailableWord = "未取得"
    override val secAppearance = "外観"
    override val secPlaybackAudio = "再生とオーディオ"
    override val secMusicLibraryScanner = "音楽ライブラリとスキャン"
    override val secAiHelperMetadata = "AIヘルパーとメタデータ"
    override val secStorageCache = "ストレージとキャッシュ"
    override val secLanguageText = "言語とテキスト"
    override val secAboutEcho = "${com.echo.musicplayer.platform.AppBranding.appNameUpper}について"
    override val themeLabel = "テーマ"
    override val themeDarkMesh = "ダーク"
    override val themeLight = "ライト"
    override val themeAmoled = "AMOLED"
    override val showGridOverlay = "グリッド表示"
    override val showGridOverlaySub = "プレイヤー・アーティスト・プレイリストに24dpグリッドを表示"
    override val highContrastText = "高コントラスト文字"
    override val highContrastTextSub = "暗い背景での文字の視認性を向上"
    override val defaultShuffle = "デフォルトシャッフル"
    override val defaultShuffleSub = "新しいキューをシャッフルで開始"
    override val defaultRepeatMode = "デフォルトリピート"
    override val repeatOff = "オフ"
    override val repeatOne = "1曲"
    override val repeatAll = "全曲"
    override val gaplessPlayback = "ギャップレス再生"
    override val gaplessPlaybackSub = "曲間の無音をなくし滑らかに再生"
    override val replayGain = "音量正規化 (ReplayGain)"
    override val replayGainSub = "アルバム間の音量差を自動調整"
    override val sleepTimerDefaultLabel = "スリープタイマー初期値"
    override val rescanLibrary = "ライブラリを再スキャン"
    override val rescanLibrarySub = "端末内の曲・アルバム・画像を再読み込み"
    override val filterShortTracks = "短い音声を除外"
    override val filterShortTracksSub = "30秒未満のクリップをスキップ"
    override val scanHiddenFolders = "隠しフォルダをスキャン"
    override val scanHiddenFoldersSub = "'.' や .nomedia フォルダを含める"
    override val excludedFolders = "除外フォルダ"
    override val excludedFoldersSub = "スキャンから除外するフォルダ"
    override val aiAutoEnrich = "スキャン時に自動補完"
    override val aiAutoEnrichSub = "スキャン後に不足カバーや歌詞を検索"
    override val aiAutoApply = "高精度マッチを自動適用"
    override val aiAutoApplySub = "確実なAI一致結果を自動で反映"
    override val wifiOnly = "Wi-Fi接続時のみ通信"
    override val wifiOnlySub = "モバイル通信でのカバー・歌詞取得を制限"
    override val clearArtworkCache = "アートワークキャッシュ"
    override val clearLyricsCache = "歌詞キャッシュ"
    override val clearMetadataCache = "AIメタデータキャッシュ"
    override val resetPreferences = "設定をリセット"
    override val resetPreferencesSub = "初期設定にすべて戻す"
    override val resetPreferencesBtn = "すべての設定を初期状態にリセット"
    override val appLanguageLabel = "アプリ言語"
    override val changeBtn = "変更"
    override val selectAppLanguage = "アプリの言語を選択"
    override val systemDefaultOption = "システム既定"
    override val preserveOriginalTitles = "原題を保持"
    override val preserveOriginalTitlesSub = "曲名を元のUTF-8表記でそのまま表示"
    override val preserveOriginalArtists = "元のアーティスト名を保持"
    override val preserveOriginalArtistsSub = "アーティスト名を翻訳せず元の言語で維持"
    override val originalLyricsDisplay = "原語歌詞を表示"
    override val originalLyricsDisplaySub = "漢字・キリル文字・ヒンディー語など元の文字で歌詞表示"
    override val transliterationDisplay = "ローマ字読みを表示"
    override val transliterationDisplaySub = "利用可能な場合は発音表記を追加"
    override val rtlTextSupport = "右から左 (RTL) 表示"
    override val rtlTextSupportSub = "アラビア語などの歌詞を右揃え表示"
    override val appVersionLabel = "バージョン"
    override val audioEngineLabel = "オーディオエンジン"
    override val openSourceLicenses = "オープンソースライセンス"
    override val licensesBtn = "ライセンス"
    override val doneBtn = "完了"
    override val closeDesc = "閉じる"
    override val audioAccessRequired = "オーディオ権限が必要です"
    override val permissionRequiredSettings = "設定で権限の許可が必要です"
    override val permissionDeniedBody = "ストレージ権限が拒否されたため音楽をスキャンできません。Androidの設定からオーディオ権限を許可してください。"
    override val permissionRationaleBody = "${com.echo.musicplayer.platform.AppBranding.appName}はオフライン音楽プレイヤーです。端末内の曲やアルバムを読み込むためにオーディオファイルへのアクセス権限が必要です。"
    override val notNow = "後で"
    override val openSettings = "設定を開く"
    override val grantAccess = "権限を許可"
    override val scanningLibraryTitle = "ライブラリをスキャン中"
    override val scanningSubtitle = "ローカルの音声ファイルとアートワークを読み込んでいます..."
} }

val EchoStringsHi: EchoStrings by lazy { object : EchoStrings {
    override val navHome = "होम"
    override val navLibrary = "लाइब्रेरी"
    override val navSongs = "गीत"
    override val navPlaylist = "प्लेलिस्ट"
    override val navArtist = "कलाकार"
    override val navHistory = "इतिहास"
    override val navAi = "AI"
    override val navSettings = "सेटिंग्स"
    override val navSearch = "खोजें"
    override val navPlayer = "प्लेयर"
    override val navDirectory = "फ़ोल्डर"
    override val navProfile = "प्रोफ़ाइल"
    override val engineFooter = "${com.echo.musicplayer.platform.AppBranding.appName} लॉसलेस इंजन • लोकल स्टोरेज"
    override val likedSongListTitle = "पसंदीदा"
    override val likedSongs = "पसंदीदा गीत"
    override val historySectionHeader = "इतिहास"
    override val noListeningHistory = "कोई सुनने का इतिहास नहीं"
    override val noListeningHistorySubtitle = "आपके द्वारा सुने गए गीत यहाँ क्रम से दिखाई देंगे।"
    override val tabAll = "सभी"
    override val tabSongs = "गीत"
    override val tabAlbums = "एल्बम"
    override val tabArtists = "कलाकार"
    override val tabPlaylists = "प्लेलिस्ट"
    override val tabFolders = "फ़ोल्डर"
    override val sortAndRandomize = "क्रम और शफ़ल"
    override val sortTitle = "शीर्षक"
    override val sortArtist = "कलाकार"
    override val sortDuration = "अवधि"
    override val sortLiked = "पसंदीदा"
    override val sortByPrefix = "क्रम:"
    override val randomizeShuffleSongs = "रैंडमाइज़ (गीत शफ़ल करें)"
    override val noSongsAvailable = "कोई गीत उपलब्ध नहीं"
    override val libraryEmptySubtitle = "आपकी संगीत लाइब्रेरी अभी खाली है।"
    override val libraryEmptyHint = "डिवाइस से ऑडियो फ़ाइलें जोड़ने के लिए स्कैन पर टैप करें।"
    override val scanDevice = "डिवाइस स्कैन करें"
    override val searchPlaceholder = "गीत, कलाकार, एल्बम खोजें..."
    override val popularInLibrary = "लाइब्रेरी में लोकप्रिय"
    override val featuredArtists = "प्रमुख कलाकार"
    override val noMatchesFoundPrefix = "कोई परिणाम नहीं मिला:"
    override val trySearchingSubtitle = "गीत के नाम, कलाकार, एल्बम या मूल लिपि से खोजें।"
    override val searchSectionSongs = "गीत"
    override val searchSectionArtists = "कलाकार"
    override val searchSectionAlbums = "एल्बम"
    override val searchSectionPlaylists = "प्लेलिस्ट"
    override val trackSingular = "ट्रैक"
    override val trackPlural = "ट्रैक"
    override val songsUnit = "गीत"
    override val folderHeader = "फ़ोल्डर"
    override val unknownFolder = "अज्ञात फ़ोल्डर"
    override val scanDeviceMusic = "डिवाइस संगीत स्कैन करें"
    override val scanningMusic = "स्कैन हो रहा है..."
    override val createPlaylistNewLine = "प्लेलिस्ट\nबनाएं"
    override val createPlaylistTitle = "नई प्लेलिस्ट"
    override val play = "चलाएं"
    override val sortByCustomOrder = "क्रम: कस्टम"
    override val changeOrder = "क्रम बदलें"
    override val addSongsToPlaylist = "प्लेलिस्ट में गीत जोड़ें"
    override val removeFromPlaylist = "प्लेलिस्ट से हटाएं"
    override val editPlaylistName = "प्लेलिस्ट नाम बदलें"
    override val tapToChooseCoverGallery = "गैलरी से कवर चुनने के लिए टैप करें"
    override val deletePlaylist = "प्लेलिस्ट हटाएं"
    override val playlistEmpty = "इस प्लेलिस्ट में कोई गीत नहीं है"
    override val playlistAddSongsHint = "अपनी लाइब्रेरी से गीत जोड़ने के लिए + टैप करें।"
    override val addToPlaylistUpper = "प्लेलिस्ट में जोड़ें"
    override val saveTrackPrefix = "सहेजें:"
    override val createNewPlaylist = "नई प्लेलिस्ट बनाएं"
    override val newPlaylistName = "नई प्लेलिस्ट का नाम"
    override val playlistNamePlaceholder = "जैसे: मिडनाइट बीट्स"
    override val pleaseEnterPlaylistName = "कृपया प्लेलिस्ट का नाम दर्ज करें"
    override val createAndAdd = "बनाएं और जोड़ें"
    override val added = "जोड़ा गया"
    override val add = "जोड़ें"
    override val artistWord = "कलाकार"
    override val groupWord = "समूह"
    override val ofWord = "में से"
    override val verifiedArtistBiography = "कलाकार परिचय"
    override val noSongsFoundFor = "कोई गीत नहीं मिला:"
    override val artistOptionsManagement = "कलाकार विकल्प और प्रबंधन"
    override val editArtistName = "कलाकार का नाम बदलें"
    override val editArtistNameSub = "नाम बदलें और सभी गीत अपडेट करें"
    override val editArtistNameUpper = "कलाकार नाम संपादित करें"
    override val editArtistNameDesc = "कलाकार का नाम बदलने से लाइब्रेरी के सभी संबंधित गीत अपडेट होंगे।"
    override val previewUpper = "पूर्वावलोकन"
    override val artistNameLabel = "कलाकार का नाम"
    override val changeArtistPhoto = "कलाकार फ़ोटो बदलें"
    override val changeArtistPhotoSub = "डिवाइस से चुनें या ऑनलाइन प्राप्त करें"
    override val changeArtistPhotoUpper = "कलाकार फ़ोटो बदलें"
    override val changeArtistPhotoDesc = "लोकल स्टोरेज से चुनें या ऑनलाइन सत्यापित फ़ोटो लाएं।"
    override val choosePhotoGallery = "गैलरी से फ़ोटो चुनें"
    override val onlineRefreshDeezerWiki = "ऑनलाइन खोजें (Deezer / Wikipedia)"
    override val searching = "खोज रहा है..."
    override val searchingDeezerWiki = "Deezer और Wikipedia पर खोज रहा है..."
    override val noPhotoFoundOnline = "ऑनलाइन फ़ोटो नहीं मिली। वर्तमान फ़ोटो रखी गई।"
    override val photoSelectedGallery = "गैलरी से फ़ोटो चुनी गई"
    override val couldNotDecodeImage = "चुनी गई छवि पढ़ी नहीं जा सकी"
    override val selectLocalOfflinePhoto = "ऑफ़लाइन स्थानीय फ़ोटो चुनें"
    override val applyPhoto = "फ़ोटो लागू करें"
    override val restoreOriginalArtistName = "मूल कलाकार नाम वापस लाएं"
    override val revertBackToPrefix = "वापस करें:"
    override val keepOriginalMetadataName = "मूल मेटाडेटा नाम रखें"
    override val restoreRetrievedArtistPhoto = "प्राप्त फ़ोटो वापस लाएं"
    override val revertOfficialOnlinePhoto = "आधिकारिक ऑनलाइन फ़ोटो पर वापस जाएं"
    override val lyricsHeader = "बोल (LYRICS)"
    override val completeLyrics = "पूर्ण बोल"
    override val partialLyrics = "आंशिक बोल"
    override val unavailable = "उपलब्ध नहीं"
    override val offlineCached = "ऑफ़लाइन सहेजे गए"
    override val searchingLyrics = "बोल खोज रहे हैं..."
    override val queryingLrclibPrefix = "LRCLIB डेटाबेस में खोज रहा है:"
    override val connectionError = "कनेक्शन त्रुटि"
    override val noLyricsAvailable = "बोल उपलब्ध नहीं"
    override val tapToAddLyricsManually = "मैन्युअल रूप से बोल जोड़ने के लिए टैप करें"
    override val syncedTimeTags = "सिंक टाइम-टैग"
    override val plainLyrics = "सामान्य बोल"
    override val noLyricsForSong = "इस गीत के बोल उपलब्ध नहीं हैं"
    override val tapEditAddLyrics = "बोल जोड़ने के लिए ऊपर एडिट आइकन टैप करें"
    override val syncedPlainSupported = "सिंक और सादा टेक्स्ट समर्थित"
    override val manualLyricsHint = "सिंक किए गए बोल के लिए [mm:ss.xx] टाइमस्टैम्प या सादा पाठ लिखें।"
    override val lyricsTextRequired = "गीत के बोल *"
    override val manualLyricsPlaceholder = "यहाँ गीत के बोल लिखें या पेस्ट करें...\n\n[00:05.00] शुरुआती पंक्ति\n[00:12.50] अगली पंक्ति"
    override val remove = "हटाएं"
    override val saveLyrics = "बोल सहेजें"
    override val pleaseEnterLyrics = "सहेजने से पहले बोल दर्ज करें"
    override val playNext = "अगला चलाएं"
    override val playNextSub = "मौजूदा गीत के ठीक बाद इसे चलाएं"
    override val playRandomTrack = "रैंडम गीत चलाएं"
    override val playRandomTrackSub = "लाइब्रेरी से कोई भी गीत चलाएं"
    override val addToPlaylist = "प्लेलिस्ट में जोड़ें"
    override val addToPlaylistSub = "मौजूदा या नई प्लेलिस्ट में सहेजें"
    override val addToLikedSongs = "पसंदीदा गीतों में जोड़ें"
    override val removeFromLikedSongs = "पसंदीदा से हटाएं"
    override val inFavoriteCollection = "आपके पसंदीदा संग्रह में"
    override val saveToFavorites = "पसंदीदा में सहेजें"
    override val addEditLyrics = "बोल जोड़ें / बदलें"
    override val addEditLyricsSub = "इस गीत के बोल जोड़ें या संशोधित करें"
    override val viewArtistPrefix = "कलाकार देखें:"
    override val viewArtistSub = "सभी एल्बम, गीत और परिचय देखें"
    override val downloadCover = "कवर डाउनलोड करें"
    override val downloadingCover = "कवर डाउनलोड हो रहा है..."
    override val downloadCoverHint = "टैप: iTunes • डबल-टैप: YouTube"
    override val doubleTapYtBadge = "2x YT"
    override val searchingItunes = "Apple iTunes खोज रहे हैं..."
    override val searchingItunesToast = "iTunes कवर खोज रहे हैं..."
    override val searchingYoutube = "YouTube थंबनेल खोज रहे हैं..."
    override val downloadingYoutubeToast = "YouTube कवर डाउनलोड हो रहा है..."
    override val editSongDetails = "गीत विवरण संपादित करें"
    override val editSongDetailsSub = "शीर्षक, कलाकार, शैली, एल्बम और कवर बदलें"
    override val trackInformation = "ट्रैक जानकारी"
    override val trackInformationSub = "बिटरेट, सैंपल रेट, कोडेक और फ़ाइल पथ देखें"
    override val editSongDetailsUpper = "गीत विवरण संपादित करें"
    override val albumCoverArtUpper = "एल्बम कवर आर्ट"
    override val customizeCoverArtwork = "कवर छवि बदलें"
    override val chooseImageDevice = "डिवाइस से छवि चुनें"
    override val restoreOriginal = "मूल वापस लाएं"
    override val orEnterUrlPath = "या छवि URL / फ़ाइल पथ दर्ज करें"
    override val songTitleRequired = "गीत शीर्षक *"
    override val artistNameUpper = "कलाकार का नाम"
    override val genreUpper = "शैली"
    override val albumNameUpper = "एल्बम का नाम"
    override val yearUpper = "वर्ष"
    override val saveChanges = "बदलाव सहेजें"
    override val graphicEqualizer = "ग्राफ़िक इक्वलाइज़र"
    override val dspPresets = "DSP प्रीसेट"
    override val fineTuneBands = "बैंड समायोजन"
    override val applySoundProfile = "साउंड प्रोफ़ाइल लागू करें"
    override val sleepTimerUpper = "स्लीप टाइमर"
    override val trackInformationUpper = "ट्रैक जानकारी"
    override val sleepOff = "बंद"
    override val sleepStopAfter = "प्लेबैक इसके बाद रोकें"
    override val codecLabel = "कोडेक"
    override val bitrateLabel = "बिटरेट"
    override val sampleRateLabel = "सैंपल रेट"
    override val durationLabel = "अवधि"
    override val fileSizeLabel = "फ़ाइल आकार"
    override val filePathLabel = "फ़ाइल पथ"
    override val aiResolveNamesTitle = "गीत और कलाकार नाम सुधारें"
    override val aiResolveNamesSub = "सही शीर्षक व कलाकार खोजें, फ़ाइल नाम साफ़ करें और MediaStore सिंक करें"
    override val aiResolveNamesBtn = "शीर्षक व कलाकार सुधारें"
    override val aiSongCoverTitle = "गीत कवर डाउनलोडर"
    override val aiSongCoverSub = "सही कवर रखें; लापता कवर iTunes, Cover Art Archive या YouTube से भरें"
    override val aiSongCoverBtn = "गीत कवर डाउनलोड करें"
    override val aiArtistCoverTitle = "कलाकार कवर आर्ट"
    override val aiArtistCoverSub = "अपनी लाइब्रेरी के कलाकारों की तस्वीरें प्राप्त करें"
    override val aiArtistCoverBtn = "कलाकार कवर डाउनलोड करें"
    override val aiLyricsTitle = "बोल डाउनलोडर"
    override val aiLyricsSub = "पूर्ण टाइमस्टैम्प LRC और सामान्य बोल डाउनलोड करें"
    override val aiLyricsBtn = "पूर्ण बोल डाउनलोड करें"
    override val whatChanged = "क्या बदला"
    override val clear = "साफ़ करें"
    override val sourceWord = "स्रोत"
    override val coverArtProviders = "कवर आर्ट प्रदाता"
    override val itunesProvider = "Apple iTunes Search API"
    override val primary = "प्राथमिक"
    override val coverArtArchiveProvider = "Cover Art Archive"
    override val fallback = "वैकल्पिक"
    override val youtubeProvider = "YouTube थंबनेल खोज"
    override val fallback2 = "वैकल्पिक 2"
    override val offlineSecurityTitle = "ऑफ़लाइन सुरक्षा और गोपनीयता"
    override val offlineSecurityDesc = "इंटरनेट का उपयोग केवल मेटाडेटा और कवर खोजने के लिए होता है। कोई संगीत स्ट्रीम नहीं होता।"
    override val statusReady = "तैयार"
    override val statusDownloading = "डाउनलोड हो रहा"
    override val statusComplete = "✓ पूर्ण"
    override val statusError = "त्रुटि"
    override val downloadingEllipsis = "डाउनलोड हो रहा है..."
    override val cancel = "रद्द करें"
    override val redownload = "पुनः डाउनलोड"
    override val undo = "वापस करें"
    override val understood = "समझ गया"
    override val processedWord = "प्रोसेस किए गए"
    override val unavailableWord = "अनुपलब्ध"
    override val secAppearance = "दिखावट"
    override val secPlaybackAudio = "प्लेबैक और ऑडियो"
    override val secMusicLibraryScanner = "संगीत लाइब्रेरी और स्कैनर"
    override val secAiHelperMetadata = "AI सहायक और मेटाडेटा"
    override val secStorageCache = "स्टोरेज और कैश"
    override val secLanguageText = "भाषा और टेक्स्ट"
    override val secAboutEcho = "${com.echo.musicplayer.platform.AppBranding.appNameUpper} के बारे में"
    override val themeLabel = "थीम"
    override val themeDarkMesh = "डार्क मेश"
    override val themeLight = "लाइट"
    override val themeAmoled = "AMOLED"
    override val showGridOverlay = "ग्रिड ओवरले"
    override val showGridOverlaySub = "प्लेयर, कलाकार और प्लेलिस्ट पर 24dp ग्रिड"
    override val highContrastText = "उच्च कॉन्ट्रास्ट टेक्स्ट"
    override val highContrastTextSub = "गहरे बैकग्राउंड पर पठनीयता बढ़ाएं"
    override val defaultShuffle = "डिफ़ॉल्ट शफ़ल"
    override val defaultShuffleSub = "नई कतारें शफ़ल के साथ शुरू करें"
    override val defaultRepeatMode = "डिफ़ॉल्ट रिपीट मोड"
    override val repeatOff = "बंद"
    override val repeatOne = "एक"
    override val repeatAll = "सभी"
    override val gaplessPlayback = "गैपलेस प्लेबैक"
    override val gaplessPlaybackSub = "गीतों के बीच बिना रुकावट बदलाव"
    override val replayGain = "ReplayGain वॉल्यूम संतुलन"
    override val replayGainSub = "एल्बम के बीच ध्वनि स्तर संतुलित रखें"
    override val sleepTimerDefaultLabel = "डिफ़ॉल्ट स्लीप टाइमर"
    override val rescanLibrary = "लाइब्रेरी पुनः स्कैन करें"
    override val rescanLibrarySub = "स्टोरेज से गीत, एल्बम और कवर ताज़ा करें"
    override val filterShortTracks = "छोटे क्लिप हटाएं"
    override val filterShortTracksSub = "30 सेकंड से छोटे ऑडियो छोड़ें"
    override val scanHiddenFolders = "छिपे फ़ोल्डर स्कैन करें"
    override val scanHiddenFoldersSub = "'.' या .nomedia फ़ोल्डर शामिल करें"
    override val excludedFolders = "बहिष्कृत फ़ोल्डर"
    override val excludedFoldersSub = "स्कैन के दौरान अनदेखे किए गए फ़ोल्डर"
    override val aiAutoEnrich = "स्कैन पर ऑटो अपडेट"
    override val aiAutoEnrichSub = "स्कैन के बाद कवर और बोल खोजें"
    override val aiAutoApply = "सटीक मिलान स्वतः लागू करें"
    override val aiAutoApplySub = "उच्च-सटीकता AI मिलान स्वतः सहेजें"
    override val wifiOnly = "केवल Wi-Fi पर डाउनलोड"
    override val wifiOnlySub = "कवर व बोल खोज केवल Wi-Fi तक सीमित करें"
    override val clearArtworkCache = "कवर कैश"
    override val clearLyricsCache = "बोल कैश"
    override val clearMetadataCache = "AI मेटाडेटा कैश"
    override val resetPreferences = "सेटिंग्स रीसेट करें"
    override val resetPreferencesSub = "डिफ़ॉल्ट सेटिंग्स वापस लाएं"
    override val resetPreferencesBtn = "सभी सेटिंग्स फ़ैक्टरी डिफ़ॉल्ट पर रीसेट करें"
    override val appLanguageLabel = "ऐप भाषा"
    override val changeBtn = "बदलें"
    override val selectAppLanguage = "ऐप भाषा चुनें"
    override val systemDefaultOption = "सिस्टम डिफ़ॉल्ट"
    override val preserveOriginalTitles = "मूल शीर्षक सुरक्षित रखें"
    override val preserveOriginalTitlesSub = "गीत के नाम मूल UTF-8 लिपि में दिखाएं"
    override val preserveOriginalArtists = "मूल कलाकार नाम रखें"
    override val preserveOriginalArtistsSub = "कलाकार का नाम बिना अनुवाद किए रखें"
    override val originalLyricsDisplay = "मूल लिपि में बोल"
    override val originalLyricsDisplaySub = "मूल भाषा और लिपि में गीत के बोल दिखाएं"
    override val transliterationDisplay = "रोमन लिप्यंतरण दिखाएं"
    override val transliterationDisplaySub = "उपलब्ध होने पर उच्चारण दिखाएं"
    override val rtlTextSupport = "RTL टेक्स्ट संरेखण"
    override val rtlTextSupportSub = "अरबी जैसी भाषाओं के लिए दाएं-से-बाएं प्रारूप"
    override val appVersionLabel = "संस्करण"
    override val audioEngineLabel = "ऑडियो इंजन"
    override val openSourceLicenses = "ओपन सोर्स लाइसेंस"
    override val licensesBtn = "लाइसेंस"
    override val doneBtn = "पूर्ण"
    override val closeDesc = "बंद करें"
    override val audioAccessRequired = "ऑडियो अनुमति आवश्यक"
    override val permissionRequiredSettings = "सेटिंग्स में अनुमति आवश्यक है"
    override val permissionDeniedBody = "स्टोरेज अनुमति अस्वीकृत होने के कारण ${com.echo.musicplayer.platform.AppBranding.appName} संगीत स्कैन नहीं कर सकता। कृपया Android सेटिंग्स में अनुमति दें।"
    override val permissionRationaleBody = "${com.echo.musicplayer.platform.AppBranding.appName} एक ऑफ़लाइन संगीत प्लेयर है। आपके गीत और एल्बम जोड़ने के लिए ऑडियो फ़ाइल पढ़ने की अनुमति चाहिए।"
    override val notNow = "अभी नहीं"
    override val openSettings = "सेटिंग्स खोलें"
    override val grantAccess = "अनुमति दें"
    override val scanningLibraryTitle = "संगीत लाइब्रेरी स्कैन हो रही है"
    override val scanningSubtitle = "लोकल ऑडियो फ़ाइलें और कवर जोड़े जा रहे हैं..."
} }

val EchoStringsTa: EchoStrings by lazy { object : EchoStrings {
    override val navHome = "முகப்பு"
    override val navLibrary = "நூலகம்"
    override val navSongs = "பாடல்கள்"
    override val navPlaylist = "பிளேலிஸ்ட்"
    override val navArtist = "கலைஞர்"
    override val navHistory = "வரலாறு"
    override val navAi = "AI"
    override val navSettings = "அமைப்புகள்"
    override val navSearch = "தேடல்"
    override val navPlayer = "பிளேயர்"
    override val navDirectory = "கோப்புறைகள்"
    override val navProfile = "சுயவிவரம்"
    override val engineFooter = "${com.echo.musicplayer.platform.AppBranding.appName} லாஸ்லெஸ் எஞ்சின் • உள்ளூர் சேமிப்பு"
    override val likedSongListTitle = "விருப்பம்"
    override val likedSongs = "பிடித்த பாடல்கள்"
    override val historySectionHeader = "வரலாறு"
    override val noListeningHistory = "கேட்ட வரலாறு இல்லை"
    override val noListeningHistorySubtitle = "நீங்கள் கேட்கும் பாடல்கள் காலவரிசைப்படி இங்கே தோன்றும்."
    override val tabAll = "அனைத்தும்"
    override val tabSongs = "பாடல்கள்"
    override val tabAlbums = "ஆல்பங்கள்"
    override val tabArtists = "கலைஞர்கள்"
    override val tabPlaylists = "பிளேலிஸ்ட்கள்"
    override val tabFolders = "கோப்புறைகள்"
    override val sortAndRandomize = "வரிசை & ஷஃபிள்"
    override val sortTitle = "தலைப்பு"
    override val sortArtist = "கலைஞர்"
    override val sortDuration = "நேரம்"
    override val sortLiked = "பிடித்தவை"
    override val sortByPrefix = "வரிசை:"
    override val randomizeShuffleSongs = "கலைத்து இயக்கு (ஷஃபிள்)"
    override val noSongsAvailable = "பாடல்கள் இல்லை"
    override val libraryEmptySubtitle = "உங்கள் இசை நூலகம் தற்போது காலியாக உள்ளது."
    override val libraryEmptyHint = "உள்ளூர் பாடல்களைச் சேர்க்க ஸ்கேன் செய்யவும்."
    override val scanDevice = "சாதனத்தை ஸ்கேன் செய்"
    override val searchPlaceholder = "பாடல், கலைஞர், ஆல்பம் தேடுக..."
    override val popularInLibrary = "நூலகத்தில் பிரபலமானவை"
    override val featuredArtists = "சிறப்பு கலைஞர்கள்"
    override val noMatchesFoundPrefix = "பொருத்தங்கள் இல்லை:"
    override val trySearchingSubtitle = "பாடல் தலைப்பு, கலைஞர் அல்லது ஆல்பம் மூலம் தேடவும்."
    override val searchSectionSongs = "பாடல்கள்"
    override val searchSectionArtists = "கலைஞர்கள்"
    override val searchSectionAlbums = "ஆல்பங்கள்"
    override val searchSectionPlaylists = "பிளேலிஸ்ட்கள்"
    override val trackSingular = "பாடல்"
    override val trackPlural = "பாடல்கள்"
    override val songsUnit = "பாடல்கள்"
    override val folderHeader = "கோப்புறைகள்"
    override val unknownFolder = "தெரியாத கோப்புறை"
    override val scanDeviceMusic = "இசையை ஸ்கேன் செய்"
    override val scanningMusic = "ஸ்கேன் செய்கிறது..."
    override val createPlaylistNewLine = "பிளேலிஸ்ட்\nஉருவாக்கு"
    override val createPlaylistTitle = "புதிய பிளேலிஸ்ட்"
    override val play = "இயக்கு"
    override val sortByCustomOrder = "வரிசை: தனிப்பயன்"
    override val changeOrder = "வரிசையை மாற்று"
    override val addSongsToPlaylist = "பாடல்களைச் சேர்"
    override val removeFromPlaylist = "பட்டியலிலிருந்து நீக்கு"
    override val editPlaylistName = "பெயரைத் திருத்து"
    override val tapToChooseCoverGallery = "கேலரியில் இருந்து அட்டைப்படம் தேர்வு செய்"
    override val deletePlaylist = "பிளேலிஸ்டை நீக்கு"
    override val playlistEmpty = "இந்தப் பிளேலிஸ்டில் பாடல்கள் இல்லை"
    override val playlistAddSongsHint = "பாடல்களைச் சேர்க்க + அழுத்தவும்."
    override val addToPlaylistUpper = "பிளேலிஸ்டில் சேர்"
    override val saveTrackPrefix = "சேமி:"
    override val createNewPlaylist = "புதிய பிளேலிஸ்ட் உருவாக்கு"
    override val newPlaylistName = "புதிய பிளேலிஸ்ட் பெயர்"
    override val playlistNamePlaceholder = "எ.கா: இரவுப் பாடல்கள்"
    override val pleaseEnterPlaylistName = "பிளேலிஸ்ட் பெயரை உள்ளிடவும்"
    override val createAndAdd = "உருவாக்கி சேர்"
    override val added = "சேர்க்கப்பட்டது"
    override val add = "சேர்"
    override val artistWord = "கலைஞர்"
    override val groupWord = "குழு"
    override val ofWord = "/"
    override val verifiedArtistBiography = "கலைஞர் வரலாறு"
    override val noSongsFoundFor = "பாடல்கள் கிடைக்கவில்லை:"
    override val artistOptionsManagement = "கலைஞர் விருப்பங்கள் & நிர்வாகம்"
    override val editArtistName = "கலைஞர் பெயரைத் திருத்து"
    override val editArtistNameSub = "பெயரை மாற்றி அனைத்து பாடல்களையும் ஒத்திசை"
    override val editArtistNameUpper = "கலைஞர் பெயரைத் திருத்து"
    override val editArtistNameDesc = "பெயர் மாற்றம் தொடர்புடைய அனைத்து பாடல்களிலும் புதுப்பிக்கப்படும்."
    override val previewUpper = "முன்னோட்டம்"
    override val artistNameLabel = "கலைஞர் பெயர்"
    override val changeArtistPhoto = "கலைஞர் படத்தை மாற்று"
    override val changeArtistPhotoSub = "சாதனத்தில் இருந்து அல்லது ஆன்லைனில் பெறு"
    override val changeArtistPhotoUpper = "கலைஞர் படத்தை மாற்று"
    override val changeArtistPhotoDesc = "உள்ளூர் படத்தைத் தேர்ந்தெடுக்கவும் அல்லது ஆன்லைனில் தேடவும்."
    override val choosePhotoGallery = "கேலரியில் இருந்து படம் தேர்ந்தெடு"
    override val onlineRefreshDeezerWiki = "ஆன்லைன் புதுப்பிப்பு (Deezer / Wikipedia)"
    override val searching = "தேடுகிறது..."
    override val searchingDeezerWiki = "Deezer & Wikipedia தேடுகிறது..."
    override val noPhotoFoundOnline = "ஆன்லைனில் படம் இல்லை. தற்போதைய படம் காக்கப்படும்."
    override val photoSelectedGallery = "கேலரியில் இருந்து படம் தேர்ந்தெடுக்கப்பட்டது"
    override val couldNotDecodeImage = "தேர்ந்தெடுத்த படத்தை படிக்க முடியவில்லை"
    override val selectLocalOfflinePhoto = "உள்ளூர் படத்தைத் தேர்ந்தெடு"
    override val applyPhoto = "படத்தைப் பயன்படுத்து"
    override val restoreOriginalArtistName = "அசல் பெயரை மீட்டமை"
    override val revertBackToPrefix = "மீட்டமை:"
    override val keepOriginalMetadataName = "அசல் மெட்டாடேட்டா பெயரை வைத்திரு"
    override val restoreRetrievedArtistPhoto = "பெற்ற படத்தை மீட்டமை"
    override val revertOfficialOnlinePhoto = "ஆன்லைன் படத்திற்குத் திரும்பு"
    override val lyricsHeader = "பாடல் வரிகள்"
    override val completeLyrics = "முழு வரிகள்"
    override val partialLyrics = "பகுதி வரிகள்"
    override val unavailable = "கிடைக்கவில்லை"
    override val offlineCached = "ஆஃப்லைனில் சேமிக்கப்பட்டது"
    override val searchingLyrics = "வரிகளைத் தேடுகிறது..."
    override val queryingLrclibPrefix = "LRCLIB-இல் தேடுகிறது:"
    override val connectionError = "இணைப்புப் பிழை"
    override val noLyricsAvailable = "வரிகள் இல்லை"
    override val tapToAddLyricsManually = "கைமுறையாக வரிகள் சேர்க்க தட்டவும்"
    override val syncedTimeTags = "நேர ஒத்திசைவு வரிகள்"
    override val plainLyrics = "சாதாரண வரிகள்"
    override val noLyricsForSong = "இந்தப் பாடலுக்கு வரிகள் இல்லை"
    override val tapEditAddLyrics = "வரிகள் சேர்க்க மேலே உள்ள திருத்து ஐகானை தட்டவும்"
    override val syncedPlainSupported = "LRC & சாதாரண உரை ஆதரவு"
    override val manualLyricsHint = "நேர ஒத்திசைவிற்கு [mm:ss.xx] அல்லது சாதாரண வரிகளை உள்ளிடவும்."
    override val lyricsTextRequired = "பாடல் வரிகள் *"
    override val manualLyricsPlaceholder = "பாடல் வரிகளை இங்கே உள்ளிடவும்...\n\n[00:05.00] முதல் வரி\n[00:12.50] அடுத்த வரி"
    override val remove = "நீக்கு"
    override val saveLyrics = "வரிகளைச் சேமி"
    override val pleaseEnterLyrics = "சேமிப்பதற்கு முன் வரிகளை உள்ளிடவும்"
    override val playNext = "அடுத்து இயக்கு"
    override val playNextSub = "தற்போதைய பாடலுக்குப் பிறகு சேர்க்கவும்"
    override val playRandomTrack = "சீரற்ற பாடல் இயக்கு"
    override val playRandomTrackSub = "நூலகத்தில் இருந்து ஒரு பாடலை இயக்கு"
    override val addToPlaylist = "பிளேலிஸ்டில் சேர்"
    override val addToPlaylistSub = "ஏற்கனவே உள்ள அல்லது புதிய பட்டியலில் சேமி"
    override val addToLikedSongs = "பிடித்தவற்றில் சேர்"
    override val removeFromLikedSongs = "பிடித்தவற்றில் இருந்து நீக்கு"
    override val inFavoriteCollection = "பிடித்தவை தொகுப்பில் உள்ளது"
    override val saveToFavorites = "பிடித்தவற்றில் சேமி"
    override val addEditLyrics = "வரிகள் சேர் / திருத்து"
    override val addEditLyricsSub = "பாடல் வரிகளைச் சேர்க்கவும் அல்லது மாற்றவும்"
    override val viewArtistPrefix = "கலைஞரைக் காண்க:"
    override val viewArtistSub = "ஆல்பங்கள் மற்றும் விவரங்களைக் காண்க"
    override val downloadCover = "அட்டைப்படம் பதிவிறக்கு"
    override val downloadingCover = "பதிவிறக்குகிறது..."
    override val downloadCoverHint = "தட்டு: iTunes • இரு தட்டு: YouTube"
    override val doubleTapYtBadge = "2x YT"
    override val searchingItunes = "Apple iTunes தேடுகிறது..."
    override val searchingItunesToast = "iTunes அட்டைப்படம் தேடுகிறது..."
    override val searchingYoutube = "YouTube படம் தேடுகிறது..."
    override val downloadingYoutubeToast = "YouTube படம் பதிவிறக்குகிறது..."
    override val editSongDetails = "பாடல் விவரம் திருத்து"
    override val editSongDetailsSub = "தலைப்பு, கலைஞர், ஆல்பம் & படம் மாற்று"
    override val trackInformation = "பாடல் தகவல்"
    override val trackInformationSub = "பிட்ரேட், கோடெக் & கோப்புப் பாதை காண்க"
    override val editSongDetailsUpper = "பாடல் விவரம் திருத்து"
    override val albumCoverArtUpper = "ஆல்பம் அட்டைப்படம்"
    override val customizeCoverArtwork = "அட்டைப்படத்தை மாற்று"
    override val chooseImageDevice = "சாதனத்தில் இருந்து படம் தேர்ந்தெடு"
    override val restoreOriginal = "அசலை மீட்டமை"
    override val orEnterUrlPath = "அல்லது படத்தின் URL / பாதையை உள்ளிடுக"
    override val songTitleRequired = "பாடல் தலைப்பு *"
    override val artistNameUpper = "கலைஞர் பெயர்"
    override val genreUpper = "வகை"
    override val albumNameUpper = "ஆல்பம் பெயர்"
    override val yearUpper = "ஆண்டு"
    override val saveChanges = "மாற்றங்களைச் சேமி"
    override val graphicEqualizer = "ஈக்வலைசர்"
    override val dspPresets = "DSP முன்னமைவுகள்"
    override val fineTuneBands = "அலைவரிசை அமைப்பு"
    override val applySoundProfile = "ஒலி அமைப்பைப் பயன்படுத்து"
    override val sleepTimerUpper = "தூக்க டைமர்"
    override val trackInformationUpper = "பாடல் தகவல்"
    override val sleepOff = "நிறுத்து"
    override val sleepStopAfter = "இதன் பிறகு நிறுத்து"
    override val codecLabel = "கோடெக்"
    override val bitrateLabel = "பிட்ரேட்"
    override val sampleRateLabel = "மாதிரி விகிதம்"
    override val durationLabel = "கால அளவு"
    override val fileSizeLabel = "கோப்பு அளவு"
    override val filePathLabel = "கோப்புப் பாதை"
    override val aiResolveNamesTitle = "பாடல் & கலைஞர் பெயர் சீரமைப்பு"
    override val aiResolveNamesSub = "சரியான தலைப்புகள் மற்றும் கலைஞர்களைக் கண்டறிந்து ஒத்திசை"
    override val aiResolveNamesBtn = "தலைப்பு & கலைஞரைக் கண்டறி"
    override val aiSongCoverTitle = "பாடல் அட்டைப்படம் பதிவிறக்கி"
    override val aiSongCoverSub = "iTunes, Cover Art Archive & YouTube மூலம் அட்டைப்படங்களை நிரப்பு"
    override val aiSongCoverBtn = "பாடல் அட்டைப்படம் பதிவிறக்கு"
    override val aiArtistCoverTitle = "கலைஞர் அட்டைப்படம்"
    override val aiArtistCoverSub = "கலைஞர் படங்களைத் தானாகப் பதிவிறக்கு"
    override val aiArtistCoverBtn = "கலைஞர் படங்கள் பதிவிறக்கு"
    override val aiLyricsTitle = "வரிகள் பதிவிறக்கி"
    override val aiLyricsSub = "முழு LRC மற்றும் சாதாரண வரிகளைப் பதிவிறக்கு"
    override val aiLyricsBtn = "முழு வரிகள் பதிவிறக்கு"
    override val whatChanged = "மாற்றங்கள்"
    override val clear = "அழி"
    override val sourceWord = "மூலம்"
    override val coverArtProviders = "பட வழங்குநர்கள்"
    override val itunesProvider = "Apple iTunes Search API"
    override val primary = "முதன்மை"
    override val coverArtArchiveProvider = "Cover Art Archive"
    override val fallback = "மாற்று"
    override val youtubeProvider = "YouTube படத் தேடல்"
    override val fallback2 = "மாற்று 2"
    override val offlineSecurityTitle = "ஆஃப்லைன் பாதுகாப்பு & தனியுரிமை"
    override val offlineSecurityDesc = "இணையம் மெட்டாடேட்டா மற்றும் அட்டைப்படம் தேட மட்டுமே பயன்படுத்தப்படும்."
    override val statusReady = "தயார்"
    override val statusDownloading = "பதிவிறக்குகிறது"
    override val statusComplete = "✓ முடிந்தது"
    override val statusError = "பிழை"
    override val downloadingEllipsis = "பதிவிறக்குகிறது..."
    override val cancel = "ரத்து"
    override val redownload = "மீண்டும் பதிவிறக்கு"
    override val undo = "செயல்தவிர்"
    override val understood = "புரிந்தது"
    override val processedWord = "செயலாக்கப்பட்டது"
    override val unavailableWord = "கிடைக்கவில்லை"
    override val secAppearance = "தோற்றம்"
    override val secPlaybackAudio = "இயக்கம் & ஒலி"
    override val secMusicLibraryScanner = "இசை நூலகம் & ஸ்கேனர்"
    override val secAiHelperMetadata = "AI உதவி & மெட்டாடேட்டா"
    override val secStorageCache = "சேமிப்பகம் & கேச்"
    override val secLanguageText = "மொழி & உரை"
    override val secAboutEcho = "${com.echo.musicplayer.platform.AppBranding.appNameUpper} பற்றி"
    override val themeLabel = "தீம்"
    override val themeDarkMesh = "டார்க்"
    override val themeLight = "லைட்"
    override val themeAmoled = "AMOLED"
    override val showGridOverlay = "கட்டம் காட்டு"
    override val showGridOverlaySub = "பிளேயர், கலைஞர் & பிளேலிஸ்டில் 24dp கட்டம்"
    override val highContrastText = "அதிக மாறுபாடு உரை"
    override val highContrastTextSub = "இருண்ட திரையில் உரை தெளிவை உயர்த்து"
    override val defaultShuffle = "இயல்பு ஷஃபிள்"
    override val defaultShuffleSub = "புதிய வரிசைகளைக் கலைத்துத் தொடங்கு"
    override val defaultRepeatMode = "இயல்பு மீண்டும் இயக்குதல்"
    override val repeatOff = "நிறுத்து"
    override val repeatOne = "ஒன்று"
    override val repeatAll = "அனைத்தும்"
    override val gaplessPlayback = "இடைவெளியற்ற இயக்கம்"
    override val gaplessPlaybackSub = "பாடல்களுக்கு இடையே தடையின்றி இயக்கு"
    override val replayGain = "ReplayGain ஒலி சமநிலை"
    override val replayGainSub = "ஆல்பங்களுக்கு இடையே ஒலி அளவை சமநிலைப்படுத்து"
    override val sleepTimerDefaultLabel = "இயல்பு தூக்க டைமர்"
    override val rescanLibrary = "நூலகத்தை மீண்டும் ஸ்கேன் செய்"
    override val rescanLibrarySub = "பாடல்கள் & அட்டைப்படங்களைப் புதுப்பி"
    override val filterShortTracks = "சிறிய ஒலிகளைத் தவிர்க்கவும்"
    override val filterShortTracksSub = "30 வினாடிகளுக்குக் குறைவானவற்றை விடு"
    override val scanHiddenFolders = "மறைக்கப்பட்ட கோப்புறைகள்"
    override val scanHiddenFoldersSub = "'.' அல்லது .nomedia கோப்புறைகளைச் சேர்"
    override val excludedFolders = "தவிர்க்கப்பட்ட கோப்புறைகள்"
    override val excludedFoldersSub = "ஸ்கேனில் தவிர்க்கப்படும் கோப்புறைகள்"
    override val aiAutoEnrich = "ஸ்கேன் போது தானியங்கி நிரப்புதல்"
    override val aiAutoEnrichSub = "ஸ்கேன் பின் படங்கள் & வரிகளைத் தேடு"
    override val aiAutoApply = "உறுதியான பொருத்தங்களைச் சேமி"
    override val aiAutoApplySub = "சரியான AI பொருத்தங்களைத் தானாகப் பயன்படுத்து"
    override val wifiOnly = "Wi-Fi மட்டும்"
    override val wifiOnlySub = "Wi-Fi வழியாக மட்டுமே பதிவிறக்கு"
    override val clearArtworkCache = "அட்டைப்பட கேச்"
    override val clearLyricsCache = "வரிகள் கேச்"
    override val clearMetadataCache = "AI மெட்டாடேட்டா கேச்"
    override val resetPreferences = "அமைப்புகளை மீட்டமை"
    override val resetPreferencesSub = "தொழிற்சாலை இயல்புக்கு மீட்டமை"
    override val resetPreferencesBtn = "அனைத்து அமைப்புகளையும் மீட்டமை"
    override val appLanguageLabel = "செயலி மொழி"
    override val changeBtn = "மாற்று"
    override val selectAppLanguage = "செயலி மொழியைத் தேர்வுசெய்"
    override val systemDefaultOption = "கணினி இயல்பு"
    override val preserveOriginalTitles = "அசல் தலைப்புகளைக் காக்குக"
    override val preserveOriginalTitlesSub = "பாடல் பெயர்களை அசல் எழுத்துக்களில் காட்டு"
    override val preserveOriginalArtists = "அசல் கலைஞர் பெயர்"
    override val preserveOriginalArtistsSub = "கலைஞர் பெயர்களை மொழிபெயர்க்காமல் வைத்திரு"
    override val originalLyricsDisplay = "அசல் மொழி வரிகள்"
    override val originalLyricsDisplaySub = "பாடல் வரிகளை அசல் எழுத்தில் காட்டு"
    override val transliterationDisplay = "ஒலிபெயர்ப்பு காட்டு"
    override val transliterationDisplaySub = "கிடைக்கும்போது ரோமன் எழுத்துக்களைக் காட்டு"
    override val rtlTextSupport = "RTL உரை ஆதரவு"
    override val rtlTextSupportSub = "வலமிருந்து இடமாக எழுதும் மொழி அமைப்பு"
    override val appVersionLabel = "பதிப்பு"
    override val audioEngineLabel = "ஒலி எஞ்சின்"
    override val openSourceLicenses = "திறந்த மூல உரிமங்கள்"
    override val licensesBtn = "உரிமங்கள்"
    override val doneBtn = "முடிந்தது"
    override val closeDesc = "மூடு"
    override val audioAccessRequired = "ஆடியோ அனுமதி தேவை"
    override val permissionRequiredSettings = "அமைப்புகளில் அனுமதி தேவை"
    override val permissionDeniedBody = "சேமிப்பக அனுமதி மறுக்கப்பட்டதால் ${com.echo.musicplayer.platform.AppBranding.appName} பாடல்களை ஸ்கேன் செய்ய முடியவில்லை. Android அமைப்புகளில் அனுமதி வழங்கவும்."
    override val permissionRationaleBody = "${com.echo.musicplayer.platform.AppBranding.appName} ஒரு ஆஃப்லைன் இசை பிளேயர். உங்கள் பாடல்களைக் கண்டறிய ஆடியோ அனுமதி தேவை."
    override val notNow = "இப்போது இல்லை"
    override val openSettings = "அமைப்புகளைத் திற"
    override val grantAccess = "அனுமதி வழங்கு"
    override val scanningLibraryTitle = "நூலகத்தை ஸ்கேன் செய்கிறது"
    override val scanningSubtitle = "உள்ளூர் பாடல்கள் மற்றும் படங்களை ஏற்றுகிறது..."
} }

val EchoStringsTe: EchoStrings by lazy { object : EchoStrings {
    override val navHome = "హోమ్"
    override val navLibrary = "లైబ్రరీ"
    override val navSongs = "పాటలు"
    override val navPlaylist = "ప్లేలిస్ట్"
    override val navArtist = "కళాకారుడు"
    override val navHistory = "చరిత్ర"
    override val navAi = "AI"
    override val navSettings = "సెట్టింగ్స్"
    override val navSearch = "వెతుకు"
    override val navPlayer = "ప్లేయర్"
    override val navDirectory = "ఫోల్డర్లు"
    override val navProfile = "ప్రొఫైల్"
    override val engineFooter = "${com.echo.musicplayer.platform.AppBranding.appName} లాస్‌లెస్ ఇంజిన్ • లోకల్ స్టోరేజ్"
    override val likedSongListTitle = "ఇష్టమైనవి"
    override val likedSongs = "ఇష్టమైన పాటలు"
    override val historySectionHeader = "చరిత్ర"
    override val noListeningHistory = "వినే చరిత్ర లేదు"
    override val noListeningHistorySubtitle = "మీరు విన్న పాటలు ఇక్కడ క్రమంలో కనిపిస్తాయి."
    override val tabAll = "అన్నీ"
    override val tabSongs = "పాటలు"
    override val tabAlbums = "ఆల్బమ్స్"
    override val tabArtists = "కళాకారులు"
    override val tabPlaylists = "ప్లేలిస్ట్‌లు"
    override val tabFolders = "ఫోల్డర్లు"
    override val sortAndRandomize = "క్రమం & షఫుల్"
    override val sortTitle = "శీర్షిక"
    override val sortArtist = "కళాకారుడు"
    override val sortDuration = "సమయం"
    override val sortLiked = "ఇష్టమైనవి"
    override val sortByPrefix = "క్రమం:"
    override val randomizeShuffleSongs = "షఫుల్ (పాటలు కలపండి)"
    override val noSongsAvailable = "పాటలు లేవు"
    override val libraryEmptySubtitle = "మీ సంగీత లైబ్రరీ ప్రస్తుతం ఖాళీగా ఉంది."
    override val libraryEmptyHint = "పాటలను జోడించడానికి డివైజ్ స్కాన్ నొక్కండి."
    override val scanDevice = "డివైజ్ స్కాన్ చేయి"
    override val searchPlaceholder = "పాటలు, కళాకారులు, ఆల్బమ్‌లు వెతకండి..."
    override val popularInLibrary = "లైబ్రరీలో ప్రజాదరణ"
    override val featuredArtists = "ప్రముఖ కళాకారులు"
    override val noMatchesFoundPrefix = "ఫలితాలు లేవు:"
    override val trySearchingSubtitle = "పాట పేరు, కళాకారుడు లేదా ఆల్బమ్ ద్వారా వెతకండి."
    override val searchSectionSongs = "పాటలు"
    override val searchSectionArtists = "కళాకారులు"
    override val searchSectionAlbums = "ఆల్బమ్స్"
    override val searchSectionPlaylists = "ప్లేలిస్ట్‌లు"
    override val trackSingular = "పాట"
    override val trackPlural = "పాటలు"
    override val songsUnit = "పాటలు"
    override val folderHeader = "ఫోల్డర్లు"
    override val unknownFolder = "తెలియని ఫోల్డర్"
    override val scanDeviceMusic = "సంగీతం స్కాన్ చేయి"
    override val scanningMusic = "స్కాన్ చేస్తోంది..."
    override val createPlaylistNewLine = "ప్లేలిస్ట్\nసృష్టించు"
    override val createPlaylistTitle = "కొత్త ప్లేలిస్ట్"
    override val play = "ప్లే"
    override val sortByCustomOrder = "క్రమం: కస్టమ్"
    override val changeOrder = "క్రమం మార్చు"
    override val addSongsToPlaylist = "పాటలు జోడించు"
    override val removeFromPlaylist = "జాబితా నుండి తీసివేయి"
    override val editPlaylistName = "ప్లేలిస్ట్ పేరు మార్చు"
    override val tapToChooseCoverGallery = "గ్యాలరీ నుండి కవర్ ఎంచుకోండి"
    override val deletePlaylist = "ప్లేలిస్ట్ తొలగించు"
    override val playlistEmpty = "ఈ ప్లేలిస్ట్‌లో పాటలు లేవు"
    override val playlistAddSongsHint = "పాటలు జోడించడానికి + నొక్కండి."
    override val addToPlaylistUpper = "ప్లేలిస్ట్‌లో చేర్చు"
    override val saveTrackPrefix = "సేవ్:"
    override val createNewPlaylist = "కొత్త ప్లేలిస్ట్ సృష్టించు"
    override val newPlaylistName = "కొత్త ప్లేలిస్ట్ పేరు"
    override val playlistNamePlaceholder = "ఉదా: మిడ్‌నైట్ బీట్స్"
    override val pleaseEnterPlaylistName = "దయచేసి ప్లేలిస్ట్ పేరు నమోదు చేయండి"
    override val createAndAdd = "సృష్టించు & చేర్చు"
    override val added = "చేర్చబడింది"
    override val add = "చేర్చు"
    override val artistWord = "కళాకారుడు"
    override val groupWord = "సమూహం"
    override val ofWord = "/"
    override val verifiedArtistBiography = "కళాకారుడి పరిచయం"
    override val noSongsFoundFor = "పాటలు కనుగొనబడలేదు:"
    override val artistOptionsManagement = "కళాకారుడి ఎంపికలు & నిర్వహణ"
    override val editArtistName = "కళాకారుడి పేరు మార్చు"
    override val editArtistNameSub = "పేరు మార్చి అన్ని పాటలను సింక్ చేయండి"
    override val editArtistNameUpper = "కళాకారుడి పేరు మార్చు"
    override val editArtistNameDesc = "పేరు మారిస్తే లైబ్రరీలోని సంబంధిత పాటలన్నీ అప్‌డేట్ అవుతాయి."
    override val previewUpper = "ప్రివ్యూ"
    override val artistNameLabel = "కళాకారుడి పేరు"
    override val changeArtistPhoto = "కళాకారుడి ఫోటో మార్చు"
    override val changeArtistPhotoSub = "డివైజ్ నుండి ఎంచుకోండి లేదా ఆన్‌లైన్‌లో పొందండి"
    override val changeArtistPhotoUpper = "కళాకారుడి ఫోటో మార్చు"
    override val changeArtistPhotoDesc = "స్థానిక ఫోటోను ఎంచుకోండి లేదా ఆన్‌లైన్‌లో శోధించండి."
    override val choosePhotoGallery = "గ్యాలరీ నుండి ఫోటో ఎంచుకోండి"
    override val onlineRefreshDeezerWiki = "ఆన్‌లైన్ రిఫ్రెష్ (Deezer / Wikipedia)"
    override val searching = "వెతుకుతోంది..."
    override val searchingDeezerWiki = "Deezer & Wikipedia వెతుకుతోంది..."
    override val noPhotoFoundOnline = "ఆన్‌లైన్‌లో ఫోటో దొరకలేదు. ప్రస్తుత ఫోటో ఉంచబడింది."
    override val photoSelectedGallery = "గ్యాలరీ నుండి ఫోటో ఎంచుకోబడింది"
    override val couldNotDecodeImage = "ఎంచుకున్న చిత్రాన్ని లోడ్ చేయలేకపోయాము"
    override val selectLocalOfflinePhoto = "స్థానిక ఆఫ్‌లైన్ ఫోటో ఎంచుకోండి"
    override val applyPhoto = "ఫోటో వర్తింపజేయి"
    override val restoreOriginalArtistName = "అసలు పేరును పునరుద్ధరించు"
    override val revertBackToPrefix = "పునరుద్ధరించు:"
    override val keepOriginalMetadataName = "అసలు మెటాడేటా పేరు ఉంచు"
    override val restoreRetrievedArtistPhoto = "పొందిన ఫోటోను పునరుద్ధరించు"
    override val revertOfficialOnlinePhoto = "ఆన్‌లైన్ ఫోటోకు తిరిగి వెళ్ళు"
    override val lyricsHeader = "సాహిత్యం (LYRICS)"
    override val completeLyrics = "పూర్తి సాహిత్యం"
    override val partialLyrics = "పాక్షిక సాహిత్యం"
    override val unavailable = "అందుబాటులో లేదు"
    override val offlineCached = "ఆఫ్‌లైన్‌లో సేవ్ చేయబడింది"
    override val searchingLyrics = "సాహిత్యం వెతుకుతోంది..."
    override val queryingLrclibPrefix = "LRCLIB డేటాబేస్‌లో వెతుకుతోంది:"
    override val connectionError = "కనెక్షన్ లోపం"
    override val noLyricsAvailable = "సాహిత్యం లేదు"
    override val tapToAddLyricsManually = "మాన్యువల్‌గా సాహిత్యం చేర్చడానికి నొక్కండి"
    override val syncedTimeTags = "సింక్ టైమ్-ట్యాగ్స్"
    override val plainLyrics = "సాధారణ సాహిత్యం"
    override val noLyricsForSong = "ఈ పాటకు సాహిత్యం లేదు"
    override val tapEditAddLyrics = "సాహిత్యం చేర్చడానికి పై ఎడిట్ చిహ్నాన్ని నొక్కండి"
    override val syncedPlainSupported = "సింక్ & సాధారణ వచనం మద్దతు"
    override val manualLyricsHint = "సింక్ కోసం [mm:ss.xx] లేదా సాధారణ వచనాన్ని నమోదు చేయండి."
    override val lyricsTextRequired = "సాహిత్య వచనం *"
    override val manualLyricsPlaceholder = "పాట సాహిత్యాన్ని ఇక్కడ నమోదు చేయండి...\n\n[00:05.00] మొదటి పంక్తి\n[00:12.50] తరువాతి పంక్తి"
    override val remove = "తొలగించు"
    override val saveLyrics = "సాహిత్యం సేవ్ చేయి"
    override val pleaseEnterLyrics = "సేవ్ చేయడానికి ముందు సాహిత్యం నమోదు చేయండి"
    override val playNext = "తరువాత ప్లే చేయి"
    override val playNextSub = "ప్రస్తుత పాట తర్వాత వెంటనే ప్లే చేయి"
    override val playRandomTrack = "యాదృచ్ఛిక పాట ప్లే చేయి"
    override val playRandomTrackSub = "లైబ్రరీ నుండి ఏదైనా పాటను ప్లే చేయి"
    override val addToPlaylist = "ప్లేలిస్ట్‌లో చేర్చు"
    override val addToPlaylistSub = "ఉన్న లేదా కొత్త ప్లేలిస్ట్‌లో సేవ్ చేయండి"
    override val addToLikedSongs = "ఇష్టమైన పాటలలో చేర్చు"
    override val removeFromLikedSongs = "ఇష్టమైన వాటి నుండి తీసివేయి"
    override val inFavoriteCollection = "మీ ఇష్టమైన సేకరణలో ఉంది"
    override val saveToFavorites = "ఇష్టమైన వాటిలో సేవ్ చేయండి"
    override val addEditLyrics = "సాహిత్యం చేర్చు / మార్చు"
    override val addEditLyricsSub = "ఈ పాటకు సాహిత్యం చేర్చండి లేదా సవరించండి"
    override val viewArtistPrefix = "కళాకారుడిని చూడండి:"
    override val viewArtistSub = "అన్ని పాటలు మరియు ఆల్బమ్‌లు చూడండి"
    override val downloadCover = "కవర్ డౌన్‌లోడ్"
    override val downloadingCover = "కవర్ డౌన్‌లోడ్ అవుతోంది..."
    override val downloadCoverHint = "ట్యాప్: iTunes • డబుల్-ట్యాప్: YouTube"
    override val doubleTapYtBadge = "2x YT"
    override val searchingItunes = "Apple iTunes వెతుకుతోంది..."
    override val searchingItunesToast = "iTunes కవర్ వెతుకుతోంది..."
    override val searchingYoutube = "YouTube థంబ్‌నెయిల్ వెతుకుతోంది..."
    override val downloadingYoutubeToast = "YouTube కవర్ డౌన్‌లోడ్ అవుతోంది..."
    override val editSongDetails = "పాట వివరాలు మార్చు"
    override val editSongDetailsSub = "పేరు, కళాకారుడు, ఆల్బమ్ & కవర్ మార్చండి"
    override val trackInformation = "పాట సమాచారం"
    override val trackInformationSub = "బిట్‌రేట్, కోడెక్ & ఫైల్ మార్గం చూడండి"
    override val editSongDetailsUpper = "పాట వివరాలు మార్చు"
    override val albumCoverArtUpper = "ఆల్బమ్ కవర్ ఆర్ట్"
    override val customizeCoverArtwork = "కవర్ చిత్రాన్ని మార్చండి"
    override val chooseImageDevice = "డివైజ్ నుండి చిత్రం ఎంచుకోండి"
    override val restoreOriginal = "అసలు పునరుద్ధరించు"
    override val orEnterUrlPath = "లేదా చిత్రం URL / ఫైల్ మార్గం నమోదు చేయండి"
    override val songTitleRequired = "పాట పేరు *"
    override val artistNameUpper = "కళాకారుడి పేరు"
    override val genreUpper = "శైలి"
    override val albumNameUpper = "ఆల్బమ్ పేరు"
    override val yearUpper = "సంవత్సరం"
    override val saveChanges = "మార్పులు సేవ్ చేయి"
    override val graphicEqualizer = "ఈక్వలైజర్"
    override val dspPresets = "DSP ప్రీసెట్స్"
    override val fineTuneBands = "బ్యాండ్ సర్దుబాటు"
    override val applySoundProfile = "సౌండ్ ప్రొఫైల్ వర్తింపజేయి"
    override val sleepTimerUpper = "స్లీప్ టైమర్"
    override val trackInformationUpper = "పాట సమాచారం"
    override val sleepOff = "ఆఫ్"
    override val sleepStopAfter = "తర్వాత ప్లేబ్యాక్ ఆపండి"
    override val codecLabel = "కోడెక్"
    override val bitrateLabel = "బిట్‌రేట్"
    override val sampleRateLabel = "శాంపిల్ రేట్"
    override val durationLabel = "నిడివి"
    override val fileSizeLabel = "ఫైల్ పరిమాణం"
    override val filePathLabel = "ఫైల్ మార్గం"
    override val aiResolveNamesTitle = "పాట & కళాకారుల పేర్లు సరిచేయి"
    override val aiResolveNamesSub = "ఖచ్చితమైన శీర్షికలు & కళాకారులను కనుగొని MediaStore సింక్ చేయి"
    override val aiResolveNamesBtn = "పేర్లు & కళాకారులను సరిచేయి"
    override val aiSongCoverTitle = "పాట కవర్ డౌన్‌లోడర్"
    override val aiSongCoverSub = "iTunes, Cover Art Archive & YouTube ద్వారా కవర్లను పూరించండి"
    override val aiSongCoverBtn = "పాట కవర్లు డౌన్‌లోడ్ చేయి"
    override val aiArtistCoverTitle = "కళాకారుల కవర్ ఆర్ట్"
    override val aiArtistCoverSub = "మీ లైబ్రరీ కళాకారుల ఫోటోలను పొందండి"
    override val aiArtistCoverBtn = "కళాకారుల కవర్లు డౌన్‌లోడ్ చేయి"
    override val aiLyricsTitle = "సాహిత్య డౌన్‌లోడర్"
    override val aiLyricsSub = "పూర్తి LRC మరియు సాధారణ సాహిత్యాన్ని డౌన్‌లోడ్ చేయి"
    override val aiLyricsBtn = "పూర్తి సాహిత్యం డౌన్‌లోడ్ చేయి"
    override val whatChanged = "ఏమి మారింది"
    override val clear = "క్లియర్"
    override val sourceWord = "మూలం"
    override val coverArtProviders = "కవర్ ఆర్ట్ ప్రొవైడర్లు"
    override val itunesProvider = "Apple iTunes Search API"
    override val primary = "ప్రధానం"
    override val coverArtArchiveProvider = "Cover Art Archive"
    override val fallback = "ప్రత్యామ్నాయం"
    override val youtubeProvider = "YouTube థంబ్‌నెయిల్ శోధన"
    override val fallback2 = "ప్రత్యామ్నాయం 2"
    override val offlineSecurityTitle = "ఆఫ్‌లైన్ భద్రత & గోప్యత"
    override val offlineSecurityDesc = "నెట్‌వర్క్ మెటాడేటా & కవర్ శోధన కోసం మాత్రమే ఉపయోగించబడుతుంది."
    override val statusReady = "సిద్ధం"
    override val statusDownloading = "డౌన్‌లోడ్ అవుతోంది"
    override val statusComplete = "✓ పూర్తయింది"
    override val statusError = "లోపం"
    override val downloadingEllipsis = "డౌన్‌లోడ్ అవుతోంది..."
    override val cancel = "రద్దు"
    override val redownload = "మళ్ళీ డౌన్‌లోడ్"
    override val undo = "వెనక్కి"
    override val understood = "అర్థమైంది"
    override val processedWord = "ప్రాసెస్ అయినవి"
    override val unavailableWord = "లభ్యం కాదు"
    override val secAppearance = "రూపం"
    override val secPlaybackAudio = "ప్లేబ్యాక్ & ఆడియో"
    override val secMusicLibraryScanner = "సంగీత లైబ్రరీ & స్కానర్"
    override val secAiHelperMetadata = "AI సహాయకుడు & మెటాడేటా"
    override val secStorageCache = "స్టోరేజ్ & క్యాష్"
    override val secLanguageText = "భాష & వచనం"
    override val secAboutEcho = "${com.echo.musicplayer.platform.AppBranding.appNameUpper} గురించి"
    override val themeLabel = "థీమ్"
    override val themeDarkMesh = "డార్క్"
    override val themeLight = "లైట్"
    override val themeAmoled = "AMOLED"
    override val showGridOverlay = "గ్రిడ్ ఓవర్లే"
    override val showGridOverlaySub = "ప్లేయర్, కళాకారుడు & ప్లేలిస్ట్‌లో 24dp గ్రిడ్"
    override val highContrastText = "అధిక కాంట్రాస్ట్ వచనం"
    override val highContrastTextSub = "చీకటి నేపథ్యంపై స్పష్టతను పెంచండి"
    override val defaultShuffle = "డిఫాల్ట్ షఫుల్"
    override val defaultShuffleSub = "కొత్త క్యూలను షఫుల్‌తో ప్రారంభించండి"
    override val defaultRepeatMode = "డిఫాల్ట్ రిపీట్"
    override val repeatOff = "ఆఫ్"
    override val repeatOne = "ఒకటి"
    override val repeatAll = "అన్నీ"
    override val gaplessPlayback = "గ్యాప్‌లెస్ ప్లేబ్యాక్"
    override val gaplessPlaybackSub = "పాటల మధ్య విరామం లేకుండా ప్లే చేయండి"
    override val replayGain = "ReplayGain వాల్యూమ్ సమతుల్యత"
    override val replayGainSub = "ఆల్బమ్‌ల మధ్య ధ్వని స్థాయిని సమన్వయం చేయండి"
    override val sleepTimerDefaultLabel = "డిఫాల్ట్ స్లీప్ టైమర్"
    override val rescanLibrary = "లైబ్రరీని మళ్ళీ స్కాన్ చేయి"
    override val rescanLibrarySub = "పాటలు, ఆల్బమ్‌లు & కవర్లను రిఫ్రెష్ చేయండి"
    override val filterShortTracks = "చిన్న క్లిప్‌లను వదిలివేయి"
    override val filterShortTracksSub = "30 సెకన్ల కంటే తక్కువ క్లిప్‌లను దాటవేయండి"
    override val scanHiddenFolders = "దాచిన ఫోల్డర్లు స్కాన్ చేయి"
    override val scanHiddenFoldersSub = "'.' లేదా .nomedia ఫోల్డర్లను చేర్చండి"
    override val excludedFolders = "మినహాయించిన ఫోల్డర్లు"
    override val excludedFoldersSub = "స్కాన్ సమయంలో విస్మరించే ఫోల్డర్లు"
    override val aiAutoEnrich = "స్కాన్ పై ఆటో అప్‌డేట్"
    override val aiAutoEnrichSub = "స్కాన్ తర్వాత కవర్లు & సాహిత్యం వెతకండి"
    override val aiAutoApply = "ఖచ్చితమైన సరిపోలికలను ఆటో-సేవ్ చేయి"
    override val aiAutoApplySub = "ఖచ్చితమైన AI సరిపోలికలను వర్తింపజేయండి"
    override val wifiOnly = "Wi-Fi మాత్రమే"
    override val wifiOnlySub = "కవర్లు & సాహిత్య డౌన్‌లోడ్ Wi-Fiకి మాత్రమే"
    override val clearArtworkCache = "కవర్ క్యాష్"
    override val clearLyricsCache = "సాహిత్య క్యాష్"
    override val clearMetadataCache = "AI మెటాడేటా క్యాష్"
    override val resetPreferences = "సెట్టింగ్స్ రీసెట్"
    override val resetPreferencesSub = "ఫ్యాక్టరీ డిఫాల్ట్ సెట్టింగ్స్ పునరుద్ధరించండి"
    override val resetPreferencesBtn = "అన్ని సెట్టింగ్స్ రీసెట్ చేయండి"
    override val appLanguageLabel = "యాప్ భాష"
    override val changeBtn = "మార్చు"
    override val selectAppLanguage = "యాప్ భాషను ఎంచుకోండి"
    override val systemDefaultOption = "సిస్టమ్ డిఫాల్ట్"
    override val preserveOriginalTitles = "అసలు శీర్షికలను ఉంచు"
    override val preserveOriginalTitlesSub = "పాటల పేర్లను అసలు UTF-8 లిపిలో చూపించు"
    override val preserveOriginalArtists = "అసలు కళాకారుల పేర్లు ఉంచు"
    override val preserveOriginalArtistsSub = "కళాకారుల పేర్లను అనువదించకుండా ఉంచండి"
    override val originalLyricsDisplay = "అసలు లిపిలో సాహిత్యం"
    override val originalLyricsDisplaySub = "పాట సాహిత్యాన్ని అసలు లిపిలో చూపించు"
    override val transliterationDisplay = "రోమన్ లిప్యంతరీకరణ చూపు"
    override val transliterationDisplaySub = "అందుబాటులో ఉన్నప్పుడు ఉచ్చారణను చూపించు"
    override val rtlTextSupport = "RTL వచన మద్దతు"
    override val rtlTextSupportSub = "కుడి నుండి ఎడమకు ఉండే భాషల ఫార్మాటింగ్"
    override val appVersionLabel = "వెర్షన్"
    override val audioEngineLabel = "ఆడియో ఇంజిన్"
    override val openSourceLicenses = "ఓపెన్ సోర్స్ లైసెన్సులు"
    override val licensesBtn = "లైసెన్సులు"
    override val doneBtn = "పూర్తి"
    override val closeDesc = "మూసివేయి"
    override val audioAccessRequired = "ఆడియో అనుమతి అవసరం"
    override val permissionRequiredSettings = "సెట్టింగ్స్‌లో అనుమతి అవసరం"
    override val permissionDeniedBody = "స్టోరేజ్ అనుమతి లేనందున ${com.echo.musicplayer.platform.AppBranding.appName} పాటలను స్కాన్ చేయలేకపోయింది. దయచేసి Android సెట్టింగ్స్‌లో అనుమతి ఇవ్వండి."
    override val permissionRationaleBody = "${com.echo.musicplayer.platform.AppBranding.appName} ఆఫ్‌లైన్ మ్యూజిక్ ప్లేయర్. మీ పాటలను లోడ్ చేయడానికి ఆడియో ఫైల్ అనుమతి అవసరం."
    override val notNow = "ఇప్పుడు కాదు"
    override val openSettings = "సెట్టింగ్స్ తెరువు"
    override val grantAccess = "అనుమతి ఇవ్వు"
    override val scanningLibraryTitle = "లైబ్రరీని స్కాన్ చేస్తోంది"
    override val scanningSubtitle = "లోకల్ ఆడియో ఫైళ్లు & కవర్లను లోడ్ చేస్తోంది..."
} }
