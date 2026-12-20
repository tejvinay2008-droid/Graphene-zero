package com.echo.musicplayer.music.backup

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.documentfile.provider.DocumentFile
import com.echo.musicplayer.audiofx.PlatformAudioEffectManager
import com.echo.musicplayer.data.MusicRepository
import com.echo.musicplayer.platform.BackupActionResult
import com.echo.musicplayer.platform.PlatformStorage
import com.echo.musicplayer.settings.EchoPreferencesManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
data class GrapheneBackupPayload(
    val schemaVersion: Int = 1,
    val appId: String = "",
    val exportedAtMs: Long = 0L,
    val backupKind: String = "manual",
    val storageEntries: Map<String, String> = emptyMap(),
    val lyricsFiles: Map<String, String> = emptyMap()
)

object GrapheneDataBackupManager {
    const val MANUAL_BACKUP_FILENAME = "graphene_zero_backup.json"
    const val AUTO_BACKUP_FILENAME = "graphene_zero_autosave.json"

    private const val MAX_IMPORT_BYTES = 25 * 1024 * 1024

    private val jsonCodec = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = true
    }

    // Device-local caches and SAF permission handles must remain bound to the current phone
    private val EXCLUDED_STORAGE_KEYS = setOf(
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

    fun hasValidWritableBackupFolder(context: Context): Boolean {
        val appContext = context.applicationContext
        val uriStr = EchoPreferencesManager.instance.backupFolderTreeUri.value
            .ifBlank { PlatformStorage.getString(EchoPreferencesManager.KEY_BACKUP_TREE_URI, "") }
            .trim()
        if (uriStr.isEmpty()) return false
        return runCatching {
            val uri = Uri.parse(uriStr)
            val hasPersistedGrant = appContext.contentResolver.persistedUriPermissions.any { perm ->
                perm.uri == uri && perm.isWritePermission && perm.isReadPermission
            }
            val doc = DocumentFile.fromTreeUri(appContext, uri)
            val isDirWritable = doc != null && doc.exists() && doc.isDirectory && doc.canWrite()
            hasPersistedGrant && isDirWritable
        }.getOrDefault(false)
    }

    fun formatTreeDisplayLabel(context: Context, uri: Uri): String {
        val doc = runCatching { DocumentFile.fromTreeUri(context.applicationContext, uri) }.getOrNull()
        val docId = runCatching { DocumentsContract.getTreeDocumentId(uri) }.getOrNull().orEmpty()
        if (docId.contains(':')) {
            val volume = docId.substringBefore(':')
            val rel = docId.substringAfter(':').trim('/')
            val rootName = when {
                volume.equals("primary", ignoreCase = true) -> "Internal Storage"
                uri.authority.orEmpty().contains("google", ignoreCase = true) -> "Google Drive"
                else -> volume
            }
            if (rel.isNotEmpty() && !rel.startsWith("com.")) {
                return "$rootName/$rel"
            }
        }
        return doc?.name?.takeIf { it.isNotBlank() }
            ?: uri.lastPathSegment?.substringAfterLast(':')?.takeIf { it.isNotBlank() }
            ?: "Selected Backup Folder"
    }

    suspend fun exportManualBackup(context: Context): BackupActionResult =
        exportBackupInternal(
            context = context.applicationContext,
            fileName = MANUAL_BACKUP_FILENAME,
            backupKind = "manual"
        )

    suspend fun exportAutoSaveBackup(context: Context): BackupActionResult =
        exportBackupInternal(
            context = context.applicationContext,
            fileName = AUTO_BACKUP_FILENAME,
            backupKind = "autosave"
        )

    private suspend fun exportBackupInternal(
        context: Context,
        fileName: String,
        backupKind: String
    ): BackupActionResult = withContext(Dispatchers.IO) {
        PlatformStorage.init(context.filesDir, context)
        val uriStr = EchoPreferencesManager.instance.backupFolderTreeUri.value
            .ifBlank { PlatformStorage.getString(EchoPreferencesManager.KEY_BACKUP_TREE_URI, "") }
            .trim()
        if (uriStr.isBlank()) {
            return@withContext BackupActionResult(
                success = false,
                message = "No backup folder selected. Choose a Drive or storage folder first."
            )
        }

        val treeUri = runCatching { Uri.parse(uriStr) }.getOrNull()
            ?: return@withContext BackupActionResult(false, "Saved backup folder URI is invalid.")

        val rootDoc = runCatching { DocumentFile.fromTreeUri(context, treeUri) }.getOrNull()
        if (rootDoc == null || !rootDoc.exists() || !rootDoc.isDirectory || !rootDoc.canWrite()) {
            return@withContext BackupActionResult(
                success = false,
                message = "Backup folder permission expired or folder is read-only. Re-select the folder."
            )
        }

        val now = System.currentTimeMillis()
        val payload = GrapheneBackupPayload(
            schemaVersion = 1,
            appId = context.packageName,
            exportedAtMs = now,
            backupKind = backupKind,
            storageEntries = collectStorageEntries(context),
            lyricsFiles = collectLyricsFiles(context)
        )
        val jsonBytes = jsonCodec.encodeToString(GrapheneBackupPayload.serializer(), payload)
            .toByteArray(Charsets.UTF_8)

        val existing = runCatching { rootDoc.findFile(fileName) }.getOrNull()
        if (existing != null && existing.exists()) {
            runCatching { existing.delete() }
        }

        val createdFile = runCatching {
            rootDoc.createFile("application/json", fileName)
        }.getOrNull() ?: return@withContext BackupActionResult(
            success = false,
            message = "Could not create $fileName in the selected folder."
        )

        val writeOutcome = runCatching {
            context.contentResolver.openOutputStream(createdFile.uri, "wt")?.use { out ->
                out.write(jsonBytes)
                out.flush()
            } ?: throw IllegalStateException("Unable to open output stream for backup file")
        }

        if (writeOutcome.isFailure) {
            runCatching { createdFile.delete() }
            return@withContext BackupActionResult(
                success = false,
                message = writeOutcome.exceptionOrNull()?.message ?: "Failed writing backup file."
            )
        }

        EchoPreferencesManager.instance.setLastBackupTimestampMs(now)
        val kindLabel = if (backupKind == "autosave") "Auto-saved" else "Exported"
        BackupActionResult(
            success = true,
            message = "$kindLabel $fileName cleanly",
            timestampMs = now
        )
    }

    suspend fun importBackupFromUri(context: Context, uri: Uri): BackupActionResult =
        withContext(Dispatchers.IO) {
            PlatformStorage.init(context.filesDir, context)
            val rawText = runCatching {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    val buffer = ByteArray(16 * 1024)
                    val out = java.io.ByteArrayOutputStream()
                    var total = 0
                    while (true) {
                        val read = stream.read(buffer)
                        if (read <= 0) break
                        total += read
                        if (total > MAX_IMPORT_BYTES) {
                            throw IllegalArgumentException("Backup file is too large (over 25 MB).")
                        }
                        out.write(buffer, 0, read)
                    }
                    out.toString(Charsets.UTF_8.name())
                } ?: throw IllegalStateException("Unable to open selected backup file.")
            }.getOrElse { err ->
                return@withContext BackupActionResult(
                    success = false,
                    message = err.message ?: "Could not read selected file."
                )
            }

            val payload = runCatching {
                jsonCodec.decodeFromString(GrapheneBackupPayload.serializer(), rawText)
            }.getOrElse {
                return@withContext BackupActionResult(
                    success = false,
                    message = "Malformed or invalid Graphene Zero JSON backup file."
                )
            }

            if (payload.schemaVersion < 1 || (payload.storageEntries.isEmpty() && payload.lyricsFiles.isEmpty())) {
                return@withContext BackupActionResult(
                    success = false,
                    message = "Backup file contains no restorable playlists, favorites, history, or settings."
                )
            }

            var restoredKeys = 0
            payload.storageEntries.forEach { (key, value) ->
                if (key.isNotBlank() && key !in EXCLUDED_STORAGE_KEYS) {
                    PlatformStorage.setString(key, value)
                    restoredKeys++
                }
            }

            var restoredLyrics = 0
            if (payload.lyricsFiles.isNotEmpty()) {
                val lyricsDir = File(context.filesDir, "lyrics")
                if (!lyricsDir.exists()) lyricsDir.mkdirs()
                payload.lyricsFiles.forEach { (rawName, content) ->
                    val safeName = rawName.substringAfterLast('/').substringAfterLast('\\')
                        .replace(Regex("[^a-zA-Z0-9._-]"), "_")
                    if (safeName.endsWith(".json") && content.isNotBlank()) {
                        runCatching {
                            File(lyricsDir, safeName).writeText(content, Charsets.UTF_8)
                            restoredLyrics++
                        }
                    }
                }
            }

            runCatching { EchoPreferencesManager.instance.reloadPersistedPreferences() }
            runCatching { EchoPreferencesManager.instance.setHasCompletedTasteOnboarding(true) }
            runCatching { PlatformAudioEffectManager.reloadFromStorage() }
            runCatching { MusicRepository.instance.reloadFromPersistedBackup() }

            BackupActionResult(
                success = true,
                message = "Restored $restoredKeys data entries" +
                    if (restoredLyrics > 0) " & $restoredLyrics lyrics files." else "."
            )
        }

    fun releaseFolderPermission(context: Context, uriStr: String) {
        if (uriStr.isBlank()) return
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        runCatching {
            context.applicationContext.contentResolver.releasePersistableUriPermission(Uri.parse(uriStr), flags)
        }
    }

    private fun collectStorageEntries(context: Context): Map<String, String> {
        val entries = linkedMapOf<String, String>()
        val files = context.filesDir.listFiles().orEmpty()
        files.forEach { f ->
            if (f.isFile && f.name.startsWith("echo_") && f.name.endsWith(".dat")) {
                val key = f.name.removePrefix("echo_").removeSuffix(".dat")
                if (key.isNotBlank() && key !in EXCLUDED_STORAGE_KEYS) {
                    val value = PlatformStorage.getString(key, "")
                    if (value.isNotEmpty()) {
                        entries[key] = value
                    }
                }
            }
        }
        return entries
    }

    private fun collectLyricsFiles(context: Context): Map<String, String> {
        val lyricsMap = linkedMapOf<String, String>()
        val lyricsDir = File(context.filesDir, "lyrics")
        if (!lyricsDir.exists() || !lyricsDir.isDirectory) return lyricsMap
        lyricsDir.listFiles().orEmpty().forEach { f ->
            if (f.isFile && f.name.endsWith(".json") && f.length() in 1L..512_000L) {
                runCatching { f.readText(Charsets.UTF_8) }.getOrNull()?.let { text ->
                    lyricsMap[f.name] = text
                }
            }
        }
        return lyricsMap
    }
}
