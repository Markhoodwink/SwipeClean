package ru.markkun.swipeclean.core.mediastore

import org.junit.Assert.assertEquals
import org.junit.Test

class MediaDateResolverTest {

    @Test
    fun `returns dateTaken when valid positive value is provided`() {
        val dateTaken = 1_730_000_123_456L
        val dateAddedSeconds = 1_720_000_000L

        val resolved = MediaDateResolver.resolveEffectiveDateMillis(
            dateTakenMillis = dateTaken,
            dateAddedSeconds = dateAddedSeconds,
        )

        assertEquals(dateTaken, resolved)
    }

    @Test
    fun `falls back to dateAdded in millis when dateTaken is zero`() {
        val dateAddedSeconds = 1_725_000_000L

        val resolved = MediaDateResolver.resolveEffectiveDateMillis(
            dateTakenMillis = 0L,
            dateAddedSeconds = dateAddedSeconds,
        )

        assertEquals(dateAddedSeconds * 1000L, resolved)
    }

    @Test
    fun `falls back to dateAdded in millis when dateTaken is null or negative`() {
        val dateAddedSeconds = 1_725_000_123L

        assertEquals(
            dateAddedSeconds * 1000L,
            MediaDateResolver.resolveEffectiveDateMillis(null, dateAddedSeconds),
        )
        assertEquals(
            dateAddedSeconds * 1000L,
            MediaDateResolver.resolveEffectiveDateMillis(-1L, dateAddedSeconds),
        )
    }

    @Test
    fun `returns zero when both dateTaken and dateAdded are zero or null`() {
        assertEquals(0L, MediaDateResolver.resolveEffectiveDateMillis(0L, 0L))
        assertEquals(0L, MediaDateResolver.resolveEffectiveDateMillis(null, null))
        assertEquals(0L, MediaDateResolver.resolveEffectiveDateMillis(-5L, 0L))
    }
}
