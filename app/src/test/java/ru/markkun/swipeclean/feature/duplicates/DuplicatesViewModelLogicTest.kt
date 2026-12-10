package ru.markkun.swipeclean.feature.duplicates

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.markkun.swipeclean.core.database.MediaCategory
import ru.markkun.swipeclean.core.database.MediaIndexEntity
import ru.markkun.swipeclean.core.database.UserStatus
import ru.markkun.swipeclean.core.duplicates.DuplicateSeries

class DuplicatesViewModelLogicTest {

    @Test
    fun `entering series defaults focus and keepIds to bestMediaId`() {
        val series = createSeries(
            seriesId = "s1",
            mediaIds = listOf(101L, 102L, 103L),
            bestMediaId = 102L,
        )

        val state = DuplicatesSessionReducer.onSeriesListUpdated(
            state = DuplicatesDecisionState(),
            newSeriesList = listOf(series),
        )

        assertFalse(state.isLoading)
        assertEquals("s1", state.activeSeries?.seriesId)
        assertEquals(102L, state.focusedMediaId)
        assertEquals(102L, state.focusedPhoto?.mediaId)
        assertEquals(setOf(102L), state.keepIds)
        assertEquals(1, state.currentSeriesPosition)
        assertEquals(1, state.totalSeriesInSession)
        assertFalse(state.canUndo)
    }

    @Test
    fun `selectPhoto changes focused photo without altering keepIds`() {
        val series = createSeries("s1", listOf(1L, 2L, 3L), bestMediaId = 1L)
        var state = DuplicatesSessionReducer.onSeriesListUpdated(
            state = DuplicatesDecisionState(),
            newSeriesList = listOf(series),
        )

        state = DuplicatesSessionReducer.selectPhoto(state, 3L)

        assertEquals(3L, state.focusedMediaId)
        assertEquals(3L, state.focusedPhoto?.mediaId)
        assertEquals(setOf(1L), state.keepIds)
    }

    @Test
    fun `togglePhotoKeep adds removes and allows empty keep selection`() {
        val series = createSeries("s1", listOf(1L, 2L, 3L), bestMediaId = 1L)
        var state = DuplicatesSessionReducer.onSeriesListUpdated(
            state = DuplicatesDecisionState(),
            newSeriesList = listOf(series),
        )

        state = DuplicatesSessionReducer.togglePhotoKeep(state, 2L)
        assertEquals(setOf(1L, 2L), state.keepIds)

        state = DuplicatesSessionReducer.togglePhotoKeep(state, 1L)
        assertEquals(setOf(2L), state.keepIds)

        state = DuplicatesSessionReducer.togglePhotoKeep(state, 2L)
        assertTrue(state.keepIds.isEmpty())
    }

    @Test
    fun `custom selection builds accurate keep and trash lists and advances to next series`() {
        val s1 = createSeries("s1", listOf(10L, 11L, 12L), bestMediaId = 10L)
        val s2 = createSeries("s2", listOf(20L, 21L), bestMediaId = 21L)

        var state = DuplicatesSessionReducer.onSeriesListUpdated(
            state = DuplicatesDecisionState(),
            newSeriesList = listOf(s1, s2),
        )
        state = DuplicatesSessionReducer.selectPhoto(state, 12L)
        state = DuplicatesSessionReducer.togglePhotoKeep(state, 12L)

        val decision = DuplicatesSessionReducer.buildDecision(state, keepAll = false)
        assertNotNull(decision)
        requireNotNull(decision)
        assertEquals(listOf(10L, 12L), decision.keptIds)
        assertEquals(listOf(11L), decision.trashedIds)

        state = DuplicatesSessionReducer.commitDecision(state, decision)
        state = DuplicatesSessionReducer.onSeriesListUpdated(state, listOf(s2))

        assertTrue(state.canUndo)
        assertEquals(1, state.processedSeriesCount)
        assertEquals(2, state.sessionKeptCount)
        assertEquals(1, state.sessionQueuedCount)
        assertEquals("s2", state.activeSeries?.seriesId)
        assertEquals(21L, state.focusedMediaId)
        assertEquals(setOf(21L), state.keepIds)
        assertEquals(2, state.currentSeriesPosition)
        assertEquals(2, state.totalSeriesInSession)
    }

    @Test
    fun `keepAll decision keeps every photo and queues none`() {
        val s1 = createSeries("s1", listOf(10L, 11L, 12L), bestMediaId = 10L)
        val state = DuplicatesSessionReducer.onSeriesListUpdated(
            state = DuplicatesDecisionState(),
            newSeriesList = listOf(s1),
        )

        val decision = DuplicatesSessionReducer.buildDecision(state, keepAll = true)
        assertNotNull(decision)
        requireNotNull(decision)
        assertEquals(listOf(10L, 11L, 12L), decision.keptIds)
        assertTrue(decision.trashedIds.isEmpty())

        val committed = DuplicatesSessionReducer.commitDecision(state, decision)
        assertEquals(3, committed.sessionKeptCount)
        assertEquals(0, committed.sessionQueuedCount)
    }

    @Test
    fun `undo restores series from completed state with exact keepIds focus and counters`() {
        val s1 = createSeries("s1", listOf(1L, 2L, 3L), bestMediaId = 1L)
        val s2 = createSeries("s2", listOf(4L, 5L), bestMediaId = 4L)

        var state = DuplicatesSessionReducer.onSeriesListUpdated(
            state = DuplicatesDecisionState(),
            newSeriesList = listOf(s1, s2),
        )

        // Resolve s1: keep 2 and 3, trash 1, focused on 3
        state = DuplicatesSessionReducer.selectPhoto(state, 3L)
        state = DuplicatesSessionReducer.togglePhotoKeep(state, 1L)
        state = DuplicatesSessionReducer.togglePhotoKeep(state, 2L)
        state = DuplicatesSessionReducer.togglePhotoKeep(state, 3L)
        val d1 = DuplicatesSessionReducer.buildDecision(state, keepAll = false)!!
        state = DuplicatesSessionReducer.commitDecision(state, d1)
        state = DuplicatesSessionReducer.onSeriesListUpdated(state, listOf(s2))

        // Resolve s2: keep 4, trash 5
        val d2 = DuplicatesSessionReducer.buildDecision(state, keepAll = false)!!
        state = DuplicatesSessionReducer.commitDecision(state, d2)
        state = DuplicatesSessionReducer.onSeriesListUpdated(state, emptyList())

        assertNull(state.activeSeries)
        assertEquals(2, state.processedSeriesCount)
        assertEquals(3, state.sessionKeptCount)
        assertEquals(2, state.sessionQueuedCount)

        // Undo s2
        val undo2 = DuplicatesSessionReducer.prepareUndo(state)!!
        state = undo2.first
        assertEquals(listOf(4L, 5L), undo2.second.allMediaIds)
        assertEquals(1, state.processedSeriesCount)
        assertEquals(2, state.sessionKeptCount)
        assertEquals(1, state.sessionQueuedCount)

        state = DuplicatesSessionReducer.onSeriesListUpdated(state, listOf(s2))
        assertEquals("s2", state.activeSeries?.seriesId)
        assertEquals(setOf(4L), state.keepIds)
        assertEquals(4L, state.focusedMediaId)
        assertNull(state.pendingRestore)

        // Undo s1 even when Room returns [s2, s1] (restored series not at index 0)
        val undo1 = DuplicatesSessionReducer.prepareUndo(state)!!
        state = undo1.first
        state = DuplicatesSessionReducer.onSeriesListUpdated(state, listOf(s2, s1))

        assertEquals("s1", state.activeSeries?.seriesId)
        assertEquals(setOf(2L, 3L), state.keepIds)
        assertEquals(3L, state.focusedMediaId)
        assertEquals(0, state.processedSeriesCount)
        assertEquals(0, state.sessionKeptCount)
        assertEquals(0, state.sessionQueuedCount)
        assertFalse(state.canUndo)
    }

    @Test
    fun `rollbackUndo restores undo stack and session counters`() {
        val s1 = createSeries("s1", listOf(1L, 2L), bestMediaId = 1L)
        var state = DuplicatesSessionReducer.onSeriesListUpdated(
            state = DuplicatesDecisionState(),
            newSeriesList = listOf(s1),
        )
        val decision = DuplicatesSessionReducer.buildDecision(state, keepAll = false)!!
        state = DuplicatesSessionReducer.commitDecision(state, decision)
        state = DuplicatesSessionReducer.onSeriesListUpdated(state, emptyList())

        val (preparedState, record) = DuplicatesSessionReducer.prepareUndo(state)!!
        val rolledBack = DuplicatesSessionReducer.rollbackUndo(preparedState, record)

        assertTrue(rolledBack.canUndo)
        assertNull(rolledBack.pendingRestore)
        assertEquals(1, rolledBack.processedSeriesCount)
        assertEquals(1, rolledBack.sessionKeptCount)
        assertEquals(1, rolledBack.sessionQueuedCount)
    }

    @Test
    fun `trash queue confirmation and clear purge invalidated undo records`() {
        val s1 = createSeries("s1", listOf(1L, 2L), bestMediaId = 1L)
        val s2 = createSeries("s2", listOf(3L, 4L), bestMediaId = 3L)
        var state = DuplicatesSessionReducer.onSeriesListUpdated(
            state = DuplicatesDecisionState(),
            newSeriesList = listOf(s1, s2),
        )

        val d1 = DuplicatesSessionReducer.buildDecision(state, keepAll = false)!! // trash [2L]
        state = DuplicatesSessionReducer.commitDecision(state, d1)
        state = DuplicatesSessionReducer.onSeriesListUpdated(state, listOf(s2))

        val d2 = DuplicatesSessionReducer.buildDecision(state, keepAll = true)!! // trash []
        state = DuplicatesSessionReducer.commitDecision(state, d2)
        state = DuplicatesSessionReducer.onSeriesListUpdated(state, emptyList())

        val afterConfirm = DuplicatesSessionReducer.removeUndoRecordsByMediaIds(state, listOf(2L))
        assertEquals(listOf("s2"), afterConfirm.undoStack.map { it.seriesId })

        val afterClear = DuplicatesSessionReducer.removeUndoRecordsWithTrashedItems(state)
        assertEquals(listOf("s2"), afterClear.undoStack.map { it.seriesId })
    }

    private fun createSeries(
        seriesId: String,
        mediaIds: List<Long>,
        bestMediaId: Long,
    ): DuplicateSeries {
        val items = mediaIds.mapIndexed { index, id ->
            MediaIndexEntity(
                mediaId = id,
                contentUri = "content://media/external/images/media/$id",
                bucketName = "Camera",
                dateTaken = 1_700_000_000_000L + index * 1_000L,
                sizeBytes = 2_000_000L + index * 100_000L,
                dHash = 12345L,
                blurScore = if (id == bestMediaId) 150f else 80f,
                category = MediaCategory.OTHER,
                userStatus = UserStatus.UNSEEN,
                indexedAt = 1_700_000_010_000L,
            )
        }
        val reclaimable = items.filter { it.mediaId != bestMediaId }.sumOf { it.sizeBytes }
        return DuplicateSeries(
            seriesId = seriesId,
            bucketName = "Camera",
            items = items,
            bestMediaId = bestMediaId,
            maxDateTaken = items.maxOf { it.dateTaken },
            reclaimableBytes = reclaimable,
            extraPhotoCount = (items.size - 1).coerceAtLeast(0),
        )
    }
}
