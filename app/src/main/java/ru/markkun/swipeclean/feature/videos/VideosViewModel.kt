package ru.markkun.swipeclean.feature.videos

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import ru.markkun.swipeclean.core.format.FileSizeFormatter
import ru.markkun.swipeclean.core.permissions.MediaPermissionState
import ru.markkun.swipeclean.core.settings.SettingsRepository
import ru.markkun.swipeclean.core.videos.VideoStoreDataSource
import ru.markkun.swipeclean.di.AppContainer

/**
 * Управляет загрузкой крупных видео, фильтрацией, выбором и перемещением в корзину.
 */
class VideosViewModel(
    private val videoStoreDataSource: VideoStoreDataSource,
    private val settingsRepository: SettingsRepository,
) : ViewModel() {

    private var loadJob: Job? = null

    private val _uiState = MutableStateFlow(VideosUiState())
    val uiState: StateFlow<VideosUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<VideosEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<VideosEvent> = _events.asSharedFlow()

    fun syncPermissionState(
        newState: MediaPermissionState,
        forceReload: Boolean = false,
    ) {
        val current = _uiState.value
        val previousState = current.permissionState
        _uiState.update { it.copy(permissionState = newState) }

        if (newState == MediaPermissionState.DENIED) {
            loadJob?.cancel()
            _uiState.update {
                it.copy(
                    isLoading = false,
                    allVideos = emptyList(),
                    selectedIds = emptySet(),
                    pendingTrashBatch = null,
                )
            }
            return
        }

        if (forceReload || previousState != newState || !current.hasLoadedOnce) {
            refreshVideos()
        }
    }

    fun refreshVideos() {
        if (_uiState.value.permissionState == MediaPermissionState.DENIED) {
            _uiState.update { it.copy(isLoading = false) }
            return
        }

        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            try {
                val loaded = videoStoreDataSource.loadVideos()
                val loadedIds = loaded.mapTo(HashSet(loaded.size)) { it.mediaId }
                _uiState.update { state ->
                    state.copy(
                        isLoading = false,
                        hasLoadedOnce = true,
                        allVideos = loaded,
                        selectedIds = state.selectedIds.filterTo(mutableSetOf()) { it in loadedIds },
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                _uiState.update { it.copy(isLoading = false) }
                _events.tryEmit(
                    VideosEvent.ShowLoadError(t.localizedMessage ?: t.javaClass.simpleName),
                )
            }
        }
    }

    fun selectFilter(filter: VideoSizeFilter) {
        _uiState.update { it.copy(selectedFilter = filter) }
    }

    fun toggleSelection(mediaId: Long) {
        _uiState.update { state ->
            val updated = if (mediaId in state.selectedIds) {
                state.selectedIds - mediaId
            } else {
                state.selectedIds + mediaId
            }
            state.copy(selectedIds = updated)
        }
    }

    fun clearSelection() {
        _uiState.update { it.copy(selectedIds = emptySet()) }
    }

    fun prepareTrashUris(): List<Uri> {
        val state = _uiState.value
        val selected = state.allVideos.filter { it.mediaId in state.selectedIds }
        if (selected.isEmpty()) return emptyList()

        val batch = PendingVideosTrashBatch(
            mediaIds = selected.map { it.mediaId },
            count = selected.size,
            totalBytes = selected.sumOf { it.sizeBytes },
        )
        _uiState.update { it.copy(pendingTrashBatch = batch) }
        return selected.map { it.contentUri }
    }

    fun onTrashLaunchFailed(error: Throwable) {
        _uiState.update { it.copy(pendingTrashBatch = null) }
        _events.tryEmit(
            VideosEvent.ShowTrashError(error.localizedMessage ?: error.javaClass.simpleName),
        )
    }

    fun onTrashRequestResult(isConfirmed: Boolean) {
        val batch = _uiState.value.pendingTrashBatch
        _uiState.update { it.copy(pendingTrashBatch = null) }

        if (isConfirmed && batch != null) {
            val trashedIds = batch.mediaIds.toSet()
            _uiState.update { state ->
                state.copy(
                    allVideos = state.allVideos.filterNot { it.mediaId in trashedIds },
                    selectedIds = state.selectedIds - trashedIds,
                )
            }
            viewModelScope.launch {
                settingsRepository.recordFreedSpace(batch.count, batch.totalBytes)
                _events.tryEmit(
                    VideosEvent.ShowTrashConfirmed(
                        count = batch.count,
                        formattedSize = FileSizeFormatter.format(batch.totalBytes),
                    ),
                )
                refreshVideos()
            }
        } else {
            _events.tryEmit(VideosEvent.ShowTrashCancelled)
        }
    }

    fun notifyNoPlayerFound() {
        _events.tryEmit(VideosEvent.ShowNoPlayerFound)
    }

    companion object {
        fun factory(appContainer: AppContainer): ViewModelProvider.Factory {
            return object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return VideosViewModel(
                        videoStoreDataSource = appContainer.videoStoreDataSource,
                        settingsRepository = appContainer.settingsRepository,
                    ) as T
                }
            }
        }
    }
}
