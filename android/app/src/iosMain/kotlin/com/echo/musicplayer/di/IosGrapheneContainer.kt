package com.echo.musicplayer.di

import com.echo.musicplayer.audiofx.PlatformAudioEffectManager
import com.echo.musicplayer.data.MusicRepository
import com.echo.musicplayer.playback.EchoPlaybackManager
import com.echo.musicplayer.platform.BackupActionResult
import com.echo.musicplayer.platform.PlatformStorage
import com.echo.musicplayer.player.IosGraphenePlaybackController
import com.echo.musicplayer.player.IosMediaPlayerBridge
import com.echo.musicplayer.player.IosMediaPlayerRegistry
import com.echo.musicplayer.settings.AutoBackupInterval
import com.echo.musicplayer.settings.EchoPreferencesManager
import kotlin.concurrent.Volatile

/**
 * Lazy manual DI container for iOS matching Android's [GrapheneContainer] contract.
 * Binds iOS storage, preferences, audio effects, and [IosMediaPlayerBridge] into [GrapheneServices].
 */
object IosGrapheneContainer {

    @Volatile
    private var initialized: Boolean = false

    private val playbackController: IosGraphenePlaybackController by lazy {
        IosGraphenePlaybackController(
            legacy = EchoPlaybackManager.instance,
            repository = MusicRepository.instance
        )
    }

    fun init(mediaBridge: IosMediaPlayerBridge? = null) {
        if (mediaBridge != null) {
            IosMediaPlayerRegistry.attachBridge(mediaBridge)
        }
        if (initialized) {
            return
        }
        initialized = true
        GrapheneBuildConfig.isDeveloperBuild = false
        PlatformStorage.warmCachesSync()
        EchoPreferencesManager.instance
        MusicRepository.instance
        PlatformAudioEffectManager.restorePersistedSettings()

        GrapheneServices.playbackController = playbackController
        GrapheneServices.autoSaveBridge = object : AutoSaveBridge {
            override fun scheduleAutoSave(interval: AutoBackupInterval) {
                EchoPreferencesManager.instance.setAutoBackupInterval(interval)
                EchoPreferencesManager.instance.setAutoBackupEnabled(true)
            }

            override fun cancelAutoSave() {
                EchoPreferencesManager.instance.setAutoBackupEnabled(false)
            }

            override fun hasValidBackupFolder(): Boolean = true

            override suspend fun runAutoSaveNow(): BackupActionResult {
                return BackupActionResult(
                    success = true,
                    message = "Auto-Save preferences synced for iOS Documents storage."
                )
            }
        }
        GrapheneServices.markServicesReady()
    }

    fun currentBackdropStyleKey(): String {
        val prefs = EchoPreferencesManager.instance
        return when (prefs.appStyleMode.value) {
            com.echo.musicplayer.settings.AppStyleMode.AMBIENT_THEME,
            com.echo.musicplayer.settings.AppStyleMode.FROST_GLASS_THEME -> "stage_dark"
            com.echo.musicplayer.settings.AppStyleMode.DEFAULT_THEME -> when (prefs.themeMode.value) {
                com.echo.musicplayer.settings.ThemeMode.LIGHT_MODE -> "light"
                com.echo.musicplayer.settings.ThemeMode.AMOLED_BLACK -> "amoled"
                com.echo.musicplayer.settings.ThemeMode.DARK_MESH -> "dark"
            }
        }
    }
}
