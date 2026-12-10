package ru.markkun.swipeclean.core.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppSettingsTest {

    @Test
    fun `default settings match expected defaults`() {
        val settings = AppSettings()

        assertEquals(7, settings.ageThresholdDays)
        assertEquals(7L * 86_400_000L, settings.ageThresholdMillis)
        assertTrue(settings.excludedBuckets.isEmpty())
        assertFalse(settings.weeklyReminderEnabled)
        assertEquals(0L, settings.totalFreedBytes)
        assertEquals(0, settings.totalTrashedCount)
    }

    @Test
    fun `age threshold sanitization accepts allowed values and falls back otherwise`() {
        for (allowed in AppSettings.ALLOWED_AGE_THRESHOLD_DAYS) {
            assertEquals(allowed, AppSettings.sanitizeAgeThresholdDays(allowed))
            assertEquals(allowed, AppSettings().withAgeThresholdDays(allowed).ageThresholdDays)
        }

        val invalidValues = listOf(-10, 0, 1, 5, 10, 21, 90)
        for (invalid in invalidValues) {
            assertEquals(AppSettings.DEFAULT_AGE_THRESHOLD_DAYS, AppSettings.sanitizeAgeThresholdDays(invalid))
            assertEquals(
                AppSettings.DEFAULT_AGE_THRESHOLD_DAYS,
                AppSettings(ageThresholdDays = 14).withAgeThresholdDays(invalid).ageThresholdDays,
            )
        }
    }

    @Test
    fun `bucket normalization trims and lowercases with root locale`() {
        assertEquals("whatsapp images", AppSettings.normalizeBucketName("  WhatsApp Images  "))
        assertEquals("camera", AppSettings.normalizeBucketName("CAMERA"))
        assertEquals("", AppSettings.normalizeBucketName("   \t "))
    }

    @Test
    fun `toggling buckets adds removes and ignores blank names`() {
        val initial = AppSettings()

        val withCamera = initial.withToggledBucket("  Camera ")
        assertTrue(withCamera.isBucketExcluded("CAMERA"))
        assertTrue(withCamera.isBucketExcluded("camera"))
        assertFalse(withCamera.isBucketExcluded("Screenshots"))

        val withBlankIgnored = withCamera.withToggledBucket("   ")
        assertEquals(withCamera, withBlankIgnored)

        val toggledOff = withCamera.withToggledBucket("camera")
        assertFalse(toggledOff.isBucketExcluded("Camera"))
        assertTrue(toggledOff.excludedBuckets.isEmpty())
    }

    @Test
    fun `isBucketExcluded returns false for blank bucket names`() {
        val settings = AppSettings(excludedBuckets = setOf("camera"))
        assertFalse(settings.isBucketExcluded(""))
        assertFalse(settings.isBucketExcluded("   "))
    }

    @Test
    fun `recorded freed space accumulates and guards against negative inputs`() {
        val initial = AppSettings()

        val unchangedZero = initial.withRecordedFreedSpace(count = 0, bytes = 0L)
        assertEquals(initial, unchangedZero)

        val unchangedNegative = initial.withRecordedFreedSpace(count = -3, bytes = -100L)
        assertEquals(initial, unchangedNegative)

        val partialNegativeCount = initial.withRecordedFreedSpace(count = -2, bytes = 2048L)
        assertEquals(0, partialNegativeCount.totalTrashedCount)
        assertEquals(2048L, partialNegativeCount.totalFreedBytes)

        val partialNegativeBytes = partialNegativeCount.withRecordedFreedSpace(count = 3, bytes = -500L)
        assertEquals(3, partialNegativeBytes.totalTrashedCount)
        assertEquals(2048L, partialNegativeBytes.totalFreedBytes)

        val accumulated = partialNegativeBytes.withRecordedFreedSpace(count = 4, bytes = 4096L)
        assertEquals(7, accumulated.totalTrashedCount)
        assertEquals(6144L, accumulated.totalFreedBytes)
    }

    @Test
    fun `repository updates state flow and persists changes via storage`() {
        val fakeStorage = InMemorySettingsStorage(
            initial = AppSettings(ageThresholdDays = 14),
        )
        val repository = SettingsRepository(fakeStorage)

        assertEquals(14, repository.currentSettings.ageThresholdDays)
        assertEquals(0, fakeStorage.saveCalls)

        repository.setAgeThresholdDays(30)
        repository.toggleBucketExcluded("Screenshots")
        repository.setWeeklyReminderEnabled(true)
        repository.recordFreedSpace(count = 5, bytes = 1_024_000L)

        val current = repository.settings.value
        assertEquals(30, current.ageThresholdDays)
        assertTrue(current.isBucketExcluded("screenshots"))
        assertTrue(current.weeklyReminderEnabled)
        assertEquals(5, current.totalTrashedCount)
        assertEquals(1_024_000L, current.totalFreedBytes)
        assertEquals(current, fakeStorage.stored)
        assertEquals(4, fakeStorage.saveCalls)
    }

    private class InMemorySettingsStorage(
        initial: AppSettings = AppSettings(),
    ) : SettingsStorage {
        var stored: AppSettings = initial
            private set
        var saveCalls: Int = 0
            private set

        override fun load(): AppSettings = stored

        override fun save(settings: AppSettings) {
            stored = settings
            saveCalls++
        }
    }
}
