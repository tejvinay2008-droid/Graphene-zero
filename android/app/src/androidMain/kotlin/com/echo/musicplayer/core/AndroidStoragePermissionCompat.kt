package com.echo.musicplayer.core

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import androidx.core.content.ContextCompat
import com.echo.musicplayer.platform.AppBranding
import java.io.File

/**
 * Android 8.0 (API 26) through Android 17 (API 37) storage & runtime permission helper
 * used by the independent Phase Two data, metadata, and download layers.
 */
object AndroidStoragePermissionCompat {

    fun requiredAudioReadPermission(): String =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_AUDIO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }

    fun requiredImageReadPermissions(): Array<String> = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> arrayOf(
            Manifest.permission.READ_MEDIA_IMAGES,
            Manifest.permission.READ_MEDIA_VIDEO,
            Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
        )
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> arrayOf(
            Manifest.permission.READ_MEDIA_IMAGES,
            Manifest.permission.READ_MEDIA_VIDEO
        )
        else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
    }

    fun hasVisualMediaReadAccess(context: Context): Boolean = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> {
            val img = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_IMAGES) == PackageManager.PERMISSION_GRANTED
            val vid = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_VIDEO) == PackageManager.PERMISSION_GRANTED
            val sel = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED) == PackageManager.PERMISSION_GRANTED
            img || vid || sel
        }
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> {
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_IMAGES) == PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_VIDEO) == PackageManager.PERMISSION_GRANTED
        }
        else -> {
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
        }
    }

    fun requiresLegacyWritePermission(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.Q

    fun hasAudioReadAccess(context: Context): Boolean =
        ContextCompat.checkSelfPermission(
            context,
            requiredAudioReadPermission()
        ) == PackageManager.PERMISSION_GRANTED

    fun hasDownloadWriteAccess(context: Context): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            // Scoped Storage MediaStore inserts require no legacy WRITE_EXTERNAL_STORAGE permission.
            true
        } else {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.WRITE_EXTERNAL_STORAGE
            ) == PackageManager.PERMISSION_GRANTED
        }

    fun hasNotificationPermission(context: Context): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }

    /**
     * Internal staging directory for resumable partial downloads (.part) before atomic commit.
     */
    fun resolveDownloadStagingDir(context: Context): File =
        File(context.filesDir, "graphene_downloads_staging").apply {
            if (!exists()) mkdirs()
        }

    /**
     * App-private completed audio directory fallback when public storage isn't permitted on API 26-28.
     */
    fun resolvePrivateCompletedAudioDir(context: Context): File =
        File(context.filesDir, "saved_songs").apply {
            if (!exists()) mkdirs()
        }

    /**
     * Relative path inside MediaStore.Audio.Media (Android 10+ / API 29-37).
     */
    fun scopedRelativeMusicPath(): String =
        "${Environment.DIRECTORY_MUSIC}/${AppBranding.downloadFolderName}"

    /**
     * Legacy public music directory for Android 8-9 (API 26-28).
     */
    @Suppress("DEPRECATION")
    fun resolveLegacyPublicMusicDir(): File =
        File(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC),
            AppBranding.downloadFolderName
        )

    fun sanitizeFilenameComponent(raw: String, fallback: String): String {
        val cleaned = raw
            .replace(Regex("[\\\\/:*?\"<>|]"), "_")
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(80)
        return cleaned.ifBlank { fallback }
    }
}
