package com.echo.musicplayer.platform

import androidx.compose.runtime.Composable
import com.echo.musicplayer.settings.AutoBackupInterval

data class BackupActionResult(
    val success: Boolean,
    val message: String,
    val timestampMs: Long = 0L
)

interface BackupUiBridge {
    fun pickBackupFolder()
    fun exportManualBackup()
    fun importManualBackup()
    fun requestEnableAutoSave(interval: AutoBackupInterval? = null)
    fun disableAutoSave()
    fun selectAutoSaveInterval(interval: AutoBackupInterval)
}

/**
 * Multiplatform Settings bridge wrapping Android SAF (`OpenDocumentTree` / `OpenDocument`)
 * and WorkManager periodic auto-save scheduling.
 */
@Composable
expect fun rememberBackupUiBridge(
    onStatusResult: (BackupActionResult) -> Unit
): BackupUiBridge

expect fun formatBackupTimestamp(timestampMs: Long): String
