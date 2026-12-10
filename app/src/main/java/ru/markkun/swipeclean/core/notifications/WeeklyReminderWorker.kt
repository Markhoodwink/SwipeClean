package ru.markkun.swipeclean.core.notifications

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import kotlinx.coroutines.CancellationException
import ru.markkun.swipeclean.di.SwipeCleanApplication

class WeeklyReminderWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val appContainer = (applicationContext as SwipeCleanApplication).appContainer
        val settings = appContainer.settingsRepository.currentSettings
        if (!settings.weeklyReminderEnabled) {
            return Result.success()
        }

        return try {
            val stats = appContainer.repository.getActionableReminderStats(settings)
            if (stats.photoCount >= MIN_PHOTOS_TO_NOTIFY) {
                ReminderNotificationHelper.postReminder(
                    context = applicationContext,
                    photoCount = stats.photoCount,
                    bytes = stats.totalBytes,
                    thresholdDays = settings.ageThresholdDays,
                )
            }
            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            Result.retry()
        }
    }

    companion object {
        const val MIN_PHOTOS_TO_NOTIFY = 3
    }
}
