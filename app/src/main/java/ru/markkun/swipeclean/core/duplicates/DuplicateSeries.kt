package ru.markkun.swipeclean.core.duplicates

import ru.markkun.swipeclean.core.database.MediaIndexEntity

data class DuplicateSeries(
    val seriesId: String,
    val bucketName: String,
    val items: List<MediaIndexEntity>,
    val bestMediaId: Long,
    val maxDateTaken: Long,
    val reclaimableBytes: Long,
    val extraPhotoCount: Int,
)

data class DuplicatesSummary(
    val seriesCount: Int = 0,
    val extraPhotoCount: Int = 0,
    val reclaimableBytes: Long = 0L,
)

fun List<DuplicateSeries>.toSummary(): DuplicatesSummary = DuplicatesSummary(
    seriesCount = size,
    extraPhotoCount = sumOf { it.extraPhotoCount },
    reclaimableBytes = sumOf { it.reclaimableBytes },
)
