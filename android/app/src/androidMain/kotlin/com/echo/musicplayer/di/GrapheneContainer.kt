package com.echo.musicplayer.di

import android.content.Context
import com.echo.musicplayer.core.ApiRateLimiter
import com.echo.musicplayer.core.DefaultDispatcherProvider
import com.echo.musicplayer.core.DispatcherProvider
import com.echo.musicplayer.data.MusicRepository
import com.echo.musicplayer.data.local.GrapheneDatabase
import com.echo.musicplayer.data.repository.OnlineCatalogRepositoryImpl
import com.echo.musicplayer.music.library.UnifiedLibraryRepositoryImpl
import com.echo.musicplayer.domain.repository.DownloadRepository
import com.echo.musicplayer.domain.repository.OnlineCatalogRepository
import com.echo.musicplayer.domain.repository.UnifiedLibraryRepository
import com.echo.musicplayer.downloads.DownloadManagerController
import com.echo.musicplayer.downloads.DownloadManagerControllerImpl
import com.echo.musicplayer.music.download.MusicDownloadManager
import com.echo.musicplayer.music.download.DownloadManagerControllerImpl as MusicDownloadControllerImpl
import com.echo.musicplayer.metadata.AuthorizedLyricsResolver
import com.echo.musicplayer.metadata.CoverArtArchiveResolver
import com.echo.musicplayer.metadata.IndependentMetadataRepository
import com.echo.musicplayer.metadata.ItunesMetadataResolver
import com.echo.musicplayer.metadata.MetadataRepository
import com.echo.musicplayer.music.metadata.MetadataEnricher
import com.echo.musicplayer.music.metadata.MetadataEnricherImpl
import com.echo.musicplayer.music.providers.MusicProviderRegistry
import com.echo.musicplayer.music.providers.archive.InternetArchiveProvider
import com.echo.musicplayer.music.providers.audius.AudiusProvider
import com.echo.musicplayer.music.providers.jamendo.JamendoApi
import com.echo.musicplayer.music.providers.jamendo.JamendoProvider
import com.echo.musicplayer.music.providers.ytm.AndroidWebViewYouTubePoEngine
import com.echo.musicplayer.music.providers.ytm.ControlledFallbackManager
import com.echo.musicplayer.music.providers.ytm.YouTubeMusicCatalogProvider
import com.echo.musicplayer.music.providers.ytm.YouTubeStreamCipherBridge
import com.echo.musicplayer.music.health.ProviderHealthMonitor
import com.echo.musicplayer.music.health.PublicRepoUpdateChecker
import com.echo.musicplayer.music.update.AndroidAppUpdateManager
import com.echo.musicplayer.music.domain.ProviderErrorCategory
import com.echo.musicplayer.music.search.HomeRecommendationService
import com.echo.musicplayer.music.search.OnlineSearchRepository
import com.echo.musicplayer.music.search.OnlineSearchRepositoryImpl
import com.echo.musicplayer.music.search.PlaylistImportService
import com.echo.musicplayer.network.AuthorizedEndpointRegistry
import com.echo.musicplayer.network.MusicBrainzClient
import com.echo.musicplayer.network.OkHttpClientFactory
import com.echo.musicplayer.network.RetrofitClientFactory
import com.echo.musicplayer.network.api.AuthorizedAudioCatalogApi
import com.echo.musicplayer.network.api.CoverArtArchiveApi
import com.echo.musicplayer.network.api.ItunesSearchApi
import com.echo.musicplayer.network.api.LrclibApi
import com.echo.musicplayer.network.api.MusicBrainzApi
import com.echo.musicplayer.playback.EchoPlaybackManager
import com.echo.musicplayer.player.AndroidGraphenePlaybackController
import com.echo.musicplayer.player.GraphenePlaybackController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient

/**
 * Lazy, non-blocking manual DI graph for Graphene Zero's independent architecture.
 * Calling [init] binds context references in O(1) so Frame-0 startup stays instant,
 * and exposes all repositories cleanly into `commonMain` via [GrapheneServices].
 */
object GrapheneContainer {

    @Volatile
    private var appContext: Context? = null
    private var syncJob: Job? = null
    private var poWarmupJob: Job? = null

    fun init(context: Context) {
        val appCtx = context.applicationContext
        if (appContext == null) {
            appContext = appCtx
        }
        com.echo.musicplayer.platform.PlatformStorage.init(appCtx.filesDir, appCtx)
        com.echo.musicplayer.settings.EchoPreferencesManager.instance.reloadPersistedPreferences()
        com.echo.musicplayer.ui.image.PlatformArtworkCache.configureMemoryBudget(requireContext())
        GrapheneBuildConfig.isDeveloperBuild = com.echo.musicplayer.BuildConfig.ENABLE_PROVIDER_DIAGNOSTICS
    }

    @Synchronized
    fun bindServices() {
        requireContext()
        GrapheneBuildConfig.isDeveloperBuild = com.echo.musicplayer.BuildConfig.ENABLE_PROVIDER_DIAGNOSTICS
        com.echo.musicplayer.widget.GrapheneWidgetManager.startObserving(requireContext())
        GrapheneServices.onlineCatalogRepository = onlineCatalogRepository
        GrapheneServices.downloadManagerController = downloadController
        GrapheneServices.unifiedLibraryRepository = unifiedLibraryRepository
        GrapheneServices.grapheneUnifiedLibraryRepository = unifiedLibraryRepository
        GrapheneServices.metadataRepository = metadataRepository
        GrapheneServices.providerRegistry = musicProviderRegistry
        GrapheneServices.onlineSearchRepository = onlineSearchRepository
        GrapheneServices.metadataEnricher = metadataEnricher
        GrapheneServices.playbackController = playbackController
        GrapheneServices.musicDownloadManager = musicDownloadManager
        GrapheneServices.playlistImporter = playlistImportService
        GrapheneServices.providerDiagnosticsBridge = providerHealthMonitor
        GrapheneServices.appUpdateBridge = appUpdateManager
        GrapheneServices.autoSaveBridge = object : AutoSaveBridge {
            override fun scheduleAutoSave(interval: com.echo.musicplayer.settings.AutoBackupInterval) {
                com.echo.musicplayer.music.backup.AutoBackupWorker.schedule(requireContext(), interval)
            }

            override fun cancelAutoSave() {
                com.echo.musicplayer.music.backup.AutoBackupWorker.cancel(requireContext())
            }

            override fun hasValidBackupFolder(): Boolean =
                com.echo.musicplayer.music.backup.GrapheneDataBackupManager.hasValidWritableBackupFolder(requireContext())

            override suspend fun runAutoSaveNow(): com.echo.musicplayer.platform.BackupActionResult =
                com.echo.musicplayer.music.backup.GrapheneDataBackupManager.exportAutoSaveBackup(requireContext())
        }
        val prefs = com.echo.musicplayer.settings.EchoPreferencesManager.instance
        if (prefs.autoBackupEnabled.value &&
            com.echo.musicplayer.music.backup.GrapheneDataBackupManager.hasValidWritableBackupFolder(requireContext())
        ) {
            com.echo.musicplayer.music.backup.AutoBackupWorker.ensureScheduled(
                requireContext(),
                prefs.autoBackupInterval.value
            )
        }
        registerHealthProbes()
        providerHealthMonitor.startMonitoring()
        GrapheneServices.tasteOnboardingBridge = object : TasteOnboardingBridge {
            override suspend fun searchArtists(
                query: String,
                limit: Int
            ) = homeRecommendationService.searchArtistsForOnboarding(query, limit)

            override suspend fun loadDefaultArtistsForLanguages(
                languages: List<String>,
                limit: Int
            ) = homeRecommendationService.loadDefaultArtistsForLanguages(languages, limit)

            override suspend fun findSimilarArtists(
                artist: com.echo.musicplayer.music.domain.OnlineArtist,
                limit: Int
            ) = homeRecommendationService.findSimilarArtistsForOnboarding(artist, limit)

            override suspend fun seedFromOnboarding(
                selectedArtists: List<com.echo.musicplayer.music.domain.OnlineArtist>,
                selectedLanguages: List<String>
            ) = homeRecommendationService.seedFromOnboarding(selectedArtists, selectedLanguages)

            override suspend fun seedTrendingFallback() =
                homeRecommendationService.seedTrendingFallback()
        }
        GrapheneServices.markServicesReady()
        if (poWarmupJob?.isActive != true) {
            poWarmupJob = CoroutineScope(SupervisorJob() + dispatchers.io).launch {
                runCatching { youtubeWebPoBridge.warmUp() }
            }
        }
    }

    private fun requireContext(): Context =
        checkNotNull(appContext) { "GrapheneContainer.init(context) must be called before accessing dependencies." }

    val dispatchers: DispatcherProvider by lazy { DefaultDispatcherProvider() }

    val musicBrainzRateLimiter: ApiRateLimiter by lazy { ApiRateLimiter(minIntervalMs = 1_050L) }

    val endpointRegistry: AuthorizedEndpointRegistry by lazy { AuthorizedEndpointRegistry() }

    val database: GrapheneDatabase by lazy { GrapheneDatabase.getInstance(requireContext()) }

    val metadataOkHttpClient: OkHttpClient by lazy {
        OkHttpClientFactory.createMetadataClient(requireContext())
    }

    val streamingOkHttpClient: OkHttpClient by lazy {
        OkHttpClientFactory.createStreamingClient(requireContext(), metadataOkHttpClient)
    }

    val downloadOkHttpClient: OkHttpClient by lazy {
        OkHttpClientFactory.createDownloadClient(requireContext())
    }

    val retrofitFactory: RetrofitClientFactory by lazy {
        RetrofitClientFactory(metadataOkHttpClient)
    }

    val musicBrainzApi: MusicBrainzApi by lazy { retrofitFactory.createMusicBrainzApi() }
    val coverArtArchiveApi: CoverArtArchiveApi by lazy { retrofitFactory.createCoverArtArchiveApi() }
    val itunesSearchApi: ItunesSearchApi by lazy { retrofitFactory.createItunesSearchApi() }
    val lrclibApi: LrclibApi by lazy { retrofitFactory.createLrclibApi() }
    val authorizedAudioCatalogApi: AuthorizedAudioCatalogApi by lazy {
        retrofitFactory.createAuthorizedCatalogApi()
    }
    val jamendoApi: JamendoApi by lazy { retrofitFactory.createJamendoApi() }

    val youtubeWebPoBridge: YouTubeStreamCipherBridge by lazy {
        AndroidWebViewYouTubePoEngine(
            context = requireContext(),
            httpClient = metadataOkHttpClient,
            dispatchers = dispatchers
        )
    }

    val youtubeMusicCatalogProvider: YouTubeMusicCatalogProvider by lazy {
        YouTubeMusicCatalogProvider(
            httpClient = metadataOkHttpClient,
            dispatchers = dispatchers,
            streamCipherBridge = youtubeWebPoBridge,
            secondaryAudioFallback = { title, artist ->
                resolveFromSecondaryCatalogs(title, artist)
            },
            healthMonitor = providerHealthMonitor
        )
    }

    val publicRepoUpdateChecker: PublicRepoUpdateChecker by lazy {
        PublicRepoUpdateChecker(
            httpClient = metadataOkHttpClient,
            dispatchers = dispatchers
        )
    }

    val providerHealthMonitor: ProviderHealthMonitor by lazy {
        ProviderHealthMonitor(
            context = requireContext(),
            dao = database.providerHealthDao(),
            dispatchers = dispatchers,
            publicRepoUpdateChecker = publicRepoUpdateChecker
        )
    }

    val appUpdateManager: AndroidAppUpdateManager by lazy {
        AndroidAppUpdateManager(
            context = requireContext(),
            httpClient = metadataOkHttpClient,
            dispatchers = dispatchers,
            releaseChecker = publicRepoUpdateChecker
        )
    }

    private fun registerHealthProbes() {
        providerHealthMonitor.registerDefaultProviders(
            listOf(
                ProviderHealthMonitor.HealthProbeDefinition(
                    providerId = "YOUTUBE_MUSIC",
                    displayName = "YT Music (InnerTube)",
                    searchSupported = true,
                    streamSupported = true,
                    downloadSupported = true,
                    probe = {
                        val initialRes = youtubeMusicCatalogProvider.searchTracks("music", limit = 1, offset = 0)
                        val resolvedRes = when {
                            initialRes is com.echo.musicplayer.core.AppResult.Success && initialRes.data.items.isEmpty() -> {
                                youtubeMusicCatalogProvider.clientManager.invalidateVisitorData()
                                youtubeMusicCatalogProvider.searchTracks("trending", limit = 1, offset = 0)
                            }
                            initialRes is com.echo.musicplayer.core.AppResult.Error &&
                                initialRes.error !is com.echo.musicplayer.core.NetworkError.Offline -> {
                                youtubeMusicCatalogProvider.clientManager.invalidateVisitorData()
                                youtubeMusicCatalogProvider.searchTracks("music", limit = 1, offset = 0)
                            }
                            else -> initialRes
                        }
                        when (resolvedRes) {
                            is com.echo.musicplayer.core.AppResult.Success -> {
                                if (resolvedRes.data.items.isNotEmpty()) {
                                    ProviderHealthMonitor.ProbeOutcome.Healthy("Search API operational")
                                } else {
                                    ProviderHealthMonitor.ProbeOutcome.Failed(
                                        ProviderErrorCategory.MissingRequiredFields,
                                        detail = "Search probe returned 0 items"
                                    )
                                }
                            }
                            is com.echo.musicplayer.core.AppResult.Error -> {
                                val (cat, code) = ProviderHealthMonitor.classifyNetworkError(resolvedRes.error, resolvedRes.throwable)
                                ProviderHealthMonitor.ProbeOutcome.Failed(cat, code, resolvedRes.error.userMessage)
                            }
                            com.echo.musicplayer.core.AppResult.Loading ->
                                ProviderHealthMonitor.ProbeOutcome.Healthy()
                        }
                    }
                ),
                ProviderHealthMonitor.HealthProbeDefinition(
                    providerId = "AUDIUS",
                    displayName = "Audius",
                    searchSupported = true,
                    streamSupported = true,
                    downloadSupported = true,
                    probe = {
                        when (val res = audiusProvider.searchTracks("electronic", limit = 1, offset = 0)) {
                            is com.echo.musicplayer.core.AppResult.Success ->
                                ProviderHealthMonitor.ProbeOutcome.Healthy("${res.data.items.size} sample result")
                            is com.echo.musicplayer.core.AppResult.Error -> {
                                val (cat, code) = ProviderHealthMonitor.classifyNetworkError(res.error, res.throwable)
                                ProviderHealthMonitor.ProbeOutcome.Failed(cat, code, res.error.userMessage)
                            }
                            com.echo.musicplayer.core.AppResult.Loading ->
                                ProviderHealthMonitor.ProbeOutcome.Healthy()
                        }
                    }
                ),
                ProviderHealthMonitor.HealthProbeDefinition(
                    providerId = "INTERNET_ARCHIVE",
                    displayName = "Internet Archive (CC / PD)",
                    searchSupported = true,
                    streamSupported = true,
                    downloadSupported = true,
                    probe = {
                        when (val res = archiveProvider.searchAlbums("piano", limit = 1, offset = 0)) {
                            is com.echo.musicplayer.core.AppResult.Success ->
                                ProviderHealthMonitor.ProbeOutcome.Healthy("Archive catalog reachable")
                            is com.echo.musicplayer.core.AppResult.Error -> {
                                val (cat, code) = ProviderHealthMonitor.classifyNetworkError(res.error, res.throwable)
                                ProviderHealthMonitor.ProbeOutcome.Failed(cat, code, res.error.userMessage)
                            }
                            com.echo.musicplayer.core.AppResult.Loading ->
                                ProviderHealthMonitor.ProbeOutcome.Healthy()
                        }
                    }
                ),
                ProviderHealthMonitor.HealthProbeDefinition(
                    providerId = "JAMENDO",
                    displayName = "Jamendo (Creative Commons)",
                    searchSupported = true,
                    streamSupported = true,
                    downloadSupported = true,
                    enabledByConfig = { jamendoProvider.isConfigured },
                    disabledReason = { "Configure JAMENDO_CLIENT_ID in local.properties" },
                    probe = {
                        when (val res = jamendoProvider.searchTracks("ambient", limit = 1, offset = 0)) {
                            is com.echo.musicplayer.core.AppResult.Success ->
                                ProviderHealthMonitor.ProbeOutcome.Healthy("Jamendo API active")
                            is com.echo.musicplayer.core.AppResult.Error -> {
                                val (cat, code) = ProviderHealthMonitor.classifyNetworkError(res.error, res.throwable)
                                ProviderHealthMonitor.ProbeOutcome.Failed(cat, code, res.error.userMessage)
                            }
                            com.echo.musicplayer.core.AppResult.Loading ->
                                ProviderHealthMonitor.ProbeOutcome.Healthy()
                        }
                    }
                ),
                ProviderHealthMonitor.HealthProbeDefinition(
                    providerId = "LRCLIB",
                    displayName = "LRCLIB Lyrics",
                    searchSupported = true,
                    streamSupported = false,
                    downloadSupported = false,
                    probe = {
                        try {
                            val req = okhttp3.Request.Builder()
                                .url("${com.echo.musicplayer.network.NetworkConfig.LRCLIB_BASE_URL}api/search?q=echo")
                                .header("User-Agent", com.echo.musicplayer.network.NetworkConfig.USER_AGENT)
                                .build()
                            metadataOkHttpClient.newCall(req).execute().use { resp ->
                                if (resp.isSuccessful) {
                                    ProviderHealthMonitor.ProbeOutcome.Healthy("HTTP ${resp.code}")
                                } else {
                                    ProviderHealthMonitor.ProbeOutcome.Failed(
                                        category = if (resp.code == 429) ProviderErrorCategory.Http429 else ProviderErrorCategory.Http5xx,
                                        httpStatusCode = resp.code,
                                        detail = "HTTP ${resp.code}"
                                    )
                                }
                            }
                        } catch (t: Throwable) {
                            val (cat, code) = ProviderHealthMonitor.classifyThrowable(t)
                            ProviderHealthMonitor.ProbeOutcome.Failed(cat, code, t.message.orEmpty())
                        }
                    }
                ),
                ProviderHealthMonitor.HealthProbeDefinition(
                    providerId = "MUSICBRAINZ",
                    displayName = "MusicBrainz WS/2",
                    searchSupported = true,
                    streamSupported = false,
                    downloadSupported = false,
                    probe = {
                        when (val res = musicBrainzClient.searchRecordings("echo", limit = 1, offset = 0)) {
                            is com.echo.musicplayer.core.AppResult.Success ->
                                ProviderHealthMonitor.ProbeOutcome.Healthy("Rate-limited WS/2 active")
                            is com.echo.musicplayer.core.AppResult.Error -> {
                                val (cat, code) = ProviderHealthMonitor.classifyNetworkError(res.error, res.throwable)
                                ProviderHealthMonitor.ProbeOutcome.Failed(cat, code, res.error.userMessage)
                            }
                            com.echo.musicplayer.core.AppResult.Loading ->
                                ProviderHealthMonitor.ProbeOutcome.Healthy()
                        }
                    }
                )
            )
        )
    }

    val audiusProvider: AudiusProvider by lazy {
        AudiusProvider(audiusApi = retrofitFactory.createAudiusApi(), dispatchers = dispatchers)
    }

    val archiveProvider: InternetArchiveProvider by lazy {
        InternetArchiveProvider(archiveApi = retrofitFactory.createInternetArchiveApi(), dispatchers = dispatchers)
    }

    val jamendoProvider: JamendoProvider by lazy {
        JamendoProvider(jamendoApi = jamendoApi, dispatchers = dispatchers)
    }

    private suspend fun resolveFromSecondaryCatalogs(
        title: String,
        artist: String
    ): YouTubeMusicCatalogProvider.ResolvedAudioStream? = withTimeoutOrNull(4_500L) {
        val rawTitle = title.trim()
        val rawArtist = artist.trim()
        val (effectiveTitle, effectiveArtist) = if (rawArtist.isBlank() && rawTitle.contains(" - ")) {
            val splitArtist = rawTitle.substringBefore(" - ").trim()
            val splitTitle = rawTitle.substringAfter(" - ").trim()
            if (splitArtist.isNotBlank() && splitTitle.isNotBlank()) splitTitle to splitArtist else rawTitle to rawArtist
        } else {
            rawTitle to rawArtist
        }
        val cleanQuery = listOf(
            ControlledFallbackManager.normalizeTitleOrArtist(effectiveTitle),
            ControlledFallbackManager.normalizeTitleOrArtist(effectiveArtist)
        )
            .filter { it.isNotBlank() }
            .joinToString(" ")
            .ifBlank { effectiveTitle }
        if (cleanQuery.isBlank() || effectiveArtist.isBlank()) return@withTimeoutOrNull null
        val candidates = listOf(audiusProvider, archiveProvider, jamendoProvider)
            .filter { it.isConfigured && !providerHealthMonitor.isInCooldown(it.source.name) }

        val ranked = coroutineScope {
            candidates.map { prov ->
                async(dispatchers.io) {
                    val res = runCatching { prov.searchTracks(cleanQuery, limit = 6, offset = 0) }.getOrNull()
                    if (res is com.echo.musicplayer.core.AppResult.Error) {
                        val (cat, code) = ProviderHealthMonitor.classifyNetworkError(res.error, res.throwable)
                        providerHealthMonitor.recordFailure(
                            providerId = prov.source.name,
                            displayName = prov.displayName,
                            operation = "secondary_fallback_search",
                            category = cat,
                            httpStatusCode = code,
                            rawMessage = res.error.userMessage
                        )
                        return@async null
                    }
                    val tracks = (res as? com.echo.musicplayer.core.AppResult.Success)?.data?.items.orEmpty()
                    // Strict artist + title guard: never silently substitute a different artist/song on fallback
                    val exactMatch = tracks.firstOrNull { cand ->
                        cand.isFullTrackStreamAllowed &&
                            ControlledFallbackManager.isStrictTrackMatch(
                                expectedTitle = effectiveTitle,
                                expectedArtist = effectiveArtist,
                                candidateTitle = cand.title,
                                candidateArtist = cand.artistName,
                                candidateDurationMs = cand.durationMs
                            )
                    } ?: return@async null
                    val direct = if (exactMatch.streamUrl.startsWith("http")) {
                        exactMatch.streamUrl
                    } else {
                        (runCatching { prov.resolveStreamUrl(exactMatch.id) }.getOrNull() as? com.echo.musicplayer.core.AppResult.Success)?.data
                    }
                    if (!direct.isNullOrBlank() && direct.startsWith("http")) {
                        providerHealthMonitor.recordSuccess(
                            providerId = prov.source.name,
                            displayName = prov.displayName,
                            operation = "secondary_fallback_stream"
                        )
                        2 to YouTubeMusicCatalogProvider.ResolvedAudioStream(
                            url = direct,
                            userAgent = com.echo.musicplayer.network.NetworkConfig.USER_AGENT,
                            mimeType = "audio/mpeg",
                            itag = 0,
                            clientLabel = prov.source.name,
                            videoId = exactMatch.id
                        )
                    } else null
                }
            }.awaitAll().filterNotNull()
        }
        ranked.maxByOrNull { it.first }?.second
    }

    val musicProviderRegistry: MusicProviderRegistry by lazy {
        MusicProviderRegistry(
            initialProviders = listOf(
                youtubeMusicCatalogProvider,
                audiusProvider,
                archiveProvider,
                jamendoProvider
            )
        )
    }

    val metadataEnricher: MetadataEnricher by lazy {
        MetadataEnricherImpl(
            musicBrainzClient = musicBrainzClient,
            coverArtArchiveResolver = coverArtArchiveResolver,
            dispatchers = dispatchers
        )
    }

    val onlineSearchRepository: OnlineSearchRepository by lazy {
        OnlineSearchRepositoryImpl(
            providerRegistry = musicProviderRegistry,
            historyDao = database.onlineSearchHistoryDao(),
            dispatchers = dispatchers
        )
    }

    val homeRecommendationService: HomeRecommendationService by lazy {
        HomeRecommendationService(
            ytmProvider = youtubeMusicCatalogProvider,
            dispatchers = dispatchers,
            repository = MusicRepository.instance
        )
    }

    val playlistImportService: PlaylistImportService by lazy {
        PlaylistImportService(
            httpClient = metadataOkHttpClient,
            ytmProvider = youtubeMusicCatalogProvider,
            dispatchers = dispatchers,
            repository = MusicRepository.instance
        )
    }

    val musicBrainzClient: MusicBrainzClient by lazy {
        MusicBrainzClient(
            api = musicBrainzApi,
            rateLimiter = musicBrainzRateLimiter
        )
    }

    val coverArtArchiveResolver: CoverArtArchiveResolver by lazy {
        CoverArtArchiveResolver(coverArtArchiveApi)
    }

    val itunesMetadataResolver: ItunesMetadataResolver by lazy {
        ItunesMetadataResolver(itunesSearchApi)
    }

    val authorizedLyricsResolver: AuthorizedLyricsResolver by lazy {
        AuthorizedLyricsResolver(lrclibApi)
    }

    val metadataRepository: MetadataRepository by lazy {
        IndependentMetadataRepository(
            musicBrainzClient = musicBrainzClient,
            coverArtArchiveResolver = coverArtArchiveResolver,
            itunesMetadataResolver = itunesMetadataResolver,
            authorizedLyricsResolver = authorizedLyricsResolver,
            cachedMetadataDao = database.cachedMetadataDao(),
            dispatchers = dispatchers
        )
    }

    val onlineCatalogRepository: OnlineCatalogRepository by lazy {
        OnlineCatalogRepositoryImpl(
            musicBrainzClient = musicBrainzClient,
            itunesMetadataResolver = itunesMetadataResolver,
            coverArtArchiveResolver = coverArtArchiveResolver,
            authorizedAudioCatalogApi = authorizedAudioCatalogApi,
            endpointRegistry = endpointRegistry,
            searchHistoryDao = database.searchHistoryDao(),
            dispatchers = dispatchers
        )
    }

    val unifiedLibraryRepository: UnifiedLibraryRepositoryImpl by lazy {
        UnifiedLibraryRepositoryImpl(
            context = requireContext(),
            legacyMusicRepository = MusicRepository.instance,
            musicDownloadDao = database.musicDownloadDao(),
            trackSourceDao = database.trackSourceDao(),
            dispatchers = dispatchers
        )
    }

    val downloadController: DownloadManagerController by lazy {
        DownloadManagerControllerImpl(
            context = requireContext(),
            downloadDao = database.downloadDao(),
            dispatchers = dispatchers
        )
    }

    val downloadRepository: DownloadRepository
        get() = downloadController

    val musicDownloadManager: MusicDownloadManager by lazy {
        MusicDownloadControllerImpl(
            context = requireContext(),
            downloadDao = database.musicDownloadDao(),
            providerRegistry = musicProviderRegistry,
            dispatchers = dispatchers
        )
    }

    val playbackController: GraphenePlaybackController by lazy {
        AndroidGraphenePlaybackController(
            context = requireContext(),
            legacyPlaybackManager = EchoPlaybackManager.instance,
            providerRegistry = musicProviderRegistry,
            playbackStateDao = database.playbackStateDao(),
            downloadDao = database.musicDownloadDao(),
            dispatchers = dispatchers
        )
    }

    /**
     * Non-destructively keeps Room TrackSourceDao synchronized with ECHO's MusicRepository
     * tracks, favorites, and playlists without interrupting startup.
     */
    @OptIn(kotlinx.coroutines.FlowPreview::class)
    fun startNonDestructiveLibrarySync() {
        unifiedLibraryRepository.startObserving()
        if (syncJob?.isActive == true) return
        val scope = CoroutineScope(SupervisorJob() + dispatchers.io)
        syncJob = scope.launch {
            combine(
                MusicRepository.instance.tracks,
                MusicRepository.instance.playlists
            ) { tracks, playlists -> tracks to playlists }
                .debounce(400L)
                .collect { (tracks, playlists) ->
                    runCatching {
                        unifiedLibraryRepository.syncLegacySnapshot(tracks, playlists)
                    }
                }
        }
    }
}
