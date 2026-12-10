package ru.markkun.swipeclean.core.duplicates

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LaplacianSharpnessCalculatorTest {

    @Test
    fun `returns zero for invalid dimensions or undersized luma array`() {
        assertEquals(0f, LaplacianSharpnessCalculator.computeFromGrayscale(IntArray(4), 2, 2), 0.0001f)
        assertEquals(0f, LaplacianSharpnessCalculator.computeFromGrayscale(IntArray(6), 2, 3), 0.0001f)
        assertEquals(0f, LaplacianSharpnessCalculator.computeFromGrayscale(IntArray(6), 3, 2), 0.0001f)
        assertEquals(0f, LaplacianSharpnessCalculator.computeFromGrayscale(IntArray(8), 3, 3), 0.0001f)
    }

    @Test
    fun `returns zero for uniform image and linear gradient`() {
        val uniform = IntArray(36) { 100 }
        assertEquals(0f, LaplacianSharpnessCalculator.computeFromGrayscale(uniform, 6, 6), 0.0001f)

        val gradient = IntArray(36) { index ->
            val x = index % 6
            val y = index / 6
            x * 15 + y * 20
        }
        assertEquals(0f, LaplacianSharpnessCalculator.computeFromGrayscale(gradient, 6, 6), 0.0001f)
    }

    @Test
    fun `computes exact laplacian variance on 4x3 grid`() {
        // 4x3 grid has 2 interior pixels: (1, 1) and (2, 1)
        val luma = intArrayOf(
            0, 0, 0, 0,
            0, 10, 0, 0,
            0, 0, 0, 0,
        )
        // At (1, 1): 0 + 0 + 0 + 0 - 4*10 = -40
        // At (2, 1): 0 + 0 + 10 + 0 - 4*0 = 10
        // mean = (-40 + 10) / 2 = -15
        // E[X^2] = (1600 + 100) / 2 = 850
        // variance = 850 - (-15)^2 = 625
        val score = LaplacianSharpnessCalculator.computeFromGrayscale(luma, 4, 3)
        assertEquals(625f, score, 0.001f)
    }

    @Test
    fun `sharp edge yields higher score than blurred version`() {
        val width = 8
        val height = 8
        val sharp = IntArray(width * height) { index ->
            val x = index % width
            if (x < 4) 0 else 200
        }
        val blurred = IntArray(width * height) { index ->
            when (index % width) {
                0, 1, 2 -> 0
                3 -> 60
                4 -> 140
                else -> 200
            }
        }

        val sharpScore = LaplacianSharpnessCalculator.computeFromGrayscale(sharp, width, height)
        val blurredScore = LaplacianSharpnessCalculator.computeFromGrayscale(blurred, width, height)

        assertTrue("Expected sharp ($sharpScore) > blurred ($blurredScore)", sharpScore > blurredScore)
        assertTrue(blurredScore > 0f)
    }
}
