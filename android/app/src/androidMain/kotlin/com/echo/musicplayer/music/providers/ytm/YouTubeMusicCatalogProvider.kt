package com.echo.musicplayer.music.providers.ytm

import com.echo.musicplayer.core.AppResult
import com.echo.musicplayer.core.DispatcherProvider
import com.echo.musicplayer.music.domain.OnlineAlbum
import com.echo.musicplayer.music.domain.OnlineArtist
import com.echo.musicplayer.music.domain.OnlinePlaylist
import com.echo.musicplayer.music.domain.OnlineTrack
import com.echo.musicplayer.music.domain.ProviderSource
import com.echo.musicplayer.music.domain.SearchPageResult
import com.echo.musicplayer.music.domain.SearchSuggestion
import com.echo.musicplayer.music.health.ProviderHealthMonitor
import com.echo.musicplayer.music.providers.MusicProvider
import okhttp3.OkHttpClient

/**
 * Modular façade for YouTube Music / InnerTube search, browse, related recommendations,
 * and stream resolution powered by [InnerTubeClientManager], [InnerTubeSearchCoordinator],
 * and [InnerTubeStreamResolver].
 */
class YouTubeMusicCatalogProvider(
    httpClient: OkHttpClient,
    dispatchers: DispatcherProvider,
    musicBaseUrl: String = MUSIC_BASE_URL,
    playerBaseUrl: String = PLAYER_BASE_URL,
    streamCipherBridge: YouTubeStreamCipherBridge? = null,
    secondaryAudioFallback: (suspend (title: String, artist: String) -> ResolvedAudioStream?)? = null,
    healthMonitor: ProviderHealthMonitor? = null
) : MusicProvider {

    companion object {
        const val MUSIC_BASE_URL = "https://music.youtube.com/"
        const val PLAYER_BASE_URL = "https://www.youtube.com/"

        internal val WAA_API_KEY: String
            get() = com.echo.musicplayer.BuildConfig.WAA_API_KEY
        internal val WAA_REQUEST_KEY: String
            get() = com.echo.musicplayer.BuildConfig.WAA_REQUEST_KEY
    }

    data class ResolvedAudioStream(
        val url: String,
        val userAgent: String,
        val mimeType: String,
        val itag: Int,
        val contentLength: Long = -1L,
        val extraHeaders: Map<String, String> = emptyMap(),
        val clientLabel: String = "unknown",
        val videoId: String = "",
        val companionAudioUrl: String? = null,
        val companionAudioMimeType: String? = null,
        val companionAudioUserAgent: String? = null,
        val companionAudioHeaders: Map<String, String> = emptyMap(),
        val forceAudioOnly: Boolean = false
    ) {
        val isVideoStream: Boolean
            get() = !forceAudioOnly && mimeType.startsWith("video/", ignoreCase = true)
    }

    internal val clientManager = InnerTubeClientManager(
        httpClient = httpClient,
        musicBaseUrl = musicBaseUrl,
        playerBaseUrl = playerBaseUrl,
        healthMonitor = healthMonitor,
        dispatchers = dispatchers
    )

    internal val searchCoordinator = InnerTubeSearchCoordinator(
        clientManager = clientManager,
        dispatchers = dispatchers,
        musicBaseUrl = musicBaseUrl
    )

    internal val streamResolver = InnerTubeStreamResolver(
        clientManager = clientManager,
        dispatchers = dispatchers,
        playerBaseUrl = playerBaseUrl,
        musicBaseUrl = musicBaseUrl,
        streamCipherBridge = streamCipherBridge,
        secondaryAudioFallback = secondaryAudioFallback
    )

    override val source: ProviderSource = ProviderSource.YOUTUBE_MUSIC
    override val displayName: String = "YT Music"
    override val isConfigured: Boolean = true
    override val configurationNotice: String? = null

    override suspend fun searchTracks(
        query: String,
        limit: Int,
        offset: Int
    ): AppResult<SearchPageResult<OnlineTrack>> =
        searchCoordinator.searchTracks(query, limit, offset)

    override suspend fun searchVideos(
        query: String,
        limit: Int,
        offset: Int
    ): AppResult<SearchPageResult<OnlineTrack>> =
        searchCoordinator.searchVideos(query, limit, offset)

    override suspend fun searchArtists(
        query: String,
        limit: Int,
        offset: Int
    ): AppResult<SearchPageResult<OnlineArtist>> =
        searchCoordinator.searchArtists(query, limit, offset)

    override suspend fun searchAlbums(
        query: String,
        limit: Int,
        offset: Int
    ): AppResult<SearchPageResult<OnlineAlbum>> =
        searchCoordinator.searchAlbums(query, limit, offset)

    override suspend fun searchPlaylists(
        query: String,
        limit: Int,
        offset: Int
    ): AppResult<SearchPageResult<OnlinePlaylist>> =
        searchCoordinator.searchPlaylists(query, limit, offset)

    override suspend fun fetchPlaylistTracks(
        playlistId: String,
        limit: Int
    ): AppResult<List<OnlineTrack>> =
        searchCoordinator.fetchPlaylistTracks(playlistId, limit)

    override suspend fun fetchAlbumTracks(
        albumId: String,
        artistName: String,
        limit: Int
    ): AppResult<List<OnlineTrack>> =
        searchCoordinator.fetchAlbumTracks(albumId, artistName, limit)

    override suspend fun fetchArtistTopTracks(
        artistId: String,
        artistName: String,
        limit: Int
    ): AppResult<Pair<OnlineArtist?, List<OnlineTrack>>> =
        searchCoordinator.fetchArtistTopTracks(artistId, artistName, limit)

    suspend fun fetchNextRelatedTracks(
        videoId: String,
        limit: Int = 15
    ): AppResult<List<OnlineTrack>> =
        searchCoordinator.fetchNextRelatedTracks(videoId, limit)

    override suspend fun getSuggestions(query: String, limit: Int): List<SearchSuggestion> =
        searchCoordinator.getSuggestions(query, limit)

    override suspend fun resolveStreamUrl(trackId: String): AppResult<String?> =
        when (val res = resolveFreshAudioStream(trackId)) {
            is AppResult.Success -> AppResult.Success(res.data?.url)
            is AppResult.Error -> res
            AppResult.Loading -> AppResult.Loading
        }

    override suspend fun resolveDownloadUrl(trackId: String): AppResult<String?> =
        resolveStreamUrl(trackId)

    fun invalidateCachedStream(trackId: String) =
        streamResolver.invalidateCachedStream(trackId)

    fun clearFailedClients(trackId: String) =
        streamResolver.clearFailedClients(trackId)

    fun markClientFailed(trackId: String, clientLabel: String, failedItag: Int = 0) =
        streamResolver.markClientFailed(trackId, clientLabel, failedItag)

    fun invalidateOtherStreams(activeTrackId: String) =
        streamResolver.invalidateOtherStreams(activeTrackId)

    suspend fun findBestVideoIdForSong(
        title: String,
        artist: String,
        fallbackVideoId: String
    ): String = fallbackVideoId

    suspend fun resolveFreshAudioStream(
        trackId: String,
        preferVideo: Boolean = false,
        trackTitle: String = "",
        trackArtist: String = ""
    ): AppResult<ResolvedAudioStream?> = streamResolver.resolveFreshStream(
        trackId = trackId,
        preferVideo = preferVideo,
        trackTitle = trackTitle,
        trackArtist = trackArtist,
        searchCoordinator = searchCoordinator
    )
}
