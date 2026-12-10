package ru.markkun.swipeclean.core.notifications

import android.content.Context
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit

class WeeklyReminderScheduler(
    context: Context,
) {
    private val appContext = context.applicationContext

    fun syncSchedule(enabled: Boolean) {
        val workManager = WorkManager.getInstance(appContext)
        if (enabled) {
            val request = PeriodicWorkRequestBuilder<WeeklyReminderWorker>(
                INTERVAL_DAYS,
                TimeUnit.DAYS,
            )
                .setInitialDelay(INTERVAL_DAYS, TimeUnit.DAYS)
                .build()

            workManager.enqueueUniquePeriodicWork(
                UNIQUE_WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request,
            )
        } else {
            workManager.cancelUniqueWork(UNIQUE_WORK_NAME)
        }
    }

    companion object {
        private const val UNIQUE_WORK_NAME = "swipeclean_weekly_reminder_work"
        private const val INTERVAL_DAYS = 7L
    }
}
