package ru.markkun.swipeclean.core.duplicates

import android.graphics.Bitmap

data class VisualFingerprint(
    val dHash: Long,
    val blurScore: Float,
)

object VisualFingerprintAnalyzer {

    fun analyze(bitmap: Bitmap): VisualFingerprint = VisualFingerprint(
        dHash = DHashCalculator.computeFromBitmap(bitmap),
        blurScore = LaplacianSharpnessCalculator.computeFromBitmap(bitmap),
    )
}
