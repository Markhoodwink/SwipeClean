package ru.markkun.swipeclean.feature.swipe

import ru.markkun.swipeclean.core.database.UserStatus

enum class SwipeActionType {
    KEEP,
    TRASH_QUEUE,
    SNOOZE,
}

enum class SnoozeDuration(
    val days: Int,
    val label: String,
) {
    SEVEN_DAYS(7, "+7 дн."),
    FOURTEEN_DAYS(14, "+14 дн."),
    ;

    fun computeDeadlineMillis(nowMillis: Long): Long =
        nowMillis + days * MILLIS_PER_DAY

    private companion object {
        const val MILLIS_PER_DAY = 24L * 60L * 60L * 1000L
    }
}

data class SwipeActionRecord(
    val mediaId: Long,
    val previousStatus: UserStatus,
    val previousSnoozeUntil: Long?,
    val actionType: SwipeActionType,
)

class SwipeUndoStack {

    private val records = ArrayDeque<SwipeActionRecord>()

    val size: Int
        get() = records.size

    val isEmpty: Boolean
        get() = records.isEmpty()

    val canUndo: Boolean
        get() = records.isNotEmpty()

    fun push(record: SwipeActionRecord) {
        records.addLast(record)
    }

    fun pop(): SwipeActionRecord? = records.removeLastOrNull()

    fun peek(): SwipeActionRecord? = records.lastOrNull()

    fun removeByMediaIds(ids: Collection<Long>) {
        if (ids.isEmpty()) return
        val idSet = if (ids is Set<Long>) ids else ids.toHashSet()
        records.removeAll { it.mediaId in idSet }
    }

    fun removeByActionType(actionType: SwipeActionType) {
        records.removeAll { it.actionType == actionType }
    }

    fun clear() {
        records.clear()
    }
}
