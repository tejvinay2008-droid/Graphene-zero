import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.window.ComposeViewport
import kotlinx.browser.document
import kotlinx.browser.window
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import com.echo.musicplayer.EchoApp
import com.echo.musicplayer.ui.navigation.EchoScreen
import com.echo.musicplayer.ui.theme.EchoTheme

private external fun decodeURIComponent(encodedURI: String): String

@OptIn(ExperimentalComposeUiApi::class)
fun main() {
    val body = document.body ?: return
    val query = window.location.search
    val hash = window.location.hash
    val isPlayer = query.contains("screen=player") || hash.contains("player")
    val isQueue = query.contains("screen=queue") || hash.contains("queue")
    val isMenu = query.contains("menu=expanded") || hash.contains("menu")
    val isPlaylist = query.contains("screen=playlist") || hash.contains("playlist")
    val isArtists = query.contains("screen=artists") || hash.contains("artists")
    val isHistory = query.contains("screen=history") || hash.contains("history")
    val isLibrary = query.contains("screen=library") || hash.contains("library")
    val isSongs = query.contains("screen=songs") || hash.contains("songs")
    val isLyrics = query.contains("screen=lyrics") || query.contains("lyrics=true") || hash.contains("lyrics")
    val isSettings = query.contains("screen=settings") || hash.contains("settings")
    val isSearch = query.contains("screen=search") || hash.contains("search") || query.contains("search=")
    val searchQueryText = when {
        query.contains("query=") -> {
            val raw = query.substringAfter("query=").substringBefore("&")
            try { decodeURIComponent(raw) } catch (_: Throwable) { raw.replace("%20", " ").replace("+", " ") }
        }
        query.contains("search=") && !query.contains("screen=search") -> {
            val raw = query.substringAfter("search=").substringBefore("&")
            try { decodeURIComponent(raw) } catch (_: Throwable) { raw.replace("%20", " ").replace("+", " ") }
        }
        else -> ""
    }
    val isLoadedInit = run {
        com.echo.musicplayer.di.WasmGrapheneContainer.init()
        true
    }
    kotlinx.coroutines.MainScope().launch {
        if (isLoadedInit) {
            com.echo.musicplayer.font.WasmFontLoader.loadAllFonts()
        }
        ComposeViewport(body) {
            EchoTheme {
            if (isSearch) {
                EchoApp(
                    initialScreen = EchoScreen.Search,
                    initialOriginatingScreen = EchoScreen.Home,
                    initialSearchOpen = true,
                    initialSearchQuery = searchQueryText
                )
            } else if (isMenu) {
                val isMenuScrollBottom = query.contains("menu_scroll=bottom")
                EchoApp(
                    initialScreen = EchoScreen.Home,
                    initialOriginatingScreen = EchoScreen.Home,
                    initialTrackIndex = 0,
                    initialQueueExpanded = false,
                    initialMenuOpen = true,
                    initialMenuScrollToBottom = isMenuScrollBottom
                )
            } else if (isPlaylist) {
                EchoApp(
                    initialScreen = EchoScreen.Playlist,
                    initialOriginatingScreen = EchoScreen.Playlist,
                    initialTrackIndex = 2
                )
            } else if (isArtists) {
                EchoApp(
                    initialScreen = EchoScreen.Artists,
                    initialOriginatingScreen = EchoScreen.Artists,
                    initialTrackIndex = 3
                )
            } else if (isHistory) {
                EchoApp(
                    initialScreen = EchoScreen.History,
                    initialOriginatingScreen = EchoScreen.History,
                    initialTrackIndex = 2
                )
            } else if (isLibrary || isSongs) {
                EchoApp(
                    initialScreen = EchoScreen.Playlist,
                    initialOriginatingScreen = EchoScreen.Playlist,
                    initialTrackIndex = 0
                )
            } else if (isSettings) {
                EchoApp(
                    initialScreen = EchoScreen.Settings,
                    initialOriginatingScreen = EchoScreen.Settings,
                    initialTrackIndex = 0
                )
            } else if (isLyrics) {
                val originating = when {
                    query.contains("from=home") -> EchoScreen.Home
                    query.contains("from=playlist") -> EchoScreen.Playlist
                    query.contains("from=library") || query.contains("from=songs") -> EchoScreen.Playlist
                    query.contains("from=history") -> EchoScreen.History
                    else -> EchoScreen.Artists
                }
                val trackIdx = when {
                    query.contains("empty=true") -> 19
                    query.contains("track=") -> query.substringAfter("track=").substringBefore("&").toIntOrNull() ?: 5
                    else -> 5
                }
                val posMs = if (query.contains("pos=")) query.substringAfter("pos=").substringBefore("&").toLongOrNull() else null
                EchoApp(
                    initialScreen = EchoScreen.NowPlaying,
                    initialOriginatingScreen = originating,
                    initialTrackIndex = trackIdx,
                    initialQueueExpanded = false,
                    initialLyricsExpanded = true,
                    initialPositionMs = posMs ?: 0L
                )
            } else if (isQueue) {
                val originating = when {
                    query.contains("from=home") -> EchoScreen.Home
                    query.contains("from=playlist") -> EchoScreen.Playlist
                    query.contains("from=library") || query.contains("from=songs") -> EchoScreen.Playlist
                    query.contains("from=history") -> EchoScreen.History
                    else -> EchoScreen.Artists
                }
                EchoApp(
                    initialScreen = EchoScreen.NowPlaying,
                    initialOriginatingScreen = originating,
                    initialTrackIndex = 5,
                    initialQueueExpanded = true
                )
            } else if (isPlayer) {
                val originating = when {
                    query.contains("from=home") -> EchoScreen.Home
                    query.contains("from=playlist") -> EchoScreen.Playlist
                    query.contains("from=library") || query.contains("from=songs") -> EchoScreen.Playlist
                    query.contains("from=history") -> EchoScreen.History
                    else -> EchoScreen.Artists
                }
                val sheet = when {
                    query.contains("sheet=more") -> "more"
                    query.contains("sheet=create_playlist_error") -> "create_playlist_error"
                    query.contains("sheet=create_playlist") -> "create_playlist"
                    query.contains("sheet=playlist") -> "playlist"
                    query.contains("sheet=edit") -> "edit"
                    query.contains("sheet=info") -> "info"
                    query.contains("sheet=timer") -> "timer"
                    query.contains("sheet=eq") -> "eq"
                    else -> null
                }
                val playerTrackIdx = when {
                    query.contains("track=") -> query.substringAfter("track=").substringBefore("&").toIntOrNull() ?: 5
                    else -> 5
                }
                EchoApp(
                    initialScreen = EchoScreen.NowPlaying,
                    initialOriginatingScreen = originating,
                    initialTrackIndex = playerTrackIdx,
                    initialQueueExpanded = false,
                    initialSheet = sheet
                )
            } else {
                EchoApp()
            }
        }
    }
}
}
