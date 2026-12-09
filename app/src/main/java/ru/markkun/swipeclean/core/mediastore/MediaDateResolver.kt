package ru.markkun.swipeclean.core.mediastore

object MediaDateResolver {

    fun resolveEffectiveDateMillis(
        dateTakenMillis: Long?,
        dateAddedSeconds: Long?,
    ): Long {
        if (dateTakenMillis != null && dateTakenMillis > 0L) {
            return dateTakenMillis
        }
        if (dateAddedSeconds != null && dateAddedSeconds > 0L) {
            return dateAddedSeconds * 1000L
        }
        return 0L
    }
}
