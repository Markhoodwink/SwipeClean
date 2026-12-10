package ru.markkun.swipeclean.core.format

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class MediaDateFormatterTest {

    private val zoneId = ZoneId.of("Europe/Moscow")
    private val nowMillis = ZonedDateTime.of(2026, 12, 10, 14, 30, 0, 0, zoneId)
        .toInstant()
        .toEpochMilli()

    @Test
    fun `formats unknown non-positive timestamps`() {
        assertEquals("Дата неизвестна", MediaDateFormatter.formatRelative(0L, nowMillis, zoneId))
        assertEquals("Дата неизвестна", MediaDateFormatter.formatRelative(-100L, nowMillis, zoneId))
    }

    @Test
    fun `formats today and yesterday in Russian`() {
        val sameDayMorning = ZonedDateTime.of(2026, 12, 10, 8, 0, 0, 0, zoneId)
            .toInstant()
            .toEpochMilli()
        val futureTimestamp = ZonedDateTime.of(2026, 12, 11, 8, 0, 0, 0, zoneId)
            .toInstant()
            .toEpochMilli()
        val yesterday = ZonedDateTime.of(2026, 12, 9, 23, 50, 0, 0, zoneId)
            .toInstant()
            .toEpochMilli()

        assertEquals("Сегодня", MediaDateFormatter.formatRelative(sameDayMorning, nowMillis, zoneId))
        assertEquals("Сегодня", MediaDateFormatter.formatRelative(futureTimestamp, nowMillis, zoneId))
        assertEquals("Вчера", MediaDateFormatter.formatRelative(yesterday, nowMillis, zoneId))
    }

    @Test
    fun `formats two to six days ago with Russian plurals`() {
        val twoDaysAgo = ZonedDateTime.of(2026, 12, 8, 12, 0, 0, 0, zoneId)
            .toInstant()
            .toEpochMilli()
        val fiveDaysAgo = ZonedDateTime.of(2026, 12, 5, 12, 0, 0, 0, zoneId)
            .toInstant()
            .toEpochMilli()

        assertEquals("2 дня назад", MediaDateFormatter.formatRelative(twoDaysAgo, nowMillis, zoneId))
        assertEquals("5 дней назад", MediaDateFormatter.formatRelative(fiveDaysAgo, nowMillis, zoneId))
    }

    @Test
    fun `formats seven or more days ago with short date and optional year`() {
        val sevenDaysAgoSameYear = ZonedDateTime.of(2026, 12, 3, 10, 0, 0, 0, zoneId)
            .toInstant()
            .toEpochMilli()
        val maySameYear = ZonedDateTime.of(2026, 5, 9, 10, 0, 0, 0, zoneId)
            .toInstant()
            .toEpochMilli()
        val previousYear = ZonedDateTime.of(2025, 12, 10, 10, 0, 0, 0, zoneId)
            .toInstant()
            .toEpochMilli()

        assertEquals(
            "7 дней назад · 3 дек",
            MediaDateFormatter.formatRelative(sevenDaysAgoSameYear, nowMillis, zoneId),
        )
        assertEquals(
            "215 дней назад · 9 мая",
            MediaDateFormatter.formatRelative(maySameYear, nowMillis, zoneId),
        )
        assertEquals(
            "365 дней назад · 10 дек 2025",
            MediaDateFormatter.formatRelative(previousYear, nowMillis, zoneId),
        )
    }

    @Test
    fun `formats Russian day plurals across edge cases`() {
        assertEquals("1 день", MediaDateFormatter.formatDays(1L))
        assertEquals("2 дня", MediaDateFormatter.formatDays(2L))
        assertEquals("4 дня", MediaDateFormatter.formatDays(4L))
        assertEquals("5 дней", MediaDateFormatter.formatDays(5L))
        assertEquals("11 дней", MediaDateFormatter.formatDays(11L))
        assertEquals("14 дней", MediaDateFormatter.formatDays(14L))
        assertEquals("21 день", MediaDateFormatter.formatDays(21L))
        assertEquals("22 дня", MediaDateFormatter.formatDays(22L))
        assertEquals("25 дней", MediaDateFormatter.formatDays(25L))
        assertEquals("101 день", MediaDateFormatter.formatDays(101L))
        assertEquals("111 дней", MediaDateFormatter.formatDays(111L))
    }
}
