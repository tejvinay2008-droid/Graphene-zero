package com.echo.musicplayer.music.search

import com.echo.musicplayer.music.domain.OnlineAlbum
import com.echo.musicplayer.music.domain.OnlineArtist
import com.echo.musicplayer.music.domain.OnlinePlaylist
import com.echo.musicplayer.music.domain.OnlineTrack
import com.echo.musicplayer.music.domain.SearchFilterType
import com.echo.musicplayer.music.domain.SearchSuggestion
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

data class OnlineSearchHistoryRecord(
    val id: Long,
    val query: String,
    val filterType: SearchFilterType,
    val resultCount: Int,
    val searchedAtMs: Long
)

sealed interface OnlineSearchUiState {
    data class Idle(
        val history: List<OnlineSearchHistoryRecord> = emptyList(),
        val suggestions: List<SearchSuggestion> = emptyList()
    ) : OnlineSearchUiState

    data class Loading(
        val query: String,
        val filterType: SearchFilterType
    ) : OnlineSearchUiState

    data class Success(
        val query: String,
        val filterType: SearchFilterType,
        val tracks: List<OnlineTrack> = emptyList(),
        val artists: List<OnlineArtist> = emptyList(),
        val albums: List<OnlineAlbum> = emptyList(),
        val playlists: List<OnlinePlaylist> = emptyList(),
        val hasMore: Boolean = false,
        val providerNotices: List<String> = emptyList()
    ) : OnlineSearchUiState

    data class Empty(
        val query: String,
        val filterType: SearchFilterType,
        val providerNotices: List<String> = emptyList()
    ) : OnlineSearchUiState

    data class Error(
        val query: String,
        val message: String,
        val retryable: Boolean = true
    ) : OnlineSearchUiState
}

/**
 * Multi-provider online search coordinator supporting category filters, debounced suggestions,
 * Room search history management, offset pagination, and duplicate prevention.
 */
interface OnlineSearchRepository {
    val uiState: StateFlow<OnlineSearchUiState>
    val liveSuggestions: StateFlow<List<SearchSuggestion>>

    fun observeSearchHistory(limit: Int = 25): Flow<List<OnlineSearchHistoryRecord>>
    suspend fun updateQueryPrefix(prefix: String, filterType: SearchFilterType = SearchFilterType.ALL)
    suspend fun search(
        query: String,
        filterType: SearchFilterType = SearchFilterType.ALL,
        loadMore: Boolean = false
    )
    suspend fun recordSearchHistory(
        query: String,
        filterType: SearchFilterType = SearchFilterType.ALL,
        resultCount: Int = 0
    ) {}
    suspend fun deleteSearchHistoryItem(id: Long)
    suspend fun clearSearchHistory()
}
