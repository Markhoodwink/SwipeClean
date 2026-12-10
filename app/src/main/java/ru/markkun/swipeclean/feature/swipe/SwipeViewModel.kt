package ru.markkun.swipeclean.feature.swipe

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
import ru.markkun.swipeclean.core.database.MediaIndexEntity
import ru.markkun.swipeclean.core.domain.DeckType
import ru.markkun.swipeclean.core.domain.SwipeCleanRepository
import ru.markkun.swipeclean.core.format.FileSizeFormatter
import ru.markkun.swipeclean.core.settings.SettingsRepository
import ru.markkun.swipeclean.di.AppContainer

class SwipeViewModel(
    private val deckType: DeckType,
    private val repository: SwipeCleanRepository,
    private val settingsRepository: SettingsRepository,
    private val nowMillisProvider: () -> Long = { System.currentTimeMillis() },
) : ViewModel() {

    private val sessionNowMillis: Long = nowMillisProvider()
    private val undoStack = SwipeUndoStack()
    private var inFlightMediaId: Long? = null
    private var isUndoInFlight: Boolean = false

    private val _uiState = MutableStateFlow(SwipeUiState(deckType = deckType))
    val uiState: StateFlow<SwipeUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<SwipeEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<SwipeEvent> = _events.asSharedFlow()

    init {
        viewModelScope.launch {
            repository.observeDeckItemsUi(deckType, sessionNowMillis).collect { items ->
                _uiState.update { state ->
                    val updatedInitialTotal = when {
                        state.initialTotalCount == 0 && items.isNotEmpty() -> items.size
                        items.size > state.initialTotalCount -> items.size
                        else -> state.initialTotalCount
                    }
                    state.copy(
                        isLoading = false,
                        items = items,
                        initialTotalCount = updatedInitialTotal,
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

        viewModelScope.launch {
            settingsRepository.settings.collect { settings ->
                _uiState.update { state ->
                    state.copy(ageThresholdDays = settings.ageThresholdDays)
                }
            }
        }
    }

    fun keepCurrent() {
        performCardAction(SwipeActionType.KEEP) { item ->
            repository.markKeep(item.mediaId)
        }
    }

    fun trashCurrent() {
        performCardAction(SwipeActionType.TRASH_QUEUE) { item ->
            repository.markTrashQueue(item.mediaId)
        }
    }

    fun snoozeCurrent() {
        val duration = _uiState.value.selectedSnoozeDuration
        val deadlineMillis = duration.computeDeadlineMillis(nowMillisProvider())
        performCardAction(SwipeActionType.SNOOZE) { item ->
            repository.markSnoozed(item.mediaId, deadlineMillis)
        }
    }

    fun undoLastAction() {
        if (isUndoInFlight) return
        val record = undoStack.pop() ?: return
        isUndoInFlight = true
        _uiState.update { state ->
            state.copy(
                canUndo = undoStack.canUndo,
                sessionStats = updateStats(state.sessionStats, record.actionType, delta = -1),
            )
        }

        viewModelScope.launch {
            try {
                repository.restoreStatus(
                    mediaId = record.mediaId,
                    previousStatus = record.previousStatus,
                    previousSnoozeUntil = record.previousSnoozeUntil,
                )
                _events.tryEmit(SwipeEvent.ShowUndone)
            } catch (t: Throwable) {
                undoStack.push(record)
                _uiState.update { state ->
                    state.copy(
                        canUndo = undoStack.canUndo,
                        sessionStats = updateStats(state.sessionStats, record.actionType, delta = 1),
                    )
                }
            } finally {
                isUndoInFlight = false
            }
        }
    }

    fun selectSnoozeDuration(duration: SnoozeDuration) {
        _uiState.update { it.copy(selectedSnoozeDuration = duration) }
    }

    fun prepareTrashUris(): List<Uri> {
        val queueItems = _uiState.value.trashQueueItems
        if (queueItems.isEmpty()) return emptyList()

        val batch = PendingSwipeTrashBatch(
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
            SwipeEvent.ShowTrashError(error.localizedMessage ?: error.javaClass.simpleName),
        )
    }

    fun onTrashRequestResult(isConfirmed: Boolean) {
        val batch = _uiState.value.pendingTrashBatch
        _uiState.update { it.copy(pendingTrashBatch = null) }
        if (isConfirmed && batch != null) {
            undoStack.removeByMediaIds(batch.mediaIds)
            _uiState.update { it.copy(canUndo = undoStack.canUndo) }
            viewModelScope.launch {
                repository.onTrashConfirmed(batch.mediaIds)
                settingsRepository.recordFreedSpace(batch.count, batch.totalBytes)
                _events.tryEmit(
                    SwipeEvent.ShowTrashConfirmed(
                        count = batch.count,
                        formattedSize = FileSizeFormatter.format(batch.totalBytes),
                    ),
                )
            }
        } else {
            _events.tryEmit(SwipeEvent.ShowTrashCancelled)
        }
    }

    fun clearTrashQueue() {
        val restoredCount = _uiState.value.trashQueueCount
        if (restoredCount == 0) return

        undoStack.removeByActionType(SwipeActionType.TRASH_QUEUE)
        _uiState.update { it.copy(canUndo = undoStack.canUndo) }
        viewModelScope.launch {
            repository.clearTrashQueue()
            _events.tryEmit(SwipeEvent.ShowQueueCleared(restoredCount = restoredCount))
        }
    }

    private fun performCardAction(
        actionType: SwipeActionType,
        persistAction: suspend (MediaIndexEntity) -> Unit,
    ) {
        val item = _uiState.value.currentItem?.entity ?: return
        if (inFlightMediaId == item.mediaId) return
        inFlightMediaId = item.mediaId

        viewModelScope.launch {
            try {
                persistAction(item)
                undoStack.push(
                    SwipeActionRecord(
                        mediaId = item.mediaId,
                        previousStatus = item.userStatus,
                        previousSnoozeUntil = item.snoozeUntil,
                        actionType = actionType,
                    ),
                )
                _uiState.update { state ->
                    state.copy(
                        canUndo = undoStack.canUndo,
                        sessionStats = updateStats(state.sessionStats, actionType, delta = 1),
                    )
                }
            } finally {
                if (inFlightMediaId == item.mediaId) {
                    inFlightMediaId = null
                }
            }
        }
    }

    private fun updateStats(
        stats: SwipeSessionStats,
        actionType: SwipeActionType,
        delta: Int,
    ): SwipeSessionStats = when (actionType) {
        SwipeActionType.KEEP -> stats.copy(
            keptCount = (stats.keptCount + delta).coerceAtLeast(0),
        )
        SwipeActionType.SNOOZE -> stats.copy(
            snoozedCount = (stats.snoozedCount + delta).coerceAtLeast(0),
        )
        SwipeActionType.TRASH_QUEUE -> stats.copy(
            trashedCount = (stats.trashedCount + delta).coerceAtLeast(0),
        )
    }

    companion object {
        fun factory(
            appContainer: AppContainer,
            deckType: DeckType,
        ): ViewModelProvider.Factory {
            return object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return SwipeViewModel(
                        deckType = deckType,
                        repository = appContainer.repository,
                        settingsRepository = appContainer.settingsRepository,
                    ) as T
                }
            }
        }
    }
}
