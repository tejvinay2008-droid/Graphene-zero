package com.echo.musicplayer.music.domain

import kotlinx.coroutines.flow.StateFlow

/**
 * GitHub release update availability metadata for Graphene-0.
 */
data class UpdateAvailability(
    val versionTag: String,
    val notes: String,
    val apkDownloadUrl: String,
    val releasePageUrl: String
)

/**
 * Remote APK update manifest schema (`update.json`, optional custom override).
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
 * UI state exposed to Settings and startup banner for update checks, APK download progress, and install launch.
 */
sealed interface AppUpdateUiState {
    data object Idle : AppUpdateUiState
    data object Checking : AppUpdateUiState
    data class UpToDate(
        val installedVersionCode: Int,
        val installedVersionName: String,
        val latestVersionTag: String = ""
    ) : AppUpdateUiState
    data class UpdateAvailable(
        val availability: UpdateAvailability,
        val installedVersionCode: Int,
        val installedVersionName: String
    ) : AppUpdateUiState
    data class Downloading(
        val availability: UpdateAvailability,
        val progressPercent: Int
    ) : AppUpdateUiState
    data class ReadyToInstall(
        val availability: UpdateAvailability,
        val filePath: String
    ) : AppUpdateUiState
    data class Error(
        val message: String,
        val releasePageUrl: String = DEFAULT_GITHUB_RELEASES_URL
    ) : AppUpdateUiState

    companion object {
        const val DEFAULT_GITHUB_RELEASES_URL =
            "https://github.com/tejvinay2008-droid/Graphene-zero/releases/latest"
    }
}

/**
 * KMP-clean bridge implemented on Android by `AndroidAppUpdateManager`.
 */
interface AppUpdateBridge {
    val updateState: StateFlow<AppUpdateUiState>
    val dismissedVersionTag: StateFlow<String?>
    val installedVersionCode: Int
    val installedVersionName: String
    val variantLabel: String

    fun checkForUpdates(overrideManifestUrl: String? = null)
    fun checkForUpdatesOnLaunch()
    fun downloadUpdate(availability: UpdateAvailability)
    fun launchApkInstaller(filePath: String, fallbackReleasePageUrl: String = AppUpdateUiState.DEFAULT_GITHUB_RELEASES_URL)
    fun openReleasePage(url: String = AppUpdateUiState.DEFAULT_GITHUB_RELEASES_URL)
    fun dismissPromptForVersion(versionTag: String)
    fun resetState()
}
