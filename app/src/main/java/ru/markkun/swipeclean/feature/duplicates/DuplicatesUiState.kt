package ru.markkun.swipeclean.feature.duplicates

import ru.markkun.swipeclean.core.database.MediaIndexEntity
import ru.markkun.swipeclean.core.duplicates.DuplicateSeries

data class SeriesUndoRecord(
    val seriesId: String,
    val allMediaIds: List<Long>,
    val keptIds: List<Long>,
    val trashedIds: List<Long>,
    val focusedMediaId: Long,
)

data class PendingDuplicatesTrashBatch(
    val mediaIds: List<Long>,
    val count: Int,
    val totalBytes: Long,
)

data class PendingSeriesDecision(
    val undoRecord: SeriesUndoRecord,
) {
    val keptIds: List<Long> get() = undoRecord.keptIds
    val trashedIds: List<Long> get() = undoRecord.trashedIds
}

data class DuplicatesDecisionState(
    val isLoading: Boolean = true,
    val seriesList: List<DuplicateSeries> = emptyList(),
    val activeSeriesId: String? = null,
    val focusedMediaId: Long? = null,
    val keepIds: Set<Long> = emptySet(),
    val undoStack: List<SeriesUndoRecord> = emptyList(),
    val pendingRestore: SeriesUndoRecord? = null,
    val processedSeriesCount: Int = 0,
    val sessionKeptCount: Int = 0,
    val sessionQueuedCount: Int = 0,
) {
    val activeSeries: DuplicateSeries?
        get() = if (activeSeriesId != null) {
            seriesList.firstOrNull { it.seriesId == activeSeriesId } ?: seriesList.firstOrNull()
        } else {
            seriesList.firstOrNull()
        }

    val focusedPhoto: MediaIndexEntity?
        get() {
            val series = activeSeries ?: return null
            return series.items.firstOrNull { it.mediaId == focusedMediaId }
                ?: series.items.firstOrNull { it.mediaId == series.bestMediaId }
                ?: series.items.firstOrNull()
        }

    val canUndo: Boolean
        get() = undoStack.isNotEmpty()

    val remainingSeriesCount: Int
        get() = seriesList.size

    val totalSeriesInSession: Int
        get() = processedSeriesCount + seriesList.size

    val currentSeriesPosition: Int
        get() = if (seriesList.isEmpty()) {
            totalSeriesInSession
        } else {
            processedSeriesCount + 1
        }
}

object DuplicatesSessionReducer {

    fun onSeriesListUpdated(
        state: DuplicatesDecisionState,
        newSeriesList: List<DuplicateSeries>,
    ): DuplicatesDecisionState {
        val pending = state.pendingRestore
        if (pending != null) {
            val restoredSeries = findMatchingSeries(newSeriesList, pending)
            if (restoredSeries != null) {
                val validIds = restoredSeries.items.mapTo(mutableSetOf()) { it.mediaId }
                val restoredKeepIds = pending.keptIds.filter { it in validIds }.toSet()
                val restoredFocusedId = pending.focusedMediaId.takeIf { it in validIds }
                    ?: defaultFocusId(restoredSeries)
                return state.copy(
                    isLoading = false,
                    seriesList = newSeriesList,
                    activeSeriesId = restoredSeries.seriesId,
                    focusedMediaId = restoredFocusedId,
                    keepIds = restoredKeepIds,
                    pendingRestore = null,
                )
            }
        }

        if (newSeriesList.isEmpty()) {
            return state.copy(
                isLoading = false,
                seriesList = emptyList(),
                activeSeriesId = null,
                focusedMediaId = null,
                keepIds = emptySet(),
            )
        }

        val existingActive = state.activeSeriesId?.let { id ->
            newSeriesList.firstOrNull { it.seriesId == id }
        }
        return if (existingActive != null) {
            val validIds = existingActive.items.mapTo(mutableSetOf()) { it.mediaId }
            state.copy(
                isLoading = false,
                seriesList = newSeriesList,
                activeSeriesId = existingActive.seriesId,
                focusedMediaId = state.focusedMediaId?.takeIf { it in validIds }
                    ?: defaultFocusId(existingActive),
                keepIds = state.keepIds.filterTo(mutableSetOf()) { it in validIds },
            )
        } else {
            val nextSeries = newSeriesList.first()
            state.copy(
                isLoading = false,
                seriesList = newSeriesList,
                activeSeriesId = nextSeries.seriesId,
                focusedMediaId = defaultFocusId(nextSeries),
                keepIds = defaultKeepIds(nextSeries),
            )
        }
    }

    fun selectPhoto(
        state: DuplicatesDecisionState,
        mediaId: Long,
    ): DuplicatesDecisionState {
        val series = state.activeSeries ?: return state
        if (series.items.none { it.mediaId == mediaId }) return state
        return state.copy(focusedMediaId = mediaId)
    }

    fun togglePhotoKeep(
        state: DuplicatesDecisionState,
        mediaId: Long,
    ): DuplicatesDecisionState {
        val series = state.activeSeries ?: return state
        if (series.items.none { it.mediaId == mediaId }) return state
        val updatedKeepIds = if (mediaId in state.keepIds) {
            state.keepIds - mediaId
        } else {
            state.keepIds + mediaId
        }
        return state.copy(keepIds = updatedKeepIds)
    }

    fun buildDecision(
        state: DuplicatesDecisionState,
        keepAll: Boolean,
    ): PendingSeriesDecision? {
        val series = state.activeSeries ?: return null
        if (series.items.isEmpty()) return null
        val allMediaIds = series.items.map { it.mediaId }
        val keptIds = if (keepAll) {
            allMediaIds
        } else {
            allMediaIds.filter { it in state.keepIds }
        }
        val trashedIds = if (keepAll) {
            emptyList()
        } else {
            allMediaIds.filter { it !in state.keepIds }
        }
        val focusedId = state.focusedPhoto?.mediaId ?: defaultFocusId(series) ?: allMediaIds.first()
        return PendingSeriesDecision(
            undoRecord = SeriesUndoRecord(
                seriesId = series.seriesId,
                allMediaIds = allMediaIds,
                keptIds = keptIds,
                trashedIds = trashedIds,
                focusedMediaId = focusedId,
            ),
        )
    }

    fun commitDecision(
        state: DuplicatesDecisionState,
        decision: PendingSeriesDecision,
    ): DuplicatesDecisionState {
        val record = decision.undoRecord
        return state.copy(
            undoStack = state.undoStack + record,
            pendingRestore = null,
            processedSeriesCount = state.processedSeriesCount + 1,
            sessionKeptCount = state.sessionKeptCount + record.keptIds.size,
            sessionQueuedCount = state.sessionQueuedCount + record.trashedIds.size,
        )
    }

    fun prepareUndo(
        state: DuplicatesDecisionState,
    ): Pair<DuplicatesDecisionState, SeriesUndoRecord>? {
        val record = state.undoStack.lastOrNull() ?: return null
        val updated = state.copy(
            undoStack = state.undoStack.dropLast(1),
            pendingRestore = record,
            processedSeriesCount = (state.processedSeriesCount - 1).coerceAtLeast(0),
            sessionKeptCount = (state.sessionKeptCount - record.keptIds.size).coerceAtLeast(0),
            sessionQueuedCount = (state.sessionQueuedCount - record.trashedIds.size).coerceAtLeast(0),
        )
        return updated to record
    }

    fun rollbackUndo(
        state: DuplicatesDecisionState,
        record: SeriesUndoRecord,
    ): DuplicatesDecisionState = state.copy(
        undoStack = state.undoStack + record,
        pendingRestore = null,
        processedSeriesCount = state.processedSeriesCount + 1,
        sessionKeptCount = state.sessionKeptCount + record.keptIds.size,
        sessionQueuedCount = state.sessionQueuedCount + record.trashedIds.size,
    )

    fun removeUndoRecordsByMediaIds(
        state: DuplicatesDecisionState,
        mediaIds: Collection<Long>,
    ): DuplicatesDecisionState {
        if (mediaIds.isEmpty() || state.undoStack.isEmpty()) return state
        val idSet = mediaIds.toSet()
        return state.copy(
            undoStack = state.undoStack.filterNot { record ->
                record.trashedIds.any { it in idSet }
            },
        )
    }

    fun removeUndoRecordsWithTrashedItems(
        state: DuplicatesDecisionState,
    ): DuplicatesDecisionState {
        if (state.undoStack.isEmpty()) return state
        return state.copy(
            undoStack = state.undoStack.filterNot { record ->
                record.trashedIds.isNotEmpty()
            },
        )
    }

    private fun findMatchingSeries(
        seriesList: List<DuplicateSeries>,
        pending: SeriesUndoRecord,
    ): DuplicateSeries? {
        seriesList.firstOrNull { it.seriesId == pending.seriesId }?.let { return it }
        val targetSet = pending.allMediaIds.toSet()
        seriesList.firstOrNull { series ->
            series.items.mapTo(mutableSetOf()) { it.mediaId } == targetSet
        }?.let { return it }
        return seriesList.firstOrNull { series ->
            series.items.any { it.mediaId in targetSet }
        }
    }

    private fun defaultFocusId(series: DuplicateSeries): Long? {
        val validIds = series.items.mapTo(mutableSetOf()) { it.mediaId }
        return series.bestMediaId.takeIf { it in validIds }
            ?: series.items.firstOrNull()?.mediaId
    }

    private fun defaultKeepIds(series: DuplicateSeries): Set<Long> =
        defaultFocusId(series)?.let(::setOf) ?: emptySet()
}

data class DuplicatesUiState(
    val decisionState: DuplicatesDecisionState = DuplicatesDecisionState(),
    val trashQueueItems: List<MediaIndexEntity> = emptyList(),
    val pendingTrashBatch: PendingDuplicatesTrashBatch? = null,
) {
    val isLoading: Boolean
        get() = decisionState.isLoading

    val activeSeries: DuplicateSeries?
        get() = decisionState.activeSeries

    val focusedPhoto: MediaIndexEntity?
        get() = decisionState.focusedPhoto

    val keepIds: Set<Long>
        get() = decisionState.keepIds

    val canUndo: Boolean
        get() = decisionState.canUndo

    val remainingSeriesCount: Int
        get() = decisionState.remainingSeriesCount

    val processedSeriesCount: Int
        get() = decisionState.processedSeriesCount

    val totalSeriesInSession: Int
        get() = decisionState.totalSeriesInSession

    val currentSeriesPosition: Int
        get() = decisionState.currentSeriesPosition

    val sessionKeptCount: Int
        get() = decisionState.sessionKeptCount

    val sessionQueuedCount: Int
        get() = decisionState.sessionQueuedCount

    val trashQueueCount: Int
        get() = trashQueueItems.size

    val trashQueueSizeBytes: Long
        get() = trashQueueItems.sumOf { it.sizeBytes }
}

sealed interface DuplicatesEvent {
    data class ShowTrashConfirmed(val count: Int, val formattedSize: String) : DuplicatesEvent
    data object ShowTrashCancelled : DuplicatesEvent
    data class ShowTrashError(val details: String) : DuplicatesEvent
    data class ShowQueueCleared(val restoredCount: Int) : DuplicatesEvent
    data object ShowUndone : DuplicatesEvent
}
