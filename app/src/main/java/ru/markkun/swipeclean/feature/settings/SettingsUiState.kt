package ru.markkun.swipeclean.feature.settings

import ru.markkun.swipeclean.core.settings.AppSettings

data class BucketFilterItem(
    val bucketName: String,
    val photoCount: Int,
    val isExcluded: Boolean,
)

data class SettingsUiState(
    val settings: AppSettings = AppSettings(),
    val buckets: List<BucketFilterItem> = emptyList(),
    val isBusy: Boolean = false,
)

sealed interface SettingsEvent {
    data class ShowKeepReset(val count: Int) : SettingsEvent
    data object ShowRescanStarted : SettingsEvent
    data object ShowTestNotificationSent : SettingsEvent
    data object ShowNotificationPermissionMissing : SettingsEvent
}
