package ru.markkun.swipeclean.feature.duplicates

import android.net.Uri
import androidx.core.net.toUri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import ru.markkun.swipeclean.core.domain.SwipeCleanRepository
import ru.markkun.swipeclean.core.format.FileSizeFormatter
import ru.markkun.swipeclean.core.settings.SettingsRepository
import ru.markkun.swipeclean.di.AppContainer

class DuplicatesViewModel(
    private val repository: SwipeCleanRepository,
    private val settingsRepository: SettingsRepository,
) : ViewModel() {

    private var isDecisionInFlight: Boolean = false
    private var isUndoInFlight: Boolean = false

    private val _uiState = MutableStateFlow(DuplicatesUiState())
    val uiState: StateFlow<DuplicatesUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<DuplicatesEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<DuplicatesEvent> = _events.asSharedFlow()

    init {
        viewModelScope.launch {
            repository.observeDuplicateSeries().collect { seriesList ->
                _uiState.update { state ->
                    state.copy(
                        decisionState = DuplicatesSessionReducer.onSeriesListUpdated(
                            state = state.decisionState,
                            newSeriesList = seriesList,
                        ),
                    )
                }
            }
        }

        viewModelScope.launch {
            repository.observeTrashQueue().collect { queueItems ->
                _uiState.update { state ->
                    state.copy(trashQueueItems = queueItems)
                }
            }
        }
    }

    fun selectPhoto(mediaId: Long) {
        _uiState.update { state ->
            state.copy(
                decisionState = DuplicatesSessionReducer.selectPhoto(state.decisionState, mediaId),
            )
        }
    }

    fun togglePhotoKeep(mediaId: Long) {
        _uiState.update { state ->
            state.copy(
                decisionState = DuplicatesSessionReducer.togglePhotoKeep(state.decisionState, mediaId),
            )
        }
    }

    fun applyCurrentSelection() {
        applySeriesDecision(keepAll = false)
    }

    fun keepAllInCurrentSeries() {
        applySeriesDecision(keepAll = true)
    }

    fun undoLastSeries() {
        if (isUndoInFlight || isDecisionInFlight) return
        val prepared = DuplicatesSessionReducer.prepareUndo(_uiState.value.decisionState) ?: return
        val (updatedDecisionState, record) = prepared
        isUndoInFlight = true
        _uiState.update { it.copy(decisionState = updatedDecisionState) }

        viewModelScope.launch {
            try {
                repository.restoreSeriesToUnseen(record.allMediaIds)
                _events.tryEmit(DuplicatesEvent.ShowUndone)
            } catch (_: Throwable) {
                _uiState.update { state ->
                    state.copy(
                        decisionState = DuplicatesSessionReducer.rollbackUndo(
                            state = state.decisionState,
                            record = record,
                        ),
                    )
                }
            } finally {
                isUndoInFlight = false
            }
        }
    }

    fun prepareTrashUris(): List<Uri> {
        val queueItems = _uiState.value.trashQueueItems
        if (queueItems.isEmpty()) return emptyList()

        val batch = PendingDuplicatesTrashBatch(
            mediaIds = queueItems.map { it.mediaId },
            count = queueItems.size,
            totalBytes = queueItems.sumOf { it.sizeBytes },
        )
        _uiState.update { it.copy(pendingTrashBatch = batch) }
        return queueItems.map { it.contentUri.toUri() }
    }

    fun onTrashLaunchFailed(error: Throwable) {
        _uiState.update { it.copy(pendingTrashBatch = null) }
        _events.tryEmit(
            DuplicatesEvent.ShowTrashError(error.localizedMessage ?: error.javaClass.simpleName),
        )
    }

    fun onTrashRequestResult(isConfirmed: Boolean) {
        val batch = _uiState.value.pendingTrashBatch
        _uiState.update { it.copy(pendingTrashBatch = null) }
        if (isConfirmed && batch != null) {
            _uiState.update { state ->
                state.copy(
                    decisionState = DuplicatesSessionReducer.removeUndoRecordsByMediaIds(
                        state = state.decisionState,
                        mediaIds = batch.mediaIds,
                    ),
                )
            }
            viewModelScope.launch {
                repository.onTrashConfirmed(batch.mediaIds)
                settingsRepository.recordFreedSpace(batch.count, batch.totalBytes)
                _events.tryEmit(
                    DuplicatesEvent.ShowTrashConfirmed(
                        count = batch.count,
                        formattedSize = FileSizeFormatter.format(batch.totalBytes),
                    ),
                )
            }
        } else {
            _events.tryEmit(DuplicatesEvent.ShowTrashCancelled)
        }
    }

    fun clearTrashQueue() {
        val restoredCount = _uiState.value.trashQueueCount
        if (restoredCount == 0) return

        _uiState.update { state ->
            state.copy(
                decisionState = DuplicatesSessionReducer.removeUndoRecordsWithTrashedItems(
                    state = state.decisionState,
                ),
            )
        }
        viewModelScope.launch {
            repository.clearTrashQueue()
            _events.tryEmit(DuplicatesEvent.ShowQueueCleared(restoredCount = restoredCount))
        }
    }

    private fun applySeriesDecision(keepAll: Boolean) {
        if (isDecisionInFlight || isUndoInFlight) return
        val decision = DuplicatesSessionReducer.buildDecision(
            state = _uiState.value.decisionState,
            keepAll = keepAll,
        ) ?: return
        isDecisionInFlight = true

        viewModelScope.launch {
            try {
                repository.applySeriesDecision(
                    keepIds = decision.keptIds,
                    trashIds = decision.trashedIds,
                )
                _uiState.update { state ->
                    state.copy(
                        decisionState = DuplicatesSessionReducer.commitDecision(
                            state = state.decisionState,
                            decision = decision,
                        ),
                    )
                }
            } finally {
                isDecisionInFlight = false
            }
        }
    }

    companion object {
        fun factory(appContainer: AppContainer): ViewModelProvider.Factory {
            return object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return DuplicatesViewModel(
                        repository = appContainer.repository,
                        settingsRepository = appContainer.settingsRepository,
                    ) as T
                }
            }
        }
    }
}
