package ru.markkun.swipeclean.core.format

import org.junit.Assert.assertEquals
import org.junit.Test

class FileSizeFormatterTest {

    @Test
    fun `formats zero and negative bytes as zero B`() {
        assertEquals("0 Б", FileSizeFormatter.format(0L))
        assertEquals("0 Б", FileSizeFormatter.format(-42L))
    }

    @Test
    fun `formats bytes below 1 KiB`() {
        assertEquals("512 Б", FileSizeFormatter.format(512L))
        assertEquals("1023 Б", FileSizeFormatter.format(1023L))
    }

    @Test
    fun `formats kilobytes in Russian`() {
        assertEquals("1,5 КБ", FileSizeFormatter.format(1536L))
        assertEquals("250 КБ", FileSizeFormatter.format(250L * 1024L))
    }

    @Test
    fun `formats megabytes in Russian`() {
        assertEquals("3,5 МБ", FileSizeFormatter.format((3.5 * 1024.0 * 1024.0).toLong()))
        assertEquals("24 МБ", FileSizeFormatter.format(24L * 1024L * 1024L))
    }

    @Test
    fun `formats gigabytes in Russian`() {
        assertEquals("1,50 ГБ", FileSizeFormatter.format((1.5 * 1024.0 * 1024.0 * 1024.0).toLong()))
    }
}
