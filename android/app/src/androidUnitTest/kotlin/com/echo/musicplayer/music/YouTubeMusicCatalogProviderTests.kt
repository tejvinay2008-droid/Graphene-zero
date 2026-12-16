package com.echo.musicplayer.music

import com.echo.musicplayer.core.AppResult
import com.echo.musicplayer.core.DispatcherProvider
import com.echo.musicplayer.music.domain.ProviderSource
import com.echo.musicplayer.music.domain.SearchFilterType
import com.echo.musicplayer.music.playback.buildGrapheneStreamUri
import com.echo.musicplayer.music.playback.parseGrapheneStreamUri
import com.echo.musicplayer.music.providers.ytm.WebPoSession
import com.echo.musicplayer.music.providers.ytm.YouTubeMusicCatalogProvider
import com.echo.musicplayer.music.providers.ytm.YouTubeStreamCipherBridge
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetSocketAddress

class YouTubeMusicCatalogProviderTests {

    private val testDispatchers = object : DispatcherProvider {
        override val main: CoroutineDispatcher = Dispatchers.Unconfined
        override val io: CoroutineDispatcher = Dispatchers.Unconfined
        override val default: CoroutineDispatcher = Dispatchers.Unconfined
        override val unconfined: CoroutineDispatcher = Dispatchers.Unconfined
    }

    @Test
    fun parsesSongsArtistsAlbumsPlaylistsSuggestionsPaginationAndResolvesAudioStream() = runBlocking {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        try {
            server.createContext("/youtubei/v1/search") { ex ->
                val queryStr = ex.requestURI.query.orEmpty()
                val reqBody = ex.requestBody.bufferedReader().use { it.readText() }
                val bodyBytes = when {
                    queryStr.contains("continuation=page2_token") -> {
                        """
                        {
                          "continuationContents": {
                            "musicShelfContinuation": {
                              "contents": [
                                {
                                  "musicResponsiveListItemRenderer": {
                                    "playlistItemData": { "videoId": "phk_02" },
                                    "thumbnail": {
                                      "musicThumbnailRenderer": {
                                        "thumbnail": {
                                          "thumbnails": [
                                            { "url": "https://yt3.googleusercontent.com/art2=w120-h120-l90-rj", "width": 120, "height": 120 }
                                          ]
                                        }
                                      }
                                    },
                                    "flexColumns": [
                                      { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [ { "text": "Close Eyes" } ] } } },
                                      {
                                        "musicResponsiveListItemFlexColumnRenderer": {
                                          "text": {
                                            "runs": [
                                              {
                                                "text": "DVRST",
                                                "navigationEndpoint": {
                                                  "browseEndpoint": {
                                                    "browseId": "UC_dvrst",
                                                    "browseEndpointContextSupportedConfigs": {
                                                      "browseEndpointContextMusicConfig": { "pageType": "MUSIC_PAGE_TYPE_ARTIST" }
                                                    }
                                                  }
                                                }
                                              },
                                              { "text": " • " },
                                              { "text": "2:13" }
                                            ]
                                          }
                                        }
                                      }
                                    ]
                                  }
                                }
                              ]
                            }
                          }
                        }
                        """.trimIndent().toByteArray()
                    }
                    reqBody.contains("EgWKAQIgAWoKEAkQBRAKEAMQBA==") -> {
                        """
                        {
                          "contents": {
                            "tabbedSearchResultsRenderer": {
                              "tabs": [
                                {
                                  "tabRenderer": {
                                    "content": {
                                      "sectionListRenderer": {
                                        "contents": [
                                          {
                                            "musicShelfRenderer": {
                                              "contents": [
                                                {
                                                  "musicResponsiveListItemRenderer": {
                                                    "navigationEndpoint": { "browseEndpoint": { "browseId": "UC_kordhell" } },
                                                    "thumbnail": {
                                                      "musicThumbnailRenderer": {
                                                        "thumbnail": {
                                                          "thumbnails": [
                                                            { "url": "https://yt3.googleusercontent.com/kordhell=w120-h120-p-l90-rj", "width": 120, "height": 120 }
                                                          ]
                                                        }
                                                      }
                                                    },
                                                    "flexColumns": [
                                                      { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [ { "text": "Kordhell" } ] } } },
                                                      { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [ { "text": "Artist • 183M monthly audience" } ] } } }
                                                    ]
                                                  }
                                                }
                                              ]
                                            }
                                          }
                                        ]
                                      }
                                    }
                                  }
                                }
                              ]
                            }
                          }
                        }
                        """.trimIndent().toByteArray()
                    }
                    reqBody.contains("EgWKAQIYAWoKEAkQBRAKEAMQBA==") -> {
                        """
                        {
                          "contents": {
                            "tabbedSearchResultsRenderer": {
                              "tabs": [
                                {
                                  "tabRenderer": {
                                    "content": {
                                      "sectionListRenderer": {
                                        "contents": [
                                          {
                                            "musicShelfRenderer": {
                                              "contents": [
                                                {
                                                  "musicResponsiveListItemRenderer": {
                                                    "navigationEndpoint": { "browseEndpoint": { "browseId": "MPREb_123" } },
                                                    "thumbnail": {
                                                      "musicThumbnailRenderer": {
                                                        "thumbnail": {
                                                          "thumbnails": [
                                                            { "url": "https://lh3.googleusercontent.com/alb=w120-h120-l90-rj", "width": 120, "height": 120 }
                                                          ]
                                                        }
                                                      }
                                                    },
                                                    "flexColumns": [
                                                      { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [ { "text": "A MILLION WAYS TO MURDER" } ] } } },
                                                      { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [ { "text": "Album • Kordhell • 2023" } ] } } }
                                                    ]
                                                  }
                                                }
                                              ]
                                            }
                                          }
                                        ]
                                      }
                                    }
                                  }
                                }
                              ]
                            }
                          }
                        }
                        """.trimIndent().toByteArray()
                    }
                    reqBody.contains("EgWKAQIoAWoKEAkQBRAKEAMQBA==") -> {
                        """
                        {
                          "contents": {
                            "tabbedSearchResultsRenderer": {
                              "tabs": [
                                {
                                  "tabRenderer": {
                                    "content": {
                                      "sectionListRenderer": {
                                        "contents": [
                                          {
                                            "musicShelfRenderer": {
                                              "contents": [
                                                {
                                                  "musicResponsiveListItemRenderer": {
                                                    "navigationEndpoint": { "browseEndpoint": { "browseId": "VLPL_phonk" } },
                                                    "thumbnail": {
                                                      "musicThumbnailRenderer": {
                                                        "thumbnail": {
                                                          "thumbnails": [
                                                            { "url": "https://lh3.googleusercontent.com/pl=w120-h120-l90-rj", "width": 120, "height": 120 }
                                                          ]
                                                        }
                                                      }
                                                    },
                                                    "flexColumns": [
                                                      { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [ { "text": "Phonk Drift Mix" } ] } } },
                                                      { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [ { "text": "Phonk Time • 10M views" } ] } } }
                                                    ]
                                                  }
                                                }
                                              ]
                                            }
                                          }
                                        ]
                                      }
                                    }
                                  }
                                }
                              ]
                            }
                          }
                        }
                        """.trimIndent().toByteArray()
                    }
                    else -> {
                        """
                        {
                          "contents": {
                            "tabbedSearchResultsRenderer": {
                              "tabs": [
                                {
                                  "tabRenderer": {
                                    "content": {
                                      "sectionListRenderer": {
                                        "contents": [
                                          {
                                            "musicShelfRenderer": {
                                              "contents": [
                                                {
                                                  "musicResponsiveListItemRenderer": {
                                                    "playlistItemData": { "videoId": "RXRWE_XQ8aE" },
                                                    "thumbnail": {
                                                      "musicThumbnailRenderer": {
                                                        "thumbnail": {
                                                          "thumbnails": [
                                                            { "url": "https://yt3.googleusercontent.com/art1=w120-h120-l90-rj", "width": 120, "height": 120 }
                                                          ]
                                                        }
                                                      }
                                                    },
                                                    "flexColumns": [
                                                      { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [ { "text": "Murder In My Mind" } ] } } },
                                                      {
                                                        "musicResponsiveListItemFlexColumnRenderer": {
                                                          "text": {
                                                            "runs": [
                                                              {
                                                                "text": "Kordhell",
                                                                "navigationEndpoint": {
                                                                  "browseEndpoint": {
                                                                    "browseId": "UC_kordhell",
                                                                    "browseEndpointContextSupportedConfigs": {
                                                                      "browseEndpointContextMusicConfig": { "pageType": "MUSIC_PAGE_TYPE_ARTIST" }
                                                                    }
                                                                  }
                                                                }
                                                              },
                                                              { "text": " • " },
                                                              {
                                                                "text": "Murder In My Mind",
                                                                "navigationEndpoint": {
                                                                  "browseEndpoint": {
                                                                    "browseId": "MPREb_m",
                                                                    "browseEndpointContextSupportedConfigs": {
                                                                      "browseEndpointContextMusicConfig": { "pageType": "MUSIC_PAGE_TYPE_ALBUM" }
                                                                    }
                                                                  }
                                                                }
                                                              },
                                                              { "text": " • " },
                                                              { "text": "2:25" }
                                                            ]
                                                          }
                                                        }
                                                      }
                                                    ]
                                                  }
                                                }
                                              ],
                                              "continuations": [
                                                { "nextContinuationData": { "continuation": "page2_token" } }
                                              ]
                                            }
                                          }
                                        ]
                                      }
                                    }
                                  }
                                }
                              ]
                            }
                          }
                        }
                        """.trimIndent().toByteArray()
                    }
                }
                ex.responseHeaders.add("Content-Type", "application/json")
                ex.sendResponseHeaders(200, bodyBytes.size.toLong())
                ex.responseBody.use { it.write(bodyBytes) }
            }

            server.createContext("/youtubei/v1/music/get_search_suggestions") { ex ->
                val body = """
                    {
                      "contents": [
                        {
                          "searchSuggestionsSectionRenderer": {
                            "contents": [
                              { "searchSuggestionRenderer": { "suggestion": { "runs": [ { "text": "phonk" } ] } } },
                              { "searchSuggestionRenderer": { "suggestion": { "runs": [ { "text": "phonk murder in my mind" } ] } } }
                            ]
                          }
                        }
                      ]
                    }
                """.trimIndent().toByteArray()
                ex.responseHeaders.add("Content-Type", "application/json")
                ex.sendResponseHeaders(200, body.size.toLong())
                ex.responseBody.use { it.write(body) }
            }

            server.createContext("/youtubei/v1/player") { ex ->
                val reqBody = ex.requestBody.bufferedReader().use { it.readText() }
                val userAgent = ex.requestHeaders.getFirst("User-Agent").orEmpty()
                val referer = ex.requestHeaders.getFirst("Referer")
                assertNull("Mobile player request must omit Referer header", referer)
                val body = if (reqBody.contains("\"ANDROID_VR\"")) {
                    assertTrue(userAgent.contains("com.google.android.apps.youtube.vr.oculus/"))
                    assertTrue(reqBody.contains("\"gl\":"))
                    """
                    {
                      "playabilityStatus": { "status": "OK" },
                      "streamingData": {
                        "adaptiveFormats": [
                          {
                            "itag": 251,
                            "mimeType": "audio/webm; codecs=\"opus\"",
                            "bitrate": 161348,
                            "contentLength": "2619151",
                            "url": "https://cdn.example.test/videoplayback?itag=251&mime=audio%2Fwebm"
                          },
                          {
                            "itag": 140,
                            "mimeType": "audio/mp4; codecs=\"mp4a.40.2\"",
                            "bitrate": 131173,
                            "contentLength": "2349437",
                            "url": "https://cdn.example.test/videoplayback?itag=140&mime=audio%2Fmp4"
                          }
                        ]
                      }
                    }
                    """.trimIndent().toByteArray()
                } else {
                    """{"playabilityStatus":{"status":"ERROR"}}""".toByteArray()
                }
                ex.responseHeaders.add("Content-Type", "application/json")
                ex.sendResponseHeaders(200, body.size.toLong())
                ex.responseBody.use { it.write(body) }
            }

            server.start()
            val base = "http://127.0.0.1:${server.address.port}/"
            val provider = YouTubeMusicCatalogProvider(
                httpClient = OkHttpClient(),
                dispatchers = testDispatchers,
                musicBaseUrl = base,
                playerBaseUrl = base
            )

            // 1) Page 1 songs + high-res cover upgrade + pagination
            val page1 = (provider.searchTracks("Kordhell Murder", limit = 20, offset = 0) as AppResult.Success).data
            assertEquals(1, page1.items.size)
            val track = page1.items.single()
            assertEquals("RXRWE_XQ8aE", track.id)
            assertEquals("Murder In My Mind", track.title)
            assertEquals("Kordhell", track.artistName)
            assertEquals("UC_kordhell", track.artistId)
            assertEquals("Murder In My Mind", track.albumName)
            assertEquals(145_000L, track.durationMs)
            assertEquals("https://yt3.googleusercontent.com/art1=w544-h544-l90-rj", track.artworkUrl)
            assertTrue(track.isFullTrackStreamAllowed)
            assertTrue(track.isDownloadAuthorized)
            assertTrue(page1.hasMore)
            assertNotNull(page1.nextOffset)

            // 2) Page 2 continuation
            val page2 = (provider.searchTracks("Kordhell Murder", limit = 20, offset = page1.nextOffset!!) as AppResult.Success).data
            assertEquals(1, page2.items.size)
            assertEquals("Close Eyes", page2.items.single().title)
            assertEquals("DVRST", page2.items.single().artistName)
            assertNull(page2.items.single().albumName)
            assertEquals(133_000L, page2.items.single().durationMs)
            assertEquals(false, page2.hasMore)

            // 3) Artists, Albums, Playlists, Suggestions
            val artists = (provider.searchArtists("Kordhell", 10, 0) as AppResult.Success).data.items
            assertEquals("Kordhell", artists.single().name)
            assertEquals("183M monthly audience", artists.single().bio)

            val albums = (provider.searchAlbums("Kordhell", 10, 0) as AppResult.Success).data.items
            assertEquals("A MILLION WAYS TO MURDER", albums.single().title)
            assertEquals("Kordhell", albums.single().artistName)
            assertEquals("2023", albums.single().releaseDate)

            val playlists = (provider.searchPlaylists("phonk", 10, 0) as AppResult.Success).data.items
            assertEquals("Phonk Drift Mix", playlists.single().title)
            assertEquals("Phonk Time", playlists.single().creatorName)

            val sugs = provider.getSuggestions("phonk", 5)
            assertEquals(listOf("phonk", "phonk murder in my mind"), sugs.map { it.text })

            // 4) Stream resolution uses ANDROID_VR first, carries matching User-Agent & contentLength, and prefers itag=140
            val resolvedStream = (provider.resolveFreshAudioStream("RXRWE_XQ8aE") as AppResult.Success).data
            assertNotNull(resolvedStream)
            assertEquals("https://cdn.example.test/videoplayback?itag=140&mime=audio%2Fmp4", resolvedStream!!.url)
            assertTrue(resolvedStream.userAgent.contains("com.google.android.apps.youtube.vr.oculus/"))
            assertEquals(140, resolvedStream.itag)
            assertEquals(2349437L, resolvedStream.contentLength)
            val streamUrl = (provider.resolveStreamUrl("RXRWE_XQ8aE") as AppResult.Success).data
            assertEquals("https://cdn.example.test/videoplayback?itag=140&mime=audio%2Fmp4", streamUrl)

            // 5) Deferred stream URI round-trip & ordered search filter tabs
            val uri = buildGrapheneStreamUri(ProviderSource.YOUTUBE_MUSIC, "RXRWE_XQ8aE")
            assertEquals(ProviderSource.YOUTUBE_MUSIC to "RXRWE_XQ8aE", parseGrapheneStreamUri(uri))
            assertEquals(
                listOf(SearchFilterType.SONGS, SearchFilterType.VIDEOS, SearchFilterType.PLAYLISTS, SearchFilterType.ALBUMS, SearchFilterType.ARTISTS),
                SearchFilterType.SEARCH_TABS
            )
            assertEquals(listOf("Songs", "Videos", "Playlist", "Album", "Artist"), SearchFilterType.SEARCH_TABS.map { it.label })
            assertEquals("orig_vid_id", provider.findBestVideoIdForSong("Title", "Artist", "orig_vid_id"))
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun resolvesWebRemixStreamWithBotGuardPoTokenAndDecipherBridge() = runBlocking {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        var invalidated = false
        try {
            server.createContext("/youtubei/v1/player") { ex ->
                val reqBody = ex.requestBody.bufferedReader().use { it.readText() }
                val userAgent = ex.requestHeaders.getFirst("User-Agent").orEmpty()
                val visitorHeader = ex.requestHeaders.getFirst("X-Goog-Visitor-Id").orEmpty()
                val clientHeader = ex.requestHeaders.getFirst("X-YouTube-Client-Name").orEmpty()
                assertTrue(reqBody.contains("\"WEB_REMIX\""))
                assertTrue(reqBody.contains("\"poToken\":\"session_pot_vd\""))
                assertTrue(reqBody.contains("\"signatureTimestamp\":20788"))
                assertEquals("WebView-Test-UA", userAgent)
                assertEquals("visitor_123", visitorHeader)
                assertEquals("67", clientHeader)

                val body = """
                    {
                      "playabilityStatus": { "status": "OK" },
                      "streamingData": {
                        "adaptiveFormats": [
                          {
                            "itag": 140,
                            "mimeType": "audio/mp4; codecs=\"mp4a.40.2\"",
                            "contentLength": "1530630",
                            "signatureCipher": "s=abc&sp=sig&url=https%3A%2F%2Fcdn.example.test%2Fvideoplayback"
                          }
                        ]
                      }
                    }
                """.trimIndent().toByteArray()
                ex.responseHeaders.add("Content-Type", "application/json")
                ex.sendResponseHeaders(200, body.size.toLong())
                ex.responseBody.use { it.write(body) }
            }

            server.start()
            val base = "http://127.0.0.1:${server.address.port}/"
            val fakeBridge = object : YouTubeStreamCipherBridge {
                override suspend fun getSession(): WebPoSession = WebPoSession(
                    visitorData = "visitor_123",
                    sessionPoToken = "session_pot_vd",
                    signatureTimestamp = 20788,
                    userAgent = "WebView-Test-UA"
                )

                override suspend fun mintContentToken(videoId: String): String = "content_pot_$videoId"

                override suspend fun decipherFormat(formatJson: JsonObject): String =
                    "https://cdn.example.test/videoplayback?itag=140&sig=decoded_sig&n=decoded_n"

                override fun invalidateSession() {
                    invalidated = true
                }
            }
            val provider = YouTubeMusicCatalogProvider(
                httpClient = OkHttpClient(),
                dispatchers = testDispatchers,
                musicBaseUrl = base,
                playerBaseUrl = base,
                streamCipherBridge = fakeBridge
            )

            val resolved = (provider.resolveFreshAudioStream("VPI2ORXVwgg") as AppResult.Success).data
            assertNotNull(resolved)
            assertEquals("WEB_REMIX+PoT", resolved!!.clientLabel)
            assertEquals("WebView-Test-UA", resolved.userAgent)
            assertEquals(140, resolved.itag)
            assertEquals(1530630L, resolved.contentLength)
            assertEquals(base.trimEnd('/'), resolved.extraHeaders["Origin"])
            assertEquals(base, resolved.extraHeaders["Referer"])
            assertEquals(
                "https://cdn.example.test/videoplayback?itag=140&sig=decoded_sig&n=decoded_n&potc=1&pot=content_pot_VPI2ORXVwgg",
                resolved.url
            )

            provider.invalidateCachedStream("VPI2ORXVwgg")
            assertTrue(invalidated)
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun ranksOfficialTopResultSongsAndVideosAheadOfCoversAndEdits() = runBlocking {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        try {
            server.createContext("/youtubei/v1/search") { ex ->
                val reqBody = ex.requestBody.bufferedReader().use { it.readText() }
                val body = if (reqBody.contains("EgWKAQIQAWoKEAkQBRAKEAMQBA==")) {
                    """
                    {
                      "contents": {
                        "tabbedSearchResultsRenderer": {
                          "tabs": [
                            {
                              "tabRenderer": {
                                "content": {
                                  "sectionListRenderer": {
                                    "contents": [
                                      {
                                        "musicShelfRenderer": {
                                          "contents": [
                                            {
                                              "musicResponsiveListItemRenderer": {
                                                "playlistItemData": { "videoId": "vid_cover_1" },
                                                "flexColumns": [
                                                  { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [ { "text": "One Dance (Acoustic Cover)" } ] } } },
                                                  { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [ { "text": "Random Cover Artist • 12K views • 3:02" } ] } } }
                                                ]
                                              }
                                            },
                                            {
                                              "musicResponsiveListItemRenderer": {
                                                "overlay": {
                                                  "musicItemThumbnailOverlayRenderer": {
                                                    "content": {
                                                      "musicPlayButtonRenderer": {
                                                        "playNavigationEndpoint": {
                                                          "watchEndpoint": {
                                                            "videoId": "vid_drake_omv",
                                                            "watchEndpointMusicSupportedConfigs": {
                                                              "watchEndpointMusicConfig": { "musicVideoType": "MUSIC_VIDEO_TYPE_OMV" }
                                                            }
                                                          }
                                                        }
                                                      }
                                                    }
                                                  }
                                                },
                                                "flexColumns": [
                                                  { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [ { "text": "One Dance (Official Music Video)" } ] } } },
                                                  { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [ { "text": "Drake", "navigationEndpoint": { "browseEndpoint": { "browseId": "UC_drake", "browseEndpointContextSupportedConfigs": { "browseEndpointContextMusicConfig": { "pageType": "MUSIC_PAGE_TYPE_ARTIST" } } } } }, { "text": " • 820M views • 2:54" } ] } } }
                                                ]
                                              }
                                            }
                                          ]
                                        }
                                      }
                                    ]
                                  }
                                }
                              }
                            }
                          ]
                        }
                      }
                    }
                    """.trimIndent().toByteArray()
                } else {
                    """
                    {
                      "contents": {
                        "tabbedSearchResultsRenderer": {
                          "tabs": [
                            {
                              "tabRenderer": {
                                "content": {
                                  "sectionListRenderer": {
                                    "contents": [
                                      {
                                        "musicCardShelfRenderer": {
                                          "onTap": {
                                            "watchEndpoint": {
                                              "videoId": "song_drake_atv",
                                              "watchEndpointMusicSupportedConfigs": {
                                                "watchEndpointMusicConfig": { "musicVideoType": "MUSIC_VIDEO_TYPE_ATV" }
                                              }
                                            }
                                          },
                                          "title": { "runs": [ { "text": "One Dance" } ] },
                                          "subtitle": { "runs": [ { "text": "Song • Drake • 2.9B plays • 2:54" } ] }
                                        }
                                      },
                                      {
                                        "musicShelfRenderer": {
                                          "contents": [
                                            {
                                              "musicResponsiveListItemRenderer": {
                                                "playlistItemData": { "videoId": "song_slowed_1" },
                                                "flexColumns": [
                                                  { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [ { "text": "One Dance (Slowed + Reverb)" } ] } } },
                                                  { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [ { "text": "Unknown Edits • 45K plays • 3:28" } ] } } }
                                                ]
                                              }
                                            },
                                            {
                                              "musicResponsiveListItemRenderer": {
                                                "playlistItemData": { "videoId": "song_cover_2" },
                                                "flexColumns": [
                                                  { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [ { "text": "One Dance (Cover)" } ] } } },
                                                  { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [ { "text": "Cover Singer • 18K plays • 2:45" } ] } } }
                                                ]
                                              }
                                            }
                                          ]
                                        }
                                      }
                                    ]
                                  }
                                }
                              }
                            }
                          ]
                        }
                      }
                    }
                    """.trimIndent().toByteArray()
                }
                ex.responseHeaders.add("Content-Type", "application/json")
                ex.sendResponseHeaders(200, body.size.toLong())
                ex.responseBody.use { it.write(body) }
            }
            server.createContext("/sw.js_data") { ex ->
                val body = ")]}'\n\"CgJTRRoA\"".toByteArray()
                ex.sendResponseHeaders(200, body.size.toLong())
                ex.responseBody.use { it.write(body) }
            }
            server.start()
            val base = "http://127.0.0.1:${server.address.port}/"
            val provider = YouTubeMusicCatalogProvider(
                httpClient = OkHttpClient(),
                dispatchers = testDispatchers,
                musicBaseUrl = base,
                playerBaseUrl = base
            )

            val songRes = (provider.searchTracks("one dance", limit = 10, offset = 0) as AppResult.Success).data.items
            assertEquals("song_drake_atv", songRes.first().id)
            assertEquals("Drake", songRes.first().artistName)

            val videoRes = (provider.searchVideos("one dance", limit = 10, offset = 0) as AppResult.Success).data.items
            assertEquals("vid_drake_omv", videoRes.first().id)
            assertEquals("Drake", videoRes.first().artistName)
        } finally {
            server.stop(0)
        }
    }
}
