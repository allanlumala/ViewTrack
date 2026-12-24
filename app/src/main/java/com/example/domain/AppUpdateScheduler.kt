package com.example.domain

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.ViewTrackApplication
import com.example.data.local.TraccarPreferences
import java.util.concurrent.TimeUnit

class AppUpdateCheckWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? ViewTrackApplication ?: return Result.failure()
        val outcome = app.repository.runScheduledDriveUpdateCheck()
        return if (outcome.isSuccess) Result.success() else Result.retry()
    }
}

object AppUpdateScheduler {
    private const val UNIQUE_WORK_NAME = "viewtrack_30day_drive_update_check"

    fun syncSchedule(context: Context, enabled: Boolean, hasDriveFolder: Boolean) {
        val workManager = WorkManager.getInstance(context.applicationContext)
        if (!enabled || !hasDriveFolder) {
            workManager.cancelUniqueWork(UNIQUE_WORK_NAME)
            return
        }

        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val request = PeriodicWorkRequestBuilder<AppUpdateCheckWorker>(
            TraccarPreferences.UPDATE_CHECK_INTERVAL_DAYS,
            TimeUnit.DAYS
        )
            .setConstraints(constraints)
            .setInitialDelay(TraccarPreferences.UPDATE_CHECK_INTERVAL_DAYS, TimeUnit.DAYS)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 1, TimeUnit.HOURS)
            .build()

        workManager.enqueueUniquePeriodicWork(
            UNIQUE_WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            request
        )
    }
}
