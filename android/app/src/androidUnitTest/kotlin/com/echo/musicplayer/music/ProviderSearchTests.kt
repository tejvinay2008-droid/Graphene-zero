package com.echo.musicplayer.music

import com.echo.musicplayer.core.DispatcherProvider
import com.echo.musicplayer.music.data.OnlineSearchHistoryDao
import com.echo.musicplayer.music.data.OnlineSearchHistoryEntity
import com.echo.musicplayer.music.domain.ProviderSource
import com.echo.musicplayer.music.domain.SearchFilterType
import com.echo.musicplayer.music.providers.MusicProviderRegistry
import com.echo.musicplayer.music.providers.audius.AudiusApi
import com.echo.musicplayer.music.providers.audius.AudiusArtworkDto
import com.echo.musicplayer.music.providers.audius.AudiusDownloadDto
import com.echo.musicplayer.music.providers.audius.AudiusPlaylistsResponse
import com.echo.musicplayer.music.providers.audius.AudiusProvider
import com.echo.musicplayer.music.providers.audius.AudiusSingleTrackResponse
import com.echo.musicplayer.music.providers.audius.AudiusTrackDto
import com.echo.musicplayer.music.providers.audius.AudiusTracksResponse
import com.echo.musicplayer.music.providers.audius.AudiusUserDto
import com.echo.musicplayer.music.providers.audius.AudiusUsersResponse
import com.echo.musicplayer.music.providers.jamendo.JamendoAlbumsResponse
import com.echo.musicplayer.music.providers.jamendo.JamendoApi
import com.echo.musicplayer.music.providers.jamendo.JamendoArtistsResponse
import com.echo.musicplayer.music.providers.jamendo.JamendoPlaylistsResponse
import com.echo.musicplayer.music.providers.jamendo.JamendoProvider
import com.echo.musicplayer.music.providers.jamendo.JamendoTrackDto
import com.echo.musicplayer.music.providers.jamendo.JamendoTracksResponse
import com.echo.musicplayer.music.search.OnlineSearchRepositoryImpl
import com.echo.musicplayer.music.search.OnlineSearchUiState
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProviderSearchTests {

    private val testDispatchers = object : DispatcherProvider {
        override val main: CoroutineDispatcher = Dispatchers.Unconfined
        override val io: CoroutineDispatcher = Dispatchers.Unconfined
        override val default: CoroutineDispatcher = Dispatchers.Unconfined
        override val unconfined: CoroutineDispatcher = Dispatchers.Unconfined
    }

    @Test
    fun jamendoAndAudiusEnforcePerTrackDownloadAuthorizationAndSearchDedup() = runBlocking {
        val jamendoApi = object : JamendoApi {
            override suspend fun searchTracks(
                clientId: String,
                nameSearch: String?,
                trackId: String?,
                format: String,
                limit: Int,
                offset: Int,
                audioFormat: String,
                audioDlFormat: String,
                imageSize: Int
            ) = JamendoTracksResponse(
                results = listOf(
                    JamendoTrackDto(
                        id = "jam-1",
                        name = "Allowed Drift",
                        duration = 195L,
                        artistName = "CC Artist",
                        audio = "https://mp3d.jamendo.com/stream/1",
                        audiodownload = "https://mp3d.jamendo.com/dl/1",
                        audioDownloadAllowed = true,
                        image = "https://img.jamendo.com/400/1.jpg",
                        licenseCcUrl = "https://creativecommons.org/licenses/by-nc-sa/3.0/"
                    ),
                    JamendoTrackDto(
                        id = "jam-2",
                        name = "Stream Only Anthem",
                        duration = 180L,
                        artistName = "CC Artist",
                        audio = "https://mp3d.jamendo.com/stream/2",
                        audiodownload = "https://mp3d.jamendo.com/dl/2",
                        audioDownloadAllowed = false,
                        licenseCcUrl = "https://creativecommons.org/licenses/by-nc-nd/3.0/"
                    )
                )
            )

            override suspend fun searchArtists(clientId: String, nameSearch: String, format: String, limit: Int, offset: Int) =
                JamendoArtistsResponse()

            override suspend fun searchAlbums(clientId: String, nameSearch: String, format: String, limit: Int, offset: Int, imageSize: Int) =
                JamendoAlbumsResponse()

            override suspend fun searchPlaylists(clientId: String, nameSearch: String, format: String, limit: Int, offset: Int) =
                JamendoPlaylistsResponse()
        }

        val audiusApi = object : AudiusApi {
            override suspend fun searchTracks(query: String, appName: String, limit: Int, offset: Int) =
                AudiusTracksResponse(
                    data = listOf(
                        AudiusTrackDto(
                            id = "aud-1",
                            title = "Open Stem",
                            duration = 210L,
                            isStreamable = true,
                            isDownloadable = false,
                            download = AudiusDownloadDto(isDownloadable = false),
                            artwork = AudiusArtworkDto(medium480 = "https://cdn.audius.test/480.jpg"),
                            user = AudiusUserDto(id = "u1", name = "Indie Producer")
                        ),
                        AudiusTrackDto(
                            id = "aud-2",
                            title = "Downloadable Dub",
                            duration = 240L,
                            isStreamable = true,
                            isDownloadable = true,
                            download = AudiusDownloadDto(isDownloadable = true),
                            user = AudiusUserDto(id = "u2", name = "Dub Maker")
                        )
                    )
                )

            override suspend fun getTrack(trackId: String, appName: String) = AudiusSingleTrackResponse()
            override suspend fun searchUsers(query: String, appName: String, limit: Int, offset: Int) = AudiusUsersResponse()
            override suspend fun searchPlaylists(query: String, appName: String, limit: Int, offset: Int) = AudiusPlaylistsResponse()
        }

        val historyFlow = MutableStateFlow<List<OnlineSearchHistoryEntity>>(emptyList())
        val dao = object : OnlineSearchHistoryDao {
            override fun observeHistory(limit: Int): Flow<List<OnlineSearchHistoryEntity>> = historyFlow
            override suspend fun suggestByPrefix(prefix: String, limit: Int) =
                historyFlow.value.filter { it.normalizedQuery.startsWith(prefix) }
            override suspend fun upsert(entity: OnlineSearchHistoryEntity) {
                historyFlow.value = listOf(entity) + historyFlow.value
            }
            override suspend fun deleteById(id: Long) {
                historyFlow.value = historyFlow.value.filterNot { it.id == id }
            }
            override suspend fun clearAll() {
                historyFlow.value = emptyList()
            }
        }

        val registry = MusicProviderRegistry(
            listOf(
                JamendoProvider(jamendoApi, testDispatchers, clientIdProvider = { "test_client_id" }),
                AudiusProvider(audiusApi, testDispatchers)
            )
        )
        val searchRepo = OnlineSearchRepositoryImpl(registry, dao, testDispatchers)

        searchRepo.search("ambient", SearchFilterType.SONGS)
        val state = searchRepo.uiState.value as OnlineSearchUiState.Success

        assertEquals(4, state.tracks.size)
        val jamAllowed = state.tracks.first { it.id == "jam-1" }
        val jamBlocked = state.tracks.first { it.id == "jam-2" }
        val audBlocked = state.tracks.first { it.id == "aud-1" }
        val audAllowed = state.tracks.first { it.id == "aud-2" }

        assertTrue(jamAllowed.isDownloadAuthorized)
        assertEquals("https://mp3d.jamendo.com/dl/1", jamAllowed.downloadUrl)
        assertEquals(ProviderSource.JAMENDO, jamAllowed.provider)

        assertFalse(jamBlocked.isDownloadAuthorized)
        assertNull(jamBlocked.downloadUrl)

        assertFalse(audBlocked.isDownloadAuthorized)
        assertNull(audBlocked.downloadUrl)

        assertTrue(audAllowed.isDownloadAuthorized)
        assertTrue(audAllowed.downloadUrl!!.contains("/v1/tracks/aud-2/download?app_name=GrapheneZero"))

        assertEquals(1, searchRepo.observeSearchHistory().first().size)
        searchRepo.clearSearchHistory()
        assertEquals(0, searchRepo.observeSearchHistory().first().size)
    }
}
