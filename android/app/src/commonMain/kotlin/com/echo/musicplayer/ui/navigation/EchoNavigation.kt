package com.echo.musicplayer.ui.navigation

sealed class EchoScreen(val route: String, val title: String) {
    object Home : EchoScreen("home", "HOME")
    object Songs : EchoScreen("songs", "SONGS")
    object Directory : EchoScreen("directory", "ALL")
    object Artists : EchoScreen("artists", "ARTIST")
    object History : EchoScreen("history", "HISTORY")
    object Playlist : EchoScreen("playlist", "PLAYLIST")
    object Settings : EchoScreen("settings", "SETTINGS")
    object NowPlaying : EchoScreen("now_playing", "NOW PLAYING")
    object Lyrics : EchoScreen("lyrics", "LYRICS")
    object Search : EchoScreen("search", "SEARCH")
    object MostListened : EchoScreen("most_listened", "MOST LISTENED")
    object Profile : EchoScreen("profile", "PROFILE")
}
