package com.echo.musicplayer.music.health

import com.echo.musicplayer.core.AppResult
import com.echo.musicplayer.core.DispatcherProvider
import com.echo.musicplayer.core.NetworkError
import com.echo.musicplayer.music.domain.ProviderErrorCategory
import com.echo.musicplayer.music.domain.ProviderHealthStatus
import com.echo.musicplayer.music.domain.SearchFilterType
import com.echo.musicplayer.music.providers.ytm.ControlledFallbackManager
import com.echo.musicplayer.music.providers.ytm.YouTubeMusicCatalogProvider
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetSocketAddress
import java.util.concurrent.atomic.AtomicInteger

class ProviderHealthAndInnerTubeFallbackTests {

    private val testDispatchers = object : DispatcherProvider {
        override val main: CoroutineDispatcher = Dispatchers.Unconfined
        override val io: CoroutineDispatcher = Dispatchers.Unconfined
        override val default: CoroutineDispatcher = Dispatchers.Unconfined
        override val unconfined: CoroutineDispatcher = Dispatchers.Unconfined
    }

    @Test
    fun preferredClientHttp403TriggersControlledFallbackAndHealthRecovery() = runBlocking {
        var nowMs = 1_000_000L
        val notifications = mutableListOf<Triple<String, String, String>>()
        val monitor = ProviderHealthMonitor(
            context = null,
            dao = null,
            dispatchers = testDispatchers,
            clockMs = { nowMs },
            notificationDispatcher = { id, title, msg -> notifications += Triple(id, title, msg) }
        )

        val playerClientsSeen = mutableListOf<String>()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        try {
            server.createContext("/youtubei/v1/player") { ex ->
                val reqBody = ex.requestBody.bufferedReader().use { it.readText() }
                val clientName = Regex(""""clientName"\s*:\s*"([^"]+)"""").find(reqBody)?.groupValues?.getOrNull(1).orEmpty()
                playerClientsSeen += clientName
                when (clientName) {
                    "ANDROID_VR" -> {
                        val err = """{"error":{"code":403}}""".toByteArray()
                        ex.sendResponseHeaders(403, err.size.toLong())
                        ex.responseBody.use { it.write(err) }
                    }
                    else -> {
                        val ok = """
                            {
                              "playabilityStatus": { "status": "OK" },
                              "videoDetails": { "videoId": "abc12345678" },
                              "streamingData": {
                                "adaptiveFormats": [
                                  { "itag": 140, "mimeType": "audio/mp4; codecs=\"mp4a.40.2\"", "url": "https://cdn.example.test/stream140.m4a?expire=9999999999" }
                                ]
                              }
                            }
                        """.trimIndent().toByteArray()
                        ex.responseHeaders.add("Content-Type", "application/json")
                        ex.sendResponseHeaders(200, ok.size.toLong())
                        ex.responseBody.use { it.write(ok) }
                    }
                }
            }
            server.start()
            val baseUrl = "http://127.0.0.1:${server.address.port}/"
            val provider = YouTubeMusicCatalogProvider(
                httpClient = OkHttpClient(),
                dispatchers = testDispatchers,
                musicBaseUrl = baseUrl,
                playerBaseUrl = baseUrl,
                healthMonitor = monitor
            )

            val res = provider.resolveFreshAudioStream("abc12345678", preferVideo = false) as AppResult.Success
            assertNotNull(res.data)
            assertEquals("IOS", res.data!!.clientLabel)
            assertEquals(listOf("ANDROID_VR", "IOS"), playerClientsSeen)

            delay(50)
            // Aggregate YOUTUBE_MUSIC recovers to Operational via fallback, while ANDROID_VR records Degraded
            val ytmStatus = monitor.getStatus("YOUTUBE_MUSIC")
            assertNotNull(ytmStatus)
            assertEquals(ProviderHealthStatus.Operational, ytmStatus!!.status)

            val vrStatus = monitor.getStatus("YTM_CLIENT_ANDROID_VR")
            assertNotNull(vrStatus)
            assertEquals(ProviderHealthStatus.Degraded, vrStatus!!.status)
            assertEquals(ProviderErrorCategory.Http403, vrStatus.lastErrorCategory)
            assertEquals(0, notifications.size)
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun allClientsUnavailableFailsCleanlyAndRateLimitCooldownPreventsStorm() = runBlocking {
        var nowMs = 5_000_000L
        val notifications = mutableListOf<String>()
        val monitor = ProviderHealthMonitor(
            context = null,
            dao = null,
            dispatchers = testDispatchers,
            clockMs = { nowMs },
            notificationDispatcher = { id, _, _ -> notifications += id }
        )

        val requestCount = AtomicInteger(0)
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        try {
            server.createContext("/youtubei/v1/player") { ex ->
                requestCount.incrementAndGet()
                ex.responseHeaders.add("Retry-After", "45")
                val err = """{"error":"rate limited"}""".toByteArray()
                ex.sendResponseHeaders(429, err.size.toLong())
                ex.responseBody.use { it.write(err) }
            }
            server.createContext("/youtubei/v1/search") { ex ->
                val body = """{"error":"rate limited"}""".toByteArray()
                ex.sendResponseHeaders(429, body.size.toLong())
                ex.responseBody.use { it.write(body) }
            }
            server.start()
            val baseUrl = "http://127.0.0.1:${server.address.port}/"
            val provider = YouTubeMusicCatalogProvider(
                httpClient = OkHttpClient(),
                dispatchers = testDispatchers,
                musicBaseUrl = baseUrl,
                playerBaseUrl = baseUrl,
                healthMonitor = monitor
            )

            // Search on 429 stops immediately without extra retry loops
            val searchErr = provider.searchTracks("test", limit = 5, offset = 0)
            assertTrue(searchErr is AppResult.Error && searchErr.error is NetworkError.RateLimited)

            // Stream failure across all un-attested clients reports clean RateLimited error
            val streamRes = provider.resolveFreshAudioStream("zzz12345678", preferVideo = false)
            assertTrue(streamRes is AppResult.Error && streamRes.error is NetworkError.RateLimited)

            delay(50)
            val ytm = monitor.getStatus("YOUTUBE_MUSIC")
            assertNotNull(ytm)
            assertEquals(ProviderHealthStatus.RateLimited, ytm!!.status)
            assertTrue(monitor.isInCooldown("YOUTUBE_MUSIC"))
            assertEquals(1, notifications.size) // Notifies on transition to RateLimited after >=2 failures

            // Subsequent recovery restores Operational & clears failure counter
            nowMs += 120_000L
            assertFalse(monitor.isInCooldown("YOUTUBE_MUSIC"))
            monitor.recordSuccess("YOUTUBE_MUSIC", "YT Music", "search")
            val recovered = monitor.getStatus("YOUTUBE_MUSIC")!!
            assertEquals(ProviderHealthStatus.Operational, recovered.status)
            assertEquals(0, recovered.consecutiveFailures)
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun diagnosticLogSanitizationStripsTokensKeysAndCdnQueries() {
        val raw = "HTTP 403 on https://rr3---sn-4g5ednsd.googlevideo.com/videoplayback?expire=1700&pot=SECRET_POT_123&sig=MY_SIG " +
            "Authorization: Bearer abcdef123456 Cookie: SID=xyz987 X-Goog-Api-Key=TEST_API_KEY_00000000000000000000000"
        val clean = ProviderHealthMonitor.sanitizeLogMessage(raw)

        assertFalse(clean.contains("SECRET_POT_123"))
        assertFalse(clean.contains("MY_SIG"))
        assertFalse(clean.contains("abcdef123456"))
        assertFalse(clean.contains("SID=xyz987"))
        assertFalse(clean.contains("TEST_API_KEY_0000"))
        assertTrue(clean.contains("[redacted]") || clean.contains("[redacted_key]"))
    }

    @Test
    fun controlledFallbackManagerRejectsMismatchedArtistOrDuration() {
        assertTrue(
            ControlledFallbackManager.isStrictTrackMatch(
                expectedTitle = "After Dark (Official Video)",
                expectedArtist = "Mr.Kitty",
                candidateTitle = "After Dark",
                candidateArtist = "Mr.Kitty",
                expectedDurationMs = 257_000L,
                candidateDurationMs = 255_000L
            )
        )
        // Must reject different artist covering same title so wrong song never plays silently
        assertFalse(
            ControlledFallbackManager.isStrictTrackMatch(
                expectedTitle = "After Dark",
                expectedArtist = "Mr.Kitty",
                candidateTitle = "After Dark",
                candidateArtist = "Random Cover Band",
                expectedDurationMs = 257_000L,
                candidateDurationMs = 257_000L
            )
        )
        // Must reject completely mismatched duration (>15s diff)
        assertFalse(
            ControlledFallbackManager.isStrictTrackMatch(
                expectedTitle = "After Dark",
                expectedArtist = "Mr.Kitty",
                candidateTitle = "After Dark",
                candidateArtist = "Mr.Kitty",
                expectedDurationMs = 257_000L,
                candidateDurationMs = 60_000L
            )
        )
    }

    @Test
    fun publicRepoUpdateCheckerHandlesValidReleaseAnd404Gracefully() = runBlocking {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        try {
            server.createContext("/repos/org/valid-repo/releases/latest") { ex ->
                val json = """{"tag_name":"v1.2.0","published_at":"2026-12-01T10:00:00Z","body":"# Notes\nImproved stability","html_url":"https://github.com/org/valid-repo/releases/tag/v1.2.0"}""".toByteArray()
                ex.responseHeaders.add("Content-Type", "application/json")
                ex.sendResponseHeaders(200, json.size.toLong())
                ex.responseBody.use { it.write(json) }
            }
            server.createContext("/repos/org/empty-repo/releases/latest") { ex ->
                val json = """{"message":"Not Found"}""".toByteArray()
                ex.sendResponseHeaders(404, json.size.toLong())
                ex.responseBody.use { it.write(json) }
            }
            server.start()
            val checker = PublicRepoUpdateChecker(
                httpClient = OkHttpClient(),
                dispatchers = testDispatchers,
                apiBaseUrl = "http://127.0.0.1:${server.address.port}/",
                trackedRepos = listOf(
                    PublicRepoUpdateChecker.TrackedRepo("org/valid-repo", "Valid Repo"),
                    PublicRepoUpdateChecker.TrackedRepo("org/empty-repo", "Empty Repo")
                )
            )
            val notices = checker.fetchNotices(forceRefresh = true)
            assertEquals(2, notices.size)
            assertEquals("v1.2.0", notices[0].latestTag)
            assertEquals("2026-12-01", notices[0].publishedAt)
            assertEquals("Notes", notices[0].summary)
            assertEquals("No public release yet", notices[1].latestTag)
        } finally {
            server.stop(0)
        }
    }
}
