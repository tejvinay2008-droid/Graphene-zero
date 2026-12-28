package com.echo.musicplayer.music.update

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.core.content.FileProvider
import com.echo.musicplayer.BuildConfig
import com.echo.musicplayer.core.DispatcherProvider
import com.echo.musicplayer.music.domain.AppUpdateBridge
import com.echo.musicplayer.music.domain.AppUpdateUiState
import com.echo.musicplayer.music.domain.UpdateAvailability
import com.echo.musicplayer.music.health.PublicRepoUpdateChecker
import com.echo.musicplayer.network.NetworkConfig
import com.echo.musicplayer.platform.PlatformStorage
import com.echo.musicplayer.settings.EchoPreferencesManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File

/**
 * GitHub release update checker, Android [DownloadManager] APK downloader, and scoped
 * [FileProvider] package installer launcher for Graphene-0 (`zeroDev` / `zeroPublic`).
 */
class AndroidAppUpdateManager(
    context: Context,
    private val httpClient: OkHttpClient,
    private val dispatchers: DispatcherProvider,
    private val releaseChecker: PublicRepoUpdateChecker
) : AppUpdateBridge {

    companion object {
        private const val UPDATE_APK_PREFIX = "graphene-zero-update-"
    }

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + dispatchers.io)
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private var activeJob: Job? = null
    private var activeDownloadId: Long = -1L

    private val _updateState = MutableStateFlow<AppUpdateUiState>(AppUpdateUiState.Idle)
    override val updateState: StateFlow<AppUpdateUiState> = _updateState.asStateFlow()

    private val _dismissedVersionTag = MutableStateFlow<String?>(null)
    override val dismissedVersionTag: StateFlow<String?> = _dismissedVersionTag.asStateFlow()

    override val installedVersionCode: Int by lazy { readInstalledVersion().first }
    override val installedVersionName: String by lazy { readInstalledVersion().second }
    override val variantLabel: String
        get() = if (BuildConfig.ENABLE_PROVIDER_DIAGNOSTICS) "zeroDev" else "zeroPublic"

    private fun readInstalledVersion(): Pair<Int, String> {
        return runCatching {
            val pm = appContext.packageManager
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(appContext.packageName, PackageManager.PackageInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(appContext.packageName, 0)
            }
            val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                info.longVersionCode.toInt()
            } else {
                @Suppress("DEPRECATION")
                info.versionCode
            }
            val name = info.versionName?.takeIf { it.isNotBlank() } ?: BuildConfig.VERSION_NAME
            code to name
        }.getOrElse {
            BuildConfig.VERSION_CODE to BuildConfig.VERSION_NAME
        }
    }

    override fun checkForUpdatesOnLaunch() {
        val current = _updateState.value
        if (current is AppUpdateUiState.Downloading || current is AppUpdateUiState.ReadyToInstall) {
            return
        }
        runUpdateCheck(forceRefresh = false, isSilentLaunch = true, overrideManifestUrl = null)
    }

    override fun checkForUpdates(overrideManifestUrl: String?) {
        runUpdateCheck(forceRefresh = true, isSilentLaunch = false, overrideManifestUrl = overrideManifestUrl)
    }

    private fun runUpdateCheck(
        forceRefresh: Boolean,
        isSilentLaunch: Boolean,
        overrideManifestUrl: String?
    ) {
        val customUrl = (overrideManifestUrl ?: EchoPreferencesManager.instance.updateManifestUrl.value)
            .trim()
            .ifBlank { NetworkConfig.UPDATE_MANIFEST_URL.trim() }

        activeJob?.cancel()
        if (!isSilentLaunch) {
            _updateState.value = AppUpdateUiState.Checking
        }

        activeJob = scope.launch {
            try {
                if (customUrl.startsWith("https://", true) || customUrl.startsWith("http://", true)) {
                    val customAvailability = fetchCustomManifestAsAvailability(customUrl)
                    if (customAvailability != null) {
                        _updateState.value = AppUpdateUiState.UpdateAvailable(
                            availability = customAvailability,
                            installedVersionCode = installedVersionCode,
                            installedVersionName = installedVersionName
                        )
                    } else if (!isSilentLaunch) {
                        _updateState.value = AppUpdateUiState.UpToDate(
                            installedVersionCode = installedVersionCode,
                            installedVersionName = installedVersionName
                        )
                    }
                    return@launch
                }

                when (
                    val result = releaseChecker.checkLatestGrapheneRelease(
                        forceRefresh = forceRefresh,
                        isDevVariant = BuildConfig.ENABLE_PROVIDER_DIAGNOSTICS
                    )
                ) {
                    is PublicRepoUpdateChecker.GitHubReleaseCheckResult.Success -> {
                        val availability = result.availability
                        if (isNewerRelease(availability.versionTag, installedVersionName, installedVersionCode)) {
                            _updateState.value = AppUpdateUiState.UpdateAvailable(
                                availability = availability,
                                installedVersionCode = installedVersionCode,
                                installedVersionName = installedVersionName
                            )
                        } else if (!isSilentLaunch) {
                            _updateState.value = AppUpdateUiState.UpToDate(
                                installedVersionCode = installedVersionCode,
                                installedVersionName = installedVersionName,
                                latestVersionTag = availability.versionTag
                            )
                        }
                    }

                    is PublicRepoUpdateChecker.GitHubReleaseCheckResult.NoPublishedRelease -> {
                        if (!isSilentLaunch) {
                            _updateState.value = AppUpdateUiState.UpToDate(
                                installedVersionCode = installedVersionCode,
                                installedVersionName = installedVersionName
                            )
                        }
                    }

                    is PublicRepoUpdateChecker.GitHubReleaseCheckResult.Error -> {
                        if (!isSilentLaunch) {
                            _updateState.value = AppUpdateUiState.Error(
                                message = result.message,
                                releasePageUrl = result.releasePageUrl
                            )
                        }
                    }
                }
            } catch (c: CancellationException) {
                throw c
            } catch (t: Throwable) {
                if (!isSilentLaunch) {
                    _updateState.value = AppUpdateUiState.Error(
                        message = t.message?.takeIf { it.isNotBlank() } ?: "Unable to check for updates",
                        releasePageUrl = PublicRepoUpdateChecker.GRAPHENE_RELEASES_URL
                    )
                }
            }
        }
    }

    override fun downloadUpdate(availability: UpdateAvailability) {
        val apkUrl = availability.apkDownloadUrl.trim()
        val releaseUrl = availability.releasePageUrl.ifBlank { PublicRepoUpdateChecker.GRAPHENE_RELEASES_URL }
        if (!apkUrl.startsWith("https://", ignoreCase = true) &&
            !apkUrl.startsWith("http://", ignoreCase = true)
        ) {
            PlatformStorage.showToast("No direct $variantLabel APK attached; opening GitHub release page.")
            openReleasePage(releaseUrl)
            return
        }

        val dm = appContext.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager
        if (dm == null) {
            _updateState.value = AppUpdateUiState.Error(
                message = "Android DownloadManager is unavailable on this device. Open GitHub release page instead.",
                releasePageUrl = releaseUrl
            )
            return
        }

        activeJob?.cancel()
        if (activeDownloadId > 0L) {
            runCatching { dm.remove(activeDownloadId) }
            activeDownloadId = -1L
        }

        _updateState.value = AppUpdateUiState.Downloading(availability, progressPercent = 0)
        activeJob = scope.launch {
            try {
                val downloadsDir = appContext.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
                    ?: throw IllegalStateException("External downloads directory unavailable")
                downloadsDir.mkdirs()

                // Remove older update APKs to avoid stale files
                downloadsDir.listFiles()?.forEach { old ->
                    if (old.isFile && old.name.startsWith(UPDATE_APK_PREFIX) && old.name.endsWith(".apk")) {
                        runCatching { old.delete() }
                    }
                }

                val safeTag = availability.versionTag.replace(Regex("[^a-zA-Z0-9._-]"), "_")
                val targetFileName = "$UPDATE_APK_PREFIX$variantLabel-$safeTag.apk"
                val expectedFile = File(downloadsDir, targetFileName)

                val request = DownloadManager.Request(Uri.parse(apkUrl))
                    .setTitle("Graphene-0 ${availability.versionTag}")
                    .setDescription("Downloading $variantLabel APK update")
                    .setMimeType("application/vnd.android.package-archive")
                    .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                    .setAllowedOverMetered(true)
                    .setAllowedOverRoaming(true)
                    .addRequestHeader("User-Agent", NetworkConfig.USER_AGENT)
                    .setDestinationInExternalFilesDir(
                        appContext,
                        Environment.DIRECTORY_DOWNLOADS,
                        targetFileName
                    )

                val downloadId = dm.enqueue(request)
                activeDownloadId = downloadId

                var completedFilePath: String? = null
                while (isActive) {
                    val query = DownloadManager.Query().setFilterById(downloadId)
                    var status = -1
                    var downloadedBytes = 0L
                    var totalBytes = -1L
                    var reason = 0
                    var localUriStr = ""

                    dm.query(query)?.use { cursor ->
                        if (cursor.moveToFirst()) {
                            val statusIdx = cursor.getColumnIndex(DownloadManager.COLUMN_STATUS)
                            val bytesIdx = cursor.getColumnIndex(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)
                            val totalIdx = cursor.getColumnIndex(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)
                            val reasonIdx = cursor.getColumnIndex(DownloadManager.COLUMN_REASON)
                            val localUriIdx = cursor.getColumnIndex(DownloadManager.COLUMN_LOCAL_URI)

                            if (statusIdx >= 0) status = cursor.getInt(statusIdx)
                            if (bytesIdx >= 0) downloadedBytes = cursor.getLong(bytesIdx)
                            if (totalIdx >= 0) totalBytes = cursor.getLong(totalIdx)
                            if (reasonIdx >= 0) reason = cursor.getInt(reasonIdx)
                            if (localUriIdx >= 0) localUriStr = cursor.getString(localUriIdx).orEmpty()
                        }
                    }

                    when (status) {
                        DownloadManager.STATUS_SUCCESSFUL -> {
                            val resolvedFile = when {
                                expectedFile.exists() && expectedFile.length() > 0L -> expectedFile
                                localUriStr.startsWith("file://") -> {
                                    Uri.parse(localUriStr).path?.let { File(it) }
                                        ?.takeIf { it.exists() && it.length() > 0L }
                                }
                                else -> null
                            }
                            if (resolvedFile == null) {
                                throw IllegalStateException("Downloaded APK file could not be accessed.")
                            }
                            completedFilePath = resolvedFile.absolutePath
                            break
                        }

                        DownloadManager.STATUS_FAILED -> {
                            throw IllegalStateException(
                                "APK download failed (DownloadManager error $reason)."
                            )
                        }

                        DownloadManager.STATUS_RUNNING,
                        DownloadManager.STATUS_PENDING,
                        DownloadManager.STATUS_PAUSED -> {
                            val pct = if (totalBytes > 0L) {
                                ((downloadedBytes * 100L) / totalBytes).toInt().coerceIn(0, 99)
                            } else {
                                0
                            }
                            _updateState.value = AppUpdateUiState.Downloading(availability, pct)
                        }

                        else -> {
                            // Download removed externally
                            throw IllegalStateException("APK download was cancelled.")
                        }
                    }

                    delay(350L)
                }

                val apkPath = completedFilePath ?: return@launch
                activeDownloadId = -1L
                _updateState.value = AppUpdateUiState.ReadyToInstall(
                    availability = availability,
                    filePath = apkPath
                )
                launchApkInstaller(apkPath, releaseUrl)
            } catch (c: CancellationException) {
                throw c
            } catch (t: Throwable) {
                activeDownloadId = -1L
                _updateState.value = AppUpdateUiState.Error(
                    message = t.message?.takeIf { it.isNotBlank() }
                        ?: "APK download failed. Open GitHub releases to download manually.",
                    releasePageUrl = releaseUrl
                )
            }
        }
    }

    override fun launchApkInstaller(filePath: String, fallbackReleasePageUrl: String) {
        val releaseUrl = fallbackReleasePageUrl.ifBlank { PublicRepoUpdateChecker.GRAPHENE_RELEASES_URL }
        val apkFile = File(filePath)
        if (!apkFile.exists() || !apkFile.isFile) {
            _updateState.value = AppUpdateUiState.Error(
                message = "Downloaded APK file not found; download again or open GitHub releases.",
                releasePageUrl = releaseUrl
            )
            return
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !appContext.packageManager.canRequestPackageInstalls()
        ) {
            val permIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${appContext.packageName}")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching {
                appContext.startActivity(permIntent)
                PlatformStorage.showToast("Allow app installs for Graphene-0, then tap Install APK.")
            }.onFailure { err ->
                _updateState.value = AppUpdateUiState.Error(
                    message = err.message ?: "Unable to open install permission settings. Open GitHub releases instead.",
                    releasePageUrl = releaseUrl
                )
            }
            return
        }

        runCatching {
            val authority = "${appContext.packageName}.fileprovider"
            val contentUri = FileProvider.getUriForFile(appContext, authority, apkFile)
            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(contentUri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            appContext.startActivity(installIntent)
        }.onFailure { primaryErr ->
            runCatching {
                val authority = "${appContext.packageName}.fileprovider"
                val contentUri = FileProvider.getUriForFile(appContext, authority, apkFile)
                @Suppress("DEPRECATION")
                val fallbackIntent = Intent(Intent.ACTION_INSTALL_PACKAGE).apply {
                    data = contentUri
                    putExtra(Intent.EXTRA_NOT_UNKNOWN_SOURCE, true)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                appContext.startActivity(fallbackIntent)
            }.onFailure { fallbackErr ->
                _updateState.value = AppUpdateUiState.Error(
                    message = fallbackErr.message
                        ?: primaryErr.message
                        ?: "Unable to launch package installer. Open GitHub releases instead.",
                    releasePageUrl = releaseUrl
                )
            }
        }
    }

    override fun openReleasePage(url: String) {
        val target = url.trim()
            .takeIf { it.startsWith("https://", true) || it.startsWith("http://", true) }
            ?: PublicRepoUpdateChecker.GRAPHENE_RELEASES_URL
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(target)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            appContext.startActivity(intent)
        }.onFailure {
            PlatformStorage.showToast("Unable to open browser for release page.")
        }
    }

    override fun dismissPromptForVersion(versionTag: String) {
        _dismissedVersionTag.value = versionTag
    }

    override fun resetState() {
        activeJob?.cancel()
        if (activeDownloadId > 0L) {
            val dm = appContext.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager
            runCatching { dm?.remove(activeDownloadId) }
            activeDownloadId = -1L
        }
        _updateState.value = AppUpdateUiState.Idle
    }

    private fun fetchCustomManifestAsAvailability(url: String): UpdateAvailability? {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", NetworkConfig.USER_AGENT)
            .header("Accept", "application/json")
            .build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IllegalStateException("Manifest request failed (HTTP ${resp.code})")
            }
            val raw = resp.body?.string().orEmpty().trim()
            if (raw.isEmpty()) {
                throw IllegalStateException("Manifest response was empty")
            }
            val root = json.parseToJsonElement(raw) as? JsonObject
                ?: throw IllegalStateException("Manifest must be a JSON object")

            val versionCode = (root["versionCode"] as? JsonPrimitive)?.intOrNull
                ?: (root["latestVersionCode"] as? JsonPrimitive)?.intOrNull
                ?: throw IllegalStateException("Manifest missing integer versionCode")
            val versionName = (root["versionName"] as? JsonPrimitive)?.contentOrNull?.trim()
                ?.takeIf { it.isNotEmpty() }
                ?: versionCode.toString()
            val apkUrl = (root["apkUrl"] as? JsonPrimitive)?.contentOrNull?.trim()
                ?.takeIf { it.startsWith("https://", true) || it.startsWith("http://", true) }
                ?: throw IllegalStateException("Manifest missing valid apkUrl")
            val changelog = (root["changelog"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()

            if (versionCode <= installedVersionCode) return null
            return UpdateAvailability(
                versionTag = if (versionName.startsWith("v", true)) versionName else "v$versionName",
                notes = changelog.ifBlank { "Update v$versionName (build $versionCode) available." },
                apkDownloadUrl = apkUrl,
                releasePageUrl = PublicRepoUpdateChecker.GRAPHENE_RELEASES_URL
            )
        }
    }

    internal fun isNewerRelease(
        remoteTag: String,
        currentVersionName: String,
        currentVersionCode: Int
    ): Boolean {
        val remoteParts = parseSemverParts(remoteTag)
        val localParts = parseSemverParts(currentVersionName)
        if (remoteParts.isNotEmpty() && localParts.isNotEmpty()) {
            val maxLen = maxOf(remoteParts.size, localParts.size)
            for (i in 0 until maxLen) {
                val r = remoteParts.getOrElse(i) { 0 }
                val l = localParts.getOrElse(i) { 0 }
                if (r > l) return true
                if (r < l) return false
            }
            val remoteBuild = parseOptionalBuildCode(remoteTag)
            if (remoteBuild != null && remoteBuild > currentVersionCode) return true
            return false
        }
        val cleanRemote = remoteTag.trim().removePrefix("v").removePrefix("V")
        val cleanLocal = currentVersionName.trim().removePrefix("v").removePrefix("V")
        return cleanRemote.isNotBlank() &&
            !cleanRemote.equals("latest", ignoreCase = true) &&
            !cleanRemote.equals(cleanLocal, ignoreCase = true)
    }

    private fun parseSemverParts(raw: String): List<Int> {
        val core = raw.trim()
            .removePrefix("v")
            .removePrefix("V")
            .substringBefore('+')
            .substringBefore('-')
            .trim()
        val match = Regex("""\d+(?:\.\d+)*""").find(core) ?: return emptyList()
        return match.value.split('.').mapNotNull { it.toIntOrNull() }
    }

    private fun parseOptionalBuildCode(raw: String): Int? {
        val plusPart = raw.substringAfter('+', "").trim()
        return plusPart.takeWhile { it.isDigit() }.toIntOrNull()
    }
}
