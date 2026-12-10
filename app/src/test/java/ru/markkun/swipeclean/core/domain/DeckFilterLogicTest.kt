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
    fun `screenshots and messengers filter by category and sort oldest first with mediaId tiebreak`() {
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
            listOf(3L, 1L, 2L),
            DeckRules.filterForDeck(all, DeckType.SCREENSHOTS, nowMillis).map { it.mediaId },
        )
        assertEquals(
            listOf(5L, 4L),
            DeckRules.filterForDeck(all, DeckType.MESSENGERS, nowMillis).map { it.mediaId },
        )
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
                DeckSummary(DeckType.CAMERA_OLD, count = 1, totalSizeBytes = 100L),
                DeckSummary(DeckType.EXPIRED_TTL, count = 1, totalSizeBytes = 400L),
                DeckSummary(DeckType.SCREENSHOTS, count = 1, totalSizeBytes = 200L),
                DeckSummary(DeckType.MESSENGERS, count = 1, totalSizeBytes = 300L),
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
        assertEquals(DeckType.CAMERA_OLD, DeckType.fromRouteArg("camera_old"))
        assertEquals(DeckType.EXPIRED_TTL, DeckType.fromRouteArg("EXPIRED_TTL"))
        assertEquals(DeckType.SCREENSHOTS, DeckType.fromRouteArg(" Screenshots "))
        assertEquals(DeckType.MESSENGERS, DeckType.fromRouteArg("messengers"))
        assertNull(DeckType.fromRouteArg(null))
        assertNull(DeckType.fromRouteArg(""))
        assertNull(DeckType.fromRouteArg("unknown"))
    }

    private fun entity(
        mediaId: Long,
        bucketName: String = "Other",
        dateTaken: Long = nowMillis,
        sizeBytes: Long = 1024L,
        category: MediaCategory = MediaCategory.OTHER,
        userStatus: UserStatus = UserStatus.UNSEEN,
        snoozeUntil: Long? = null,
    ): MediaIndexEntity = MediaIndexEntity(
        mediaId = mediaId,
        contentUri = "content://media/external/images/media/$mediaId",
        bucketName = bucketName,
        dateTaken = dateTaken,
        sizeBytes = sizeBytes,
        category = category,
        userStatus = userStatus,
        snoozeUntil = snoozeUntil,
        indexedAt = nowMillis,
    )
}
