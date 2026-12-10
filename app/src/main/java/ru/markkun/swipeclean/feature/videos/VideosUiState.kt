package ru.markkun.swipeclean.feature.videos

import ru.markkun.swipeclean.core.permissions.MediaPermissionState
import ru.markkun.swipeclean.core.videos.VideoItem

/**
 * Фильтр списка видео по минимальному размеру файла.
 */
enum class VideoSizeFilter(
    val label: String,
    val minSizeBytes: Long,
) {
    ALL("Все", 0L),
    OVER_50_MB("> 50 МБ", 50L * 1024L * 1024L),
    OVER_200_MB("> 200 МБ", 200L * 1024L * 1024L),
}

/**
 * Снимок выбранных видео на момент запуска системного диалога удаления в корзину.
 */
data class PendingVideosTrashBatch(
    val mediaIds: List<Long>,
    val count: Int,
    val totalBytes: Long,
)

/**
 * Состояние экрана «Крупные видео».
 */
data class VideosUiState(
    val permissionState: MediaPermissionState = MediaPermissionState.DENIED,
    val isLoading: Boolean = false,
    val hasLoadedOnce: Boolean = false,
    val allVideos: List<VideoItem> = emptyList(),
    val selectedFilter: VideoSizeFilter = VideoSizeFilter.ALL,
    val selectedIds: Set<Long> = emptySet(),
    val pendingTrashBatch: PendingVideosTrashBatch? = null,
) {
    val filteredVideos: List<VideoItem>
        get() = if (selectedFilter.minSizeBytes <= 0L) {
            allVideos
        } else {
            allVideos.filter { it.sizeBytes >= selectedFilter.minSizeBytes }
        }

    val selectedCount: Int
        get() = allVideos.count { it.mediaId in selectedIds }

    val selectedTotalBytes: Long
        get() = allVideos.filter { it.mediaId in selectedIds }.sumOf { it.sizeBytes }
}

/**
 * Одноразовые UI-события экрана «Крупные видео».
 */
sealed interface VideosEvent {
    data class ShowTrashConfirmed(val count: Int, val formattedSize: String) : VideosEvent
    data object ShowTrashCancelled : VideosEvent
    data class ShowTrashError(val details: String) : VideosEvent
    data class ShowLoadError(val details: String) : VideosEvent
    data object ShowNoPlayerFound : VideosEvent
}
