package com.echo.musicplayer.domain.repository

import com.echo.musicplayer.core.AppResult
import com.echo.musicplayer.core.NetworkError
import com.echo.musicplayer.domain.model.AlbumItem
import com.echo.musicplayer.domain.model.ArtistItem
import com.echo.musicplayer.domain.model.DownloadTask
import com.echo.musicplayer.domain.model.PlaybackSource
import com.echo.musicplayer.domain.model.PlaylistItem
import com.echo.musicplayer.domain.model.SearchHistoryRecord
import com.echo.musicplayer.domain.model.SearchScope
import com.echo.musicplayer.domain.model.TrackItem
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

data class OnlineCatalogSearchPage(
    val query: String,
    val offset: Int = 0,
    val limit: Int = 25,
    val totalCount: Int = 0,
    val hasMore: Boolean = false,
    val tracks: List<TrackItem> = emptyList(),
    val artists: List<ArtistItem> = emptyList(),
    val albums: List<AlbumItem> = emptyList(),
    val playlists: List<PlaylistItem> = emptyList(),
    val hasPlayableStreams: Boolean = false
)

sealed interface CatalogSearchState {
    data object Idle : CatalogSearchState
    data class Loading(val query: String, val offset: Int = 0) : CatalogSearchState
    data class Success(val page: OnlineCatalogSearchPage) : CatalogSearchState
    data class Error(val query: String, val error: NetworkError) : CatalogSearchState
}

/**
 * Authorized online metadata, catalog discovery, and stream lookup repository.
 * Queries official/open APIs (MusicBrainz, iTunes Search API, Cover Art Archive) and
 * optional user/app-configured authorized streaming endpoints.
 */
interface OnlineCatalogRepository {
    val searchState: StateFlow<CatalogSearchState>

    fun isAuthorizedStreamEndpointConfigured(): Boolean
    suspend fun searchTracks(query: String, limit: Int = 25, offset: Int = 0): AppResult<OnlineCatalogSearchPage>
    suspend fun searchArtists(query: String, limit: Int = 15, offset: Int = 0): AppResult<List<ArtistItem>>
    suspend fun searchAlbums(query: String, limit: Int = 20, offset: Int = 0): AppResult<List<AlbumItem>>
    suspend fun searchPlaylists(query: String, limit: Int = 15, offset: Int = 0): AppResult<List<PlaylistItem>>
    suspend fun getSearchSuggestions(
        prefix: String,
        scope: SearchScope = SearchScope.ONLINE,
        limit: Int = 10
    ): List<String>

    suspend fun resolveAuthorizedStreamUrl(trackId: String): AppResult<String>
    fun observeRecentSearches(scope: SearchScope = SearchScope.ONLINE, limit: Int = 20): Flow<List<SearchHistoryRecord>>
    suspend fun clearSearchHistory(scope: SearchScope? = null)
}

/**
 * Repository managing persistent track downloads backed by WorkManager + Room.
 */
interface DownloadRepository {
    fun observeDownloads(): Flow<List<DownloadTask>>
    fun observeDownload(trackId: String): Flow<DownloadTask?>
    suspend fun enqueue(track: TrackItem): AppResult<DownloadTask>
    suspend fun pause(trackId: String): AppResult<Unit>
    suspend fun resume(trackId: String): AppResult<Unit>
    suspend fun cancel(trackId: String): AppResult<Unit>
    suspend fun retry(trackId: String): AppResult<Unit>
    suspend fun isDownloaded(trackId: String): Boolean
}

/**
 * Unified library view joining ECHO's preserved offline library with Room track-source records.
 */
interface UnifiedLibraryRepository {
    fun observeAllTracks(): Flow<List<TrackItem>>
    fun observeTracksBySource(source: PlaybackSource): Flow<List<TrackItem>>
    fun observePlaylists(): Flow<List<PlaylistItem>>
    suspend fun getTrackById(trackId: String): TrackItem?
    suspend fun upsertTrackSource(track: TrackItem, playlistIds: List<String> = emptyList())
    suspend fun triggerNonDestructiveRescan()
}
