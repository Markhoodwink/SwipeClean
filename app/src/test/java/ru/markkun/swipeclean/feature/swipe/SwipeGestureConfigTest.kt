package ru.markkun.swipeclean.feature.swipe

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SwipeGestureConfigTest {

    private val density = 2f
    private val standardThresholds = SwipeGestureConfig.computeThresholds(
        cardWidthPx = 900f,
        density = density,
    )

    @Test
    fun `computeThresholds clamps horizontal threshold to 76dp through 108dp`() {
        val narrow = SwipeGestureConfig.computeThresholds(cardWidthPx = 300f, density = density)
        assertEquals(76f * density, narrow.horizontalDistancePx, 0.01f)

        val mid = SwipeGestureConfig.computeThresholds(cardWidthPx = 800f, density = density)
        assertEquals(800f * 0.22f, mid.horizontalDistancePx, 0.01f)

        val wide = SwipeGestureConfig.computeThresholds(cardWidthPx = 1600f, density = density)
        assertEquals(108f * density, wide.horizontalDistancePx, 0.01f)

        assertEquals(36f * density, mid.horizontalFlingMinDistancePx, 0.01f)
        assertEquals(650f, mid.horizontalFlingMinVelocityPxPerSec, 0.01f)
        assertEquals(92f * density, mid.verticalSnoozeDistancePx, 0.01f)
        assertEquals(48f * density, mid.verticalFlingMinDistancePx, 0.01f)
        assertEquals(900f, mid.verticalFlingMinVelocityPxPerSec, 0.01f)
    }

    @Test
    fun `distance commit left and right at 22 percent card width`() {
        val threshold = standardThresholds.horizontalDistancePx // 900 * 0.22 = 198f (99dp)
        assertEquals(198f, threshold, 0.01f)

        assertEquals(
            SwipeDirection.RIGHT,
            SwipeGestureConfig.resolveSwipeDirection(
                offsetX = threshold,
                offsetY = 0f,
                velocityX = 0f,
                velocityY = 0f,
                thresholds = standardThresholds,
            ),
        )
        assertEquals(
            SwipeDirection.LEFT,
            SwipeGestureConfig.resolveSwipeDirection(
                offsetX = -threshold,
                offsetY = 0f,
                velocityX = 0f,
                velocityY = 0f,
                thresholds = standardThresholds,
            ),
        )
    }

    @Test
    fun `fast short fling commits left and right`() {
        val shortDistancePx = 40f * density // >= 36dp, < 76dp

        assertEquals(
            SwipeDirection.RIGHT,
            SwipeGestureConfig.resolveSwipeDirection(
                offsetX = shortDistancePx,
                offsetY = 0f,
                velocityX = 720f,
                velocityY = 0f,
                thresholds = standardThresholds,
            ),
        )
        assertEquals(
            SwipeDirection.LEFT,
            SwipeGestureConfig.resolveSwipeDirection(
                offsetX = -shortDistancePx,
                offsetY = 0f,
                velocityX = -720f,
                velocityY = 0f,
                thresholds = standardThresholds,
            ),
        )
    }

    @Test
    fun `opposite direction velocity with tiny drag snaps back`() {
        assertNull(
            SwipeGestureConfig.resolveSwipeDirection(
                offsetX = 40f * density,
                offsetY = 0f,
                velocityX = -1100f,
                velocityY = 0f,
                thresholds = standardThresholds,
            ),
        )
        assertNull(
            SwipeGestureConfig.resolveSwipeDirection(
                offsetX = -40f * density,
                offsetY = 0f,
                velocityX = 1100f,
                velocityY = 0f,
                thresholds = standardThresholds,
            ),
        )
    }

    @Test
    fun `sub-threshold slow drag snaps back`() {
        assertNull(
            SwipeGestureConfig.resolveSwipeDirection(
                offsetX = 65f * density,
                offsetY = 10f * density,
                velocityX = 250f,
                velocityY = 0f,
                thresholds = standardThresholds,
            ),
        )
        assertNull(
            SwipeGestureConfig.resolveSwipeDirection(
                offsetX = 0f,
                offsetY = -75f * density,
                velocityX = 0f,
                velocityY = -400f,
                thresholds = standardThresholds,
            ),
        )
        assertNull(
            SwipeGestureConfig.resolveSwipeDirection(
                offsetX = 0f,
                offsetY = 130f * density,
                velocityX = 0f,
                velocityY = 1200f,
                thresholds = standardThresholds,
            ),
        )
    }

    @Test
    fun `deliberate upward snooze commits by distance or fast upward fling`() {
        assertEquals(
            SwipeDirection.UP,
            SwipeGestureConfig.resolveSwipeDirection(
                offsetX = 15f * density,
                offsetY = -95f * density,
                velocityX = 0f,
                velocityY = -100f,
                thresholds = standardThresholds,
            ),
        )

        assertEquals(
            SwipeDirection.UP,
            SwipeGestureConfig.resolveSwipeDirection(
                offsetX = 12f * density,
                offsetY = -52f * density,
                velocityX = 120f,
                velocityY = -980f,
                thresholds = standardThresholds,
            ),
        )
    }

    @Test
    fun `fast horizontal flick with slight upward drift commits RIGHT and never misfires UP`() {
        val result = SwipeGestureConfig.resolveSwipeDirection(
            offsetX = 60f * density,
            offsetY = -55f * density,
            velocityX = 1100f,
            velocityY = -400f,
            thresholds = standardThresholds,
        )

        assertEquals(SwipeDirection.RIGHT, result)
    }

    @Test
    fun `crossedCommitThreshold tracks horizontal and upward distance dominance`() {
        assertFalse(
            SwipeGestureConfig.crossedCommitThreshold(
                offsetX = 70f * density,
                offsetY = 0f,
                thresholds = standardThresholds,
            ),
        )
        assertTrue(
            SwipeGestureConfig.crossedCommitThreshold(
                offsetX = standardThresholds.horizontalDistancePx,
                offsetY = 0f,
                thresholds = standardThresholds,
            ),
        )
        assertFalse(
            SwipeGestureConfig.crossedCommitThreshold(
                offsetX = 80f * density,
                offsetY = -95f * density,
                thresholds = standardThresholds,
            ),
        )
        assertTrue(
            SwipeGestureConfig.crossedCommitThreshold(
                offsetX = 10f * density,
                offsetY = -95f * density,
                thresholds = standardThresholds,
            ),
        )
    }
}
