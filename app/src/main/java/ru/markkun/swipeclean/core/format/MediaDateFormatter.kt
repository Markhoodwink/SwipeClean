package ru.markkun.swipeclean.core.format

import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlin.math.abs

object MediaDateFormatter {

    fun formatRelative(
        dateMillis: Long,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): String {
        if (dateMillis <= 0L) return "Дата неизвестна"
        val targetDate = Instant.ofEpochMilli(dateMillis).atZone(zoneId).toLocalDate()
        val today = Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalDate()
        val daysDiff = ChronoUnit.DAYS.between(targetDate, today)

        return when {
            daysDiff <= 0L -> "Сегодня"
            daysDiff == 1L -> "Вчера"
            daysDiff in 2L..6L -> "${formatDays(daysDiff)} назад"
            else -> {
                val yearSuffix = if (targetDate.year != today.year) " ${targetDate.year}" else ""
                "${formatDays(daysDiff)} назад · ${targetDate.dayOfMonth} ${shortMonth(targetDate.monthValue)}$yearSuffix"
            }
        }
    }

    fun formatDays(days: Long): String {
        val absDays = abs(days)
        val mod100 = absDays % 100L
        val mod10 = absDays % 10L
        val unit = when {
            mod100 in 11L..14L -> "дней"
            mod10 == 1L -> "день"
            mod10 in 2L..4L -> "дня"
            else -> "дней"
        }
        return "$days $unit"
    }

    private fun shortMonth(monthValue: Int): String = when (monthValue) {
        1 -> "янв"
        2 -> "фев"
        3 -> "мар"
        4 -> "апр"
        5 -> "мая"
        6 -> "июн"
        7 -> "июл"
        8 -> "авг"
        9 -> "сен"
        10 -> "окт"
        11 -> "ноя"
        12 -> "дек"
        else -> ""
    }
}
