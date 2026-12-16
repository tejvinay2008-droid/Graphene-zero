package com.echo.musicplayer.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.echo.musicplayer.settings.AutoBackupInterval

@Composable
actual fun rememberBackupUiBridge(
    onStatusResult: (BackupActionResult) -> Unit
): BackupUiBridge = remember {
    object : BackupUiBridge {
        override fun pickBackupFolder() {
            onStatusResult(BackupActionResult(false, "Folder backup requires Android storage access."))
        }

        override fun exportManualBackup() {
            onStatusResult(BackupActionResult(false, "Manual export is supported on Android."))
        }

        override fun importManualBackup() {
            onStatusResult(BackupActionResult(false, "Manual import is supported on Android."))
        }

        override fun requestEnableAutoSave(interval: AutoBackupInterval?) {
            onStatusResult(BackupActionResult(false, "Scheduled auto-save is supported on Android."))
        }

        override fun disableAutoSave() {}

        override fun selectAutoSaveInterval(interval: AutoBackupInterval) {}
    }
}

actual fun formatBackupTimestamp(timestampMs: Long): String =
    if (timestampMs <= 0L) "Never" else "$timestampMs"
