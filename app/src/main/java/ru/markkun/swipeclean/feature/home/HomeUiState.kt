package ru.markkun.swipeclean.feature.home

import ru.markkun.swipeclean.core.database.IndexingCounts
import ru.markkun.swipeclean.core.database.MediaIndexEntity
import ru.markkun.swipeclean.core.domain.DeckSummary
import ru.markkun.swipeclean.core.domain.GalleryStats
import ru.markkun.swipeclean.core.duplicates.DuplicatesSummary
import ru.markkun.swipeclean.core.permissions.MediaPermissionState
import ru.markkun.swipeclean.core.settings.AppSettings

data class VideosHomeSummary(
    val hasAccess: Boolean = false,
    val count: Int = 0,
    val totalSizeBytes: Long = 0L,
)

data class PendingHomeTrashBatch(
    val mediaIds: List<Long>,
    val count: Int,
    val totalBytes: Long,
)

data class HomeUiState(
    val permissionState: MediaPermissionState = MediaPermissionState.DENIED,
    val isSyncing: Boolean = false,
    val hasLoadedOnce: Boolean = false,
    val indexingCounts: IndexingCounts = IndexingCounts(),
    val galleryStats: GalleryStats = GalleryStats(),
    val deckSummaries: List<DeckSummary> = emptyList(),
    val duplicatesSummary: DuplicatesSummary = DuplicatesSummary(),
    val videosSummary: VideosHomeSummary = VideosHomeSummary(),
    val ageThresholdDays: Int = AppSettings.DEFAULT_AGE_THRESHOLD_DAYS,
    val trashQueueItems: List<MediaIndexEntity> = emptyList(),
    val pendingTrashBatch: PendingHomeTrashBatch? = null,
)

sealed interface HomeEvent {
    data class ShowTrashConfirmed(val count: Int, val formattedSize: String) : HomeEvent
    data object ShowTrashCancelled : HomeEvent
    data class ShowTrashError(val details: String) : HomeEvent
    data class ShowQueueCleared(val restoredCount: Int) : HomeEvent
    data class ShowSyncError(val details: String) : HomeEvent
    data object ShowRescanStarted : HomeEvent
}
