package com.echo.musicplayer

import android.content.ComponentName
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.zIndex
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.lifecycleScope
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.echo.musicplayer.model.Track
import com.echo.musicplayer.music.playback.GraphenePlaybackService
import com.echo.musicplayer.permission.AndroidPermissionHelper
import com.echo.musicplayer.playback.EchoPlaybackController
import com.echo.musicplayer.playback.EchoPlaybackManager
import com.echo.musicplayer.ui.theme.EchoTheme
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var mediaController: MediaController? = null
    private var pendingPlayRunnable: Runnable? = null
    private val mainLooperHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private val isRuntimeReadyState = mutableStateOf(false)
    private val widgetOpenPlayerTick = androidx.compose.runtime.mutableIntStateOf(0)
    private var memoryTrimCallback: android.content.ComponentCallbacks2? = null

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { _ ->
        com.echo.musicplayer.data.MusicRepository.instance.markInitialLoadComplete()
    }

    private val photoPickerLauncher = registerForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        com.echo.musicplayer.platform.PlatformImagePicker.handleUri(uri)
    }

    private val getContentLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        com.echo.musicplayer.platform.PlatformImagePicker.handleUri(uri)
    }

    private val openMediaDocumentLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        com.echo.musicplayer.platform.PlatformImagePicker.handleUri(uri)
    }

    private val imagePermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val granted = permissions.values.any { it }
        com.echo.musicplayer.platform.PlatformImagePicker.launchPickerAfterPermission(granted)
    }

    private val mediaWritePermissionLauncher = registerForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        com.echo.musicplayer.platform.PlatformMediaStoreWriter.onWritePermissionResult(
            result.resultCode == RESULT_OK
        )
    }

    private val folderPickerLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        com.echo.musicplayer.platform.PlatformDownloadFolderPicker.handleTreeUri(uri)
    }

    private val backupFolderPickerLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        com.echo.musicplayer.platform.PlatformDataBackupHost.handleTreeUri(uri)
    }

    private val backupImportFileLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        com.echo.musicplayer.platform.PlatformDataBackupHost.handleImportUri(uri)
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(com.echo.musicplayer.widget.GrapheneWidgetManager.EXTRA_OPEN_NOW_PLAYING, false)) {
            widgetOpenPlayerTick.intValue++
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (intent?.getBooleanExtra(com.echo.musicplayer.widget.GrapheneWidgetManager.EXTRA_OPEN_NOW_PLAYING, false) == true) {
            widgetOpenPlayerTick.intValue++
        }
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        applySystemBarsVisibility()

        // Register activity result launchers cleanly before composition (pure field references, zero I/O)
        com.echo.musicplayer.platform.PlatformImagePicker.register(
            activity = this,
            photoPicker = photoPickerLauncher,
            getContent = getContentLauncher,
            openDocument = openMediaDocumentLauncher,
            permission = imagePermissionLauncher
        )
        com.echo.musicplayer.platform.PlatformMediaStoreWriter.register(
            activity = this,
            launcher = mediaWritePermissionLauncher
        )
        com.echo.musicplayer.platform.PlatformDownloadFolderPicker.register(
            activity = this,
            openDocumentTreeLauncher = folderPickerLauncher
        )
        com.echo.musicplayer.platform.PlatformDataBackupHost.register(
            activity = this,
            openDocumentTreeLauncher = backupFolderPickerLauncher,
            openDocumentLauncher = backupImportFileLauncher
        )
        com.echo.musicplayer.platform.PlatformRecapExport.init(applicationContext)
        com.echo.musicplayer.platform.PlatformYouTubeAccountSession.init(applicationContext)

        // Register ComponentCallbacks2 to trim RAM image/widget caches under Android 8-17 memory pressure
        com.echo.musicplayer.ui.image.PlatformArtworkCache.configureMemoryBudget(applicationContext)
        val trimCb = object : android.content.ComponentCallbacks2 {
            override fun onTrimMemory(level: Int) {
                com.echo.musicplayer.ui.image.PlatformArtworkCache.onSystemTrimMemory(level)
                val evictWidgetArt = level >= android.content.ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN
                com.echo.musicplayer.widget.GrapheneWidgetManager.trimMemory(evictAll = evictWidgetArt)
            }
            override fun onConfigurationChanged(newConfig: android.content.res.Configuration) = Unit
            @Deprecated("Deprecated in Java")
            override fun onLowMemory() {
                com.echo.musicplayer.ui.image.PlatformArtworkCache.clearMemoryCache()
                com.echo.musicplayer.widget.GrapheneWidgetManager.trimMemory(evictAll = true)
            }
        }
        memoryTrimCallback = trimCb
        registerComponentCallbacks(trimCb)

        // Commit Frame 0 immediately before any repository, Room, or playback service initialization
        setContent {
            val isRuntimeReady by isRuntimeReadyState
            var showIntroOverlay by remember { mutableStateOf(true) }
            var isIntroExiting by remember { mutableStateOf(false) }
            val isAppInitialized = if (isRuntimeReady) {
                val loadDone by com.echo.musicplayer.data.MusicRepository.instance.isInitialLoadComplete.collectAsState()
                loadDone
            } else {
                false
            }
            val handoffEasing = remember { CubicBezierEasing(0.22f, 1f, 0.36f, 1f) }
            val appRevealed = !showIntroOverlay || isIntroExiting
            val appContentAlpha by animateFloatAsState(
                targetValue = if (appRevealed) 1f else 0f,
                animationSpec = tween(durationMillis = 280, easing = handoffEasing),
                label = "mainAppRevealAlpha"
            )
            val appContentScale by animateFloatAsState(
                targetValue = if (appRevealed) 1f else 0.985f,
                animationSpec = tween(durationMillis = 280, easing = handoffEasing),
                label = "mainAppRevealScale"
            )

            if (isRuntimeReady) {
                androidx.compose.runtime.LaunchedEffect(Unit) {
                    kotlinx.coroutines.delay(1_500L)
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        kotlinx.coroutines.withTimeoutOrNull(5_000L) {
                            runCatching {
                                com.echo.musicplayer.di.GrapheneContainer.youtubeWebPoBridge.warmUp()
                            }
                        }
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(ComposeColor(0xFF121214))
            ) {
                if (isRuntimeReady) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                alpha = appContentAlpha
                                scaleX = appContentScale
                                scaleY = appContentScale
                            }
                    ) {
                        EchoTheme {
                            EchoApp(
                                showLaunchOverlay = false,
                                externalOpenPlayerTick = widgetOpenPlayerTick.intValue,
                                onRequestPermission = {
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                        !AndroidPermissionHelper.hasNotificationPermission(this@MainActivity)
                                    ) {
                                        permissionLauncher.launch(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS))
                                    }
                                },
                                onOpenSettings = {
                                    AndroidPermissionHelper.openApplicationSettings(this@MainActivity)
                                },
                                onRescan = {
                                    lifecycleScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                                        kotlinx.coroutines.withTimeoutOrNull(8_000L) {
                                            com.echo.musicplayer.di.GrapheneContainer.bindServices()
                                            com.echo.musicplayer.di.GrapheneContainer.unifiedLibraryRepository.refreshLibrary(
                                                triggerMediaStoreScan = false
                                            )
                                        }
                                    }
                                }
                            )
                        }
                    }
                }

                if (showIntroOverlay) {
                    com.echo.musicplayer.ui.components.GrapheneSplashOverlay(
                        isAppInitialized = isAppInitialized,
                        modifier = Modifier
                            .fillMaxSize()
                            .zIndex(100f),
                        onStartExit = { isIntroExiting = true },
                        onFinished = { showIntroOverlay = false }
                    )
                }
            }
        }

        // Defer all container, preferences, Room/repository, and MediaController initialization until after Frame-0 draws
        window.decorView.post {
            lifecycleScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                com.echo.musicplayer.platform.PlatformStorage.init(filesDir, applicationContext)
                com.echo.musicplayer.platform.PlatformSongStorage.init(filesDir, applicationContext)
                com.echo.musicplayer.ai.network.PlatformHttpClient.appContext = applicationContext
                com.echo.musicplayer.di.GrapheneContainer.init(applicationContext)

                // Hydrate persisted preferences synchronously on IO after PlatformStorage.init before mounting UI
                val prefs = com.echo.musicplayer.settings.EchoPreferencesManager.instance
                prefs.reloadPersistedPreferences()
                val repo = com.echo.musicplayer.data.MusicRepository.instance

                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main.immediate) {
                    isRuntimeReadyState.value = true

                    lifecycle.addObserver(
                        LifecycleEventObserver { _, event ->
                            if (event == Lifecycle.Event.ON_RESUME) {
                                com.echo.musicplayer.di.GrapheneContainer.playbackController.syncFromActivePlayer()
                            }
                        }
                    )

                    lifecycleScope.launch(kotlinx.coroutines.Dispatchers.Main.immediate) {
                        kotlinx.coroutines.flow.combine(
                            prefs.keepScreenOn,
                            EchoPlaybackManager.instance.isPlaying
                        ) { keepPref, playing -> keepPref && playing }
                            .collect { shouldKeepOn ->
                                if (shouldKeepOn) {
                                    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                                } else {
                                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                                }
                            }
                    }

                    if (!AndroidPermissionHelper.hasNotificationPermission(this@MainActivity) &&
                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                    ) {
                        permissionLauncher.launch(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS))
                    }

                    val sessionToken = SessionToken(
                        this@MainActivity,
                        ComponentName(this@MainActivity, GraphenePlaybackService::class.java)
                    )
                    controllerFuture = MediaController.Builder(this@MainActivity, sessionToken).buildAsync()
                    controllerFuture?.addListener({
                        try {
                            mediaController = controllerFuture?.get()
                            setupNativePlaybackBridge()
                            com.echo.musicplayer.di.GrapheneContainer.playbackController.syncFromActivePlayer()
                        } catch (e: Exception) {
                            e.printStackTrace()
                        }
                    }, ContextCompat.getMainExecutor(this@MainActivity))
                }

                // Non-blocking Dispatchers.IO startup pipeline with hard 8s timeout + guaranteed UI unblock:
                try {
                    kotlinx.coroutines.withTimeoutOrNull(8_000L) {
                        runCatching { com.echo.musicplayer.di.GrapheneContainer.bindServices() }
                        runCatching { com.echo.musicplayer.audiofx.PlatformAudioEffectManager.restorePersistedSettings() }
                        runCatching { repo.restorePersistedStateAsync() }
                        runCatching {
                            com.echo.musicplayer.di.GrapheneContainer.playbackController.restorePersistedSession(
                                com.echo.musicplayer.di.GrapheneContainer.unifiedLibraryRepository
                            )
                        }
                        runCatching { com.echo.musicplayer.di.GrapheneContainer.startNonDestructiveLibrarySync() }
                    }
                } finally {
                    repo.markInitialLoadComplete()
                }

                // Background SAF download sync (never blocks initial frame)
                launch {
                    kotlinx.coroutines.withTimeoutOrNull(8_000L) {
                        runCatching {
                            com.echo.musicplayer.di.GrapheneContainer.musicDownloadManager.syncSafFolderDownloads()
                            com.echo.musicplayer.di.GrapheneContainer.unifiedLibraryRepository.refreshLibrary(false)
                        }
                    }
                }

                // Start dynamic 5-song rolling recommendation observer & initial epoch seed
                com.echo.musicplayer.di.GrapheneContainer.homeRecommendationService.startObserving()

                // Cached/cooldown-guarded GitHub release check (never blocks startup or spams API)
                launch {
                    kotlinx.coroutines.delay(2_000L)
                    runCatching {
                        com.echo.musicplayer.di.GrapheneContainer.appUpdateManager.checkForUpdatesOnLaunch()
                    }
                }
            }
        }
    }

    private fun setupNativePlaybackBridge() {
        val controller = mediaController ?: return
        EchoPlaybackManager.instance.nativeDelegate = object : EchoPlaybackController {
            override val currentTrack: StateFlow<Track?> = EchoPlaybackManager.instance.currentTrack
            override val isPlaying: StateFlow<Boolean> = EchoPlaybackManager.instance.isPlaying
            override val isExplicitlyPausedOrStopped: StateFlow<Boolean> = EchoPlaybackManager.instance.isExplicitlyPausedOrStopped
            override val currentPositionMs: StateFlow<Long> = EchoPlaybackManager.instance.currentPositionMs
            override val durationMs: StateFlow<Long> = EchoPlaybackManager.instance.durationMs
            override val queue: StateFlow<List<Track>> = EchoPlaybackManager.instance.queue
            override val isShuffle: StateFlow<Boolean> = EchoPlaybackManager.instance.isShuffle
            override val repeatMode: StateFlow<Int> = EchoPlaybackManager.instance.repeatMode

            override fun playTrack(track: Track, newQueue: List<Track>) {
                pendingPlayRunnable?.let { mainLooperHandler.removeCallbacks(it) }
                val runnable = Runnable {
                    if (EchoPlaybackManager.instance.isExplicitlyPausedOrStopped.value) {
                        controller.playWhenReady = false
                        controller.pause()
                        return@Runnable
                    }
                    val rawQueue = if (newQueue.isNotEmpty()) {
                        newQueue.distinctBy { it.id }
                    } else {
                        EchoPlaybackManager.instance.queue.value.distinctBy { it.id }
                    }
                    // Guarantee the requested track is always present in the queue so startIdx never silently falls back to index 0
                    val activeQueue = if (rawQueue.any { it.id == track.id }) {
                        rawQueue
                    } else {
                        listOf(track) + rawQueue
                    }
                    val startIdx = activeQueue.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
                    val mediaItems = activeQueue.map { GraphenePlaybackService.buildMediaItem(it) }
                    controller.shuffleModeEnabled = EchoPlaybackManager.instance.isShuffle.value
                    controller.repeatMode = EchoPlaybackManager.instance.repeatMode.value
                    val isSameItem = controller.currentMediaItem?.mediaId == track.id
                    val resumePos = if (isSameItem) {
                        EchoPlaybackManager.instance.currentPositionMs.value.coerceAtLeast(0L)
                    } else {
                        0L
                    }
                    controller.setMediaItems(mediaItems, startIdx, resumePos)
                    controller.setPlaybackParameters(
                        androidx.media3.common.PlaybackParameters(
                            com.echo.musicplayer.settings.EchoPreferencesManager.instance.playbackSpeed.value,
                            1.0f
                        )
                    )
                    controller.playWhenReady = true
                    controller.prepare()
                    controller.play()
                }
                pendingPlayRunnable = runnable
                // Post onto main Looper Handler so background auto-advance runs reliably even when
                // the Activity window/decorView is stopped or detached (screen off / locked).
                mainLooperHandler.post(runnable)
            }

            override fun play() {
                pendingPlayRunnable?.let { mainLooperHandler.removeCallbacks(it) }
                pendingPlayRunnable = null
                runOnUiThread {
                    if (EchoPlaybackManager.instance.isExplicitlyPausedOrStopped.value) {
                        controller.playWhenReady = false
                        controller.pause()
                        return@runOnUiThread
                    }
                    val activeTrack = EchoPlaybackManager.instance.currentTrack.value
                    val curItem = controller.currentMediaItem
                    val curUriStr = curItem?.localConfiguration?.uri?.toString().orEmpty()
                    if (controller.playbackState == androidx.media3.common.Player.STATE_IDLE ||
                        (activeTrack != null && (curItem?.mediaId != activeTrack.id ||
                            (activeTrack.contentUri.isNotBlank() && curUriStr != activeTrack.contentUri)))
                    ) {
                        if (activeTrack != null && controller.currentMediaItem?.mediaId != activeTrack.id) {
                            val curQueue = EchoPlaybackManager.instance.queue.value.distinctBy { it.id }
                                .let { q -> if (q.any { it.id == activeTrack.id }) q else listOf(activeTrack) + q }
                            val startIdx = curQueue.indexOfFirst { it.id == activeTrack.id }.coerceAtLeast(0)
                            controller.setMediaItems(
                                curQueue.map { GraphenePlaybackService.buildMediaItem(it) },
                                startIdx,
                                EchoPlaybackManager.instance.currentPositionMs.value.coerceAtLeast(0L)
                            )
                        }
                        controller.prepare()
                    }
                    controller.playWhenReady = true
                    controller.play()
                }
            }

            override fun pause() {
                pendingPlayRunnable?.let { mainLooperHandler.removeCallbacks(it) }
                pendingPlayRunnable = null
                runOnUiThread {
                    controller.playWhenReady = false
                    controller.pause()
                }
            }

            override fun stop() {
                pendingPlayRunnable?.let { mainLooperHandler.removeCallbacks(it) }
                pendingPlayRunnable = null
                runOnUiThread {
                    controller.playWhenReady = false
                    controller.stop()
                    controller.clearMediaItems()
                }
            }

            override fun togglePlayPause() {
                if (EchoPlaybackManager.instance.isExplicitlyPausedOrStopped.value) {
                    pause()
                } else {
                    play()
                }
            }

            override fun playNext() {
                // Next handled through queue
            }

            override fun playPrevious() {
                // Previous handled through queue
            }

            override fun seekTo(positionMs: Long) {
                runOnUiThread {
                    controller.seekTo(positionMs)
                }
            }

            override fun toggleShuffle() {
                runOnUiThread {
                    controller.shuffleModeEnabled = !controller.shuffleModeEnabled
                }
            }

            override fun cycleRepeatMode() {
                runOnUiThread {
                    controller.repeatMode = (controller.repeatMode + 1) % 3
                }
            }

            override fun setPlaybackSpeed(speed: Float) {
                runOnUiThread {
                    controller.setPlaybackParameters(
                        androidx.media3.common.PlaybackParameters(speed.coerceIn(0.5f, 2.0f), 1.0f)
                    )
                }
            }

            override fun reorderQueue(newQueue: List<Track>) {
                if (newQueue.isEmpty()) return
                runOnUiThread {
                    val activeMediaId = controller.currentMediaItem?.mediaId
                        ?: EchoPlaybackManager.instance.currentTrack.value?.id
                    val activeCtrlIdx = controller.currentMediaItemIndex
                    val targetIdxInNew = if (activeMediaId != null) {
                        newQueue.indexOfFirst { it.id == activeMediaId }
                    } else -1

                    if (targetIdxInNew >= 0 && activeCtrlIdx in 0 until controller.mediaItemCount) {
                        val afterItems = if (targetIdxInNew + 1 < newQueue.size) {
                            newQueue.subList(targetIdxInNew + 1, newQueue.size)
                                .map { GraphenePlaybackService.buildMediaItem(it) }
                        } else emptyList()
                        val beforeItems = if (targetIdxInNew > 0) {
                            newQueue.subList(0, targetIdxInNew)
                                .map { GraphenePlaybackService.buildMediaItem(it) }
                        } else emptyList()
                        if (activeCtrlIdx + 1 <= controller.mediaItemCount) {
                            controller.replaceMediaItems(activeCtrlIdx + 1, controller.mediaItemCount, afterItems)
                        }
                        if (activeCtrlIdx > 0 || beforeItems.isNotEmpty()) {
                            controller.replaceMediaItems(0, activeCtrlIdx, beforeItems)
                        }
                    } else {
                        controller.setMediaItems(
                            newQueue.map { GraphenePlaybackService.buildMediaItem(it) },
                            targetIdxInNew.coerceAtLeast(0),
                            controller.currentPosition.coerceAtLeast(0L)
                        )
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        applySystemBarsVisibility()
        if (isRuntimeReadyState.value) {
            runCatching {
                com.echo.musicplayer.di.GrapheneContainer.playbackController.syncFromActivePlayer()
            }
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            applySystemBarsVisibility()
        }
    }

    private fun applySystemBarsVisibility() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching {
                val activeDisplay = display
                val currentMode = activeDisplay?.mode
                val supportedModes = activeDisplay?.supportedModes
                val highHzSameResolution = if (currentMode != null && supportedModes != null) {
                    supportedModes
                        .filter {
                            it.physicalWidth == currentMode.physicalWidth &&
                                it.physicalHeight == currentMode.physicalHeight &&
                                it.refreshRate >= 90f
                        }
                        .maxByOrNull { it.refreshRate }
                } else null
                val preferredMode = highHzSameResolution
                    ?: supportedModes?.filter { it.refreshRate >= 90f }?.maxByOrNull { it.refreshRate }
                if (preferredMode != null &&
                    (window.attributes.preferredDisplayModeId != preferredMode.modeId ||
                        window.attributes.preferredRefreshRate != preferredMode.refreshRate)
                ) {
                    window.attributes = window.attributes.apply {
                        preferredDisplayModeId = preferredMode.modeId
                        preferredRefreshRate = preferredMode.refreshRate
                    }
                }
            }
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            runCatching {
                @Suppress("DEPRECATION")
                val activeDisplay = windowManager.defaultDisplay
                @Suppress("DEPRECATION")
                val currentMode = activeDisplay?.mode
                @Suppress("DEPRECATION")
                val supportedModes = activeDisplay?.supportedModes
                val preferredMode = if (currentMode != null && supportedModes != null) {
                    supportedModes
                        .filter {
                            it.physicalWidth == currentMode.physicalWidth &&
                                it.physicalHeight == currentMode.physicalHeight &&
                                it.refreshRate >= 90f
                        }
                        .maxByOrNull { it.refreshRate }
                        ?: supportedModes.filter { it.refreshRate >= 90f }.maxByOrNull { it.refreshRate }
                } else null
                if (preferredMode != null &&
                    (window.attributes.preferredDisplayModeId != preferredMode.modeId ||
                        window.attributes.preferredRefreshRate != preferredMode.refreshRate)
                ) {
                    window.attributes = window.attributes.apply {
                        preferredDisplayModeId = preferredMode.modeId
                        preferredRefreshRate = preferredMode.refreshRate
                    }
                }
            }
        }
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val insetsController = WindowCompat.getInsetsController(window, window.decorView)
        insetsController.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        insetsController.hide(WindowInsetsCompat.Type.systemBars())
    }

    override fun onDestroy() {
        memoryTrimCallback?.let { runCatching { unregisterComponentCallbacks(it) } }
        memoryTrimCallback = null
        pendingPlayRunnable?.let { mainLooperHandler.removeCallbacks(it) }
        pendingPlayRunnable = null
        runCatching {
            com.echo.musicplayer.di.GrapheneContainer.unifiedLibraryRepository.stopObserving()
        }
        com.echo.musicplayer.platform.PlatformImagePicker.unregister()
        com.echo.musicplayer.platform.PlatformMediaStoreWriter.unregister()
        com.echo.musicplayer.platform.PlatformDownloadFolderPicker.unregister()
        com.echo.musicplayer.platform.PlatformDataBackupHost.unregister()
        controllerFuture?.let { MediaController.releaseFuture(it) }
        super.onDestroy()
    }
}
