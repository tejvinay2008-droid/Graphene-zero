package com.echo.musicplayer.platform

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultLauncher
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.documentfile.provider.DocumentFile
import com.echo.musicplayer.di.GrapheneServices
import com.echo.musicplayer.music.backup.AutoBackupWorker
import com.echo.musicplayer.music.backup.GrapheneDataBackupManager
import com.echo.musicplayer.settings.AutoBackupInterval
import com.echo.musicplayer.settings.EchoPreferencesManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.lang.ref.WeakReference
import java.text.DateFormat
import java.util.Date

/**
 * Activity-scoped coordinator for SAF backup folder (`OpenDocumentTree`) and backup JSON import
 * (`OpenDocument`) launchers so state persists cleanly across Pager disposal or Activity stops.
 */
object PlatformDataBackupHost {
    private var activityRef: WeakReference<ComponentActivity>? = null
    private var treeLauncher: ActivityResultLauncher<Uri?>? = null
    private var importLauncher: ActivityResultLauncher<Array<String>>? = null
    private var statusCallback: ((BackupActionResult) -> Unit)? = null
    private val hostScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    @Volatile
    private var pendingAutoSaveEnable: Boolean = false

    @Volatile
    private var pendingIntervalAfterPick: AutoBackupInterval? = null

    @Volatile
    private var pendingManualExport: Boolean = false

    fun register(
        activity: ComponentActivity,
        openDocumentTreeLauncher: ActivityResultLauncher<Uri?>,
        openDocumentLauncher: ActivityResultLauncher<Array<String>>
    ) {
        activityRef = WeakReference(activity)
        treeLauncher = openDocumentTreeLauncher
        importLauncher = openDocumentLauncher
    }

    fun unregister() {
        activityRef = null
        treeLauncher = null
        importLauncher = null
        statusCallback = null
    }

    fun setStatusCallback(callback: ((BackupActionResult) -> Unit)?) {
        statusCallback = callback
    }

    private fun deliverResult(result: BackupActionResult) {
        statusCallback?.invoke(result)
    }

    fun launchFolderPicker(
        forAutoSaveEnable: Boolean = false,
        intervalAfterPick: AutoBackupInterval? = null,
        forManualExport: Boolean = false,
        fallbackContext: Context? = null
    ) {
        pendingAutoSaveEnable = forAutoSaveEnable
        pendingIntervalAfterPick = intervalAfterPick
        pendingManualExport = forManualExport
        val launcher = treeLauncher
        if (launcher == null) {
            pendingAutoSaveEnable = false
            pendingIntervalAfterPick = null
            pendingManualExport = false
            deliverResult(BackupActionResult(false, "Backup folder picker is not ready yet."))
            return
        }
        val prefs = EchoPreferencesManager.instance
        val initial = prefs.backupFolderTreeUri.value
            .takeIf { it.isNotBlank() && !forAutoSaveEnable }
            ?.let { runCatching { Uri.parse(it) }.getOrNull() }
        runCatching { launcher.launch(initial) }.onFailure { err ->
            pendingAutoSaveEnable = false
            pendingIntervalAfterPick = null
            pendingManualExport = false
            val msg = err.message ?: "Unable to open folder picker"
            PlatformStorage.showToast(msg)
            deliverResult(BackupActionResult(false, msg))
        }
    }

    fun launchImportPicker() {
        val launcher = importLauncher
        if (launcher == null) {
            deliverResult(BackupActionResult(false, "Import file picker is not ready yet."))
            return
        }
        runCatching {
            launcher.launch(arrayOf("application/json", "text/plain", "application/octet-stream"))
        }.onFailure { err ->
            val msg = err.message ?: "Unable to open file picker"
            PlatformStorage.showToast(msg)
            deliverResult(BackupActionResult(false, msg))
        }
    }

    fun handleTreeUri(uri: Uri?) {
        val appContext = activityRef?.get()?.applicationContext
        val enableAuto = pendingAutoSaveEnable
        val nextInterval = pendingIntervalAfterPick ?: EchoPreferencesManager.instance.autoBackupInterval.value
        val doManualExport = pendingManualExport
        pendingAutoSaveEnable = false
        pendingIntervalAfterPick = null
        pendingManualExport = false

        if (uri == null || appContext == null) {
            deliverResult(BackupActionResult(true, ""))
            return
        }

        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        runCatching {
            appContext.contentResolver.takePersistableUriPermission(uri, flags)
        }

        val hasPersistedGrant = appContext.contentResolver.persistedUriPermissions.any { perm ->
            perm.uri == uri && perm.isWritePermission
        }
        val doc = runCatching { DocumentFile.fromTreeUri(appContext, uri) }.getOrNull()
        val isWritableDir = doc != null && doc.exists() && doc.isDirectory && (doc.canWrite() || hasPersistedGrant)
        if (!isWritableDir) {
            runCatching { appContext.contentResolver.releasePersistableUriPermission(uri, flags) }
            val msg = "Selected folder is read-only or unavailable. Please choose a writable folder."
            PlatformStorage.showToast(msg)
            deliverResult(BackupActionResult(success = false, message = msg))
            return
        }

        val prefs = EchoPreferencesManager.instance
        val prevUri = prefs.backupFolderTreeUri.value
        val label = GrapheneDataBackupManager.formatTreeDisplayLabel(appContext, uri)
        if (prevUri.isNotBlank() && prevUri != uri.toString()) {
            GrapheneDataBackupManager.releaseFolderPermission(appContext, prevUri)
        }
        prefs.setBackupFolder(uri.toString(), label)

        when {
            enableAuto -> {
                prefs.setAutoBackupInterval(nextInterval)
                if (prefs.setAutoBackupEnabled(true)) {
                    scheduleWorker(appContext, nextInterval)
                    val msg = "Auto-Save enabled (${nextInterval.label}) in $label"
                    PlatformStorage.showToast(msg)
                    deliverResult(BackupActionResult(success = true, message = msg))
                    hostScope.launch {
                        val immediate = GrapheneServices.autoSaveBridge?.runAutoSaveNow()
                            ?: GrapheneDataBackupManager.exportAutoSaveBackup(appContext)
                        if (immediate.success) {
                            deliverResult(
                                BackupActionResult(
                                    success = true,
                                    message = "Auto-Save active (${nextInterval.label}) • Saved snapshot",
                                    timestampMs = immediate.timestampMs
                                )
                            )
                        }
                    }
                } else {
                    deliverResult(BackupActionResult(false, "Unable to enable Auto-Save for selected folder."))
                }
            }
            doManualExport -> {
                hostScope.launch {
                    val res = GrapheneDataBackupManager.exportManualBackup(appContext)
                    PlatformStorage.showToast(res.message)
                    deliverResult(res)
                }
            }
            else -> {
                val msg = "Backup folder saved: $label"
                PlatformStorage.showToast(msg)
                deliverResult(BackupActionResult(success = true, message = msg))
            }
        }
    }

    fun handleImportUri(uri: Uri?) {
        val appContext = activityRef?.get()?.applicationContext
        if (uri == null || appContext == null) {
            deliverResult(BackupActionResult(true, ""))
            return
        }
        hostScope.launch {
            val res = GrapheneDataBackupManager.importBackupFromUri(appContext, uri)
            PlatformStorage.showToast(res.message)
            deliverResult(res)
        }
    }

    private fun scheduleWorker(context: Context, interval: AutoBackupInterval) {
        val bridge = GrapheneServices.autoSaveBridge
        if (bridge != null) {
            bridge.scheduleAutoSave(interval)
        } else {
            AutoBackupWorker.schedule(context, interval)
        }
    }
}

@Composable
actual fun rememberBackupUiBridge(
    onStatusResult: (BackupActionResult) -> Unit
): BackupUiBridge {
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    val prefs = remember { EchoPreferencesManager.instance }
    val latestCallback = rememberUpdatedState(onStatusResult)

    DisposableEffect(Unit) {
        PlatformDataBackupHost.setStatusCallback { result ->
            latestCallback.value(result)
        }
        onDispose {
            PlatformDataBackupHost.setStatusCallback(null)
        }
    }

    return remember(context) {
        object : BackupUiBridge {
            private fun hasValidFolder(): Boolean =
                GrapheneServices.autoSaveBridge?.hasValidBackupFolder()
                    ?: GrapheneDataBackupManager.hasValidWritableBackupFolder(context)

            private fun scheduleAutoSave(interval: AutoBackupInterval) {
                val bridge = GrapheneServices.autoSaveBridge
                if (bridge != null) {
                    bridge.scheduleAutoSave(interval)
                } else {
                    AutoBackupWorker.schedule(context, interval)
                }
            }

            private fun cancelAutoSave() {
                val bridge = GrapheneServices.autoSaveBridge
                if (bridge != null) {
                    bridge.cancelAutoSave()
                } else {
                    AutoBackupWorker.cancel(context)
                }
            }

            override fun pickBackupFolder() {
                PlatformDataBackupHost.launchFolderPicker(
                    forAutoSaveEnable = false,
                    forManualExport = false,
                    fallbackContext = context
                )
            }

            override fun exportManualBackup() {
                if (!hasValidFolder()) {
                    latestCallback.value(
                        BackupActionResult(
                            success = true,
                            message = "Choose a backup folder to export graphene_zero_backup.json"
                        )
                    )
                    PlatformDataBackupHost.launchFolderPicker(
                        forAutoSaveEnable = false,
                        forManualExport = true,
                        fallbackContext = context
                    )
                    return
                }
                scope.launch {
                    val res = GrapheneDataBackupManager.exportManualBackup(context)
                    PlatformStorage.showToast(res.message)
                    latestCallback.value(res)
                }
            }

            override fun importManualBackup() {
                PlatformDataBackupHost.launchImportPicker()
            }

            override fun requestEnableAutoSave(interval: AutoBackupInterval?) {
                val targetInterval = interval ?: prefs.autoBackupInterval.value
                if (!hasValidFolder()) {
                    latestCallback.value(
                        BackupActionResult(
                            success = true,
                            message = "Select a Drive or storage folder to enable Auto-Save"
                        )
                    )
                    PlatformDataBackupHost.launchFolderPicker(
                        forAutoSaveEnable = true,
                        intervalAfterPick = targetInterval,
                        forManualExport = false,
                        fallbackContext = context
                    )
                    return
                }
                prefs.setAutoBackupInterval(targetInterval)
                if (prefs.setAutoBackupEnabled(true)) {
                    scheduleAutoSave(targetInterval)
                    val msg = "Auto-Save scheduled every ${targetInterval.label}"
                    PlatformStorage.showToast(msg)
                    latestCallback.value(BackupActionResult(success = true, message = msg))
                    if (prefs.lastBackupTimestampMs.value == 0L) {
                        scope.launch {
                            val immediate = GrapheneServices.autoSaveBridge?.runAutoSaveNow()
                                ?: GrapheneDataBackupManager.exportAutoSaveBackup(context)
                            if (immediate.success) {
                                latestCallback.value(
                                    BackupActionResult(
                                        success = true,
                                        message = "Auto-Save active (${targetInterval.label}) • Saved snapshot",
                                        timestampMs = immediate.timestampMs
                                    )
                                )
                            }
                        }
                    }
                } else {
                    latestCallback.value(
                        BackupActionResult(false, "Choose a writable backup folder first.")
                    )
                }
            }

            override fun disableAutoSave() {
                prefs.setAutoBackupEnabled(false)
                cancelAutoSave()
                val msg = "Scheduled Auto-Save turned off"
                PlatformStorage.showToast(msg)
                latestCallback.value(BackupActionResult(true, msg))
            }

            override fun selectAutoSaveInterval(interval: AutoBackupInterval) {
                if (!hasValidFolder()) {
                    requestEnableAutoSave(interval)
                    return
                }
                prefs.setAutoBackupInterval(interval)
                if (prefs.autoBackupEnabled.value) {
                    scheduleAutoSave(interval)
                    val msg = "Auto-Save interval updated to ${interval.label}"
                    PlatformStorage.showToast(msg)
                    latestCallback.value(BackupActionResult(success = true, message = msg))
                } else {
                    if (prefs.setAutoBackupEnabled(true)) {
                        scheduleAutoSave(interval)
                        val msg = "Auto-Save enabled (${interval.label})"
                        PlatformStorage.showToast(msg)
                        latestCallback.value(BackupActionResult(success = true, message = msg))
                    }
                }
            }
        }
    }
}

actual fun formatBackupTimestamp(timestampMs: Long): String {
    if (timestampMs <= 0L) return "Never"
    return runCatching {
        DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(timestampMs))
    }.getOrDefault("Recently")
}
