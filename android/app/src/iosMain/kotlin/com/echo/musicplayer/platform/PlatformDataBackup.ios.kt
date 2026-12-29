package com.echo.musicplayer.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import com.echo.musicplayer.audiofx.PlatformAudioEffectManager
import com.echo.musicplayer.data.MusicRepository
import com.echo.musicplayer.settings.AutoBackupInterval
import com.echo.musicplayer.settings.EchoPreferencesManager
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import platform.Foundation.NSData
import platform.Foundation.NSDate
import platform.Foundation.NSDateFormatter
import platform.Foundation.NSFileManager
import platform.Foundation.NSLocale
import platform.Foundation.dataWithContentsOfFile
import platform.Foundation.dateWithTimeIntervalSince1970
import platform.Foundation.writeToFile

@Serializable
private data class IosBackupPayload(
    val schemaVersion: Int = 2,
    val appId: String = "com.echo.musicplayer.zero.ios",
    val exportedAtMs: Long = 0L,
    val backupKind: String = "manual",
    val storageEntries: Map<String, String> = emptyMap(),
    val lyricsFiles: Map<String, String> = emptyMap()
)

private object IosBackupCodec {
    const val BACKUP_FILENAME = "graphene_zero_backup.json"
    private const val MAX_IMPORT_BYTES = 25 * 1024 * 1024

    val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = true
    }

    val excludedKeys = setOf(
        "echo_cached_library_v1",
        EchoPreferencesManager.KEY_DOWNLOAD_TREE_URI,
        EchoPreferencesManager.KEY_DOWNLOAD_FOLDER_LABEL,
        EchoPreferencesManager.KEY_DOWNLOAD_FOLDER_PROMPTED,
        EchoPreferencesManager.KEY_BACKUP_TREE_URI,
        EchoPreferencesManager.KEY_BACKUP_FOLDER_LABEL,
        EchoPreferencesManager.KEY_AUTO_BACKUP_ENABLED,
        EchoPreferencesManager.KEY_AUTO_BACKUP_INTERVAL,
        EchoPreferencesManager.KEY_LAST_BACKUP_TIMESTAMP_MS
    )

    @OptIn(ExperimentalForeignApi::class)
    fun exportToDocuments(backupDir: String): BackupActionResult {
        val now = currentTimeMillis()
        val entries = PlatformStorage.exportAppStringEntries(excludedKeys)
        val lyrics = PlatformStorage.exportLyricsMap()
        val payload = IosBackupPayload(
            exportedAtMs = now,
            backupKind = "manual",
            storageEntries = entries,
            lyricsFiles = lyrics
        )
        val encoded = runCatching { json.encodeToString(payload) }.getOrNull()
            ?: return BackupActionResult(false, "Failed to encode iOS backup JSON.")
        val path = "$backupDir/$BACKUP_FILENAME"
        val wrote = encoded.encodeToByteArray().toNSData().writeToFile(path, atomically = true)
        if (!wrote) {
            return BackupActionResult(false, "Failed to write backup to Documents/GrapheneZero/backups.")
        }
        EchoPreferencesManager.instance.setLastBackupTimestampMs(now)
        return BackupActionResult(
            success = true,
            message = "Exported ${entries.size} settings and ${lyrics.size} lyrics files to Documents.",
            timestampMs = now
        )
    }

    @OptIn(ExperimentalForeignApi::class)
    suspend fun importFromDocuments(backupDir: String): BackupActionResult {
        val path = "$backupDir/$BACKUP_FILENAME"
        if (!NSFileManager.defaultManager.fileExistsAtPath(path)) {
            return BackupActionResult(false, "No iOS backup file found in Documents/GrapheneZero/backups.")
        }
        val rawData = NSData.dataWithContentsOfFile(path)
            ?: return BackupActionResult(false, "Unable to read iOS backup file.")
        if (rawData.length.toLong() > MAX_IMPORT_BYTES) {
            return BackupActionResult(false, "Backup file exceeds 25 MB safety limit.")
        }
        val rawText = rawData.toByteArray().decodeToString()
        val payload = runCatching { json.decodeFromString<IosBackupPayload>(rawText) }.getOrNull()
            ?: return BackupActionResult(false, "Invalid or corrupted backup JSON.")

        val restoredEntries = PlatformStorage.importAppStringEntries(payload.storageEntries, excludedKeys)
        var restoredLyrics = 0
        payload.lyricsFiles.forEach { (trackId, content) ->
            if (trackId.isNotBlank() && content.isNotBlank()) {
                PlatformStorage.saveLyricsFile(trackId, content)
                restoredLyrics++
            }
        }
        EchoPreferencesManager.instance.reloadPersistedPreferences()
        PlatformAudioEffectManager.restorePersistedSettings()
        MusicRepository.instance.reloadFromPersistedBackup()
        return BackupActionResult(
            success = true,
            message = "Restored $restoredEntries settings and $restoredLyrics lyrics files."
        )
    }
}

@Composable
actual fun rememberBackupUiBridge(
    onStatusResult: (BackupActionResult) -> Unit
): BackupUiBridge {
    val scope = rememberCoroutineScope()
    return remember(scope) {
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
                onStatusResult(IosBackupCodec.exportToDocuments(backupDir()))
            }

            override fun importManualBackup() {
                scope.launch {
                    onStatusResult(IosBackupCodec.importFromDocuments(backupDir()))
                }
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
