package ru.markkun.swipeclean.core.worker

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit

class MediaIndexScheduler(
    context: Context,
) {
    private val appContext = context.applicationContext

    fun enqueueImmediate(forceReplace: Boolean = false) {
        val policy = if (forceReplace) {
            ExistingWorkPolicy.REPLACE
        } else {
            ExistingWorkPolicy.KEEP
        }
        val request = OneTimeWorkRequestBuilder<MediaIndexWorker>()
            .build()

        WorkManager.getInstance(appContext).enqueueUniqueWork(
            UNIQUE_IMMEDIATE_WORK_NAME,
            policy,
            request,
        )
    }

    fun schedulePeriodic() {
        val constraints = Constraints.Builder()
            .setRequiresBatteryNotLow(true)
            .build()
        val request = PeriodicWorkRequestBuilder<MediaIndexWorker>(
            PERIODIC_INTERVAL_HOURS,
            TimeUnit.HOURS,
        )
            .setConstraints(constraints)
            .build()

        WorkManager.getInstance(appContext).enqueueUniquePeriodicWork(
            UNIQUE_PERIODIC_WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            request,
        )
    }

    companion object {
        private const val UNIQUE_IMMEDIATE_WORK_NAME = "swipeclean_media_ml_index_now"
        private const val UNIQUE_PERIODIC_WORK_NAME = "swipeclean_media_ml_index_periodic"
        private const val PERIODIC_INTERVAL_HOURS = 6L
    }
}
