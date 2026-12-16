package com.echo.musicplayer.music.providers

import com.echo.musicplayer.core.AppResult
import com.echo.musicplayer.music.domain.OnlineAlbum
import com.echo.musicplayer.music.domain.OnlineArtist
import com.echo.musicplayer.music.domain.OnlinePlaylist
import com.echo.musicplayer.music.domain.OnlineTrack
import com.echo.musicplayer.music.domain.ProviderSource
import com.echo.musicplayer.music.domain.SearchPageResult
import com.echo.musicplayer.music.domain.SearchSuggestion

/**
 * Pluggable contract for independent authorized music providers (Jamendo, Audius, Internet Archive).
 * Providers must expose true streaming/download authorization flags cleanly and never bypass DRM.
 */
interface MusicProvider {
    val source: ProviderSource
    val displayName: String
    val isConfigured: Boolean
    val configurationNotice: String?

    suspend fun searchTracks(
        query: String,
        limit: Int = 20,
        offset: Int = 0
    ): AppResult<SearchPageResult<OnlineTrack>>

    suspend fun searchVideos(
        query: String,
        limit: Int = 20,
        offset: Int = 0
    ): AppResult<SearchPageResult<OnlineTrack>> =
        AppResult.Success(SearchPageResult(emptyList(), null, false))

    suspend fun searchArtists(
        query: String,
        limit: Int = 15,
        offset: Int = 0
    ): AppResult<SearchPageResult<OnlineArtist>>

    suspend fun searchAlbums(
        query: String,
        limit: Int = 15,
        offset: Int = 0
    ): AppResult<SearchPageResult<OnlineAlbum>>

    suspend fun searchPlaylists(
        query: String,
        limit: Int = 15,
        offset: Int = 0
    ): AppResult<SearchPageResult<OnlinePlaylist>>

    suspend fun getSuggestions(query: String, limit: Int = 6): List<SearchSuggestion>

    suspend fun resolveStreamUrl(trackId: String): AppResult<String?>

    suspend fun resolveDownloadUrl(trackId: String): AppResult<String?>

    suspend fun fetchPlaylistTracks(playlistId: String, limit: Int = 50): AppResult<List<OnlineTrack>> =
        AppResult.Success(emptyList())

    suspend fun fetchAlbumTracks(
        albumId: String,
        artistName: String = "",
        limit: Int = 50
    ): AppResult<List<OnlineTrack>> = AppResult.Success(emptyList())

    suspend fun fetchArtistTopTracks(
        artistId: String,
        artistName: String,
        limit: Int = 30
    ): AppResult<Pair<OnlineArtist?, List<OnlineTrack>>> =
        AppResult.Success(null to emptyList())
}
