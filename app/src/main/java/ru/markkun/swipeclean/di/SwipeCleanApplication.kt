package ru.markkun.swipeclean.di

import android.app.Application

class SwipeCleanApplication : Application() {
    lateinit var appContainer: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        appContainer = AppContainer(this)
    }
}
