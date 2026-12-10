package ru.markkun.swipeclean.feature.swipe

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.markkun.swipeclean.core.database.UserStatus

class SwipeUndoStackTest {

    @Test
    fun `empty stack returns null on pop and peek`() {
        val stack = SwipeUndoStack()

        assertTrue(stack.isEmpty)
        assertFalse(stack.canUndo)
        assertEquals(0, stack.size)
        assertNull(stack.peek())
        assertNull(stack.pop())
    }

    @Test
    fun `push peek and pop follow LIFO order`() {
        val stack = SwipeUndoStack()
        val first = SwipeActionRecord(
            mediaId = 1L,
            previousStatus = UserStatus.UNSEEN,
            previousSnoozeUntil = null,
            actionType = SwipeActionType.KEEP,
        )
        val second = SwipeActionRecord(
            mediaId = 2L,
            previousStatus = UserStatus.SNOOZED,
            previousSnoozeUntil = 123456L,
            actionType = SwipeActionType.TRASH_QUEUE,
        )

        stack.push(first)
        stack.push(second)

        assertFalse(stack.isEmpty)
        assertTrue(stack.canUndo)
        assertEquals(2, stack.size)
        assertEquals(second, stack.peek())

        assertEquals(second, stack.pop())
        assertEquals(1, stack.size)
        assertEquals(first, stack.peek())

        assertEquals(first, stack.pop())
        assertTrue(stack.isEmpty)
        assertFalse(stack.canUndo)
        assertNull(stack.pop())
    }

    @Test
    fun `removeByMediaIds removes only matching records`() {
        val stack = SwipeUndoStack()
        val r1 = SwipeActionRecord(10L, UserStatus.UNSEEN, null, SwipeActionType.KEEP)
        val r2 = SwipeActionRecord(20L, UserStatus.UNSEEN, null, SwipeActionType.TRASH_QUEUE)
        val r3 = SwipeActionRecord(30L, UserStatus.UNSEEN, null, SwipeActionType.SNOOZE)
        val r4 = SwipeActionRecord(20L, UserStatus.TRASH_QUEUE, null, SwipeActionType.KEEP)

        stack.push(r1)
        stack.push(r2)
        stack.push(r3)
        stack.push(r4)

        stack.removeByMediaIds(listOf(20L))

        assertEquals(2, stack.size)
        assertEquals(r3, stack.pop())
        assertEquals(r1, stack.pop())
        assertTrue(stack.isEmpty)
    }

    @Test
    fun `removeByActionType removes only matching action type`() {
        val stack = SwipeUndoStack()
        val r1 = SwipeActionRecord(10L, UserStatus.UNSEEN, null, SwipeActionType.KEEP)
        val r2 = SwipeActionRecord(20L, UserStatus.UNSEEN, null, SwipeActionType.TRASH_QUEUE)
        val r3 = SwipeActionRecord(30L, UserStatus.UNSEEN, null, SwipeActionType.SNOOZE)

        stack.push(r1)
        stack.push(r2)
        stack.push(r3)

        stack.removeByActionType(SwipeActionType.TRASH_QUEUE)

        assertEquals(2, stack.size)
        assertEquals(r3, stack.pop())
        assertEquals(r1, stack.pop())
    }

    @Test
    fun `clear removes all records`() {
        val stack = SwipeUndoStack()
        stack.push(SwipeActionRecord(1L, UserStatus.UNSEEN, null, SwipeActionType.KEEP))
        stack.push(SwipeActionRecord(2L, UserStatus.UNSEEN, null, SwipeActionType.SNOOZE))

        stack.clear()

        assertTrue(stack.isEmpty)
        assertFalse(stack.canUndo)
        assertEquals(0, stack.size)
        assertNull(stack.peek())
    }

    @Test
    fun `snooze duration computes exact deadline for 7 and 14 days`() {
        val baseMillis = 1_700_000_000_000L
        val millisPerDay = 24L * 60L * 60L * 1000L

        assertEquals(
            baseMillis + 7L * millisPerDay,
            SnoozeDuration.SEVEN_DAYS.computeDeadlineMillis(baseMillis),
        )
        assertEquals(
            baseMillis + 14L * millisPerDay,
            SnoozeDuration.FOURTEEN_DAYS.computeDeadlineMillis(baseMillis),
        )
    }
}
