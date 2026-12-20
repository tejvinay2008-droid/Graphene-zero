package com.echo.musicplayer.music.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.echo.musicplayer.BuildConfig
import com.echo.musicplayer.core.DispatcherProvider
import com.echo.musicplayer.music.domain.AppUpdateBridge
import com.echo.musicplayer.music.domain.AppUpdateManifest
import com.echo.musicplayer.music.domain.AppUpdateUiState
import com.echo.musicplayer.network.NetworkConfig
import com.echo.musicplayer.platform.PlatformStorage
import com.echo.musicplayer.settings.EchoPreferencesManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest

/**
 * Lightweight self-contained app update checker, APK downloader, SHA-256 verifier,
 * and Android package installer launcher via scoped [FileProvider].
 */
class AndroidAppUpdateManager(
    context: Context,
    private val httpClient: OkHttpClient,
    private val dispatchers: DispatcherProvider
) : AppUpdateBridge {

    companion object {
        private const val UPDATES_SUBDIR = "updates"
        private val HEX_REGEX = Regex("^[a-fA-F0-9]{64}$")
    }

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + dispatchers.io)
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private var activeJob: Job? = null

    private val _updateState = MutableStateFlow<AppUpdateUiState>(AppUpdateUiState.Idle)
    override val updateState: StateFlow<AppUpdateUiState> = _updateState.asStateFlow()

    override val installedVersionCode: Int by lazy { readInstalledVersion().first }
    override val installedVersionName: String by lazy { readInstalledVersion().second }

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

    override fun checkForUpdates(overrideManifestUrl: String?) {
        val candidateUrl = (overrideManifestUrl ?: EchoPreferencesManager.instance.updateManifestUrl.value)
            .trim()
            .ifBlank { NetworkConfig.UPDATE_MANIFEST_URL.trim() }

        if (candidateUrl.isBlank()) {
            _updateState.value = AppUpdateUiState.Error(
                "Configure an update manifest URL (https://.../update.json) before checking for updates."
            )
            return
        }
        if (!candidateUrl.startsWith("https://", ignoreCase = true) &&
            !candidateUrl.startsWith("http://", ignoreCase = true)
        ) {
            _updateState.value = AppUpdateUiState.Error(
                "Update manifest URL must start with https:// or http://"
            )
            return
        }

        activeJob?.cancel()
        _updateState.value = AppUpdateUiState.Checking
        activeJob = scope.launch {
            try {
                val manifest = fetchAndParseManifest(candidateUrl)
                if (manifest.versionCode > installedVersionCode) {
                    _updateState.value = AppUpdateUiState.UpdateAvailable(
                        manifest = manifest,
                        installedVersionCode = installedVersionCode,
                        installedVersionName = installedVersionName
                    )
                } else {
                    _updateState.value = AppUpdateUiState.UpToDate(
                        installedVersionCode = installedVersionCode,
                        installedVersionName = installedVersionName
                    )
                }
            } catch (c: CancellationException) {
                throw c
            } catch (t: Throwable) {
                _updateState.value = AppUpdateUiState.Error(
                    t.message?.takeIf { it.isNotBlank() } ?: "Unable to check for updates"
                )
            }
        }
    }

    override fun downloadAndInstallUpdate(manifest: AppUpdateManifest) {
        if (!manifest.apkUrl.startsWith("https://", ignoreCase = true) &&
            !manifest.apkUrl.startsWith("http://", ignoreCase = true)
        ) {
            _updateState.value = AppUpdateUiState.Error("Invalid APK download URL in manifest")
            return
        }

        activeJob?.cancel()
        _updateState.value = AppUpdateUiState.Downloading(manifest, progressPercent = 0)
        activeJob = scope.launch {
            try {
                val updatesDir = File(appContext.cacheDir, UPDATES_SUBDIR).apply { mkdirs() }
                // Clean old cached APKs to avoid unbounded cache growth
                updatesDir.listFiles()?.forEach { old ->
                    if (old.isFile && old.name.endsWith(".apk", ignoreCase = true)) {
                        runCatching { old.delete() }
                    }
                }
                val apkFile = File(updatesDir, "graphene-zero-v${manifest.versionCode}.apk")
                val computedSha256 = downloadApkWithSha256(manifest, apkFile)

                val expectedSha = manifest.sha256.trim().lowercase()
                val shaVerified = if (expectedSha.isNotEmpty()) {
                    if (!HEX_REGEX.matches(expectedSha) || computedSha256 != expectedSha) {
                        runCatching { apkFile.delete() }
                        _updateState.value = AppUpdateUiState.Error(
                            "Downloaded APK failed SHA-256 checksum verification."
                        )
                        return@launch
                    }
                    true
                } else {
                    false
                }

                _updateState.value = AppUpdateUiState.ReadyToInstall(
                    manifest = manifest,
                    filePath = apkFile.absolutePath,
                    sha256Verified = shaVerified
                )
                launchApkInstaller(apkFile.absolutePath)
            } catch (c: CancellationException) {
                throw c
            } catch (t: Throwable) {
                _updateState.value = AppUpdateUiState.Error(
                    t.message?.takeIf { it.isNotBlank() } ?: "APK download failed"
                )
            }
        }
    }

    override fun launchApkInstaller(filePath: String) {
        val apkFile = File(filePath)
        if (!apkFile.exists() || !apkFile.isFile) {
            _updateState.value = AppUpdateUiState.Error("Downloaded APK file not found; download again.")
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
                PlatformStorage.showToast("Allow app installs for Graphene Zero, then tap Install APK.")
            }.onFailure { err ->
                _updateState.value = AppUpdateUiState.Error(
                    err.message ?: "Unable to open install permission settings."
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
                    fallbackErr.message ?: primaryErr.message ?: "Unable to launch package installer"
                )
            }
        }
    }

    override fun resetState() {
        activeJob?.cancel()
        _updateState.value = AppUpdateUiState.Idle
    }

    private fun fetchAndParseManifest(url: String): AppUpdateManifest {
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
            val mandatory = (root["mandatory"] as? JsonPrimitive)?.booleanOrNull ?: false
            val apkUrl = (root["apkUrl"] as? JsonPrimitive)?.contentOrNull?.trim()
                ?.takeIf { it.startsWith("https://", true) || it.startsWith("http://", true) }
                ?: throw IllegalStateException("Manifest missing valid apkUrl")
            val sha256 = (root["sha256"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
            val changelog = (root["changelog"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()

            return AppUpdateManifest(
                versionCode = versionCode,
                versionName = versionName,
                mandatory = mandatory,
                apkUrl = apkUrl,
                sha256 = sha256,
                changelog = changelog
            )
        }
    }

    private fun downloadApkWithSha256(manifest: AppUpdateManifest, targetFile: File): String {
        val req = Request.Builder()
            .url(manifest.apkUrl)
            .header("User-Agent", NetworkConfig.USER_AGENT)
            .build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IllegalStateException("APK download failed (HTTP ${resp.code})")
            }
            val body = resp.body ?: throw IllegalStateException("APK response body was empty")
            val totalBytes = body.contentLength()
            val digest = MessageDigest.getInstance("SHA-256")
            var downloaded = 0L
            var lastReportedPct = -1

            body.byteStream().use { input ->
                FileOutputStream(targetFile).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        digest.update(buffer, 0, read)
                        downloaded += read
                        if (totalBytes > 0L) {
                            val pct = ((downloaded * 100L) / totalBytes).toInt().coerceIn(0, 100)
                            if (pct != lastReportedPct && (pct - lastReportedPct >= 2 || pct == 100)) {
                                lastReportedPct = pct
                                _updateState.value = AppUpdateUiState.Downloading(manifest, pct)
                            }
                        }
                    }
                    output.flush()
                }
            }
            return digest.digest().joinToString("") { "%02x".format(it) }
        }
    }
}
