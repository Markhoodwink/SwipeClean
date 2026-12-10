package ru.markkun.swipeclean.feature.swipe

import ru.markkun.swipeclean.core.database.MediaIndexEntity
import ru.markkun.swipeclean.core.domain.DeckItemUi
import ru.markkun.swipeclean.core.domain.DeckType
import ru.markkun.swipeclean.core.settings.AppSettings

data class SwipeSessionStats(
    val keptCount: Int = 0,
    val snoozedCount: Int = 0,
    val trashedCount: Int = 0,
)

data class PendingSwipeTrashBatch(
    val mediaIds: List<Long>,
    val count: Int,
    val totalBytes: Long,
)

data class SwipeUiState(
    val deckType: DeckType,
    val ageThresholdDays: Int = AppSettings.DEFAULT_AGE_THRESHOLD_DAYS,
    val isLoading: Boolean = true,
    val items: List<DeckItemUi> = emptyList(),
    val initialTotalCount: Int = 0,
    val canUndo: Boolean = false,
    val selectedSnoozeDuration: SnoozeDuration = SnoozeDuration.SEVEN_DAYS,
    val sessionStats: SwipeSessionStats = SwipeSessionStats(),
    val trashQueueItems: List<MediaIndexEntity> = emptyList(),
    val pendingTrashBatch: PendingSwipeTrashBatch? = null,
) {
    val currentItem: DeckItemUi?
        get() = items.firstOrNull()

    val nextItemsToPrefetch: List<DeckItemUi>
        get() = items.drop(1).take(2)

    val remainingCount: Int
        get() = items.size

    val trashQueueCount: Int
        get() = trashQueueItems.size

    val trashQueueSizeBytes: Long
        get() = trashQueueItems.sumOf { it.sizeBytes }

    val currentStepIndex: Int
        get() = if (items.isEmpty()) {
            initialTotalCount
        } else {
            (initialTotalCount - items.size + 1).coerceAtLeast(1)
        }
}

sealed interface SwipeEvent {
    data class ShowTrashConfirmed(val count: Int, val formattedSize: String) : SwipeEvent
    data object ShowTrashCancelled : SwipeEvent
    data class ShowTrashError(val details: String) : SwipeEvent
    data class ShowQueueCleared(val restoredCount: Int) : SwipeEvent
    data object ShowUndone : SwipeEvent
}
