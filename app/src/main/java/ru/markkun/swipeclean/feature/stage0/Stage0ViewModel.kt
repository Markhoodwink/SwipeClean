package ru.markkun.swipeclean.feature.stage0

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import ru.markkun.swipeclean.core.database.MediaIndexDao
import ru.markkun.swipeclean.core.database.MediaIndexEntity
import ru.markkun.swipeclean.core.format.FileSizeFormatter
import ru.markkun.swipeclean.core.mediastore.MediaItem
import ru.markkun.swipeclean.core.mediastore.MediaStoreDataSource
import ru.markkun.swipeclean.core.permissions.MediaPermissionState
import ru.markkun.swipeclean.di.AppContainer

data class PendingTrashBatch(
    val mediaIds: Set<Long>,
    val count: Int,
    val totalBytes: Long,
)

data class Stage0UiState(
    val permissionState: MediaPermissionState = MediaPermissionState.DENIED,
    val isLoading: Boolean = false,
    val items: List<MediaItem> = emptyList(),
    val selectedIds: Set<Long> = emptySet(),
    val pendingTrashBatch: PendingTrashBatch? = null,
) {
    val totalCount: Int
        get() = items.size

    val totalSizeBytes: Long
        get() = items.sumOf { it.sizeBytes }

    val selectedCount: Int
        get() = selectedIds.size

    val selectedSizeBytes: Long
        get() = items.asSequence()
            .filter { it.mediaId in selectedIds }
            .sumOf { it.sizeBytes }
}

sealed interface Stage0Event {
    data class ShowTrashConfirmed(val count: Int, val formattedSize: String) : Stage0Event
    data object ShowTrashCancelled : Stage0Event
    data class ShowTrashError(val details: String) : Stage0Event
    data class ShowLoadError(val details: String) : Stage0Event
}

class Stage0ViewModel(
    private val mediaStoreDataSource: MediaStoreDataSource,
    private val mediaIndexDao: MediaIndexDao,
) : ViewModel() {

    private val _uiState = MutableStateFlow(Stage0UiState())
    val uiState: StateFlow<Stage0UiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<Stage0Event>(extraBufferCapacity = 4)
    val events: SharedFlow<Stage0Event> = _events.asSharedFlow()

    fun syncPermissionState(newState: MediaPermissionState, forceReload: Boolean = false) {
        val currentState = _uiState.value.permissionState
        _uiState.update { it.copy(permissionState = newState) }

        if (newState == MediaPermissionState.DENIED) {
            _uiState.update {
                it.copy(
                    isLoading = false,
                    items = emptyList(),
                    selectedIds = emptySet(),
                    pendingTrashBatch = null,
                )
            }
            return
        }

        if (forceReload || currentState != newState || _uiState.value.items.isEmpty()) {
            loadGallery()
        }
    }

    fun loadGallery() {
        if (_uiState.value.permissionState == MediaPermissionState.DENIED) return

        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            try {
                val loadedItems = mediaStoreDataSource.loadImages()
                val loadedIds = loadedItems.mapTo(HashSet(loadedItems.size)) { it.mediaId }

                launch(Dispatchers.IO) {
                    syncDatabaseIndex(loadedItems)
                }

                _uiState.update { state ->
                    state.copy(
                        isLoading = false,
                        items = loadedItems,
                        selectedIds = state.selectedIds.filterTo(HashSet()) { it in loadedIds },
                    )
                }
            } catch (t: Throwable) {
                _uiState.update { it.copy(isLoading = false) }
                _events.tryEmit(
                    Stage0Event.ShowLoadError(t.localizedMessage ?: t.javaClass.simpleName),
                )
            }
        }
    }

    private suspend fun syncDatabaseIndex(items: List<MediaItem>) {
        val existingIds = mediaIndexDao.getAllMediaIds().toHashSet()
        val now = System.currentTimeMillis()
        val newEntities = items.asSequence()
            .filter { it.mediaId !in existingIds }
            .map { item ->
                MediaIndexEntity(
                    mediaId = item.mediaId,
                    contentUri = item.contentUri.toString(),
                    bucketName = item.bucketName,
                    dateTaken = item.dateTakenMillis,
                    sizeBytes = item.sizeBytes,
                    indexedAt = now,
                )
            }
            .toList()

        if (newEntities.isNotEmpty()) {
            mediaIndexDao.upsertAll(newEntities)
        }
        mediaIndexDao.deleteMissingIds(items.map { it.mediaId })
    }

    fun toggleSelection(mediaId: Long) {
        _uiState.update { state ->
            val updated = state.selectedIds.toMutableSet()
            if (!updated.add(mediaId)) {
                updated.remove(mediaId)
            }
            state.copy(selectedIds = updated)
        }
    }

    fun clearSelection() {
        _uiState.update { it.copy(selectedIds = emptySet()) }
    }

    fun prepareTrashUris(): List<Uri> {
        val state = _uiState.value
        val selectedItems = state.items.filter { it.mediaId in state.selectedIds }
        if (selectedItems.isEmpty()) return emptyList()

        val batch = PendingTrashBatch(
            mediaIds = selectedItems.mapTo(HashSet(selectedItems.size)) { it.mediaId },
            count = selectedItems.size,
            totalBytes = selectedItems.sumOf { it.sizeBytes },
        )
        _uiState.update { it.copy(pendingTrashBatch = batch) }
        return selectedItems.map { it.contentUri }
    }

    fun onTrashLaunchFailed(error: Throwable) {
        _uiState.update { it.copy(pendingTrashBatch = null) }
        _events.tryEmit(
            Stage0Event.ShowTrashError(error.localizedMessage ?: error.javaClass.simpleName),
        )
    }

    fun onTrashRequestResult(isConfirmed: Boolean) {
        val batch = _uiState.value.pendingTrashBatch
        if (isConfirmed && batch != null) {
            _uiState.update { state ->
                state.copy(
                    pendingTrashBatch = null,
                    selectedIds = state.selectedIds - batch.mediaIds,
                )
            }
            _events.tryEmit(
                Stage0Event.ShowTrashConfirmed(
                    count = batch.count,
                    formattedSize = FileSizeFormatter.format(batch.totalBytes),
                ),
            )
            loadGallery()
        } else {
            _uiState.update { it.copy(pendingTrashBatch = null) }
            _events.tryEmit(Stage0Event.ShowTrashCancelled)
        }
    }

    companion object {
        fun factory(appContainer: AppContainer): ViewModelProvider.Factory {
            return object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return Stage0ViewModel(
                        mediaStoreDataSource = appContainer.mediaStoreDataSource,
                        mediaIndexDao = appContainer.mediaIndexDao,
                    ) as T
                }
            }
        }
    }
}
