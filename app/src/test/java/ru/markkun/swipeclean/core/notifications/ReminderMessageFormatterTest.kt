package ru.markkun.swipeclean.core.notifications

import org.junit.Assert.assertEquals
import org.junit.Test

class ReminderMessageFormatterTest {

    @Test
    fun `formats actionable reminder when photos are waiting`() {
        val (title, body) = ReminderMessageFormatter.format(
            photoCount = 12,
            bytes = 15L * 1024L * 1024L,
            thresholdDays = 7,
        )

        assertEquals("Пора быстро почистить галерею", title)
        assertEquals("Накопилось 12 фото для разбора (~15 МБ)", body)
    }

    @Test
    fun `formats calm empty reminder when no actionable photos`() {
        val (titleZero, bodyZero) = ReminderMessageFormatter.format(
            photoCount = 0,
            bytes = 0L,
            thresholdDays = 7,
        )
        assertEquals("Галерея в порядке", titleZero)
        assertEquals("Сейчас нет фото для разбора (порог — 7 дней).", bodyZero)

        val (titleNegative, bodyNegative) = ReminderMessageFormatter.format(
            photoCount = -2,
            bytes = 0L,
            thresholdDays = 3,
        )
        assertEquals("Галерея в порядке", titleNegative)
        assertEquals("Сейчас нет фото для разбора (порог — 3 дня).", bodyNegative)
    }

    @Test
    fun `formats Russian file count plurals across edge cases`() {
        assertEquals("0 файлов", ReminderMessageFormatter.formatFileCount(0))
        assertEquals("1 файл", ReminderMessageFormatter.formatFileCount(1))
        assertEquals("2 файла", ReminderMessageFormatter.formatFileCount(2))
        assertEquals("4 файла", ReminderMessageFormatter.formatFileCount(4))
        assertEquals("5 файлов", ReminderMessageFormatter.formatFileCount(5))
        assertEquals("11 файлов", ReminderMessageFormatter.formatFileCount(11))
        assertEquals("12 файлов", ReminderMessageFormatter.formatFileCount(12))
        assertEquals("14 файлов", ReminderMessageFormatter.formatFileCount(14))
        assertEquals("21 файл", ReminderMessageFormatter.formatFileCount(21))
        assertEquals("22 файла", ReminderMessageFormatter.formatFileCount(22))
        assertEquals("25 файлов", ReminderMessageFormatter.formatFileCount(25))
        assertEquals("101 файл", ReminderMessageFormatter.formatFileCount(101))
        assertEquals("111 файлов", ReminderMessageFormatter.formatFileCount(111))
    }
}
