package ru.markkun.swipeclean.feature.home

import android.net.Uri
import androidx.core.net.toUri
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
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import ru.markkun.swipeclean.core.domain.SwipeCleanRepository
import ru.markkun.swipeclean.core.duplicates.toSummary
import ru.markkun.swipeclean.core.format.FileSizeFormatter
import ru.markkun.swipeclean.core.permissions.MediaPermissionState
import ru.markkun.swipeclean.core.settings.SettingsRepository
import ru.markkun.swipeclean.core.videos.VideoStoreDataSource
import ru.markkun.swipeclean.core.worker.MediaIndexScheduler
import ru.markkun.swipeclean.di.AppContainer

class HomeViewModel(
    private val repository: SwipeCleanRepository,
    private val mediaIndexScheduler: MediaIndexScheduler,
    private val settingsRepository: SettingsRepository,
    private val videoStoreDataSource: VideoStoreDataSource,
) : ViewModel() {

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<HomeEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<HomeEvent> = _events.asSharedFlow()

    private var syncJob: Job? = null

    init {
        viewModelScope.launch {
            repository.observeGalleryStats().collect { stats ->
                _uiState.update { it.copy(galleryStats = stats) }
            }
        }
        viewModelScope.launch {
            repository.observeDeckSummaries().collect { summaries ->
                _uiState.update { it.copy(deckSummaries = summaries) }
            }
        }
        viewModelScope.launch {
            repository.observeTrashQueue().collect { items ->
                _uiState.update { it.copy(trashQueueItems = items) }
            }
        }
        viewModelScope.launch {
            repository.observeIndexingProgress().collect { counts ->
                _uiState.update { it.copy(indexingCounts = counts) }
            }
        }
        viewModelScope.launch {
            repository.observeDuplicateSeries()
                .map { it.toSummary() }
                .collect { summary ->
                    _uiState.update { it.copy(duplicatesSummary = summary) }
                }
        }
        viewModelScope.launch {
            settingsRepository.settings.collect { settings ->
                _uiState.update { it.copy(ageThresholdDays = settings.ageThresholdDays) }
            }
        }
    }

    fun refreshVideosSummary(hasVideoAccess: Boolean) {
        if (!hasVideoAccess) {
            _uiState.update { it.copy(videosSummary = VideosHomeSummary(hasAccess = false)) }
            return
        }
        viewModelScope.launch {
            runCatching { videoStoreDataSource.loadVideos() }
                .onSuccess { videos ->
                    _uiState.update {
                        it.copy(
                            videosSummary = VideosHomeSummary(
                                hasAccess = true,
                                count = videos.size,
                                totalSizeBytes = videos.sumOf { v -> v.sizeBytes },
                            ),
                        )
                    }
                }
        }
    }

    fun syncPermissionState(newState: MediaPermissionState, forceSync: Boolean = false) {
        val previousState = _uiState.value.permissionState
        _uiState.update { it.copy(permissionState = newState) }

        if (newState == MediaPermissionState.DENIED) {
            syncJob?.cancel()
            _uiState.update {
                it.copy(
                    isSyncing = false,
                    pendingTrashBatch = null,
                )
            }
            return
        }

        if (forceSync || previousState != newState || !_uiState.value.hasLoadedOnce) {
            syncGallery()
        }
    }

    fun syncGallery(forceRescan: Boolean = false) {
        if (_uiState.value.permissionState == MediaPermissionState.DENIED) return
        if (syncJob?.isActive == true) return

        syncJob = viewModelScope.launch {
            _uiState.update { it.copy(isSyncing = true) }
            try {
                repository.syncWithMediaStore()
                _uiState.update { it.copy(isSyncing = false, hasLoadedOnce = true) }
                mediaIndexScheduler.schedulePeriodic()
                val hasPending = repository.getPendingMlBatch(1).isNotEmpty()
                if (forceRescan || hasPending) {
                    mediaIndexScheduler.enqueueImmediate(forceReplace = forceRescan)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                _uiState.update { it.copy(isSyncing = false) }
                _events.tryEmit(
                    HomeEvent.ShowSyncError(t.localizedMessage ?: t.javaClass.simpleName),
                )
            }
        }
    }

    fun rescanIndex() {
        if (_uiState.value.permissionState == MediaPermissionState.DENIED) return
        _events.tryEmit(HomeEvent.ShowRescanStarted)
        if (syncJob?.isActive == true) {
            mediaIndexScheduler.enqueueImmediate(forceReplace = true)
        } else {
            syncGallery(forceRescan = true)
        }
    }

    fun prepareTrashUris(): List<Uri> {
        val items = _uiState.value.trashQueueItems
        if (items.isEmpty()) return emptyList()

        val batch = PendingHomeTrashBatch(
            mediaIds = items.map { it.mediaId },
            count = items.size,
            totalBytes = items.sumOf { it.sizeBytes },
        )
        _uiState.update { it.copy(pendingTrashBatch = batch) }
        return items.map { it.contentUri.toUri() }
    }

    fun onTrashLaunchFailed(error: Throwable) {
        _uiState.update { it.copy(pendingTrashBatch = null) }
        _events.tryEmit(
            HomeEvent.ShowTrashError(error.localizedMessage ?: error.javaClass.simpleName),
        )
    }

    fun onTrashRequestResult(isConfirmed: Boolean) {
        val batch = _uiState.value.pendingTrashBatch
        _uiState.update { it.copy(pendingTrashBatch = null) }

        if (isConfirmed && batch != null) {
            viewModelScope.launch {
                try {
                    repository.onTrashConfirmed(batch.mediaIds)
                    settingsRepository.recordFreedSpace(batch.count, batch.totalBytes)
                    _events.tryEmit(
                        HomeEvent.ShowTrashConfirmed(
                            count = batch.count,
                            formattedSize = FileSizeFormatter.format(batch.totalBytes),
                        ),
                    )
                    syncGallery()
                } catch (e: CancellationException) {
                    throw e
                } catch (t: Throwable) {
                    _events.tryEmit(
                        HomeEvent.ShowTrashError(t.localizedMessage ?: t.javaClass.simpleName),
                    )
                }
            }
        } else {
            _events.tryEmit(HomeEvent.ShowTrashCancelled)
        }
    }

    fun clearTrashQueue() {
        val count = _uiState.value.trashQueueItems.size
        if (count == 0) return

        viewModelScope.launch {
            repository.clearTrashQueue()
            _events.tryEmit(HomeEvent.ShowQueueCleared(restoredCount = count))
        }
    }

    companion object {
        fun factory(appContainer: AppContainer): ViewModelProvider.Factory {
            return object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return HomeViewModel(
                        repository = appContainer.repository,
                        mediaIndexScheduler = appContainer.mediaIndexScheduler,
                        settingsRepository = appContainer.settingsRepository,
                        videoStoreDataSource = appContainer.videoStoreDataSource,
                    ) as T
                }
            }
        }
    }
}
