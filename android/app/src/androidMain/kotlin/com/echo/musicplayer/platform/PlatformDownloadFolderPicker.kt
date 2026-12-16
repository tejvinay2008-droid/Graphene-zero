package com.echo.musicplayer.platform

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultLauncher
import androidx.documentfile.provider.DocumentFile
import com.echo.musicplayer.settings.EchoPreferencesManager
import java.lang.ref.WeakReference

actual object PlatformDownloadFolderPicker {
    private var activityRef: WeakReference<ComponentActivity>? = null
    private var treeLauncher: ActivityResultLauncher<Uri?>? = null
    private var pendingCallback: ((PickedFolderResult) -> Unit)? = null

    fun register(
        activity: ComponentActivity,
        openDocumentTreeLauncher: ActivityResultLauncher<Uri?>
    ) {
        activityRef = WeakReference(activity)
        treeLauncher = openDocumentTreeLauncher
    }

    fun unregister() {
        activityRef = null
        treeLauncher = null
        pendingCallback = null
    }

    actual fun pickFolder(onResult: (PickedFolderResult) -> Unit) {
        pendingCallback = onResult
        val launcher = treeLauncher
        val activity = activityRef?.get()
        if (launcher == null || activity == null) {
            deliverResult(
                PickedFolderResult(
                    isRestrictedError = false,
                    message = "Folder picker is unavailable right now."
                )
            )
            return
        }
        try {
            val initialUri = EchoPreferencesManager.instance.downloadFolderTreeUri.value
                .takeIf { it.isNotBlank() }
                ?.let { runCatching { Uri.parse(it) }.getOrNull() }
            launcher.launch(initialUri)
        } catch (t: Throwable) {
            deliverResult(
                PickedFolderResult(
                    isRestrictedError = false,
                    message = t.message ?: "Unable to open folder picker"
                )
            )
        }
    }

    actual fun hasValidPersistedFolder(): Boolean {
        val activity = activityRef?.get() ?: return false
        val savedUriStr = EchoPreferencesManager.instance.downloadFolderTreeUri.value.trim()
        if (savedUriStr.isEmpty()) return false
        return runCatching {
            val uri = Uri.parse(savedUriStr)
            val doc = DocumentFile.fromTreeUri(activity.applicationContext, uri)
            doc != null && doc.exists() && doc.isDirectory && doc.canWrite()
        }.getOrDefault(false)
    }

    actual fun releasePersistedFolder(treeUri: String) {
        if (treeUri.isBlank()) return
        val activity = activityRef?.get() ?: return
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        runCatching {
            activity.applicationContext.contentResolver.releasePersistableUriPermission(Uri.parse(treeUri), flags)
        }
    }

    fun handleTreeUri(uri: Uri?) {
        if (uri == null) {
            deliverResult(PickedFolderResult(message = null))
            return
        }
        val activity = activityRef?.get()
        if (activity == null) {
            deliverResult(PickedFolderResult(message = "Activity context unavailable"))
            return
        }
        val appContext = activity.applicationContext
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION

        if (isAndroid11RestrictedTreeUri(uri)) {
            deliverResult(
                PickedFolderResult(
                    isRestrictedError = true,
                    message = "Android 11+ restricts access to root or top-level Download folders. Please create or pick a subfolder (for example Music/Graphene Zero or a custom subfolder)."
                )
            )
            return
        }

        val persistedOk = runCatching {
            appContext.contentResolver.takePersistableUriPermission(uri, flags)
            true
        }.getOrDefault(false)

        if (!persistedOk) {
            deliverResult(
                PickedFolderResult(
                    isRestrictedError = true,
                    message = "Permission to persist write access to this folder was denied. Please choose a user-created subfolder."
                )
            )
            return
        }

        val doc = runCatching { DocumentFile.fromTreeUri(appContext, uri) }.getOrNull()
        if (doc == null || !doc.exists() || !doc.isDirectory || !doc.canWrite()) {
            runCatching { appContext.contentResolver.releasePersistableUriPermission(uri, flags) }
            deliverResult(
                PickedFolderResult(
                    isRestrictedError = true,
                    message = "Selected folder is read-only or restricted on Android 11+. Please choose a writable subfolder."
                )
            )
            return
        }

        val label = formatDisplayLabel(uri, doc.name)
        EchoPreferencesManager.instance.setDownloadFolder(uri.toString(), label)
        deliverResult(
            PickedFolderResult(
                treeUri = uri.toString(),
                displayLabel = label,
                isRestrictedError = false,
                message = "Saved download folder: $label"
            )
        )
    }

    private fun isAndroid11RestrictedTreeUri(uri: Uri): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return false
        val authority = uri.authority.orEmpty()
        if (!authority.contains("externalstorage.documents", ignoreCase = true)) {
            return false
        }
        val docId = runCatching { DocumentsContract.getTreeDocumentId(uri) }.getOrNull()
            ?.trim()
            .orEmpty()
        if (docId.isEmpty()) return true
        val lower = docId.lowercase()
        val afterColon = lower.substringAfter(':', "")
        return afterColon.isEmpty() ||
            afterColon == "download" ||
            afterColon == "downloads" ||
            afterColon.startsWith("android/data") ||
            afterColon.startsWith("android/obb")
    }

    private fun formatDisplayLabel(uri: Uri, fallbackName: String?): String {
        val docId = runCatching { DocumentsContract.getTreeDocumentId(uri) }.getOrNull().orEmpty()
        if (docId.contains(':')) {
            val volume = docId.substringBefore(':')
            val rel = docId.substringAfter(':').trim('/')
            val rootName = if (volume.equals("primary", ignoreCase = true)) "Internal Storage" else volume
            return if (rel.isNotEmpty()) "$rootName/$rel" else rootName
        }
        return fallbackName?.takeIf { it.isNotBlank() } ?: uri.lastPathSegment ?: "Selected Folder"
    }

    private fun deliverResult(result: PickedFolderResult) {
        val cb = pendingCallback
        pendingCallback = null
        cb?.invoke(result)
    }
}
