package ru.markkun.swipeclean.core.format

import org.junit.Assert.assertEquals
import org.junit.Test

class VideoDurationFormatterTest {

    @Test
    fun `clamps negative and sub-second durations to zero`() {
        assertEquals("0:00", VideoDurationFormatter.format(-5_000L))
        assertEquals("0:00", VideoDurationFormatter.format(0L))
        assertEquals("0:00", VideoDurationFormatter.format(999L))
    }

    @Test
    fun `formats durations under one minute`() {
        assertEquals("0:05", VideoDurationFormatter.format(5_000L))
        assertEquals("0:59", VideoDurationFormatter.format(59_400L))
    }

    @Test
    fun `formats durations under one hour`() {
        assertEquals("2:14", VideoDurationFormatter.format(134_000L))
        assertEquals("59:59", VideoDurationFormatter.format(3_599_000L))
    }

    @Test
    fun `formats durations of one hour and longer`() {
        assertEquals("1:00:00", VideoDurationFormatter.format(3_600_000L))
        assertEquals("1:05:09", VideoDurationFormatter.format(3_909_000L))
        assertEquals("12:34:56", VideoDurationFormatter.format(45_296_000L))
    }
}
