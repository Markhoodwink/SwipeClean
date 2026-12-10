package ru.markkun.swipeclean.core.domain

import ru.markkun.swipeclean.core.database.MediaIndexEntity

data class DeckSummary(
    val deckType: DeckType,
    val count: Int,
    val totalSizeBytes: Long,
)

data class DeckItemUi(
    val entity: MediaIndexEntity,
    val smartScore: Int,
    val smartReasonLabel: String,
)

data class GalleryStats(
    val totalCount: Int = 0,
    val totalSizeBytes: Long = 0L,
    val keptCount: Int = 0,
    val snoozedCount: Int = 0,
    val trashQueueCount: Int = 0,
    val trashQueueSizeBytes: Long = 0L,
)
