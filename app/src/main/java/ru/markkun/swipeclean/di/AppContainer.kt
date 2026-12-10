package ru.markkun.swipeclean.di

import android.content.Context
import ru.markkun.swipeclean.R
import ru.markkun.swipeclean.core.database.SwipeCleanDatabase
import ru.markkun.swipeclean.core.domain.SwipeCleanRepository
import ru.markkun.swipeclean.core.mediastore.MediaStoreDataSource
import ru.markkun.swipeclean.core.notifications.WeeklyReminderScheduler
import ru.markkun.swipeclean.core.settings.SettingsRepository
import ru.markkun.swipeclean.core.videos.VideoStoreDataSource
import ru.markkun.swipeclean.core.worker.MediaIndexScheduler

class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val database: SwipeCleanDatabase by lazy {
        SwipeCleanDatabase.create(appContext)
    }

    val mediaIndexDao by lazy {
        database.mediaIndexDao()
    }

    val settingsRepository: SettingsRepository by lazy {
        SettingsRepository(appContext)
    }

    val mediaStoreDataSource: MediaStoreDataSource by lazy {
        MediaStoreDataSource(
            contentResolver = appContext.contentResolver,
            defaultBucketName = appContext.getString(R.string.default_bucket_name),
        )
    }

    val videoStoreDataSource: VideoStoreDataSource by lazy {
        VideoStoreDataSource(
            contentResolver = appContext.contentResolver,
            defaultBucketName = appContext.getString(R.string.default_bucket_name),
        )
    }

    val repository: SwipeCleanRepository by lazy {
        SwipeCleanRepository(
            mediaStoreDataSource = mediaStoreDataSource,
            mediaIndexDao = mediaIndexDao,
            settingsRepository = settingsRepository,
        )
    }

    val mediaIndexScheduler: MediaIndexScheduler by lazy {
        MediaIndexScheduler(appContext)
    }

    val weeklyReminderScheduler: WeeklyReminderScheduler by lazy {
        WeeklyReminderScheduler(appContext)
    }
}
