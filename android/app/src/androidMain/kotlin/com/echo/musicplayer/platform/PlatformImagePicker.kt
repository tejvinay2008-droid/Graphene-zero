package com.echo.musicplayer.platform

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import com.echo.musicplayer.ui.image.CoverMediaType
import com.echo.musicplayer.ui.image.PickedCoverMedia
import com.echo.musicplayer.ui.image.detectCoverMediaType
import com.echo.musicplayer.ui.image.isGifCoverBytes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream
import java.lang.ref.WeakReference

actual object PlatformImagePicker {
    private val ioScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private var legacyImageCallback: ((bytes: ByteArray?, error: String?) -> Unit)? = null
    private var mediaCallback: ((media: PickedCoverMedia?, error: String?) -> Unit)? = null
    private var activityRef: WeakReference<ComponentActivity>? = null
    private var photoPickerLauncher: ActivityResultLauncher<PickVisualMediaRequest>? = null
    private var getContentLauncher: ActivityResultLauncher<String>? = null
    private var openDocumentLauncher: ActivityResultLauncher<Array<String>>? = null
    private var permissionLauncher: ActivityResultLauncher<Array<String>>? = null

    fun register(
        activity: ComponentActivity,
        photoPicker: ActivityResultLauncher<PickVisualMediaRequest>,
        getContent: ActivityResultLauncher<String>,
        openDocument: ActivityResultLauncher<Array<String>>,
        permission: ActivityResultLauncher<Array<String>>
    ) {
        activityRef = WeakReference(activity)
        photoPickerLauncher = photoPicker
        getContentLauncher = getContent
        openDocumentLauncher = openDocument
        permissionLauncher = permission
    }

    fun unregister() {
        activityRef = null
        photoPickerLauncher = null
        getContentLauncher = null
        openDocumentLauncher = null
        permissionLauncher = null
        legacyImageCallback = null
        mediaCallback = null
    }

    actual fun pickImage(onResult: (bytes: ByteArray?, error: String?) -> Unit) {
        mediaCallback = null
        legacyImageCallback = onResult
        val activity = activityRef?.get()
        if (activity == null) {
            deliverResult(null, null, "Activity context not available")
            return
        }

        try {
            if (getContentLauncher != null) {
                getContentLauncher?.launch("image/*")
            } else if (ActivityResultContracts.PickVisualMedia.isPhotoPickerAvailable(activity)) {
                photoPickerLauncher?.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            } else {
                permissionLauncher?.launch(
                    com.echo.musicplayer.permission.AndroidPermissionHelper.getRequiredImagePermissions()
                )
            }
        } catch (_: Throwable) {
            runCatching { getContentLauncher?.launch("image/*") }
                .onFailure { deliverResult(null, null, it.message ?: "Failed to launch image picker") }
        }
    }

    actual fun pickCoverMedia(onResult: (media: PickedCoverMedia?, error: String?) -> Unit) {
        legacyImageCallback = null
        mediaCallback = onResult
        val activity = activityRef?.get()
        if (activity == null) {
            deliverResult(null, null, "Activity context not available")
            return
        }

        val mimeFilters = arrayOf("image/*", "video/*")
        try {
            when {
                openDocumentLauncher != null -> openDocumentLauncher?.launch(mimeFilters)
                ActivityResultContracts.PickVisualMedia.isPhotoPickerAvailable(activity) ->
                    photoPickerLauncher?.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                    )
                getContentLauncher != null -> getContentLauncher?.launch("*/*")
                else -> permissionLauncher?.launch(
                    com.echo.musicplayer.permission.AndroidPermissionHelper.getRequiredImagePermissions()
                )
            }
        } catch (_: SecurityException) {
            runCatching {
                permissionLauncher?.launch(
                    com.echo.musicplayer.permission.AndroidPermissionHelper.getRequiredImagePermissions()
                )
            }.onFailure {
                deliverResult(null, null, it.message ?: "Media permission required")
            }
        } catch (_: Throwable) {
            runCatching {
                if (ActivityResultContracts.PickVisualMedia.isPhotoPickerAvailable(activity)) {
                    photoPickerLauncher?.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                    )
                } else {
                    getContentLauncher?.launch("*/*")
                }
            }.onFailure {
                deliverResult(null, null, it.message ?: "Failed to launch media picker")
            }
        }
    }

    fun launchPickerAfterPermission(isGranted: Boolean) {
        if (!isGranted) {
            deliverResult(null, null, "Media permission denied")
            return
        }
        val activity = activityRef?.get()
        if (activity == null) {
            deliverResult(null, null, "Activity context not available")
            return
        }
        try {
            if (mediaCallback != null && openDocumentLauncher != null) {
                openDocumentLauncher?.launch(arrayOf("image/*", "video/*"))
            } else if (mediaCallback != null) {
                getContentLauncher?.launch("*/*")
            } else {
                getContentLauncher?.launch("image/*")
            }
        } catch (e: Throwable) {
            deliverResult(null, null, e.message ?: "Failed to launch media picker")
        }
    }

    fun handleUri(uri: Uri?) {
        if (uri == null) {
            deliverResult(null, null, "No media selected")
            return
        }
        val activity = activityRef?.get()
        if (activity == null) {
            deliverResult(null, null, "Activity context not available")
            return
        }
        val appContext = activity.applicationContext
        val wantsCoverMedia = mediaCallback != null
        ioScope.launch {
            try {
                val mime = appContext.contentResolver.getType(uri)?.lowercase().orEmpty()
                val displayName = resolveDisplayName(appContext, uri)
                val extFromName = displayName?.substringAfterLast('.', "")?.lowercase().orEmpty()
                val isVideoHint = mime.startsWith("video/") ||
                    extFromName in setOf("mp4", "m4v", "mov", "mkv", "webm", "3gp", "avi")

                if (wantsCoverMedia && isVideoHint) {
                    val videoExt = when {
                        mime.contains("matroska") || extFromName == "mkv" -> "mkv"
                        mime.contains("webm") || extFromName == "webm" -> "webm"
                        mime.contains("quicktime") || extFromName == "mov" -> "mov"
                        extFromName.isNotBlank() && extFromName.length <= 5 -> extFromName
                        else -> "mp4"
                    }
                    val stageDir = File(appContext.cacheDir, "staged_covers").apply { if (!exists()) mkdirs() }
                    stageDir.listFiles()?.forEach { runCatching { it.delete() } }
                    val stagedFile = File(stageDir, "cover_${System.currentTimeMillis()}.$videoExt")
                    var copiedBytes = 0L
                    val maxVideoBytes = 150L * 1024L * 1024L
                    appContext.contentResolver.openInputStream(uri)?.use { input ->
                        FileOutputStream(stagedFile).use { output ->
                            val buf = ByteArray(32 * 1024)
                            while (true) {
                                val read = input.read(buf)
                                if (read < 0) break
                                copiedBytes += read
                                if (copiedBytes > maxVideoBytes) {
                                    throw IllegalStateException("Selected video is too large (max 150 MB)")
                                }
                                output.write(buf, 0, read)
                            }
                            output.flush()
                        }
                    } ?: throw IllegalStateException("Could not open selected video")

                    if (!stagedFile.exists() || stagedFile.length() <= 0L) {
                        throw IllegalStateException("Could not read selected video")
                    }
                    val picked = PickedCoverMedia(
                        stagedFilePath = stagedFile.absolutePath,
                        bytes = null,
                        mediaType = CoverMediaType.VIDEO,
                        extension = videoExt
                    )
                    activity.runOnUiThread { deliverResult(null, picked, null) }
                    return@launch
                }

                val bytes = appContext.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                if (bytes == null || bytes.isEmpty()) {
                    activity.runOnUiThread { deliverResult(null, null, "Could not read selected media") }
                    return@launch
                }
                val detectedType = detectCoverMediaType(displayName.orEmpty(), bytes)
                val ext = when {
                    isGifCoverBytes(bytes) || mime == "image/gif" -> "gif"
                    mime == "image/png" || extFromName == "png" -> "png"
                    mime == "image/webp" || extFromName == "webp" -> "webp"
                    detectedType == CoverMediaType.VIDEO -> extFromName.ifBlank { "mp4" }
                    else -> "jpg"
                }
                if (wantsCoverMedia && detectedType == CoverMediaType.VIDEO) {
                    val stageDir = File(appContext.cacheDir, "staged_covers").apply { if (!exists()) mkdirs() }
                    val stagedFile = File(stageDir, "cover_${System.currentTimeMillis()}.$ext")
                    stagedFile.writeBytes(bytes)
                    val picked = PickedCoverMedia(
                        stagedFilePath = stagedFile.absolutePath,
                        bytes = null,
                        mediaType = CoverMediaType.VIDEO,
                        extension = ext
                    )
                    activity.runOnUiThread { deliverResult(null, picked, null) }
                } else {
                    val picked = PickedCoverMedia(
                        stagedFilePath = null,
                        bytes = bytes,
                        mediaType = detectedType,
                        extension = ext
                    )
                    activity.runOnUiThread { deliverResult(bytes, picked, null) }
                }
            } catch (e: Throwable) {
                activity.runOnUiThread {
                    deliverResult(null, null, e.message ?: "Failed to read selected media")
                }
            }
        }
    }

    private fun resolveDisplayName(context: Context, uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
    }.getOrNull() ?: uri.lastPathSegment

    private fun deliverResult(bytes: ByteArray?, media: PickedCoverMedia?, error: String?) {
        val mCb = mediaCallback
        val lCb = legacyImageCallback
        mediaCallback = null
        legacyImageCallback = null
        if (mCb != null) {
            mCb(media, error ?: if (media == null) "No media selected" else null)
        }
        if (lCb != null) {
            lCb(bytes, error ?: if (bytes == null) "No image selected" else null)
        }
    }
}
