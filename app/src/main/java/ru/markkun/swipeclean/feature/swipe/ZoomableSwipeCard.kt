package ru.markkun.swipeclean.feature.swipe

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Size
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import ru.markkun.swipeclean.R
import ru.markkun.swipeclean.core.domain.DeckItemUi
import ru.markkun.swipeclean.core.format.FileSizeFormatter
import ru.markkun.swipeclean.core.format.MediaDateFormatter

private val CardBackgroundDark = Color(0xFF101316)
private val BadgeTrashColor = Color(0xFFD32F2F)
private val BadgeKeepColor = Color(0xFF2E7D32)
private val BadgeSnoozeSevenColor = Color(0xFF0277BD)
private val BadgeSnoozeFourteenColor = Color(0xFFEF6C00)
private const val ZOOM_ACTIVE_THRESHOLD = 1.02f
private const val DOUBLE_TAP_ZOOM_SCALE = 2.5f
private const val MAX_ZOOM_SCALE = 4f
private const val FLY_OUT_DURATION_MS = 160
private const val FALLBACK_CARD_WIDTH_PX = 1080f
private const val FALLBACK_CARD_HEIGHT_PX = 1920f

@Composable
fun ZoomableSwipeCard(
    item: DeckItemUi,
    selectedSnoozeDuration: SnoozeDuration,
    programmaticSwipeDirection: SwipeDirection?,
    onSwipeLeft: () -> Unit,
    onSwipeRight: () -> Unit,
    onSwipeUp: () -> Unit,
    onSwipeProgressChanged: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val entity = item.entity
    val context = LocalContext.current
    val density = LocalDensity.current
    val hapticFeedback = LocalHapticFeedback.current
    val coroutineScope = rememberCoroutineScope()

    val latestOnSwipeLeft by rememberUpdatedState(onSwipeLeft)
    val latestOnSwipeRight by rememberUpdatedState(onSwipeRight)
    val latestOnSwipeUp by rememberUpdatedState(onSwipeUp)
    val latestOnProgressChanged by rememberUpdatedState(onSwipeProgressChanged)

    val cardOffsetX = remember(entity.mediaId) { Animatable(0f) }
    val cardOffsetY = remember(entity.mediaId) { Animatable(0f) }
    val zoomScale = remember(entity.mediaId) { Animatable(1f) }
    val panX = remember(entity.mediaId) { Animatable(0f) }
    val panY = remember(entity.mediaId) { Animatable(0f) }
    val velocityTracker = remember(entity.mediaId) { VelocityTracker() }

    var cardWidth by remember(entity.mediaId) { mutableFloatStateOf(0f) }
    var cardHeight by remember(entity.mediaId) { mutableFloatStateOf(0f) }
    var isAnimatingOut by remember(entity.mediaId) { mutableStateOf(false) }
    var hasCompletedSwipe by remember(entity.mediaId) { mutableStateOf(false) }
    var hasTriggeredThresholdHaptic by remember(entity.mediaId) { mutableStateOf(false) }

    val imageRequest = remember(entity.contentUri) {
        ImageRequest.Builder(context).data(entity.contentUri.toUri()).size(Size(1600, 1600)).crossfade(true).build()
    }
    val relativeDate = remember(entity.dateTaken) { MediaDateFormatter.formatRelative(entity.dateTaken) }
    val formattedSize = remember(entity.sizeBytes) { FileSizeFormatter.format(entity.sizeBytes) }

    val safeWidth = cardWidth.coerceAtLeast(1f)
    val thresholds = SwipeGestureConfig.computeThresholds(safeWidth, density.density)

    fun launchFlyOut(direction: SwipeDirection) {
        if (isAnimatingOut || hasCompletedSwipe) return
        isAnimatingOut = true
        hasCompletedSwipe = true
        val flyW = if (cardWidth > 0f) cardWidth else FALLBACK_CARD_WIDTH_PX
        val flyH = if (cardHeight > 0f) cardHeight else FALLBACK_CARD_HEIGHT_PX
        val flySpec = tween<Float>(FLY_OUT_DURATION_MS, easing = FastOutLinearInEasing)
        coroutineScope.launch {
            try {
                when (direction) {
                    SwipeDirection.RIGHT -> {
                        cardOffsetX.animateTo(flyW * 1.35f, flySpec)
                        latestOnSwipeRight()
                    }
                    SwipeDirection.LEFT -> {
                        cardOffsetX.animateTo(-flyW * 1.35f, flySpec)
                        latestOnSwipeLeft()
                    }
                    SwipeDirection.UP -> {
                        cardOffsetY.animateTo(-flyH * 1.25f, flySpec)
                        latestOnSwipeUp()
                    }
                }
            } finally {
                isAnimatingOut = false
            }
        }
    }

    LaunchedEffect(entity.mediaId) { latestOnProgressChanged(0f) }
    LaunchedEffect(entity.mediaId, thresholds) {
        snapshotFlow { cardOffsetX.value to cardOffsetY.value }
            .collect { (dx, dy) -> latestOnProgressChanged(computeSwipeProgress(dx, dy, thresholds)) }
    }
    LaunchedEffect(programmaticSwipeDirection, entity.mediaId) {
        if (programmaticSwipeDirection != null) launchFlyOut(programmaticSwipeDirection)
    }

    val isZoomed = zoomScale.value > ZOOM_ACTIVE_THRESHOLD
    val isUpDominant = !isZoomed && cardOffsetY.value < -12f &&
        abs(cardOffsetY.value) > abs(cardOffsetX.value) * SwipeGestureConfig.VERTICAL_AXIS_DOMINANCE_RATIO
    val rightBadgeAlpha = if (!isZoomed && !isUpDominant && cardOffsetX.value > 12f) {
        (cardOffsetX.value / thresholds.horizontalDistancePx).coerceIn(0f, 1f)
    } else 0f
    val leftBadgeAlpha = if (!isZoomed && !isUpDominant && cardOffsetX.value < -12f) {
        (-cardOffsetX.value / thresholds.horizontalDistancePx).coerceIn(0f, 1f)
    } else 0f
    val upBadgeAlpha = if (isUpDominant) {
        (-cardOffsetY.value / thresholds.verticalSnoozeDistancePx).coerceIn(0f, 1f)
    } else 0f

    Card(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { size ->
                cardWidth = size.width.toFloat()
                cardHeight = size.height.toFloat()
            }
            .pointerInput(entity.mediaId) {
                detectTapGestures(onDoubleTap = { tapOffset ->
                    if (isAnimatingOut || hasCompletedSwipe) return@detectTapGestures
                    val w = size.width.toFloat().coerceAtLeast(1f)
                    val h = size.height.toFloat().coerceAtLeast(1f)
                    if (zoomScale.value > ZOOM_ACTIVE_THRESHOLD) {
                        animateZoomReset(coroutineScope, zoomScale, panX, panY)
                    } else {
                        val targetPan = clampPan(
                            Offset(-(tapOffset.x - w / 2f) * (DOUBLE_TAP_ZOOM_SCALE - 1f), -(tapOffset.y - h / 2f) * (DOUBLE_TAP_ZOOM_SCALE - 1f)),
                            DOUBLE_TAP_ZOOM_SCALE, w, h,
                        )
                        coroutineScope.launch {
                            launch { cardOffsetX.snapTo(0f) }
                            launch { cardOffsetY.snapTo(0f) }
                            launch { zoomScale.animateTo(DOUBLE_TAP_ZOOM_SCALE, tween(220)) }
                            launch { panX.animateTo(targetPan.x, tween(220)) }
                            launch { panY.animateTo(targetPan.y, tween(220)) }
                        }
                    }
                })
            }
            .pointerInput(entity.mediaId) {
                awaitEachGesture {
                    val firstDown = awaitFirstDown(requireUnconsumed = false)
                    if (isAnimatingOut || hasCompletedSwipe) return@awaitEachGesture
                    velocityTracker.resetTracking()
                    velocityTracker.addPosition(firstDown.uptimeMillis, firstDown.position)
                    hasTriggeredThresholdHaptic = false

                    val w = size.width.toFloat().coerceAtLeast(1f)
                    val h = size.height.toFloat().coerceAtLeast(1f)
                    val gestureThresholds = SwipeGestureConfig.computeThresholds(w, density.density)
                    var isPinching = false
                    var dragStarted = false
                    var totalDrag = Offset.Zero
                    var dx = cardOffsetX.value
                    var dy = cardOffsetY.value
                    var scale = zoomScale.value
                    var pan = Offset(panX.value, panY.value)

                    do {
                        val event = awaitPointerEvent()
                        if (event.changes.any { it.isConsumed }) break
                        val pressed = event.changes.filter { it.pressed }
                        val panChange = event.calculatePan()
                        val zoomChange = event.calculateZoom()

                        if (pressed.size >= 2) {
                            isPinching = true
                            scale = (scale * zoomChange).coerceIn(1f, MAX_ZOOM_SCALE)
                            pan = clampPan(pan + panChange, scale, w, h)
                            dx = 0f
                            dy = 0f
                            event.changes.forEach { it.consume() }
                            coroutineScope.launch {
                                zoomScale.snapTo(scale); panX.snapTo(pan.x); panY.snapTo(pan.y)
                                cardOffsetX.snapTo(0f); cardOffsetY.snapTo(0f)
                            }
                        } else if (scale > ZOOM_ACTIVE_THRESHOLD) {
                            if (panChange != Offset.Zero) {
                                dragStarted = true
                                pan = clampPan(pan + panChange, scale, w, h)
                                event.changes.forEach { it.consume() }
                                coroutineScope.launch { panX.snapTo(pan.x); panY.snapTo(pan.y) }
                            }
                        } else if (!isPinching && pressed.size == 1) {
                            val active = pressed.first()
                            velocityTracker.addPosition(active.uptimeMillis, active.position)
                            totalDrag += panChange
                            if (!dragStarted && totalDrag.getDistance() > viewConfiguration.touchSlop) {
                                dragStarted = true; dx += totalDrag.x; dy += totalDrag.y
                            } else if (dragStarted) {
                                dx += panChange.x; dy += panChange.y
                            }
                            if (dragStarted) {
                                active.consume()
                                val crossed = SwipeGestureConfig.crossedCommitThreshold(dx, dy, gestureThresholds)
                                if (crossed && !hasTriggeredThresholdHaptic) {
                                    hasTriggeredThresholdHaptic = true
                                    hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                } else if (!crossed && hasTriggeredThresholdHaptic) {
                                    hasTriggeredThresholdHaptic = false
                                }
                                coroutineScope.launch { cardOffsetX.snapTo(dx); cardOffsetY.snapTo(dy) }
                            }
                        } else if (pressed.isEmpty() && !isPinching && dragStarted) {
                            event.changes.firstOrNull()?.let { velocityTracker.addPosition(it.uptimeMillis, it.position) }
                        }
                    } while (event.changes.any { it.pressed })

                    if (isPinching && scale <= ZOOM_ACTIVE_THRESHOLD) {
                        coroutineScope.launch { zoomScale.snapTo(1f); panX.snapTo(0f); panY.snapTo(0f) }
                    }
                    if (scale <= ZOOM_ACTIVE_THRESHOLD && !isPinching && dragStarted) {
                        val v = velocityTracker.calculateVelocity()
                        val dir = SwipeGestureConfig.resolveSwipeDirection(dx, dy, v.x, v.y, gestureThresholds)
                        if (dir != null) {
                            launchFlyOut(dir)
                        } else {
                            hasTriggeredThresholdHaptic = false
                            coroutineScope.launch {
                                launch { cardOffsetX.animateTo(0f, spring(stiffness = Spring.StiffnessMediumLow)) }
                                launch { cardOffsetY.animateTo(0f, spring(stiffness = Spring.StiffnessMediumLow)) }
                            }
                        }
                    }
                }
            }
            .graphicsLayer {
                translationX = cardOffsetX.value
                translationY = cardOffsetY.value
                rotationZ = (cardOffsetX.value / safeWidth) * 10f
            },
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = CardBackgroundDark),
        elevation = CardDefaults.cardElevation(defaultElevation = 6.dp),
    ) {
        Box(modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(24.dp))) {
            AsyncImage(
                model = imageRequest,
                contentDescription = entity.bucketName.ifBlank { stringResource(R.string.default_bucket_name) },
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = zoomScale.value
                        scaleY = zoomScale.value
                        translationX = panX.value
                        translationY = panY.value
                    },
            )

            if (rightBadgeAlpha > 0.02f) {
                SwipeDirectionBadge(
                    text = stringResource(R.string.swipe_badge_keep),
                    color = BadgeKeepColor,
                    alpha = rightBadgeAlpha,
                    modifier = Modifier.align(Alignment.TopStart).padding(20.dp),
                )
            }
            if (leftBadgeAlpha > 0.02f) {
                SwipeDirectionBadge(
                    text = stringResource(R.string.swipe_badge_trash),
                    color = BadgeTrashColor,
                    alpha = leftBadgeAlpha,
                    modifier = Modifier.align(Alignment.TopEnd).padding(20.dp),
                )
            }
            if (upBadgeAlpha > 0.02f) {
                val snoozeColor = when (selectedSnoozeDuration) {
                    SnoozeDuration.SEVEN_DAYS -> BadgeSnoozeSevenColor
                    SnoozeDuration.FOURTEEN_DAYS -> BadgeSnoozeFourteenColor
                }
                SwipeDirectionBadge(
                    text = stringResource(R.string.swipe_badge_snooze, selectedSnoozeDuration.label),
                    color = snoozeColor,
                    alpha = upBadgeAlpha,
                    modifier = Modifier.align(Alignment.TopCenter).padding(top = 20.dp),
                )
            }

            if (isZoomed) {
                val formattedZoom = String.format(Locale.forLanguageTag("ru-RU"), "%.1f", zoomScale.value)
                Surface(
                    onClick = { animateZoomReset(coroutineScope, zoomScale, panX, panY) },
                    shape = RoundedCornerShape(16.dp),
                    color = Color.Black.copy(alpha = 0.72f),
                    contentColor = Color.White,
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f)),
                    modifier = Modifier.align(Alignment.TopEnd).padding(14.dp),
                ) {
                    Text(
                        text = stringResource(R.string.swipe_zoom_reset, formattedZoom),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }

            CardMetadataOverlay(
                smartReasonLabel = item.smartReasonLabel,
                relativeDate = relativeDate,
                bucketName = entity.bucketName,
                formattedSize = formattedSize,
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    }
}

private fun clampPan(rawPan: Offset, scale: Float, width: Float, height: Float): Offset {
    val maxPanX = ((scale - 1f) * width) / 2f
    val maxPanY = ((scale - 1f) * height) / 2f
    return Offset(rawPan.x.coerceIn(-maxPanX, maxPanX), rawPan.y.coerceIn(-maxPanY, maxPanY))
}

private fun animateZoomReset(
    scope: CoroutineScope,
    zoomScale: Animatable<Float, AnimationVector1D>,
    panX: Animatable<Float, AnimationVector1D>,
    panY: Animatable<Float, AnimationVector1D>,
) {
    scope.launch {
        launch { zoomScale.animateTo(1f, tween(200)) }
        launch { panX.animateTo(0f, tween(200)) }
        launch { panY.animateTo(0f, tween(200)) }
    }
}

private fun computeSwipeProgress(dx: Float, dy: Float, thresholds: SwipeThresholdsPx): Float {
    val hProgress = abs(dx) / thresholds.horizontalDistancePx.coerceAtLeast(1f)
    val vProgress = (-dy).coerceAtLeast(0f) / thresholds.verticalSnoozeDistancePx.coerceAtLeast(1f)
    return max(hProgress, vProgress).coerceIn(0f, 1f)
}

@Composable
private fun CardMetadataOverlay(
    smartReasonLabel: String,
    relativeDate: String,
    bucketName: String,
    formattedSize: String,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.78f))))
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
            val reasonText = if (smartReasonLabel.isNotBlank()) "$smartReasonLabel · $relativeDate" else relativeDate
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = Color.White.copy(alpha = 0.18f),
                contentColor = Color.White,
            ) {
                Text(
                    text = reasonText,
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = bucketName.ifBlank { stringResource(R.string.default_bucket_name) },
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(end = 12.dp),
                )
                Text(
                    text = formattedSize,
                    style = MaterialTheme.typography.labelLarge,
                    color = Color.White.copy(alpha = 0.9f),
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun SwipeDirectionBadge(
    text: String,
    color: Color,
    alpha: Float,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.graphicsLayer { this.alpha = alpha },
        shape = RoundedCornerShape(12.dp),
        color = color.copy(alpha = 0.9f),
        contentColor = Color.White,
        border = BorderStroke(2.dp, Color.White.copy(alpha = 0.85f)),
        shadowElevation = 4.dp,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
        )
    }
}
