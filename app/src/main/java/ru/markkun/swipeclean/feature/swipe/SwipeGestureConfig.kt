package ru.markkun.swipeclean.feature.swipe

import kotlin.math.abs

enum class SwipeDirection {
    LEFT,
    RIGHT,
    UP,
}

data class SwipeThresholdsPx(
    val horizontalDistancePx: Float,
    val horizontalFlingMinDistancePx: Float,
    val horizontalFlingMinVelocityPxPerSec: Float,
    val verticalSnoozeDistancePx: Float,
    val verticalFlingMinDistancePx: Float,
    val verticalFlingMinVelocityPxPerSec: Float,
)

object SwipeGestureConfig {
    const val HORIZONTAL_CARD_WIDTH_FRACTION = 0.22f
    const val HORIZONTAL_MIN_DP = 76f
    const val HORIZONTAL_MAX_DP = 108f
    const val HORIZONTAL_FLING_MIN_DP = 36f
    const val HORIZONTAL_FLING_MIN_VELOCITY_PX_PER_SEC = 650f
    const val HORIZONTAL_FLING_AXIS_RATIO = 1.2f
    const val VERTICAL_SNOOZE_DP = 92f
    const val VERTICAL_FLING_MIN_DP = 48f
    const val VERTICAL_FLING_MIN_VELOCITY_PX_PER_SEC = 900f
    const val VERTICAL_AXIS_DOMINANCE_RATIO = 1.35f

    fun computeThresholds(cardWidthPx: Float, density: Float): SwipeThresholdsPx = SwipeThresholdsPx(
        horizontalDistancePx = (cardWidthPx * HORIZONTAL_CARD_WIDTH_FRACTION)
            .coerceIn(HORIZONTAL_MIN_DP * density, HORIZONTAL_MAX_DP * density),
        horizontalFlingMinDistancePx = HORIZONTAL_FLING_MIN_DP * density,
        horizontalFlingMinVelocityPxPerSec = HORIZONTAL_FLING_MIN_VELOCITY_PX_PER_SEC,
        verticalSnoozeDistancePx = VERTICAL_SNOOZE_DP * density,
        verticalFlingMinDistancePx = VERTICAL_FLING_MIN_DP * density,
        verticalFlingMinVelocityPxPerSec = VERTICAL_FLING_MIN_VELOCITY_PX_PER_SEC,
    )

    fun resolveSwipeDirection(
        offsetX: Float,
        offsetY: Float,
        velocityX: Float,
        velocityY: Float,
        thresholds: SwipeThresholdsPx,
    ): SwipeDirection? {
        val horizontalDistanceCommit = abs(offsetX) >= thresholds.horizontalDistancePx &&
            abs(offsetX) >= abs(offsetY) * 0.85f
        if (horizontalDistanceCommit) {
            return if (offsetX > 0f) SwipeDirection.RIGHT else SwipeDirection.LEFT
        }

        val horizontalFlingCommit = abs(velocityX) >= thresholds.horizontalFlingMinVelocityPxPerSec &&
            abs(velocityX) > abs(velocityY) * HORIZONTAL_FLING_AXIS_RATIO &&
            abs(offsetX) >= thresholds.horizontalFlingMinDistancePx &&
            (offsetX * velocityX) > 0f
        if (horizontalFlingCommit) {
            return if (velocityX > 0f) SwipeDirection.RIGHT else SwipeDirection.LEFT
        }

        val isUpDominant = offsetY < 0f &&
            abs(offsetY) > abs(offsetX) * VERTICAL_AXIS_DOMINANCE_RATIO
        val distanceSnooze = offsetY <= -thresholds.verticalSnoozeDistancePx
        val flingSnooze = velocityY <= -thresholds.verticalFlingMinVelocityPxPerSec &&
            offsetY <= -thresholds.verticalFlingMinDistancePx &&
            abs(velocityY) > abs(velocityX) * VERTICAL_AXIS_DOMINANCE_RATIO

        if (isUpDominant && (distanceSnooze || flingSnooze)) {
            return SwipeDirection.UP
        }

        return null
    }

    fun crossedCommitThreshold(
        offsetX: Float,
        offsetY: Float,
        thresholds: SwipeThresholdsPx,
    ): Boolean = abs(offsetX) >= thresholds.horizontalDistancePx ||
        (offsetY <= -thresholds.verticalSnoozeDistancePx &&
            abs(offsetY) > abs(offsetX) * VERTICAL_AXIS_DOMINANCE_RATIO)
}
