package ru.markkun.swipeclean.core.settings

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class SettingsRepository(
    private val storage: SettingsStorage,
) {
    constructor(context: Context) : this(SharedPreferencesSettingsStorage(context.applicationContext))

    private val lock = Any()
    private val _settings = MutableStateFlow(storage.load())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    val currentSettings: AppSettings
        get() = settings.value

    fun setAgeThresholdDays(days: Int) {
        updateSettings { current ->
            current.withAgeThresholdDays(days)
        }
    }

    fun toggleBucketExcluded(bucketName: String) {
        updateSettings { current ->
            current.withToggledBucket(bucketName)
        }
    }

    fun setWeeklyReminderEnabled(enabled: Boolean) {
        updateSettings { current ->
            current.withWeeklyReminderEnabled(enabled)
        }
    }

    fun recordFreedSpace(count: Int, bytes: Long) {
        updateSettings { current ->
            current.withRecordedFreedSpace(count = count, bytes = bytes)
        }
    }

    private fun updateSettings(transform: (AppSettings) -> AppSettings) {
        synchronized(lock) {
            val current = _settings.value
            val updated = transform(current)
            if (updated != current) {
                _settings.value = updated
                storage.save(updated)
            }
        }
    }
}

internal class SharedPreferencesSettingsStorage(
    context: Context,
) : SettingsStorage {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    override fun load(): AppSettings {
        val rawDays = prefs.getInt(KEY_AGE_THRESHOLD_DAYS, AppSettings.DEFAULT_AGE_THRESHOLD_DAYS)
        val rawBuckets = prefs.getStringSet(KEY_EXCLUDED_BUCKETS, emptySet()).orEmpty()
        val normalizedBuckets = rawBuckets
            .mapNotNull { name ->
                AppSettings.normalizeBucketName(name).takeIf { it.isNotEmpty() }
            }
            .toSet()

        return AppSettings(
            ageThresholdDays = AppSettings.sanitizeAgeThresholdDays(rawDays),
            excludedBuckets = normalizedBuckets,
            weeklyReminderEnabled = prefs.getBoolean(KEY_WEEKLY_REMINDER_ENABLED, false),
            totalFreedBytes = prefs.getLong(KEY_TOTAL_FREED_BYTES, 0L).coerceAtLeast(0L),
            totalTrashedCount = prefs.getInt(KEY_TOTAL_TRASHED_COUNT, 0).coerceAtLeast(0),
        )
    }

    override fun save(settings: AppSettings) {
        val sanitizedBuckets = settings.excludedBuckets
            .mapNotNull { name ->
                AppSettings.normalizeBucketName(name).takeIf { it.isNotEmpty() }
            }
            .toHashSet()

        prefs.edit {
            putInt(
                KEY_AGE_THRESHOLD_DAYS,
                AppSettings.sanitizeAgeThresholdDays(settings.ageThresholdDays),
            )
            putStringSet(KEY_EXCLUDED_BUCKETS, sanitizedBuckets)
            putBoolean(KEY_WEEKLY_REMINDER_ENABLED, settings.weeklyReminderEnabled)
            putLong(KEY_TOTAL_FREED_BYTES, settings.totalFreedBytes.coerceAtLeast(0L))
            putInt(KEY_TOTAL_TRASHED_COUNT, settings.totalTrashedCount.coerceAtLeast(0))
        }
    }

    companion object {
        private const val PREFS_NAME = "swipeclean_prefs"
        private const val KEY_AGE_THRESHOLD_DAYS = "age_threshold_days"
        private const val KEY_EXCLUDED_BUCKETS = "excluded_buckets"
        private const val KEY_WEEKLY_REMINDER_ENABLED = "weekly_reminder_enabled"
        private const val KEY_TOTAL_FREED_BYTES = "total_freed_bytes"
        private const val KEY_TOTAL_TRASHED_COUNT = "total_trashed_count"
    }
}
