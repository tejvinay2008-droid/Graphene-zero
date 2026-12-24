package com.echo.musicplayer.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.echo.musicplayer.settings.AutoBackupInterval
import com.echo.musicplayer.settings.EchoPreferencesManager
import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSDate
import platform.Foundation.NSDateFormatter
import platform.Foundation.NSFileManager
import platform.Foundation.NSLocale
import platform.Foundation.dateWithTimeIntervalSince1970
import platform.Foundation.writeToFile

@OptIn(ExperimentalForeignApi::class)
@Composable
actual fun rememberBackupUiBridge(
    onStatusResult: (BackupActionResult) -> Unit
): BackupUiBridge = remember {
    object : BackupUiBridge {
        private fun backupDir(): String =
            IosFilePaths.ensureDirectory("${IosFilePaths.documentsRootDir()}/backups")

        override fun pickBackupFolder() {
            val dir = backupDir()
            EchoPreferencesManager.instance.setBackupFolder(dir, "Files / GrapheneZero / backups")
            onStatusResult(
                BackupActionResult(
                    success = true,
                    message = "Backup folder configured in iOS app Documents."
                )
            )
        }

        override fun exportManualBackup() {
            val path = "${backupDir()}/graphene_zero_backup.json"
            val payload = "{\"app\":\"Graphene Zero\",\"exportedAtMs\":${currentTimeMillis()}}"
            val wrote = payload.encodeToByteArray().toNSData().writeToFile(path, atomically = true)
            val now = currentTimeMillis()
            if (wrote) {
                EchoPreferencesManager.instance.setLastBackupTimestampMs(now)
            }
            onStatusResult(
                BackupActionResult(
                    success = wrote,
                    message = if (wrote) "Saved backup to Documents/GrapheneZero/backups." else "Failed to write iOS backup.",
                    timestampMs = if (wrote) now else 0L
                )
            )
        }

        override fun importManualBackup() {
            val path = "${backupDir()}/graphene_zero_backup.json"
            val exists = NSFileManager.defaultManager.fileExistsAtPath(path)
            onStatusResult(
                BackupActionResult(
                    success = exists,
                    message = if (exists) "Found iOS backup snapshot in Documents." else "No iOS backup snapshot found."
                )
            )
        }

        override fun requestEnableAutoSave(interval: AutoBackupInterval?) {
            val prefs = EchoPreferencesManager.instance
            if (interval != null) {
                prefs.setAutoBackupInterval(interval)
            }
            val dir = backupDir()
            prefs.setBackupFolder(dir, "Files / GrapheneZero / backups")
            prefs.setAutoBackupEnabled(true)
            onStatusResult(
                BackupActionResult(
                    success = true,
                    message = "Auto-Save preferences enabled for iOS Documents storage."
                )
            )
        }

        override fun disableAutoSave() {
            EchoPreferencesManager.instance.setAutoBackupEnabled(false)
        }

        override fun selectAutoSaveInterval(interval: AutoBackupInterval) {
            EchoPreferencesManager.instance.setAutoBackupInterval(interval)
        }
    }
}

actual fun formatBackupTimestamp(timestampMs: Long): String {
    if (timestampMs <= 0L) return "Never"
    return runCatching {
        val formatter = NSDateFormatter().apply {
            dateFormat = "MMM d, yyyy h:mm a"
            locale = NSLocale("en_US_POSIX")
        }
        formatter.stringFromDate(NSDate.dateWithTimeIntervalSince1970(timestampMs / 1000.0))
    }.getOrDefault("Never")
}
