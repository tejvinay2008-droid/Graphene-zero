package com.echo.musicplayer.music.backup

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.echo.musicplayer.di.GrapheneContainer
import com.echo.musicplayer.platform.PlatformStorage
import com.echo.musicplayer.settings.AutoBackupInterval
import com.echo.musicplayer.settings.EchoPreferencesManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

/**
 * Periodic WorkManager worker that auto-saves playlists, favorites, history,
 * play counts, cover metadata, and user settings into the user's selected SAF folder.
 */
class AutoBackupWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        PlatformStorage.init(applicationContext.filesDir, applicationContext)
        GrapheneContainer.init(applicationContext)

        val autoEnabled = PlatformStorage.getString(EchoPreferencesManager.KEY_AUTO_BACKUP_ENABLED, "false") == "true"
        val folderUri = PlatformStorage.getString(EchoPreferencesManager.KEY_BACKUP_TREE_URI, "").trim()
        if (!autoEnabled || folderUri.isEmpty()) {
            return@withContext Result.success()
        }

        val hasFolder = runCatching {
            GrapheneDataBackupManager.hasValidWritableBackupFolder(applicationContext)
        }.getOrDefault(false)
        if (!hasFolder) {
            return@withContext Result.success()
        }

        runCatching {
            GrapheneDataBackupManager.exportAutoSaveBackup(applicationContext)
        }

        // Return success cleanly so transient storage unavailability never triggers crash/failure loops
        Result.success()
    }

    companion object {
        private const val UNIQUE_WORK_NAME = "graphene_zero_periodic_auto_backup"

        fun schedule(context: Context, interval: AutoBackupInterval) {
            val hours = interval.hours.coerceAtLeast(1L)
            val request = PeriodicWorkRequestBuilder<AutoBackupWorker>(hours, TimeUnit.HOURS)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15L, TimeUnit.MINUTES)
                .build()

            WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                UNIQUE_WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request
            )
        }

        fun ensureScheduled(context: Context, interval: AutoBackupInterval) {
            val hours = interval.hours.coerceAtLeast(1L)
            val request = PeriodicWorkRequestBuilder<AutoBackupWorker>(hours, TimeUnit.HOURS)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15L, TimeUnit.MINUTES)
                .build()

            WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                UNIQUE_WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context.applicationContext).cancelUniqueWork(UNIQUE_WORK_NAME)
        }
    }
}
