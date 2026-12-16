package com.echo.musicplayer.platform

import android.app.RecoverableSecurityException
import android.content.ContentResolver
import android.content.ContentValues
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.IntentSenderRequest
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.lang.ref.WeakReference

actual object PlatformMediaStoreWriter {
    private var activityRef: WeakReference<ComponentActivity>? = null
    private var intentSenderLauncher: ActivityResultLauncher<IntentSenderRequest>? = null
    private var pendingPermissionDeferred: CompletableDeferred<Boolean>? = null

    fun register(
        activity: ComponentActivity,
        launcher: ActivityResultLauncher<IntentSenderRequest>
    ) {
        activityRef = WeakReference(activity)
        intentSenderLauncher = launcher
    }

    fun unregister() {
        activityRef = null
        intentSenderLauncher = null
        pendingPermissionDeferred?.complete(false)
        pendingPermissionDeferred = null
    }

    fun onWritePermissionResult(granted: Boolean) {
        pendingPermissionDeferred?.complete(granted)
        pendingPermissionDeferred = null
    }

    actual suspend fun updateTracksMetadata(
        updates: List<MediaStoreTrackUpdate>
    ): MediaStoreWriteBatchResult = withContext(Dispatchers.IO) {
        val activity = activityRef?.get()
            ?: return@withContext MediaStoreWriteBatchResult(failedCount = updates.size)
        val resolver = activity.applicationContext.contentResolver

        val validUpdates = updates.filter { it.contentUri.startsWith("content://") }
        if (validUpdates.isEmpty()) {
            return@withContext MediaStoreWriteBatchResult()
        }

        val updatedIds = mutableSetOf<String>()
        val updatedPaths = mutableMapOf<String, String>()
        val needPermission = mutableListOf<MediaStoreTrackUpdate>()
        var recoverableExceptionApi29: RecoverableSecurityException? = null
        var failedCount = 0

        // First pass: attempt direct ContentResolver updates
        for (item in validUpdates) {
            when (tryApplyUpdate(resolver, item)) {
                is SingleWriteOutcome.Updated -> {
                    updatedIds.add(item.trackId)
                    queryUpdatedFilePath(resolver, item.contentUri)?.let { newPath ->
                        if (newPath.isNotBlank() && newPath != item.filePath) {
                            updatedPaths[item.trackId] = newPath
                        }
                    }
                }
                is SingleWriteOutcome.SecurityRequired -> {
                    needPermission.add(item)
                }
                is SingleWriteOutcome.RecoverableApi29 -> {
                    needPermission.add(item)
                    if (recoverableExceptionApi29 == null) {
                        recoverableExceptionApi29 = (tryApplyUpdateWithException(resolver, item) as? RecoverableSecurityException)
                    }
                }
                is SingleWriteOutcome.Failed -> failedCount++
            }
        }

        // Request user approval via Scoped Storage API if needed
        var permissionPendingCount = 0
        if (needPermission.isNotEmpty()) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val uris = needPermission.mapNotNull { runCatching { Uri.parse(it.contentUri) }.getOrNull() }
                if (uris.isNotEmpty()) {
                    val granted = requestBatchWritePermission(activity, resolver, uris)
                    if (granted) {
                        for (item in needPermission) {
                            when (tryApplyUpdate(resolver, item)) {
                                is SingleWriteOutcome.Updated -> {
                                    updatedIds.add(item.trackId)
                                    queryUpdatedFilePath(resolver, item.contentUri)?.let { newPath ->
                                        if (newPath.isNotBlank() && newPath != item.filePath) {
                                            updatedPaths[item.trackId] = newPath
                                        }
                                    }
                                }
                                else -> failedCount++
                            }
                        }
                    } else {
                        permissionPendingCount = needPermission.size
                    }
                }
            } else if (Build.VERSION.SDK_INT == Build.VERSION_CODES.Q) {
                // On API 29, RecoverableSecurityException is per-item; request up to current item
                for (item in needPermission) {
                    val rse = tryApplyUpdateWithException(resolver, item) as? RecoverableSecurityException
                    if (rse != null) {
                        val granted = requestIntentSenderPermission(activity, rse.userAction.actionIntent.intentSender)
                        if (granted && tryApplyUpdate(resolver, item) is SingleWriteOutcome.Updated) {
                            updatedIds.add(item.trackId)
                            queryUpdatedFilePath(resolver, item.contentUri)?.let { newPath ->
                                if (newPath.isNotBlank() && newPath != item.filePath) {
                                    updatedPaths[item.trackId] = newPath
                                }
                            }
                        } else {
                            permissionPendingCount++
                        }
                    } else {
                        permissionPendingCount++
                    }
                }
            } else {
                permissionPendingCount = needPermission.size
            }
        }

        MediaStoreWriteBatchResult(
            updatedTrackIds = updatedIds,
            updatedFilePaths = updatedPaths,
            permissionPendingCount = permissionPendingCount,
            failedCount = failedCount
        )
    }

    private sealed class SingleWriteOutcome {
        object Updated : SingleWriteOutcome()
        object SecurityRequired : SingleWriteOutcome()
        object RecoverableApi29 : SingleWriteOutcome()
        object Failed : SingleWriteOutcome()
    }

    private fun buildValues(item: MediaStoreTrackUpdate, includeDisplayName: Boolean): ContentValues {
        return ContentValues().apply {
            if (item.newTitle.isNotBlank()) {
                put(MediaStore.Audio.Media.TITLE, item.newTitle)
            }
            if (item.newArtist.isNotBlank()) {
                put(MediaStore.Audio.Media.ARTIST, item.newArtist)
            }
            if (includeDisplayName) {
                val origFileName = item.filePath.substringAfterLast('/').substringAfterLast('\\')
                val safeDisplayName = buildSafeDisplayName(item)
                if (!safeDisplayName.isNullOrBlank() && safeDisplayName != origFileName) {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, safeDisplayName)
                }
            }
        }
    }

    private fun buildSafeDisplayName(item: MediaStoreTrackUpdate): String? {
        if (!item.updateDisplayName || item.newTitle.isBlank()) return null
        val origName = item.filePath.substringAfterLast('/').substringAfterLast('\\')
        val ext = origName.substringAfterLast('.', "").lowercase()
        if (ext.isBlank() || ext.length > 5) return null

        fun sanitize(raw: String): String {
            return raw
                .replace(Regex("""[\\/:*?"<>|]"""), " ")
                .replace(Regex("""\s+"""), " ")
                .trim()
        }

        val cleanTitle = sanitize(item.newTitle)
        val cleanArtist = sanitize(item.newArtist)
        val baseName = if (cleanArtist.isNotBlank() &&
            !cleanArtist.equals("<unknown>", ignoreCase = true) &&
            !cleanArtist.equals("Unknown Artist", ignoreCase = true)
        ) {
            "$cleanTitle ($cleanArtist)"
        } else {
            cleanTitle
        }.take(110).trim()

        if (baseName.isBlank()) return null
        return "$baseName.$ext"
    }

    private fun tryApplyUpdate(resolver: ContentResolver, item: MediaStoreTrackUpdate): SingleWriteOutcome {
        val uri = runCatching { Uri.parse(item.contentUri) }.getOrNull() ?: return SingleWriteOutcome.Failed
        // Try TITLE + ARTIST + safe DISPLAY_NAME first
        return try {
            val withDisplayName = buildValues(item, includeDisplayName = true)
            val rows = resolver.update(uri, withDisplayName, null, null)
            if (rows > 0) return SingleWriteOutcome.Updated
            // Fallback to TITLE + ARTIST only if full update didn't affect rows
            val metadataOnly = buildValues(item, includeDisplayName = false)
            if (resolver.update(uri, metadataOnly, null, null) > 0) SingleWriteOutcome.Updated else SingleWriteOutcome.Failed
        } catch (sec: SecurityException) {
            if (Build.VERSION.SDK_INT == Build.VERSION_CODES.Q && sec is RecoverableSecurityException) {
                SingleWriteOutcome.RecoverableApi29
            } else {
                SingleWriteOutcome.SecurityRequired
            }
        } catch (_: Throwable) {
            // If DISPLAY_NAME collided or was rejected by OEM MediaStore, retry TITLE + ARTIST cleanly
            try {
                val metadataOnly = buildValues(item, includeDisplayName = false)
                if (resolver.update(uri, metadataOnly, null, null) > 0) SingleWriteOutcome.Updated else SingleWriteOutcome.Failed
            } catch (sec2: SecurityException) {
                if (Build.VERSION.SDK_INT == Build.VERSION_CODES.Q && sec2 is RecoverableSecurityException) {
                    SingleWriteOutcome.RecoverableApi29
                } else {
                    SingleWriteOutcome.SecurityRequired
                }
            } catch (_: Throwable) {
                SingleWriteOutcome.Failed
            }
        }
    }

    private fun tryApplyUpdateWithException(resolver: ContentResolver, item: MediaStoreTrackUpdate): Throwable? {
        val uri = runCatching { Uri.parse(item.contentUri) }.getOrNull() ?: return null
        return try {
            resolver.update(uri, buildValues(item, includeDisplayName = false), null, null)
            null
        } catch (t: Throwable) {
            t
        }
    }

    private suspend fun requestBatchWritePermission(
        activity: ComponentActivity,
        resolver: ContentResolver,
        uris: List<Uri>
    ): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return false
        return try {
            val pi = MediaStore.createWriteRequest(resolver, uris)
            requestIntentSenderPermission(activity, pi.intentSender)
        } catch (_: Throwable) {
            false
        }
    }

    private suspend fun requestIntentSenderPermission(
        activity: ComponentActivity,
        sender: android.content.IntentSender
    ): Boolean {
        val launcher = intentSenderLauncher ?: return false
        val deferred = CompletableDeferred<Boolean>()
        pendingPermissionDeferred = deferred
        withContext(Dispatchers.Main) {
            try {
                launcher.launch(IntentSenderRequest.Builder(sender).build())
            } catch (_: Throwable) {
                pendingPermissionDeferred = null
                deferred.complete(false)
            }
        }
        return deferred.await()
    }

    @Suppress("DEPRECATION")
    private fun queryUpdatedFilePath(resolver: ContentResolver, contentUriStr: String): String? {
        return try {
            val uri = Uri.parse(contentUriStr)
            resolver.query(uri, arrayOf(MediaStore.Audio.Media.DATA), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    cursor.getString(0)
                } else null
            }
        } catch (_: Throwable) {
            null
        }
    }
}
