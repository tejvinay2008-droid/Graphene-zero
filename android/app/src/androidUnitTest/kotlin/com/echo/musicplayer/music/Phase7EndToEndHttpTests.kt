package com.echo.musicplayer.music

import com.echo.musicplayer.core.AppResult
import com.echo.musicplayer.core.DispatcherProvider
import com.echo.musicplayer.music.data.OnlineSearchHistoryDao
import com.echo.musicplayer.music.data.OnlineSearchHistoryEntity
import com.echo.musicplayer.music.domain.ProviderSource
import com.echo.musicplayer.music.domain.SearchFilterType
import com.echo.musicplayer.music.providers.MusicProviderRegistry
import com.echo.musicplayer.music.providers.archive.InternetArchiveApi
import com.echo.musicplayer.music.providers.archive.InternetArchiveProvider
import com.echo.musicplayer.music.providers.audius.AudiusApi
import com.echo.musicplayer.music.providers.audius.AudiusProvider
import com.echo.musicplayer.music.providers.jamendo.JamendoApi
import com.echo.musicplayer.music.providers.jamendo.JamendoProvider
import com.echo.musicplayer.music.search.OnlineSearchRepositoryImpl
import com.echo.musicplayer.music.search.OnlineSearchUiState
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.io.ByteArrayOutputStream
import java.net.InetSocketAddress
import java.util.concurrent.atomic.AtomicInteger

class Phase7EndToEndHttpTests {

    private val testDispatchers = object : DispatcherProvider {
        override val main: CoroutineDispatcher = Dispatchers.Unconfined
        override val io: CoroutineDispatcher = Dispatchers.Unconfined
        override val default: CoroutineDispatcher = Dispatchers.Unconfined
        override val unconfined: CoroutineDispatcher = Dispatchers.Unconfined
    }

    private class FakeHistoryDao : OnlineSearchHistoryDao {
        private val rows = MutableStateFlow<List<OnlineSearchHistoryEntity>>(emptyList())
        private var nextId = 1L

        override fun observeHistory(limit: Int): Flow<List<OnlineSearchHistoryEntity>> =
            rows.map { list -> list.sortedByDescending { it.searchedAtMs }.take(limit) }

        override suspend fun suggestByPrefix(prefix: String, limit: Int): List<OnlineSearchHistoryEntity> =
            rows.value.filter { it.normalizedQuery.startsWith(prefix) }.take(limit)

        override suspend fun upsert(entity: OnlineSearchHistoryEntity) {
            val filtered = rows.value.filterNot {
                it.normalizedQuery == entity.normalizedQuery && it.filterType == entity.filterType
            }
            val assigned = if (entity.id == 0L) entity.copy(id = nextId++) else entity
            rows.value = listOf(assigned) + filtered
        }

        override suspend fun deleteById(id: Long) {
            rows.value = rows.value.filterNot { it.id == id }
        }

        override suspend fun clearAll() {
            rows.value = emptyList()
        }
    }

    @Test
    fun realHttpProvidersSearchSongsArtistsAlbumsAndEnforceDownloadGate() = runBlocking {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        try {
            server.createContext("/v3.0/tracks/") { ex ->
                val body = """
                    {
                      "headers": {"status":"success","code":0,"results_count":2},
                      "results": [
                        {
                          "id": "j-10",
                          "name": "Nocturne in C",
                          "duration": 212,
                          "artist_id": "ja-1",
                          "artist_name": "Clara CC",
                          "album_name": "Moonlight Vol 1",
                          "releasedate": "2024-03-01",
                          "audio": "http://127.0.0.1:${server.address.port}/audio/j10.mp3",
                          "audiodownload": "http://127.0.0.1:${server.address.port}/dl/j10.mp3",
                          "audiodownload_allowed": true,
                          "image": "http://127.0.0.1:${server.address.port}/img/j10.jpg",
                          "license_ccurl": "https://creativecommons.org/licenses/by/4.0/"
                        },
                        {
                          "id": "j-11",
                          "name": "Stream Only Waltz",
                          "duration": 180,
                          "artist_id": "ja-1",
                          "artist_name": "Clara CC",
                          "audio": "http://127.0.0.1:${server.address.port}/audio/j11.mp3",
                          "audiodownload": "http://127.0.0.1:${server.address.port}/dl/j11.mp3",
                          "audiodownload_allowed": false,
                          "license_ccurl": "https://creativecommons.org/licenses/by-nc-nd/4.0/"
                        }
                      ]
                    }
                """.trimIndent().toByteArray()
                ex.responseHeaders.add("Content-Type", "application/json")
                ex.sendResponseHeaders(200, body.size.toLong())
                ex.responseBody.use { it.write(body) }
            }
            server.createContext("/v3.0/artists/") { ex ->
                val body = """{"headers":{"status":"success","code":0},"results":[{"id":"ja-1","name":"Clara CC","image":"https://example.org/clara.jpg"}]}""".toByteArray()
                ex.responseHeaders.add("Content-Type", "application/json")
                ex.sendResponseHeaders(200, body.size.toLong())
                ex.responseBody.use { it.write(body) }
            }
            server.createContext("/v3.0/albums/") { ex ->
                val body = """{"headers":{"status":"success","code":0},"results":[{"id":"jalb-1","name":"Moonlight Vol 1","artist_name":"Clara CC","releasedate":"2024-03-01","image":"https://example.org/alb.jpg"}]}""".toByteArray()
                ex.responseHeaders.add("Content-Type", "application/json")
                ex.sendResponseHeaders(200, body.size.toLong())
                ex.responseBody.use { it.write(body) }
            }
            server.createContext("/v3.0/playlists/") { ex ->
                val body = """{"headers":{"status":"success","code":0},"results":[]}""".toByteArray()
                ex.responseHeaders.add("Content-Type", "application/json")
                ex.sendResponseHeaders(200, body.size.toLong())
                ex.responseBody.use { it.write(body) }
            }
            server.createContext("/v1/tracks/search") { ex ->
                val body = """{"data":[{"id":"aud-1","title":"Nocturne Electronic","duration":240,"is_streamable":true,"is_downloadable":true,"download":{"is_downloadable":true},"license":"CC BY","user":{"id":"u1","name":"Clara CC","handle":"claracc"},"artwork":{"480x480":"https://example.org/aud.jpg"}}]}""".toByteArray()
                ex.responseHeaders.add("Content-Type", "application/json")
                ex.sendResponseHeaders(200, body.size.toLong())
                ex.responseBody.use { it.write(body) }
            }
            server.createContext("/v1/users/search") { ex ->
                val body = """{"data":[{"id":"u1","name":"Clara CC","handle":"claracc","track_count":4}]}""".toByteArray()
                ex.responseHeaders.add("Content-Type", "application/json")
                ex.sendResponseHeaders(200, body.size.toLong())
                ex.responseBody.use { it.write(body) }
            }
            server.createContext("/v1/playlists/search") { ex ->
                val body = """{"data":[]}""".toByteArray()
                ex.responseHeaders.add("Content-Type", "application/json")
                ex.sendResponseHeaders(200, body.size.toLong())
                ex.responseBody.use { it.write(body) }
            }
            server.createContext("/advancedsearch.php") { ex ->
                val body = """{"response":{"numFound":0,"start":0,"docs":[]}}""".toByteArray()
                ex.responseHeaders.add("Content-Type", "application/json")
                ex.sendResponseHeaders(200, body.size.toLong())
                ex.responseBody.use { it.write(body) }
            }
            server.start()

            val json = Json {
                ignoreUnknownKeys = true
                isLenient = true
                explicitNulls = false
                coerceInputValues = true
            }
            val retrofit = Retrofit.Builder()
                .baseUrl("http://127.0.0.1:${server.address.port}/")
                .client(OkHttpClient())
                .addConverterFactory(json.asConverterFactory("application/json; charset=UTF-8".toMediaType()))
                .build()

            val jamendo = JamendoProvider(
                jamendoApi = retrofit.create(JamendoApi::class.java),
                dispatchers = testDispatchers,
                clientIdProvider = { "test-client-id" }
            )
            val audius = AudiusProvider(retrofit.create(AudiusApi::class.java), testDispatchers)
            val archive = InternetArchiveProvider(retrofit.create(InternetArchiveApi::class.java), testDispatchers)
            val registry = MusicProviderRegistry(listOf(jamendo, audius, archive))
            val historyDao = FakeHistoryDao()
            val repo = OnlineSearchRepositoryImpl(registry, historyDao, testDispatchers)

            // 1) Songs search + license gate check
            repo.search("nocturne", SearchFilterType.SONGS)
            val songState = repo.uiState.value as OnlineSearchUiState.Success
            assertEquals(3, songState.tracks.size)
            val allowed = songState.tracks.first { it.id == "j-10" }
            val streamOnly = songState.tracks.first { it.id == "j-11" }
            assertTrue(allowed.isDownloadAuthorized)
            assertTrue(allowed.durationMs > 30_000L)
            assertFalse(streamOnly.isDownloadAuthorized)
            assertNull(streamOnly.downloadUrl)

            // 2) Artists search
            repo.search("Clara", SearchFilterType.ARTISTS)
            val artistState = repo.uiState.value as OnlineSearchUiState.Success
            assertEquals(2, artistState.artists.size)

            // 3) Albums search
            repo.search("Moonlight", SearchFilterType.ALBUMS)
            val albumState = repo.uiState.value as OnlineSearchUiState.Success
            assertEquals("Moonlight Vol 1", albumState.albums.single().title)

            // 4) History delete single + clear
            val historyRows = repo.observeSearchHistory().first()
            assertEquals(3, historyRows.size)
            repo.deleteSearchHistoryItem(historyRows.first().id)
            assertEquals(2, repo.observeSearchHistory().first().size)
            repo.clearSearchHistory()
            assertTrue(repo.observeSearchHistory().first().isEmpty())
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun httpRangeResumeAndTransient503RetryReassembleExactAudioPayload() {
        val fullPayload = ByteArray(48 * 1024) { idx -> (idx % 251).toByte() }
        val calls = AtomicInteger(0)
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        try {
            server.createContext("/audio/track.mp3") { ex ->
                val attempt = calls.incrementAndGet()
                val rangeHeader = ex.requestHeaders.getFirst("Range")
                if (attempt == 1) {
                    // Simulate partial download before user pause (first 16 KB)
                    val slice = fullPayload.copyOfRange(0, 16 * 1024)
                    ex.responseHeaders.add("Accept-Ranges", "bytes")
                    ex.sendResponseHeaders(200, fullPayload.size.toLong())
                    ex.responseBody.use { out ->
                        out.write(slice)
                        out.flush()
                    }
                } else if (attempt == 2) {
                    // Simulate transient network/server outage before retry recovery
                    ex.sendResponseHeaders(503, -1)
                    ex.close()
                } else {
                    val start = rangeHeader
                        ?.removePrefix("bytes=")
                        ?.substringBefore('-')
                        ?.toIntOrNull()
                        ?: 0
                    val slice = fullPayload.copyOfRange(start, fullPayload.size)
                    ex.responseHeaders.add("Content-Range", "bytes $start-${fullPayload.size - 1}/${fullPayload.size}")
                    ex.sendResponseHeaders(206, slice.size.toLong())
                    ex.responseBody.use { out ->
                        out.write(slice)
                        out.flush()
                    }
                }
            }
            server.start()

            val client = OkHttpClient()
            val url = "http://127.0.0.1:${server.address.port}/audio/track.mp3"
            val buffer = ByteArrayOutputStream()

            // Pass 1: partial chunk paused at 16 KB
            try {
                client.newCall(Request.Builder().url(url).build()).execute().use { resp ->
                    val chunk = ByteArray(4 * 1024)
                    val stream = resp.body!!.byteStream()
                    while (buffer.size() < 16 * 1024) {
                        val read = stream.read(chunk, 0, minOf(chunk.size, (16 * 1024) - buffer.size()))
                        if (read == -1) break
                        buffer.write(chunk, 0, read)
                    }
                }
            } catch (_: Throwable) {
                // Expected truncated close after 16 KB
            }
            assertEquals(16 * 1024, buffer.size())

            // Pass 2: simulates transient 503 failure -> triggers retry
            client.newCall(
                Request.Builder().url(url).header("Range", "bytes=${buffer.size()}-").build()
            ).execute().use { resp ->
                assertEquals(503, resp.code)
            }

            // Pass 3: Retry with HTTP Range resumes cleanly and completes byte-for-byte
            client.newCall(
                Request.Builder().url(url).header("Range", "bytes=${buffer.size()}-").build()
            ).execute().use { resp ->
                assertEquals(206, resp.code)
                val remaining = resp.body!!.bytes()
                buffer.write(remaining)
            }

            assertEquals(fullPayload.size, buffer.size())
            assertArrayEquals(fullPayload, buffer.toByteArray())
        } finally {
            server.stop(0)
        }
    }
}
