package ru.markkun.swipeclean.core.settings

import java.util.Locale

interface SettingsStorage {
    fun load(): AppSettings
    fun save(settings: AppSettings)
}

data class AppSettings(
    val ageThresholdDays: Int = DEFAULT_AGE_THRESHOLD_DAYS,
    val excludedBuckets: Set<String> = emptySet(),
    val weeklyReminderEnabled: Boolean = false,
    val totalFreedBytes: Long = 0L,
    val totalTrashedCount: Int = 0,
) {
    val ageThresholdMillis: Long
        get() = ageThresholdDays.toLong() * MILLIS_PER_DAY

    fun isBucketExcluded(bucketName: String): Boolean {
        val normalized = normalizeBucketName(bucketName)
        return normalized.isNotEmpty() && normalized in excludedBuckets
    }

    fun withAgeThresholdDays(days: Int): AppSettings {
        return copy(ageThresholdDays = sanitizeAgeThresholdDays(days))
    }

    fun withToggledBucket(bucketName: String): AppSettings {
        val normalized = normalizeBucketName(bucketName)
        if (normalized.isEmpty()) return this

        val updated = if (normalized in excludedBuckets) {
            excludedBuckets - normalized
        } else {
            excludedBuckets + normalized
        }
        return copy(excludedBuckets = updated)
    }

    fun withWeeklyReminderEnabled(enabled: Boolean): AppSettings {
        return copy(weeklyReminderEnabled = enabled)
    }

    fun withRecordedFreedSpace(count: Int, bytes: Long): AppSettings {
        if (count <= 0 && bytes <= 0L) return this
        val safeCount = count.coerceAtLeast(0)
        val safeBytes = bytes.coerceAtLeast(0L)
        return copy(
            totalFreedBytes = totalFreedBytes + safeBytes,
            totalTrashedCount = totalTrashedCount + safeCount,
        )
    }

    companion object {
        const val DEFAULT_AGE_THRESHOLD_DAYS = 7
        const val MILLIS_PER_DAY = 86_400_000L
        val ALLOWED_AGE_THRESHOLD_DAYS = listOf(3, 7, 14, 30)

        fun normalizeBucketName(bucketName: String): String {
            return bucketName.trim().lowercase(Locale.ROOT)
        }

        fun sanitizeAgeThresholdDays(days: Int): Int {
            return if (days in ALLOWED_AGE_THRESHOLD_DAYS) days else DEFAULT_AGE_THRESHOLD_DAYS
        }
    }
}
