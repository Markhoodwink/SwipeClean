package ru.markkun.swipeclean.core.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import ru.markkun.swipeclean.core.database.MediaCategory
import ru.markkun.swipeclean.core.database.MediaIndexEntity
import ru.markkun.swipeclean.core.database.UserStatus

class DeckFilterLogicTest {

    private val nowMillis = 1_750_000_000_000L
    private val sevenDaysMillis = DeckRules.CAMERA_OLD_THRESHOLD_MILLIS

    @Test
    fun `computeStaleIdChunks splits over 1200 stale IDs into chunks of 500`() {
        val activeIds = (1L..250L).toList()
        val roomIds = (1L..1500L).toList()

        val chunks = DeckRules.computeStaleIdChunks(roomIds, activeIds)

        assertEquals(3, chunks.size)
        assertEquals(500, chunks[0].size)
        assertEquals(500, chunks[1].size)
        assertEquals(250, chunks[2].size)
        assertEquals(251L, chunks.first().first())
        assertEquals(1500L, chunks.last().last())
    }

    @Test
    fun `camera old deck respects exact 7 day boundary and excludes non camera`() {
        val exactlySevenDays = entity(
            mediaId = 1L,
            bucketName = "Camera",
            dateTaken = nowMillis - sevenDaysMillis,
        )
        val oneMilliTooNew = entity(
            mediaId = 2L,
            bucketName = "Camera",
            dateTaken = nowMillis - sevenDaysMillis + 1L,
        )
        val olderThanSevenDays = entity(
            mediaId = 3L,
            bucketName = "DCIM",
            dateTaken = nowMillis - sevenDaysMillis - 10_000L,
        )
        val oldDownload = entity(
            mediaId = 4L,
            bucketName = "Downloads",
            dateTaken = nowMillis - sevenDaysMillis - 10_000L,
        )

        val result = DeckRules.filterForDeck(
            items = listOf(exactlySevenDays, oneMilliTooNew, olderThanSevenDays, oldDownload),
            deckType = DeckType.CAMERA_OLD,
            nowMillis = nowMillis,
        )

        assertEquals(listOf(3L, 1L), result.map { it.mediaId })
    }

    @Test
    fun `keep and trash queue items are excluded from all decks`() {
        val keptCamera = entity(
            mediaId = 1L,
            bucketName = "Camera",
            dateTaken = nowMillis - sevenDaysMillis - 1000L,
            userStatus = UserStatus.KEEP,
        )
        val trashedScreenshot = entity(
            mediaId = 2L,
            bucketName = "Screenshots",
            category = MediaCategory.SCREENSHOT,
            userStatus = UserStatus.TRASH_QUEUE,
        )
        val keptMessenger = entity(
            mediaId = 3L,
            bucketName = "Telegram",
            category = MediaCategory.MESSENGER,
            userStatus = UserStatus.KEEP,
        )
        val trashedSnoozeTimestamp = entity(
            mediaId = 4L,
            bucketName = "Camera",
            userStatus = UserStatus.TRASH_QUEUE,
            snoozeUntil = nowMillis - 5_000L,
        )

        val items = listOf(keptCamera, trashedScreenshot, keptMessenger, trashedSnoozeTimestamp)

        DeckType.entries.forEach { deckType ->
            assertEquals(
                "Expected empty deck for $deckType",
                emptyList<Long>(),
                DeckRules.filterForDeck(items, deckType, nowMillis).map { it.mediaId },
            )
        }
    }

    @Test
    fun `expired ttl deck distinguishes active snoozes from expired snoozes and sorts properly`() {
        val expiredEarlier = entity(
            mediaId = 10L,
            dateTaken = 500L,
            userStatus = UserStatus.SNOOZED,
            snoozeUntil = nowMillis - 1_000L,
        )
        val expiredOnBoundaryTieA = entity(
            mediaId = 20L,
            dateTaken = 400L,
            userStatus = UserStatus.SNOOZED,
            snoozeUntil = nowMillis,
        )
        val expiredOnBoundaryTieB = entity(
            mediaId = 15L,
            dateTaken = 400L,
            userStatus = UserStatus.SNOOZED,
            snoozeUntil = nowMillis,
        )
        val activeSnooze = entity(
            mediaId = 30L,
            dateTaken = 100L,
            userStatus = UserStatus.SNOOZED,
            snoozeUntil = nowMillis + 1L,
        )
        val nullSnooze = entity(
            mediaId = 40L,
            dateTaken = 100L,
            userStatus = UserStatus.SNOOZED,
            snoozeUntil = null,
        )
        val unseenWithPastSnooze = entity(
            mediaId = 50L,
            dateTaken = 100L,
            userStatus = UserStatus.UNSEEN,
            snoozeUntil = nowMillis - 10_000L,
        )

        val result = DeckRules.filterForDeck(
            items = listOf(
                activeSnooze,
                expiredOnBoundaryTieA,
                nullSnooze,
                expiredEarlier,
                unseenWithPastSnooze,
                expiredOnBoundaryTieB,
            ),
            deckType = DeckType.EXPIRED_TTL,
            nowMillis = nowMillis,
        )

        assertEquals(listOf(10L, 15L, 20L), result.map { it.mediaId })
    }

    @Test
    fun `screenshots and messengers filter by category and sort newest first with mediaId tiebreak`() {
        val s1 = entity(
            mediaId = 2L,
            dateTaken = 1000L,
            category = MediaCategory.SCREENSHOT,
        )
        val s2 = entity(
            mediaId = 1L,
            dateTaken = 1000L,
            category = MediaCategory.SCREENSHOT,
        )
        val s3 = entity(
            mediaId = 3L,
            dateTaken = 500L,
            category = MediaCategory.SCREENSHOT,
        )
        val m1 = entity(
            mediaId = 4L,
            dateTaken = 800L,
            category = MediaCategory.MESSENGER,
        )
        val m2 = entity(
            mediaId = 5L,
            dateTaken = 200L,
            category = MediaCategory.MESSENGER,
        )

        val all = listOf(s1, s2, s3, m1, m2)

        assertEquals(
            listOf(2L, 1L, 3L),
            DeckRules.filterForDeck(all, DeckType.SCREENSHOTS, nowMillis).map { it.mediaId },
        )
        assertEquals(
            listOf(4L, 5L),
            DeckRules.filterForDeck(all, DeckType.MESSENGERS, nowMillis).map { it.mediaId },
        )
    }

    @Test
    fun `smart feed filters min score excludes faces and sorts by score then newest`() {
        val faceStudy = entity(
            mediaId = 1L,
            dateTaken = nowMillis,
            category = MediaCategory.STUDY_TEXT,
            hasFace = true,
            isDocumentLike = true,
        )
        val lowScoreMessenger = entity(
            mediaId = 2L,
            dateTaken = nowMillis,
            category = MediaCategory.MESSENGER,
        )
        val freshScreenshot = entity(
            mediaId = 3L,
            dateTaken = nowMillis - 1_000L,
            category = MediaCategory.SCREENSHOT,
        )
        val freshStudy = entity(
            mediaId = 4L,
            dateTaken = nowMillis - 5_000L,
            category = MediaCategory.STUDY_TEXT,
            textCharCount = 60,
            textBlockCount = 4,
            isDocumentLike = true,
        )
        val newerThresholdScreenshot = entity(
            mediaId = 5L,
            dateTaken = nowMillis - SmartJunkScorer.THREE_DAYS_MILLIS,
            category = MediaCategory.SCREENSHOT,
        )

        val result = DeckRules.filterDeckItemsUi(
            items = listOf(faceStudy, lowScoreMessenger, freshScreenshot, freshStudy, newerThresholdScreenshot),
            deckType = DeckType.SMART_FEED,
            nowMillis = nowMillis,
        )

        // freshStudy = 70, freshScreenshot = 50 (-1s), newerThresholdScreenshot = 50 (-3d)
        assertEquals(listOf(4L, 3L, 5L), result.map { it.entity.mediaId })
        assertEquals(70, result[0].smartScore)
        assertEquals("Текст без лиц", result[0].smartReasonLabel)
        assertEquals(50, result[1].smartScore)
        assertEquals("Свежий скриншот", result[1].smartReasonLabel)
    }

    @Test
    fun `recent week deck includes unseen items newer than 7 days newest first`() {
        val boundaryOld = entity(
            mediaId = 1L,
            dateTaken = nowMillis - sevenDaysMillis,
        )
        val newerA = entity(
            mediaId = 2L,
            dateTaken = nowMillis - sevenDaysMillis + 1L,
        )
        val newerB = entity(
            mediaId = 3L,
            dateTaken = nowMillis - 1_000L,
            hasFace = true,
        )

        val result = DeckRules.filterDeckItemsUi(
            items = listOf(boundaryOld, newerA, newerB),
            deckType = DeckType.RECENT_WEEK,
            nowMillis = nowMillis,
        )

        assertEquals(listOf(3L, 2L), result.map { it.entity.mediaId })
        assertEquals("Фото с людьми", result[0].smartReasonLabel)
    }

    @Test
    fun `study text deck requires study or document flag without faces sorted newest first`() {
        val studyWithFace = entity(
            mediaId = 1L,
            dateTaken = nowMillis,
            category = MediaCategory.STUDY_TEXT,
            hasFace = true,
            isDocumentLike = true,
        )
        val documentLikeOther = entity(
            mediaId = 2L,
            dateTaken = nowMillis - 10_000L,
            category = MediaCategory.OTHER,
            isDocumentLike = true,
        )
        val studyCategory = entity(
            mediaId = 3L,
            dateTaken = nowMillis - 5_000L,
            category = MediaCategory.STUDY_TEXT,
        )
        val plainOther = entity(
            mediaId = 4L,
            dateTaken = nowMillis,
            category = MediaCategory.OTHER,
        )

        val result = DeckRules.filterForDeck(
            items = listOf(studyWithFace, documentLikeOther, studyCategory, plainOther),
            deckType = DeckType.STUDY_TEXT,
            nowMillis = nowMillis,
        )

        assertEquals(listOf(3L, 2L), result.map { it.mediaId })
    }

    @Test
    fun `study text deck excludes screenshots even when document like with text`() {
        val textScreenshot = entity(
            mediaId = 10L,
            bucketName = "Screenshots",
            dateTaken = nowMillis,
            textCharCount = 120,
            textBlockCount = 5,
            isDocumentLike = true,
            category = MediaCategory.SCREENSHOT,
        )
        val notebookPhoto = entity(
            mediaId = 11L,
            bucketName = "Camera",
            dateTaken = nowMillis - 1_000L,
            textCharCount = 90,
            textBlockCount = 4,
            isDocumentLike = true,
            category = MediaCategory.STUDY_TEXT,
        )

        val items = listOf(textScreenshot, notebookPhoto)

        assertEquals(
            listOf(11L),
            DeckRules.filterForDeck(items, DeckType.STUDY_TEXT, nowMillis).map { it.mediaId },
        )
        assertEquals(
            listOf(10L),
            DeckRules.filterForDeck(items, DeckType.SCREENSHOTS, nowMillis).map { it.mediaId },
        )
        assertEquals(
            setOf(10L, 11L),
            DeckRules.filterForDeck(items, DeckType.SMART_FEED, nowMillis).map { it.mediaId }.toSet(),
        )
    }

    @Test
    fun `burst detection identifies camera photos within 60 seconds and ignores non camera`() {
        val cam1 = entity(mediaId = 1L, bucketName = "Camera", dateTaken = nowMillis - 120_000L)
        val cam2 = entity(mediaId = 2L, bucketName = "Camera", dateTaken = nowMillis - 70_000L)
        val camNonBurst = entity(mediaId = 3L, bucketName = "DCIM", dateTaken = nowMillis)
        val nonCam1 = entity(mediaId = 4L, bucketName = "Downloads", dateTaken = nowMillis - 10_000L)
        val nonCam2 = entity(mediaId = 5L, bucketName = "Downloads", dateTaken = nowMillis - 5_000L)

        val burstIds = DeckRules.computeBurstCameraIds(
            listOf(camNonBurst, nonCam2, cam2, nonCam1, cam1),
        )

        assertEquals(setOf(1L, 2L), burstIds)
    }

    @Test
    fun `buildDeckSummaries and buildGalleryStats aggregate counts and sizes accurately`() {
        val items = listOf(
            entity(
                mediaId = 1L,
                bucketName = "Camera",
                dateTaken = nowMillis - sevenDaysMillis - 1_000L,
                sizeBytes = 100L,
                userStatus = UserStatus.UNSEEN,
            ),
            entity(
                mediaId = 2L,
                bucketName = "Screenshots",
                sizeBytes = 200L,
                category = MediaCategory.SCREENSHOT,
                userStatus = UserStatus.UNSEEN,
            ),
            entity(
                mediaId = 3L,
                bucketName = "Telegram",
                sizeBytes = 300L,
                category = MediaCategory.MESSENGER,
                userStatus = UserStatus.UNSEEN,
            ),
            entity(
                mediaId = 4L,
                sizeBytes = 400L,
                userStatus = UserStatus.SNOOZED,
                snoozeUntil = nowMillis - 10L,
            ),
            entity(
                mediaId = 5L,
                sizeBytes = 500L,
                userStatus = UserStatus.SNOOZED,
                snoozeUntil = nowMillis + 60_000L,
            ),
            entity(
                mediaId = 6L,
                sizeBytes = 600L,
                userStatus = UserStatus.KEEP,
            ),
            entity(
                mediaId = 7L,
                sizeBytes = 700L,
                userStatus = UserStatus.TRASH_QUEUE,
            ),
        )

        val summaries = DeckRules.buildDeckSummaries(items, nowMillis)
        assertEquals(
            listOf(
                DeckSummary(DeckType.SMART_FEED, count = 1, totalSizeBytes = 200L),
                DeckSummary(DeckType.RECENT_WEEK, count = 2, totalSizeBytes = 500L),
                DeckSummary(DeckType.STUDY_TEXT, count = 0, totalSizeBytes = 0L),
                DeckSummary(DeckType.EXPIRED_TTL, count = 1, totalSizeBytes = 400L),
                DeckSummary(DeckType.SCREENSHOTS, count = 1, totalSizeBytes = 200L),
                DeckSummary(DeckType.MESSENGERS, count = 1, totalSizeBytes = 300L),
                DeckSummary(DeckType.CAMERA_OLD, count = 1, totalSizeBytes = 100L),
            ),
            summaries,
        )

        val stats = DeckRules.buildGalleryStats(items)
        assertEquals(
            GalleryStats(
                totalCount = 7,
                totalSizeBytes = 2800L,
                keptCount = 1,
                snoozedCount = 2,
                trashQueueCount = 1,
                trashQueueSizeBytes = 700L,
            ),
            stats,
        )
    }

    @Test
    fun `fromRouteArg parses routeArg and enum name case insensitively`() {
        assertEquals(DeckType.SMART_FEED, DeckType.fromRouteArg("smart_feed"))
        assertEquals(DeckType.RECENT_WEEK, DeckType.fromRouteArg("RECENT_WEEK"))
        assertEquals(DeckType.STUDY_TEXT, DeckType.fromRouteArg("study_text"))
        assertEquals(DeckType.CAMERA_OLD, DeckType.fromRouteArg("camera_old"))
        assertEquals(DeckType.EXPIRED_TTL, DeckType.fromRouteArg("EXPIRED_TTL"))
        assertEquals(DeckType.SCREENSHOTS, DeckType.fromRouteArg(" Screenshots "))
        assertEquals(DeckType.MESSENGERS, DeckType.fromRouteArg("messengers"))
        assertNull(DeckType.fromRouteArg(null))
        assertNull(DeckType.fromRouteArg(""))
        assertNull(DeckType.fromRouteArg("unknown"))
    }

    @Test
    fun `dynamic ageThresholdDays adjusts recent and camera old boundaries`() {
        val twoDaysAgo = entity(
            mediaId = 1L,
            bucketName = "Camera",
            dateTaken = nowMillis - 2L * 86_400_000L,
        )
        val fiveDaysAgo = entity(
            mediaId = 2L,
            bucketName = "Camera",
            dateTaken = nowMillis - 5L * 86_400_000L,
        )
        val twentyDaysAgo = entity(
            mediaId = 3L,
            bucketName = "Camera",
            dateTaken = nowMillis - 20L * 86_400_000L,
        )
        val items = listOf(twoDaysAgo, fiveDaysAgo, twentyDaysAgo)

        assertEquals(
            listOf(1L),
            DeckRules.filterForDeck(items, DeckType.RECENT_WEEK, nowMillis, ageThresholdDays = 3).map { it.mediaId },
        )
        assertEquals(
            listOf(3L, 2L),
            DeckRules.filterForDeck(items, DeckType.CAMERA_OLD, nowMillis, ageThresholdDays = 3).map { it.mediaId },
        )
        assertEquals(
            listOf(1L, 2L),
            DeckRules.filterForDeck(items, DeckType.RECENT_WEEK, nowMillis, ageThresholdDays = 14).map { it.mediaId },
        )
        assertEquals(
            listOf(3L),
            DeckRules.filterForDeck(items, DeckType.CAMERA_OLD, nowMillis, ageThresholdDays = 14).map { it.mediaId },
        )
        assertEquals(
            listOf(1L, 2L, 3L),
            DeckRules.filterForDeck(items, DeckType.RECENT_WEEK, nowMillis, ageThresholdDays = 30).map { it.mediaId },
        )
        assertEquals(
            emptyList<Long>(),
            DeckRules.filterForDeck(items, DeckType.CAMERA_OLD, nowMillis, ageThresholdDays = 30).map { it.mediaId },
        )
    }

    @Test
    fun `excludedBuckets filters out matching buckets case insensitively across decks and summaries`() {
        val camOld = entity(
            mediaId = 1L,
            bucketName = "Camera",
            dateTaken = nowMillis - sevenDaysMillis - 1000L,
            sizeBytes = 100L,
        )
        val workDocs = entity(
            mediaId = 2L,
            bucketName = "WorkDocs",
            category = MediaCategory.STUDY_TEXT,
            isDocumentLike = true,
            sizeBytes = 250L,
        )
        val tgPhoto = entity(
            mediaId = 3L,
            bucketName = "Telegram",
            category = MediaCategory.MESSENGER,
            sizeBytes = 300L,
        )
        val items = listOf(camOld, workDocs, tgPhoto)
        val excluded = setOf(" workdocs ", "TELEGRAM")

        assertEquals(
            emptyList<Long>(),
            DeckRules.filterForDeck(items, DeckType.STUDY_TEXT, nowMillis, excludedBuckets = excluded).map { it.mediaId },
        )
        assertEquals(
            emptyList<Long>(),
            DeckRules.filterForDeck(items, DeckType.MESSENGERS, nowMillis, excludedBuckets = excluded).map { it.mediaId },
        )
        assertEquals(
            listOf(1L),
            DeckRules.filterForDeck(items, DeckType.CAMERA_OLD, nowMillis, excludedBuckets = excluded).map { it.mediaId },
        )

        val summaries = DeckRules.buildDeckSummaries(items, nowMillis, excludedBuckets = excluded)
        assertEquals(0, summaries.first { it.deckType == DeckType.STUDY_TEXT }.count)
        assertEquals(0, summaries.first { it.deckType == DeckType.MESSENGERS }.count)
        assertEquals(1, summaries.first { it.deckType == DeckType.CAMERA_OLD }.count)
    }

    private fun entity(
        mediaId: Long,
        bucketName: String = "Other",
        dateTaken: Long = nowMillis,
        sizeBytes: Long = 1024L,
        textCharCount: Int = 0,
        textBlockCount: Int = 0,
        hasFace: Boolean = false,
        isDocumentLike: Boolean = false,
        category: MediaCategory = MediaCategory.OTHER,
        userStatus: UserStatus = UserStatus.UNSEEN,
        snoozeUntil: Long? = null,
    ): MediaIndexEntity = MediaIndexEntity(
        mediaId = mediaId,
        contentUri = "content://media/external/images/media/$mediaId",
        bucketName = bucketName,
        dateTaken = dateTaken,
        sizeBytes = sizeBytes,
        textCharCount = textCharCount,
        textBlockCount = textBlockCount,
        hasFace = hasFace,
        isDocumentLike = isDocumentLike,
        category = category,
        userStatus = userStatus,
        snoozeUntil = snoozeUntil,
        indexedAt = nowMillis,
    )
}
