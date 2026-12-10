package ru.markkun.swipeclean.core.duplicates

import org.junit.Assert.assertEquals
import org.junit.Test

class DHashCalculatorTest {

    @Test
    fun `constants match 9x8 dHash specification`() {
        assertEquals(9, DHashCalculator.HASH_WIDTH)
        assertEquals(8, DHashCalculator.HASH_HEIGHT)
        assertEquals(72, DHashCalculator.EXPECTED_LUMA_SIZE)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `computeFromGrayscale9x8 rejects fewer than 72 samples`() {
        DHashCalculator.computeFromGrayscale9x8(IntArray(71))
    }

    @Test(expected = IllegalArgumentException::class)
    fun `computeFromGrayscale9x8 rejects more than 72 samples`() {
        DHashCalculator.computeFromGrayscale9x8(IntArray(73))
    }

    @Test
    fun `constant image yields zero hash`() {
        val luma = IntArray(72) { 128 }
        assertEquals(0L, DHashCalculator.computeFromGrayscale9x8(luma))
    }

    @Test
    fun `strictly increasing rows yield zero hash`() {
        val luma = IntArray(72) { index -> index % 9 }
        assertEquals(0L, DHashCalculator.computeFromGrayscale9x8(luma))
    }

    @Test
    fun `strictly decreasing rows set all 64 bits`() {
        val luma = IntArray(72) { index -> 8 - (index % 9) }
        assertEquals(-1L, DHashCalculator.computeFromGrayscale9x8(luma))
    }

    @Test
    fun `sets exact bit indices for individual row comparisons`() {
        val luma = IntArray(72) { 10 }
        // Row 0, x=0: luma[0] > luma[1] -> bit 0
        luma[0] = 20
        // Row 1, x=3: luma[9 + 3] > luma[9 + 4] -> bit (1 * 8 + 3) = 11
        luma[12] = 50
        // Row 7, x=7: luma[63 + 7] > luma[63 + 8] -> bit (7 * 8 + 7) = 63
        luma[70] = 99

        val expected = (1L shl 0) or (1L shl 11) or (1L shl 63)
        assertEquals(expected, DHashCalculator.computeFromGrayscale9x8(luma))
    }

    @Test
    fun `hammingDistance counts differing bits accurately`() {
        assertEquals(0, DHashCalculator.hammingDistance(0L, 0L))
        assertEquals(0, DHashCalculator.hammingDistance(0x123456789ABCDEF0L, 0x123456789ABCDEF0L))
        assertEquals(64, DHashCalculator.hammingDistance(0L, -1L))
        assertEquals(1, DHashCalculator.hammingDistance(0L, 1L shl 63))
        assertEquals(4, DHashCalculator.hammingDistance(0b1010L, 0b0101L))
    }
}
