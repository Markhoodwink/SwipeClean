package ru.markkun.swipeclean.core.format

import java.util.Locale

/**
 * Форматирует длительность видео из миллисекунд в читаемый вид (М:СС или Ч:ММ:СС).
 */
object VideoDurationFormatter {

    fun format(durationMillis: Long): String {
        val clamped = durationMillis.coerceAtLeast(0L)
        val totalSeconds = clamped / 1000L
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L

        return if (hours > 0L) {
            String.format(Locale.ROOT, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.ROOT, "%d:%02d", minutes, seconds)
        }
    }
}
