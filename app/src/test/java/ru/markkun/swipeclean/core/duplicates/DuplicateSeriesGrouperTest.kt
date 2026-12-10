package ru.markkun.swipeclean.core.duplicates

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.markkun.swipeclean.core.database.MediaIndexEntity
import ru.markkun.swipeclean.core.database.UserStatus

class DuplicateSeriesGrouperTest {

    @Test
    fun `filters out non unseen items and items without dHash`() {
        val items = listOf(
            entity(id = 1, dateTaken = 1_000L, dHash = 0L, status = UserStatus.UNSEEN),
            entity(id = 2, dateTaken = 2_000L, dHash = 0L, status = UserStatus.KEEP),
            entity(id = 3, dateTaken = 3_000L, dHash = 0L, status = UserStatus.TRASH_QUEUE),
            entity(id = 4, dateTaken = 4_000L, dHash = 0L, status = UserStatus.SNOOZED),
            entity(id = 5, dateTaken = 5_000L, dHash = null, status = UserStatus.UNSEEN),
        )

        val result = DuplicateSeriesGrouper.group(items)
        assertTrue(result.isEmpty())
    }

    @Test
    fun `normalizes bucket names and separates distinct buckets`() {
        val items = listOf(
            entity(id = 1, bucket = "Camera", dateTaken = 10_000L, dHash = 0b0000L),
            entity(id = 2, bucket = "  camera ", dateTaken = 20_000L, dHash = 0b0001L),
            entity(id = 3, bucket = "Screenshots", dateTaken = 15_000L, dHash = 0b0000L),
        )

        val result = DuplicateSeriesGrouper.group(items)
        assertEquals(1, result.size)
        val series = result.single()
        assertEquals("Camera", series.bucketName)
        assertEquals(listOf(1L, 2L), series.items.map { it.mediaId })
    }

    @Test
    fun `splits clusters when time gap, step hamming, or anchor drift exceeds limits`() {
        // Cluster 1: 1 (anchor=0) -> 2 (step=8, anchor=8, gap=10s) -> 3 (step=8, anchor=16 > 14!)
        // Cluster 2 starts at 3 (anchor=16-bit hash): 3 -> 4 (step=4 from 3, anchor=4 from 3, gap=10s)
        // Cluster 3 separated by time gap > 90s: 5, 6
        val hash0 = 0L
        val hash8 = (1L shl 8) - 1L // bits 0..7 -> distance 8 from hash0
        val hash16 = (1L shl 16) - 1L // bits 0..15 -> distance 8 from hash8, distance 16 from hash0
        val hash16Plus4 = hash16 or (0b1111L shl 16) // distance 4 from hash16

        val items = listOf(
            entity(id = 1, dateTaken = 1_000L, dHash = hash0),
            entity(id = 2, dateTaken = 11_000L, dHash = hash8),
            entity(id = 3, dateTaken = 21_000L, dHash = hash16),
            entity(id = 4, dateTaken = 31_000L, dHash = hash16Plus4),
            entity(id = 5, dateTaken = 31_000L + 90_001L, dHash = hash16Plus4),
            entity(id = 6, dateTaken = 31_000L + 90_001L + 90_000L, dHash = hash16Plus4),
        )

        val result = DuplicateSeriesGrouper.group(items)
        assertEquals(3, result.size)

        // Sorted by maxDateTaken descending
        assertEquals(listOf(5L, 6L), result[0].items.map { it.mediaId })
        assertEquals(listOf(3L, 4L), result[1].items.map { it.mediaId })
        assertEquals(listOf(1L, 2L), result[2].items.map { it.mediaId })
    }

    @Test
    fun `splits clusters when consecutive hamming distance exceeds maxHammingDistance`() {
        val hash0 = 0L
        val hash11 = (1L shl 11) - 1L // 11 > DEFAULT_MAX_HAMMING_DISTANCE (10)
        val items = listOf(
            entity(id = 1, dateTaken = 1_000L, dHash = hash0),
            entity(id = 2, dateTaken = 2_000L, dHash = hash0),
            entity(id = 3, dateTaken = 3_000L, dHash = hash11),
            entity(id = 4, dateTaken = 4_000L, dHash = hash11),
        )

        val result = DuplicateSeriesGrouper.group(items)
        assertEquals(2, result.size)
        assertEquals(listOf(3L, 4L), result[0].items.map { it.mediaId })
        assertEquals(listOf(1L, 2L), result[1].items.map { it.mediaId })
    }

    @Test
    fun `picks best item by blurScore then sizeBytes then dateTaken then mediaId`() {
        val byBlur = listOf(
            entity(id = 1, dateTaken = 1_000L, dHash = 0L, blurScore = 10f, sizeBytes = 5_000L),
            entity(id = 2, dateTaken = 2_000L, dHash = 0L, blurScore = 25f, sizeBytes = 1_000L),
            entity(id = 3, dateTaken = 3_000L, dHash = 0L, blurScore = null, sizeBytes = 9_000L),
        )
        val bySize = listOf(
            entity(id = 10, dateTaken = 1_000L, dHash = 0L, blurScore = 20f, sizeBytes = 2_000L),
            entity(id = 11, dateTaken = 2_000L, dHash = 0L, blurScore = 20f, sizeBytes = 4_000L),
        )
        val byDateAndId = listOf(
            entity(id = 20, dateTaken = 5_000L, dHash = 0L, blurScore = null, sizeBytes = 1_000L),
            entity(id = 21, dateTaken = 5_000L, dHash = 0L, blurScore = null, sizeBytes = 1_000L),
        )

        val blurSeries = DuplicateSeriesGrouper.group(byBlur).single()
        assertEquals(2L, blurSeries.bestMediaId)
        assertEquals(14_000L, blurSeries.reclaimableBytes)
        assertEquals(2, blurSeries.extraPhotoCount)
        assertEquals("1_3_3", blurSeries.seriesId)
        assertEquals(3_000L, blurSeries.maxDateTaken)

        val sizeSeries = DuplicateSeriesGrouper.group(bySize).single()
        assertEquals(11L, sizeSeries.bestMediaId)
        assertEquals(2_000L, sizeSeries.reclaimableBytes)

        val idTieSeries = DuplicateSeriesGrouper.group(byDateAndId).single()
        assertEquals(21L, idTieSeries.bestMediaId)
    }

    @Test
    fun `sorts series with equal maxDateTaken by bestMediaId descending and computes summary`() {
        val items = listOf(
            entity(id = 1, bucket = "A", dateTaken = 10_000L, dHash = 0L, sizeBytes = 100L),
            entity(id = 2, bucket = "A", dateTaken = 10_000L, dHash = 0L, sizeBytes = 200L),
            entity(id = 3, bucket = "B", dateTaken = 10_000L, dHash = 0L, sizeBytes = 300L),
            entity(id = 4, bucket = "B", dateTaken = 10_000L, dHash = 0L, sizeBytes = 400L),
        )

        val result = DuplicateSeriesGrouper.group(items)
        assertEquals(listOf(4L, 2L), result.map { it.bestMediaId })

        val summary = result.toSummary()
        assertEquals(2, summary.seriesCount)
        assertEquals(2, summary.extraPhotoCount)
        assertEquals(400L, summary.reclaimableBytes)

        assertEquals(DuplicatesSummary(), emptyList<DuplicateSeries>().toSummary())
    }

    private fun entity(
        id: Long,
        bucket: String = "Camera",
        dateTaken: Long,
        sizeBytes: Long = 1_000L,
        dHash: Long? = 0L,
        blurScore: Float? = null,
        status: UserStatus = UserStatus.UNSEEN,
    ): MediaIndexEntity = MediaIndexEntity(
        mediaId = id,
        contentUri = "content://media/external/images/media/$id",
        bucketName = bucket,
        dateTaken = dateTaken,
        sizeBytes = sizeBytes,
        dHash = dHash,
        blurScore = blurScore,
        userStatus = status,
        indexedAt = 1_000L,
    )
}
