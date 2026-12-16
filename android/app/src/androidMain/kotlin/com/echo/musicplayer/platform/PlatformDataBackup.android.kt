package com.echo.musicplayer.platform

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.documentfile.provider.DocumentFile
import com.echo.musicplayer.music.backup.AutoBackupWorker
import com.echo.musicplayer.music.backup.GrapheneDataBackupManager
import com.echo.musicplayer.settings.AutoBackupInterval
import com.echo.musicplayer.settings.EchoPreferencesManager
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

@Composable
actual fun rememberBackupUiBridge(
    onStatusResult: (BackupActionResult) -> Unit
): BackupUiBridge {
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    val prefs = remember { EchoPreferencesManager.instance }
    val latestCallback by rememberUpdatedState(onStatusResult)

    var pendingAutoSaveEnable by remember { mutableStateOf(false) }
    var pendingIntervalAfterPick by remember { mutableStateOf<AutoBackupInterval?>(null) }
    var pendingManualExport by remember { mutableStateOf(false) }

    val treeLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri == null) {
            val wasCancelledExport = pendingManualExport
            pendingAutoSaveEnable = false
            pendingIntervalAfterPick = null
            pendingManualExport = false
            if (wasCancelledExport) {
                latestCallback(BackupActionResult(true, ""))
            }
            return@rememberLauncherForActivityResult
        }

        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        runCatching {
            context.contentResolver.takePersistableUriPermission(uri, flags)
        }

        val doc = runCatching { DocumentFile.fromTreeUri(context, uri) }.getOrNull()
        if (doc == null || !doc.exists() || !doc.isDirectory || !doc.canWrite()) {
            runCatching { context.contentResolver.releasePersistableUriPermission(uri, flags) }
            pendingAutoSaveEnable = false
            pendingIntervalAfterPick = null
            pendingManualExport = false
            latestCallback(
                BackupActionResult(
                    success = false,
                    message = "Selected folder is read-only or unavailable. Please choose a writable folder."
                )
            )
            return@rememberLauncherForActivityResult
        }

        val prevUri = prefs.backupFolderTreeUri.value
        val label = GrapheneDataBackupManager.formatTreeDisplayLabel(context, uri)
        if (prevUri.isNotBlank() && prevUri != uri.toString()) {
            GrapheneDataBackupManager.releaseFolderPermission(context, prevUri)
        }
        prefs.setBackupFolder(uri.toString(), label)

        val enableAuto = pendingAutoSaveEnable
        val nextInterval = pendingIntervalAfterPick ?: prefs.autoBackupInterval.value
        val doManualExport = pendingManualExport
        pendingAutoSaveEnable = false
        pendingIntervalAfterPick = null
        pendingManualExport = false

        if (enableAuto) {
            prefs.setAutoBackupInterval(nextInterval)
            if (prefs.setAutoBackupEnabled(true)) {
                AutoBackupWorker.schedule(context, nextInterval)
            }
            latestCallback(
                BackupActionResult(
                    success = true,
                    message = "Auto-Save enabled (${nextInterval.label}) in $label"
                )
            )
        } else if (doManualExport) {
            scope.launch {
                val res = GrapheneDataBackupManager.exportManualBackup(context)
                latestCallback(res)
            }
        } else {
            latestCallback(
                BackupActionResult(
                    success = true,
                    message = "Backup folder saved: $label"
                )
            )
        }
    }

    val openDocLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) {
            latestCallback(BackupActionResult(true, ""))
            return@rememberLauncherForActivityResult
        }
        scope.launch {
            val res = GrapheneDataBackupManager.importBackupFromUri(context, uri)
            latestCallback(res)
        }
    }

    return remember(treeLauncher, openDocLauncher, context) {
        object : BackupUiBridge {
            override fun pickBackupFolder() {
                pendingAutoSaveEnable = false
                pendingIntervalAfterPick = null
                pendingManualExport = false
                val initial = prefs.backupFolderTreeUri.value
                    .takeIf { it.isNotBlank() }
                    ?.let { runCatching { android.net.Uri.parse(it) }.getOrNull() }
                runCatching { treeLauncher.launch(initial) }.onFailure { err ->
                    latestCallback(BackupActionResult(false, err.message ?: "Unable to open folder picker"))
                }
            }

            override fun exportManualBackup() {
                if (!GrapheneDataBackupManager.hasValidWritableBackupFolder(context)) {
                    pendingManualExport = true
                    pendingAutoSaveEnable = false
                    pendingIntervalAfterPick = null
                    latestCallback(
                        BackupActionResult(
                            success = true,
                            message = "Choose a backup folder to export graphene_zero_backup.json"
                        )
                    )
                    runCatching { treeLauncher.launch(null) }.onFailure { err ->
                        pendingManualExport = false
                        latestCallback(BackupActionResult(false, err.message ?: "Unable to open folder picker"))
                    }
                    return
                }
                scope.launch {
                    val res = GrapheneDataBackupManager.exportManualBackup(context)
                    latestCallback(res)
                }
            }

            override fun importManualBackup() {
                runCatching {
                    openDocLauncher.launch(
                        arrayOf("application/json", "text/plain", "application/octet-stream")
                    )
                }.onFailure { err ->
                    latestCallback(BackupActionResult(false, err.message ?: "Unable to open file picker"))
                }
            }

            override fun requestEnableAutoSave(interval: AutoBackupInterval?) {
                val targetInterval = interval ?: prefs.autoBackupInterval.value
                if (!GrapheneDataBackupManager.hasValidWritableBackupFolder(context)) {
                    pendingAutoSaveEnable = true
                    pendingIntervalAfterPick = targetInterval
                    pendingManualExport = false
                    latestCallback(
                        BackupActionResult(
                            success = true,
                            message = "Select a Drive or storage folder to enable Auto-Save"
                        )
                    )
                    runCatching { treeLauncher.launch(null) }.onFailure { err ->
                        pendingAutoSaveEnable = false
                        pendingIntervalAfterPick = null
                        latestCallback(BackupActionResult(false, err.message ?: "Unable to open folder picker"))
                    }
                    return
                }
                prefs.setAutoBackupInterval(targetInterval)
                if (prefs.setAutoBackupEnabled(true)) {
                    AutoBackupWorker.schedule(context, targetInterval)
                    latestCallback(
                        BackupActionResult(
                            success = true,
                            message = "Auto-Save scheduled every ${targetInterval.label}"
                        )
                    )
                }
            }

            override fun disableAutoSave() {
                prefs.setAutoBackupEnabled(false)
                AutoBackupWorker.cancel(context)
                latestCallback(BackupActionResult(true, "Scheduled Auto-Save turned off"))
            }

            override fun selectAutoSaveInterval(interval: AutoBackupInterval) {
                if (!GrapheneDataBackupManager.hasValidWritableBackupFolder(context)) {
                    requestEnableAutoSave(interval)
                    return
                }
                prefs.setAutoBackupInterval(interval)
                if (prefs.autoBackupEnabled.value) {
                    AutoBackupWorker.schedule(context, interval)
                    latestCallback(
                        BackupActionResult(
                            success = true,
                            message = "Auto-Save interval updated to ${interval.label}"
                        )
                    )
                } else {
                    if (prefs.setAutoBackupEnabled(true)) {
                        AutoBackupWorker.schedule(context, interval)
                        latestCallback(
                            BackupActionResult(
                                success = true,
                                message = "Auto-Save enabled (${interval.label})"
                            )
                        )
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
