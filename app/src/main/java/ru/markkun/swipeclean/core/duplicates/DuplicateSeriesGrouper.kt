package ru.markkun.swipeclean.core.duplicates

import ru.markkun.swipeclean.core.database.MediaIndexEntity
import ru.markkun.swipeclean.core.database.UserStatus
import java.util.Locale

object DuplicateSeriesGrouper {

    const val MAX_TIME_GAP_MS = 90_000L
    const val DEFAULT_MAX_HAMMING_DISTANCE = 10
    const val DEFAULT_MAX_ANCHOR_DRIFT = 14

    private val itemComparator = compareBy<MediaIndexEntity>(
        { it.dateTaken },
        { it.mediaId },
    )

    private val bestItemComparator = compareBy<MediaIndexEntity>(
        { it.blurScore ?: -1f },
        { it.sizeBytes },
        { it.dateTaken },
        { it.mediaId },
    )

    private val seriesComparator = compareByDescending<DuplicateSeries> {
        it.maxDateTaken
    }.thenByDescending {
        it.bestMediaId
    }

    fun group(
        items: List<MediaIndexEntity>,
        maxTimeGapMs: Long = MAX_TIME_GAP_MS,
        maxHammingDistance: Int = DEFAULT_MAX_HAMMING_DISTANCE,
        maxAnchorDrift: Int = DEFAULT_MAX_ANCHOR_DRIFT,
    ): List<DuplicateSeries> {
        val eligibleByBucket = items
            .filter { it.userStatus == UserStatus.UNSEEN && it.dHash != null }
            .groupBy { it.bucketName.trim().lowercase(Locale.ROOT) }

        val seriesList = mutableListOf<DuplicateSeries>()

        for (bucketItems in eligibleByBucket.values) {
            if (bucketItems.size < 2) continue

            val sorted = bucketItems.sortedWith(itemComparator)
            var cluster = mutableListOf(sorted.first())
            var anchor = sorted.first()

            for (index in 1 until sorted.size) {
                val current = sorted[index]
                val prev = cluster.last()

                val withinTimeGap = current.dateTaken - prev.dateTaken <= maxTimeGapMs
                val withinStepDistance = DHashCalculator.hammingDistance(
                    prev.dHash!!,
                    current.dHash!!,
                ) <= maxHammingDistance
                val withinAnchorDrift = DHashCalculator.hammingDistance(
                    anchor.dHash!!,
                    current.dHash!!,
                ) <= maxAnchorDrift

                if (withinTimeGap && withinStepDistance && withinAnchorDrift) {
                    cluster.add(current)
                } else {
                    if (cluster.size >= 2) {
                        seriesList.add(buildSeries(cluster))
                    }
                    cluster = mutableListOf(current)
                    anchor = current
                }
            }

            if (cluster.size >= 2) {
                seriesList.add(buildSeries(cluster))
            }
        }

        return seriesList.sortedWith(seriesComparator)
    }

    private fun buildSeries(cluster: List<MediaIndexEntity>): DuplicateSeries {
        val bestMediaId = cluster.maxWith(bestItemComparator).mediaId
        val maxDateTaken = cluster.maxOf { it.dateTaken }
        val reclaimableBytes = cluster
            .filter { it.mediaId != bestMediaId }
            .sumOf { it.sizeBytes }
        val extraPhotoCount = cluster.size - 1
        val seriesId = "${cluster.first().mediaId}_${cluster.last().mediaId}_${cluster.size}"
        val displayBucketName = cluster.first().bucketName

        return DuplicateSeries(
            seriesId = seriesId,
            bucketName = displayBucketName,
            items = cluster.toList(),
            bestMediaId = bestMediaId,
            maxDateTaken = maxDateTaken,
            reclaimableBytes = reclaimableBytes,
            extraPhotoCount = extraPhotoCount,
        )
    }
}
