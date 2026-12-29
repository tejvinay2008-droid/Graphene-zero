package com.echo.musicplayer.di

import com.echo.musicplayer.audiofx.PlatformAudioEffectManager
import com.echo.musicplayer.data.MusicRepository
import com.echo.musicplayer.playback.EchoPlaybackManager
import com.echo.musicplayer.platform.PlatformStorage
import com.echo.musicplayer.player.WasmGraphenePlaybackController
import com.echo.musicplayer.player.WasmStreamResolver
import com.echo.musicplayer.settings.EchoPreferencesManager

/**
 * Lazy manual DI container for `wasmJsMain` mirroring Android's [GrapheneContainer]
 * and iOS's [IosGrapheneContainer] contracts.
 */
object WasmGrapheneContainer {

    private var initialized: Boolean = false

    private val playbackController: WasmGraphenePlaybackController by lazy {
        WasmGraphenePlaybackController(
            legacy = EchoPlaybackManager.instance,
            repository = MusicRepository.instance
        )
    }

    fun init() {
        if (initialized) return
        initialized = true

        GrapheneBuildConfig.isDeveloperBuild = false
        PlatformStorage.warmCachesSync()
        EchoPreferencesManager.instance
        WasmStreamResolver.syncConfiguredBaseUrlFromEnvironment()
        MusicRepository.instance
        PlatformAudioEffectManager.restorePersistedSettings()

        GrapheneServices.playbackController = playbackController
        GrapheneServices.markServicesReady()
    }
}
