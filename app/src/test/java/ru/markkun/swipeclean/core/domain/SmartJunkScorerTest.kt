package ru.markkun.swipeclean.core.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.markkun.swipeclean.core.database.MediaCategory
import ru.markkun.swipeclean.core.database.MediaIndexEntity

class SmartJunkScorerTest {

    private val nowMillis = 1_750_000_000_000L

    @Test
    fun `face protection forces score 0 even with study screenshot burst and heavy file`() {
        val entity = entity(
            mediaId = 1L,
            dateTaken = nowMillis - SmartJunkScorer.THIRTY_DAYS_MILLIS - 1_000L,
            sizeBytes = SmartJunkScorer.HEAVY_FILE_BYTES + 1_000L,
            textCharCount = 120,
            textBlockCount = 8,
            hasFace = true,
            isDocumentLike = true,
            category = MediaCategory.SCREENSHOT,
        )

        val result = SmartJunkScorer.score(
            entity = entity,
            nowMillis = nowMillis,
            isPartOfBurst = true,
        )

        assertEquals(0, result.score)
        assertEquals("Фото с людьми", result.reasonLabel)
    }

    @Test
    fun `fresh study photo scores higher than old random photo`() {
        val freshStudy = entity(
            mediaId = 1L,
            dateTaken = nowMillis - 60_000L,
            textCharCount = 80,
            textBlockCount = 4,
            isDocumentLike = true,
            category = MediaCategory.STUDY_TEXT,
        )
        val oldRandom = entity(
            mediaId = 2L,
            dateTaken = nowMillis - SmartJunkScorer.THIRTY_DAYS_MILLIS - 1_000L,
            category = MediaCategory.OTHER,
        )

        val studyScore = SmartJunkScorer.score(freshStudy, nowMillis)
        val oldScore = SmartJunkScorer.score(oldRandom, nowMillis)

        assertEquals(70, studyScore.score)
        assertEquals("Текст без лиц", studyScore.reasonLabel)
        assertEquals(15, oldScore.score)
        assertEquals("Старое фото", oldScore.reasonLabel)
        assertTrue(studyScore.score > oldScore.score)
    }

    @Test
    fun `screenshot messenger burst aging and heavy bonuses add up accurately`() {
        val freshScreenshot = entity(
            mediaId = 1L,
            dateTaken = nowMillis - SmartJunkScorer.THREE_DAYS_MILLIS,
            category = MediaCategory.SCREENSHOT,
        )
        val oldScreenshot = entity(
            mediaId = 2L,
            dateTaken = nowMillis - SmartJunkScorer.SEVEN_DAYS_MILLIS,
            category = MediaCategory.SCREENSHOT,
        )
        val messengerBurstHeavy = entity(
            mediaId = 3L,
            dateTaken = nowMillis - 10_000L,
            sizeBytes = SmartJunkScorer.HEAVY_FILE_BYTES,
            category = MediaCategory.MESSENGER,
        )
        val plainHeavy = entity(
            mediaId = 4L,
            dateTaken = nowMillis - 10_000L,
            sizeBytes = SmartJunkScorer.HEAVY_FILE_BYTES,
            category = MediaCategory.OTHER,
        )
        val plainBurst = entity(
            mediaId = 5L,
            dateTaken = nowMillis - 10_000L,
            category = MediaCategory.OTHER,
        )
        val plainRecent = entity(
            mediaId = 6L,
            dateTaken = nowMillis - 10_000L,
            category = MediaCategory.OTHER,
        )

        val freshScreenshotRes = SmartJunkScorer.score(freshScreenshot, nowMillis)
        assertEquals(50, freshScreenshotRes.score)
        assertEquals("Свежий скриншот", freshScreenshotRes.reasonLabel)

        val oldScreenshotRes = SmartJunkScorer.score(oldScreenshot, nowMillis)
        assertEquals(40, oldScreenshotRes.score)
        assertEquals("Скриншот", oldScreenshotRes.reasonLabel)

        val messengerRes = SmartJunkScorer.score(messengerBurstHeavy, nowMillis, isPartOfBurst = true)
        assertEquals(50, messengerRes.score)
        assertEquals("Серия кадров", messengerRes.reasonLabel)

        val messengerOnlyRes = SmartJunkScorer.score(messengerBurstHeavy.copy(sizeBytes = 1024L), nowMillis)
        assertEquals(25, messengerOnlyRes.score)
        assertEquals("Мессенджер", messengerOnlyRes.reasonLabel)

        val heavyRes = SmartJunkScorer.score(plainHeavy, nowMillis)
        assertEquals(10, heavyRes.score)
        assertEquals("Крупный файл", heavyRes.reasonLabel)

        val burstRes = SmartJunkScorer.score(plainBurst, nowMillis, isPartOfBurst = true)
        assertEquals(15, burstRes.score)
        assertEquals("Серия кадров", burstRes.reasonLabel)

        val recentRes = SmartJunkScorer.score(plainRecent, nowMillis)
        assertEquals(0, recentRes.score)
        assertEquals("Снимок", recentRes.reasonLabel)
    }

    @Test
    fun `score is clamped at 100 and document without text threshold gets document label`() {
        val maxed = entity(
            mediaId = 1L,
            dateTaken = nowMillis,
            sizeBytes = SmartJunkScorer.HEAVY_FILE_BYTES + 500L,
            isDocumentLike = true,
            category = MediaCategory.SCREENSHOT,
        )
        val result = SmartJunkScorer.score(maxed, nowMillis, isPartOfBurst = true)

        // 50 (isStudyOrText) + 20 (fresh) + 30 (screenshot) + 15 (burst) + 10 (heavy) = 125 -> 100
        assertEquals(100, result.score)
        assertEquals("Документ или экран", result.reasonLabel)
    }

    private fun entity(
        mediaId: Long,
        dateTaken: Long = nowMillis,
        sizeBytes: Long = 1024L,
        textCharCount: Int = 0,
        textBlockCount: Int = 0,
        hasFace: Boolean = false,
        isDocumentLike: Boolean = false,
        category: MediaCategory = MediaCategory.OTHER,
    ): MediaIndexEntity = MediaIndexEntity(
        mediaId = mediaId,
        contentUri = "content://media/external/images/media/$mediaId",
        bucketName = "Camera",
        dateTaken = dateTaken,
        sizeBytes = sizeBytes,
        textCharCount = textCharCount,
        textBlockCount = textBlockCount,
        hasFace = hasFace,
        isDocumentLike = isDocumentLike,
        category = category,
        indexedAt = nowMillis,
    )
}
