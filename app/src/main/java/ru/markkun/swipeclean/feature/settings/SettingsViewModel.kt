package ru.markkun.swipeclean.feature.settings

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import ru.markkun.swipeclean.core.domain.SwipeCleanRepository
import ru.markkun.swipeclean.core.notifications.ReminderNotificationHelper
import ru.markkun.swipeclean.core.notifications.WeeklyReminderScheduler
import ru.markkun.swipeclean.core.settings.SettingsRepository
import ru.markkun.swipeclean.core.worker.MediaIndexScheduler
import ru.markkun.swipeclean.di.AppContainer

class SettingsViewModel(
    private val settingsRepository: SettingsRepository,
    private val repository: SwipeCleanRepository,
    private val weeklyReminderScheduler: WeeklyReminderScheduler,
    private val mediaIndexScheduler: MediaIndexScheduler,
) : ViewModel() {

    private val isBusy = MutableStateFlow(false)

    val uiState: StateFlow<SettingsUiState> = combine(
        settingsRepository.settings,
        repository.observeBucketCounts(),
        isBusy,
    ) { settings, bucketCounts, busy ->
        val buckets = bucketCounts.map { bucket ->
            BucketFilterItem(
                bucketName = bucket.bucketName,
                photoCount = bucket.photoCount,
                isExcluded = settings.isBucketExcluded(bucket.bucketName),
            )
        }
        SettingsUiState(
            settings = settings,
            buckets = buckets,
            isBusy = busy,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = SettingsUiState(settings = settingsRepository.currentSettings),
    )

    private val _events = MutableSharedFlow<SettingsEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<SettingsEvent> = _events.asSharedFlow()

    fun selectAgeThresholdDays(days: Int) {
        settingsRepository.setAgeThresholdDays(days)
    }

    fun toggleBucketExcluded(bucketName: String) {
        settingsRepository.toggleBucketExcluded(bucketName)
    }

    fun setWeeklyReminderEnabled(enabled: Boolean) {
        settingsRepository.setWeeklyReminderEnabled(enabled)
        weeklyReminderScheduler.syncSchedule(enabled)
    }

    fun sendTestNotification(context: Context) {
        val appContext = context.applicationContext
        if (!ReminderNotificationHelper.hasNotificationPermission(appContext)) {
            _events.tryEmit(SettingsEvent.ShowNotificationPermissionMissing)
            return
        }
        if (isBusy.value) return

        viewModelScope.launch {
            isBusy.value = true
            try {
                val settings = settingsRepository.currentSettings
                val stats = repository.getActionableReminderStats(settings)
                val posted = ReminderNotificationHelper.postReminder(
                    context = appContext,
                    photoCount = stats.photoCount,
                    bytes = stats.totalBytes,
                    thresholdDays = settings.ageThresholdDays,
                )
                if (posted) {
                    _events.tryEmit(SettingsEvent.ShowTestNotificationSent)
                } else {
                    _events.tryEmit(SettingsEvent.ShowNotificationPermissionMissing)
                }
            } catch (e: CancellationException) {
                throw e
            } finally {
                isBusy.value = false
            }
        }
    }

    fun resetKeepStatuses() {
        if (isBusy.value) return

        viewModelScope.launch {
            isBusy.value = true
            try {
                val resetCount = repository.resetKeepStatuses()
                _events.tryEmit(SettingsEvent.ShowKeepReset(resetCount))
            } catch (e: CancellationException) {
                throw e
            } finally {
                isBusy.value = false
            }
        }
    }

    fun rescanGallery() {
        if (isBusy.value) return

        viewModelScope.launch {
            isBusy.value = true
            try {
                repository.resetMlIndex()
                mediaIndexScheduler.enqueueImmediate(forceReplace = true)
                _events.tryEmit(SettingsEvent.ShowRescanStarted)
            } catch (e: CancellationException) {
                throw e
            } finally {
                isBusy.value = false
            }
        }
    }

    companion object {
        fun factory(appContainer: AppContainer): ViewModelProvider.Factory {
            return object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return SettingsViewModel(
                        settingsRepository = appContainer.settingsRepository,
                        repository = appContainer.repository,
                        weeklyReminderScheduler = appContainer.weeklyReminderScheduler,
                        mediaIndexScheduler = appContainer.mediaIndexScheduler,
                    ) as T
                }
            }
        }
    }
}
