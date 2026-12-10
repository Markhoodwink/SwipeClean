package ru.markkun.swipeclean.di

import android.content.Context
import ru.markkun.swipeclean.R
import ru.markkun.swipeclean.core.database.SwipeCleanDatabase
import ru.markkun.swipeclean.core.domain.SwipeCleanRepository
import ru.markkun.swipeclean.core.mediastore.MediaStoreDataSource

class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val database: SwipeCleanDatabase by lazy {
        SwipeCleanDatabase.create(appContext)
    }

    val mediaIndexDao by lazy {
        database.mediaIndexDao()
    }

    val mediaStoreDataSource: MediaStoreDataSource by lazy {
        MediaStoreDataSource(
            contentResolver = appContext.contentResolver,
            defaultBucketName = appContext.getString(R.string.default_bucket_name),
        )
    }

    val repository: SwipeCleanRepository by lazy {
        SwipeCleanRepository(
            mediaStoreDataSource = mediaStoreDataSource,
            mediaIndexDao = mediaIndexDao,
        )
    }
}
