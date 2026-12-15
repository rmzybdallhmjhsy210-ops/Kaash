package com.tikcachekeeper.worker

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.tikcachekeeper.data.local.TikCacheDatabase
import com.tikcachekeeper.data.prefs.AppPreferences
import com.tikcachekeeper.data.repository.VideoRepository
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

class AutoCleanupWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        return runCatching {
            val prefs = AppPreferences(applicationContext)
            val settings = prefs.settingsFlow.first()
            if (settings.retentionDays <= 0) {
                return@runCatching Result.success()
            }

            val db = TikCacheDatabase.getInstance(applicationContext)
            val repo = VideoRepository(
                applicationContext,
                db.cachedVideoDao(),
                db.skippedCacheDao()
            )
            val (deletedCount, freedBytes) = repo.runAutoCleanup(settings.retentionDays)
            if (deletedCount > 0) {
                prefs.recordCleanupSummary(
                    deletedCount = deletedCount,
                    freedBytes = freedBytes,
                    timestampEpochMs = System.currentTimeMillis()
                )
            }
            Result.success()
        }.getOrElse {
            Result.retry()
        }
    }

    companion object {
        private const val PERIODIC_WORK_NAME = "tikcache_periodic_cleanup"
        private const val IMMEDIATE_WORK_NAME = "tikcache_immediate_cleanup"

        fun schedulePeriodic(context: Context) {
            val request = PeriodicWorkRequestBuilder<AutoCleanupWorker>(6, TimeUnit.HOURS).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                PERIODIC_WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }

        fun runNow(context: Context) {
            val request = OneTimeWorkRequestBuilder<AutoCleanupWorker>().build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                IMMEDIATE_WORK_NAME,
                ExistingWorkPolicy.REPLACE,
                request
            )
        }
    }
}
