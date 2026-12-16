package com.echo.musicplayer.network

import com.echo.musicplayer.core.ApiRateLimiter
import com.echo.musicplayer.core.AppResult
import com.echo.musicplayer.core.DispatcherProvider
import com.echo.musicplayer.data.local.dao.SearchHistoryDao
import com.echo.musicplayer.data.local.entity.SearchHistoryEntity
import com.echo.musicplayer.data.repository.OnlineCatalogRepositoryImpl
import com.echo.musicplayer.domain.model.PlaybackSource
import com.echo.musicplayer.metadata.CoverArtArchiveResolver
import com.echo.musicplayer.metadata.ItunesMetadataResolver
import com.echo.musicplayer.network.api.AuthorizedAudioCatalogApi
import com.echo.musicplayer.network.api.CoverArtArchiveApi
import com.echo.musicplayer.network.api.ItunesSearchApi
import com.echo.musicplayer.network.api.MusicBrainzApi
import com.echo.musicplayer.network.dto.AuthorizedCatalogSearchResponse
import com.echo.musicplayer.network.dto.AuthorizedTrackStreamDto
import com.echo.musicplayer.network.dto.CoverArtImageDto
import com.echo.musicplayer.network.dto.CoverArtReleaseResponse
import com.echo.musicplayer.network.dto.CoverArtThumbnailsDto
import com.echo.musicplayer.network.dto.ItunesSearchResponse
import com.echo.musicplayer.network.dto.ItunesTrackDto
import com.echo.musicplayer.network.dto.MusicBrainzArtistCreditDto
import com.echo.musicplayer.network.dto.MusicBrainzArtistDto
import com.echo.musicplayer.network.dto.MusicBrainzArtistSearchResponse
import com.echo.musicplayer.network.dto.MusicBrainzRecordingDto
import com.echo.musicplayer.network.dto.MusicBrainzRecordingSearchResponse
import com.echo.musicplayer.network.dto.MusicBrainzReleaseDto
import com.echo.musicplayer.network.dto.MusicBrainzReleaseSearchDto
import com.echo.musicplayer.network.dto.MusicBrainzReleaseSearchResponse
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response

class MusicBrainzAndCatalogTests {

    private val testDispatchers = object : DispatcherProvider {
        override val main: CoroutineDispatcher = Dispatchers.Unconfined
        override val io: CoroutineDispatcher = Dispatchers.Unconfined
        override val default: CoroutineDispatcher = Dispatchers.Unconfined
        override val unconfined: CoroutineDispatcher = Dispatchers.Unconfined
    }

    @Test
    fun musicBrainzClientRetries503WithBackoffAndRecovers() = runBlocking {
        var calls = 0
        val fakeMbApi = object : MusicBrainzApi {
            override suspend fun searchRecordings(
                query: String,
                format: String,
                limit: Int,
                offset: Int
            ): MusicBrainzRecordingSearchResponse {
                calls++
                if (calls == 1) {
                    throw HttpException(
                        Response.error<MusicBrainzRecordingSearchResponse>(
                            503,
                            "Rate limited".toResponseBody("text/plain".toMediaType())
                        )
                    )
                }
                return MusicBrainzRecordingSearchResponse(
                    count = 1,
                    offset = offset,
                    recordings = listOf(
                        MusicBrainzRecordingDto(
                            id = "mb-rec-1",
                            title = "Zero Signal",
                            length = 210_000L,
                            artistCredit = listOf(MusicBrainzArtistCreditDto(name = "Test Artist"))
                        )
                    )
                )
            }

            override suspend fun lookupRecording(mbid: String, inc: String, format: String) =
                throw UnsupportedOperationException()

            override suspend fun searchArtists(query: String, format: String, limit: Int, offset: Int) =
                MusicBrainzArtistSearchResponse()

            override suspend fun lookupArtist(mbid: String, inc: String, format: String) =
                throw UnsupportedOperationException()

            override suspend fun searchReleases(query: String, format: String, limit: Int, offset: Int) =
                MusicBrainzReleaseSearchResponse()

            override suspend fun lookupRelease(mbid: String, inc: String, format: String) =
                throw UnsupportedOperationException()
        }

        val client = MusicBrainzClient(fakeMbApi, ApiRateLimiter(minIntervalMs = 0L))
        val res = client.searchRecordings("Zero Signal")
        assertTrue(res is AppResult.Success)
        assertEquals(2, calls)
        assertEquals("mb-rec-1", res.getOrNull()?.recordings?.firstOrNull()?.id)
    }

    @Test
    fun coverArtArchiveReturnsNullCleanlyOn404WithoutFabricatingCovers() = runBlocking {
        val fakeCaaApi = object : CoverArtArchiveApi {
            override suspend fun getReleaseArtwork(releaseMbid: String): CoverArtReleaseResponse {
                if (releaseMbid == "missing-404") {
                    throw HttpException(
                        Response.error<CoverArtReleaseResponse>(
                            404,
                            "Not Found".toResponseBody("text/plain".toMediaType())
                        )
                    )
                }
                return CoverArtReleaseResponse(
                    images = listOf(
                        CoverArtImageDto(front = false, image = "https://caa.test/back.jpg"),
                        CoverArtImageDto(
                            front = true,
                            image = "https://caa.test/front_raw.jpg",
                            thumbnails = CoverArtThumbnailsDto(medium500 = "https://caa.test/front_500.jpg")
                        )
                    )
                )
            }
        }

        val resolver = CoverArtArchiveResolver(fakeCaaApi)
        assertNull(resolver.resolveFrontCoverUrl("missing-404").getOrNull())
        assertEquals("https://caa.test/front_500.jpg", resolver.resolveFrontCoverUrl("rel-1").getOrNull())
    }

    @Test
    fun onlineCatalogDeduplicatesDuplicateMbidAndNormalizedTracksAndSavesSearchHistory() = runBlocking {
        val fakeHistory = MutableStateFlow<List<SearchHistoryEntity>>(emptyList())
        val fakeSearchHistoryDao = object : SearchHistoryDao {
            override fun observeRecentByScope(scope: String, limit: Int): Flow<List<SearchHistoryEntity>> =
                fakeHistory

            override suspend fun suggestByPrefix(scope: String, prefix: String, limit: Int): List<SearchHistoryEntity> =
                fakeHistory.value.filter { it.normalizedQuery.startsWith(prefix) }

            override suspend fun upsert(entity: SearchHistoryEntity) {
                fakeHistory.value = (listOf(entity) + fakeHistory.value.filterNot {
                    it.normalizedQuery == entity.normalizedQuery && it.scope == entity.scope
                })
            }

            override suspend fun clearByScope(scope: String) {
                fakeHistory.value = fakeHistory.value.filterNot { it.scope == scope }
            }

            override suspend fun clearAll() {
                fakeHistory.value = emptyList()
            }
        }

        val mbApi = object : MusicBrainzApi {
            override suspend fun searchRecordings(query: String, format: String, limit: Int, offset: Int) =
                MusicBrainzRecordingSearchResponse(
                    count = 2,
                    recordings = listOf(
                        MusicBrainzRecordingDto(
                            id = "dup-mbid",
                            title = "Midnight Horizon",
                            length = 200_000L,
                            artistCredit = listOf(MusicBrainzArtistCreditDto(name = "Nova")),
                            releases = listOf(MusicBrainzReleaseDto(id = "rel-1", title = "Echoes", date = "2024"))
                        ),
                        MusicBrainzRecordingDto(
                            id = "dup-mbid",
                            title = "Midnight Horizon",
                            length = 200_000L,
                            artistCredit = listOf(MusicBrainzArtistCreditDto(name = "Nova"))
                        )
                    )
                )

            override suspend fun lookupRecording(mbid: String, inc: String, format: String) =
                throw UnsupportedOperationException()

            override suspend fun searchArtists(query: String, format: String, limit: Int, offset: Int) =
                MusicBrainzArtistSearchResponse(
                    artists = listOf(
                        MusicBrainzArtistDto(id = "art-1", name = "Nova"),
                        MusicBrainzArtistDto(id = "art-1", name = "Nova")
                    )
                )

            override suspend fun lookupArtist(mbid: String, inc: String, format: String) =
                throw UnsupportedOperationException()

            override suspend fun searchReleases(query: String, format: String, limit: Int, offset: Int) =
                MusicBrainzReleaseSearchResponse()

            override suspend fun lookupRelease(mbid: String, inc: String, format: String) =
                MusicBrainzReleaseSearchDto()
        }

        val itunesApi = object : ItunesSearchApi {
            override suspend fun search(term: String, media: String, entity: String, limit: Int) =
                ItunesSearchResponse(
                    resultCount = 1,
                    results = listOf(
                        ItunesTrackDto(
                            trackId = 900L,
                            trackName = "Midnight Horizon",
                            artistName = "Nova",
                            collectionName = "Echoes",
                            artworkUrl100 = "https://is1-ssl.mzstatic.com/image/100x100bb.jpg",
                            previewUrl = "https://audio-ssl.itunes.apple.com/preview.m4a",
                            trackTimeMillis = 200_000L
                        )
                    )
                )
        }

        val caaApi = object : CoverArtArchiveApi {
            override suspend fun getReleaseArtwork(releaseMbid: String) = CoverArtReleaseResponse()
        }

        val authApi = object : AuthorizedAudioCatalogApi {
            override suspend fun searchCatalog(
                url: String,
                query: String,
                type: String,
                limit: Int,
                offset: Int,
                headers: Map<String, String>
            ) = AuthorizedCatalogSearchResponse()

            override suspend fun resolveStream(url: String, headers: Map<String, String>) =
                AuthorizedTrackStreamDto(id = "", title = "", artist = "")
        }

        val repo = OnlineCatalogRepositoryImpl(
            musicBrainzClient = MusicBrainzClient(mbApi, ApiRateLimiter(0L)),
            itunesMetadataResolver = ItunesMetadataResolver(itunesApi),
            coverArtArchiveResolver = CoverArtArchiveResolver(caaApi),
            authorizedAudioCatalogApi = authApi,
            endpointRegistry = AuthorizedEndpointRegistry(),
            searchHistoryDao = fakeSearchHistoryDao,
            dispatchers = testDispatchers
        )

        val result = repo.searchTracks("Midnight Horizon", limit = 20, offset = 0)
        assertTrue(result is AppResult.Success)
        val page = result.getOrNull()!!
        // Merged iTunes + duplicate MBID into exactly 1 deduplicated track retaining artwork + MBID + preview stream
        assertEquals(1, page.tracks.size)
        val merged = page.tracks.first()
        assertEquals("dup-mbid", merged.musicBrainzRecordingId)
        assertEquals("https://is1-ssl.mzstatic.com/image/600x600bb.jpg", merged.artworkUrl)
        assertEquals(PlaybackSource.AUTHORIZED_ONLINE, merged.playbackSource)
        assertTrue(repo.getSearchSuggestions("mid").contains("Midnight Horizon"))
        assertEquals(1, fakeHistory.first().size)
    }
}
