package ru.markkun.swipeclean.core.duplicates

import android.graphics.Bitmap
import androidx.core.graphics.scale

object DHashCalculator {

    const val HASH_WIDTH = 9
    const val HASH_HEIGHT = 8
    const val EXPECTED_LUMA_SIZE = 72

    fun computeFromGrayscale9x8(luma: IntArray): Long {
        require(luma.size == EXPECTED_LUMA_SIZE) {
            "Expected $EXPECTED_LUMA_SIZE luma values for ${HASH_WIDTH}x$HASH_HEIGHT dHash, got ${luma.size}"
        }

        var hash = 0L
        for (y in 0 until HASH_HEIGHT) {
            val rowOffset = y * HASH_WIDTH
            for (x in 0 until 8) {
                if (luma[rowOffset + x] > luma[rowOffset + x + 1]) {
                    hash = hash or (1L shl (y * 8 + x))
                }
            }
        }
        return hash
    }

    fun computeFromBitmap(bitmap: Bitmap): Long {
        val pixels = IntArray(EXPECTED_LUMA_SIZE)
        val scaled = bitmap.scale(HASH_WIDTH, HASH_HEIGHT)
        try {
            scaled.getPixels(pixels, 0, HASH_WIDTH, 0, 0, HASH_WIDTH, HASH_HEIGHT)
        } finally {
            if (scaled !== bitmap && !scaled.isRecycled) {
                scaled.recycle()
            }
        }

        val luma = IntArray(EXPECTED_LUMA_SIZE) { index ->
            val argb = pixels[index]
            val r = (argb shr 16) and 0xFF
            val g = (argb shr 8) and 0xFF
            val b = argb and 0xFF
            (299 * r + 587 * g + 114 * b) / 1000
        }
        return computeFromGrayscale9x8(luma)
    }

    fun hammingDistance(hash1: Long, hash2: Long): Int =
        java.lang.Long.bitCount(hash1 xor hash2)
}
