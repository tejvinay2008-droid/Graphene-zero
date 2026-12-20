package com.echo.musicplayer.music.domain

import kotlinx.coroutines.flow.StateFlow

/**
 * Remote APK update manifest schema (`update.json`).
 */
data class AppUpdateManifest(
    val versionCode: Int,
    val versionName: String,
    val mandatory: Boolean = false,
    val apkUrl: String,
    val sha256: String = "",
    val changelog: String = ""
)

/**
 * UI state exposed to Settings for manual update checks, APK download progress, and install launch.
 */
sealed interface AppUpdateUiState {
    data object Idle : AppUpdateUiState
    data object Checking : AppUpdateUiState
    data class UpToDate(
        val installedVersionCode: Int,
        val installedVersionName: String
    ) : AppUpdateUiState
    data class UpdateAvailable(
        val manifest: AppUpdateManifest,
        val installedVersionCode: Int,
        val installedVersionName: String
    ) : AppUpdateUiState
    data class Downloading(
        val manifest: AppUpdateManifest,
        val progressPercent: Int
    ) : AppUpdateUiState
    data class ReadyToInstall(
        val manifest: AppUpdateManifest,
        val filePath: String,
        val sha256Verified: Boolean
    ) : AppUpdateUiState
    data class Error(
        val message: String
    ) : AppUpdateUiState
}

/**
 * KMP-clean bridge implemented on Android by `AndroidAppUpdateManager`.
 */
interface AppUpdateBridge {
    val updateState: StateFlow<AppUpdateUiState>
    val installedVersionCode: Int
    val installedVersionName: String

    fun checkForUpdates(overrideManifestUrl: String? = null)
    fun downloadAndInstallUpdate(manifest: AppUpdateManifest)
    fun launchApkInstaller(filePath: String)
    fun resetState()
}
