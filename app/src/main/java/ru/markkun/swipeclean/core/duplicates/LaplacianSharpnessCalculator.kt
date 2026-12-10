package ru.markkun.swipeclean.core.duplicates

import android.graphics.Bitmap

object LaplacianSharpnessCalculator {

    const val MAX_ANALYSIS_SIZE = 256

    fun computeFromGrayscale(luma: IntArray, width: Int, height: Int): Float {
        if (width < 3 || height < 3 || luma.size < width * height) {
            return 0f
        }

        var sum = 0.0
        var sumSq = 0.0
        var count = 0L

        for (y in 1 until height - 1) {
            val rowOffset = y * width
            val prevRowOffset = (y - 1) * width
            val nextRowOffset = (y + 1) * width
            for (x in 1 until width - 1) {
                val lap = luma[prevRowOffset + x] +
                    luma[nextRowOffset + x] +
                    luma[rowOffset + (x - 1)] +
                    luma[rowOffset + (x + 1)] -
                    4 * luma[rowOffset + x]
                val lapDouble = lap.toDouble()
                sum += lapDouble
                sumSq += lapDouble * lapDouble
                count++
            }
        }

        if (count == 0L) {
            return 0f
        }

        val mean = sum / count
        return ((sumSq / count) - (mean * mean)).coerceAtLeast(0.0).toFloat()
    }

    fun computeFromBitmap(bitmap: Bitmap): Float {
        if (bitmap.width < 3 || bitmap.height < 3) {
            return 0f
        }

        val cropW = minOf(bitmap.width, MAX_ANALYSIS_SIZE)
        val cropH = minOf(bitmap.height, MAX_ANALYSIS_SIZE)
        val startX = (bitmap.width - cropW) / 2
        val startY = (bitmap.height - cropH) / 2

        val pixels = IntArray(cropW * cropH)
        bitmap.getPixels(pixels, 0, cropW, startX, startY, cropW, cropH)

        val luma = IntArray(pixels.size) { index ->
            val argb = pixels[index]
            val r = (argb shr 16) and 0xFF
            val g = (argb shr 8) and 0xFF
            val b = argb and 0xFF
            (299 * r + 587 * g + 114 * b) / 1000
        }
        return computeFromGrayscale(luma, cropW, cropH)
    }
}
