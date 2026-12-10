package ru.markkun.swipeclean.feature.swipe

import androidx.compose.animation.core.Animatable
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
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
import kotlinx.coroutines.launch
import ru.markkun.swipeclean.R
import ru.markkun.swipeclean.core.database.MediaIndexEntity
import ru.markkun.swipeclean.core.domain.DeckType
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
private const val HORIZONTAL_SWIPE_FRACTION = 0.28f
private const val VERTICAL_SWIPE_FRACTION = 0.20f

@Composable
fun ZoomableSwipeCard(
    item: MediaIndexEntity,
    deckType: DeckType,
    selectedSnoozeDuration: SnoozeDuration,
    onSwipeLeft: () -> Unit,
    onSwipeRight: () -> Unit,
    onSwipeUp: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    val cardOffsetX = remember(item.mediaId) { Animatable(0f) }
    val cardOffsetY = remember(item.mediaId) { Animatable(0f) }
    val zoomScale = remember(item.mediaId) { Animatable(1f) }
    val panX = remember(item.mediaId) { Animatable(0f) }
    val panY = remember(item.mediaId) { Animatable(0f) }

    var cardWidth by remember(item.mediaId) { mutableFloatStateOf(0f) }
    var cardHeight by remember(item.mediaId) { mutableFloatStateOf(0f) }
    var isAnimatingOut by remember(item.mediaId) { mutableStateOf(false) }
    var hasCompletedSwipe by remember(item.mediaId) { mutableStateOf(false) }

    val imageRequest = remember(item.contentUri) {
        ImageRequest.Builder(context)
            .data(item.contentUri.toUri())
            .size(Size(1600, 1600))
            .crossfade(true)
            .build()
    }

    val relativeDate = remember(item.dateTaken) {
        MediaDateFormatter.formatRelative(item.dateTaken)
    }
    val formattedSize = remember(item.sizeBytes) {
        FileSizeFormatter.format(item.sizeBytes)
    }

    val safeWidth = cardWidth.coerceAtLeast(1f)
    val safeHeight = cardHeight.coerceAtLeast(1f)
    val horizontalThreshold = safeWidth * HORIZONTAL_SWIPE_FRACTION
    val verticalThreshold = safeHeight * VERTICAL_SWIPE_FRACTION
    val isZoomed = zoomScale.value > ZOOM_ACTIVE_THRESHOLD

    val isUpDominant = !isZoomed &&
        cardOffsetY.value < -12f &&
        abs(cardOffsetY.value) > abs(cardOffsetX.value)
    val rightBadgeAlpha = if (!isZoomed && !isUpDominant && cardOffsetX.value > 12f) {
        (cardOffsetX.value / horizontalThreshold).coerceIn(0f, 1f)
    } else {
        0f
    }
    val leftBadgeAlpha = if (!isZoomed && !isUpDominant && cardOffsetX.value < -12f) {
        (-cardOffsetX.value / horizontalThreshold).coerceIn(0f, 1f)
    } else {
        0f
    }
    val upBadgeAlpha = if (isUpDominant) {
        (-cardOffsetY.value / verticalThreshold).coerceIn(0f, 1f)
    } else {
        0f
    }

    Card(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { size ->
                cardWidth = size.width.toFloat()
                cardHeight = size.height.toFloat()
            }
            .graphicsLayer {
                translationX = cardOffsetX.value
                translationY = cardOffsetY.value
                rotationZ = (cardOffsetX.value / safeWidth) * 10f
            }
            .pointerInput(item.mediaId) {
                detectTapGestures(
                    onDoubleTap = { tapOffset ->
                        if (isAnimatingOut || hasCompletedSwipe) return@detectTapGestures
                        val width = size.width.toFloat().coerceAtLeast(1f)
                        val height = size.height.toFloat().coerceAtLeast(1f)
                        coroutineScope.launch {
                            if (zoomScale.value > ZOOM_ACTIVE_THRESHOLD) {
                                launch { zoomScale.animateTo(1f, tween(220)) }
                                launch { panX.animateTo(0f, tween(220)) }
                                launch { panY.animateTo(0f, tween(220)) }
                            } else {
                                val targetScale = DOUBLE_TAP_ZOOM_SCALE
                                val maxPanX = ((targetScale - 1f) * width) / 2f
                                val maxPanY = ((targetScale - 1f) * height) / 2f
                                val targetPanX = (-(tapOffset.x - width / 2f) * (targetScale - 1f))
                                    .coerceIn(-maxPanX, maxPanX)
                                val targetPanY = (-(tapOffset.y - height / 2f) * (targetScale - 1f))
                                    .coerceIn(-maxPanY, maxPanY)
                                launch { cardOffsetX.snapTo(0f) }
                                launch { cardOffsetY.snapTo(0f) }
                                launch { zoomScale.animateTo(targetScale, tween(220)) }
                                launch { panX.animateTo(targetPanX, tween(220)) }
                                launch { panY.animateTo(targetPanY, tween(220)) }
                            }
                        }
                    },
                )
            }
            .pointerInput(item.mediaId) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    if (isAnimatingOut || hasCompletedSwipe) return@awaitEachGesture

                    val width = size.width.toFloat().coerceAtLeast(1f)
                    val height = size.height.toFloat().coerceAtLeast(1f)
                    val hThreshold = width * HORIZONTAL_SWIPE_FRACTION
                    val vThreshold = height * VERTICAL_SWIPE_FRACTION

                    var isPinching = false
                    var dragStarted = false
                    var totalDrag = Offset.Zero
                    var currentOffsetX = cardOffsetX.value
                    var currentOffsetY = cardOffsetY.value
                    var currentScale = zoomScale.value
                    var currentPanX = panX.value
                    var currentPanY = panY.value
                    val touchSlop = viewConfiguration.touchSlop

                    do {
                        val event = awaitPointerEvent()
                        if (event.changes.any { it.isConsumed }) break

                        val pressedCount = event.changes.count { it.pressed }
                        val panChange = event.calculatePan()
                        val zoomChange = event.calculateZoom()

                        if (pressedCount >= 2) {
                            isPinching = true
                            currentScale = (currentScale * zoomChange).coerceIn(1f, MAX_ZOOM_SCALE)
                            val maxPanX = ((currentScale - 1f) * width) / 2f
                            val maxPanY = ((currentScale - 1f) * height) / 2f
                            currentPanX = (currentPanX + panChange.x).coerceIn(-maxPanX, maxPanX)
                            currentPanY = (currentPanY + panChange.y).coerceIn(-maxPanY, maxPanY)
                            currentOffsetX = 0f
                            currentOffsetY = 0f
                            event.changes.forEach { it.consume() }
                            coroutineScope.launch {
                                zoomScale.snapTo(currentScale)
                                panX.snapTo(currentPanX)
                                panY.snapTo(currentPanY)
                                cardOffsetX.snapTo(0f)
                                cardOffsetY.snapTo(0f)
                            }
                        } else if (currentScale > ZOOM_ACTIVE_THRESHOLD) {
                            if (panChange != Offset.Zero) {
                                dragStarted = true
                                val maxPanX = ((currentScale - 1f) * width) / 2f
                                val maxPanY = ((currentScale - 1f) * height) / 2f
                                currentPanX = (currentPanX + panChange.x).coerceIn(-maxPanX, maxPanX)
                                currentPanY = (currentPanY + panChange.y).coerceIn(-maxPanY, maxPanY)
                                event.changes.forEach { it.consume() }
                                coroutineScope.launch {
                                    panX.snapTo(currentPanX)
                                    panY.snapTo(currentPanY)
                                }
                            }
                        } else if (!isPinching && pressedCount == 1) {
                            totalDrag += panChange
                            if (!dragStarted && totalDrag.getDistance() > touchSlop) {
                                dragStarted = true
                                currentOffsetX += totalDrag.x
                                currentOffsetY += totalDrag.y
                            } else if (dragStarted) {
                                currentOffsetX += panChange.x
                                currentOffsetY += panChange.y
                            }
                            if (dragStarted) {
                                event.changes.forEach { it.consume() }
                                coroutineScope.launch {
                                    cardOffsetX.snapTo(currentOffsetX)
                                    cardOffsetY.snapTo(currentOffsetY)
                                }
                            }
                        }
                    } while (event.changes.any { it.pressed })

                    if (isPinching && currentScale <= ZOOM_ACTIVE_THRESHOLD) {
                        coroutineScope.launch {
                            zoomScale.snapTo(1f)
                            panX.snapTo(0f)
                            panY.snapTo(0f)
                        }
                    }

                    if (currentScale <= ZOOM_ACTIVE_THRESHOLD && !isPinching && dragStarted) {
                        when {
                            currentOffsetX > hThreshold -> {
                                isAnimatingOut = true
                                hasCompletedSwipe = true
                                coroutineScope.launch {
                                    try {
                                        cardOffsetX.animateTo(width * 1.35f, tween(210))
                                        onSwipeRight()
                                    } finally {
                                        isAnimatingOut = false
                                    }
                                }
                            }
                            currentOffsetX < -hThreshold -> {
                                isAnimatingOut = true
                                hasCompletedSwipe = true
                                coroutineScope.launch {
                                    try {
                                        cardOffsetX.animateTo(-width * 1.35f, tween(210))
                                        onSwipeLeft()
                                    } finally {
                                        isAnimatingOut = false
                                    }
                                }
                            }
                            currentOffsetY < -vThreshold &&
                                abs(currentOffsetY) > abs(currentOffsetX) -> {
                                isAnimatingOut = true
                                hasCompletedSwipe = true
                                coroutineScope.launch {
                                    try {
                                        cardOffsetY.animateTo(-height * 1.25f, tween(210))
                                        onSwipeUp()
                                    } finally {
                                        isAnimatingOut = false
                                    }
                                }
                            }
                            else -> {
                                coroutineScope.launch {
                                    launch {
                                        cardOffsetX.animateTo(
                                            0f,
                                            spring(stiffness = Spring.StiffnessMediumLow),
                                        )
                                    }
                                    launch {
                                        cardOffsetY.animateTo(
                                            0f,
                                            spring(stiffness = Spring.StiffnessMediumLow),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            },
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = CardBackgroundDark),
        elevation = CardDefaults.cardElevation(defaultElevation = 6.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(24.dp)),
        ) {
            AsyncImage(
                model = imageRequest,
                contentDescription = item.bucketName.ifBlank {
                    stringResource(R.string.default_bucket_name)
                },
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
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(20.dp),
                )
            }

            if (leftBadgeAlpha > 0.02f) {
                SwipeDirectionBadge(
                    text = stringResource(R.string.swipe_badge_trash),
                    color = BadgeTrashColor,
                    alpha = leftBadgeAlpha,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(20.dp),
                )
            }

            if (upBadgeAlpha > 0.02f) {
                val snoozeBadgeColor = when (selectedSnoozeDuration) {
                    SnoozeDuration.SEVEN_DAYS -> BadgeSnoozeSevenColor
                    SnoozeDuration.FOURTEEN_DAYS -> BadgeSnoozeFourteenColor
                }
                SwipeDirectionBadge(
                    text = stringResource(
                        R.string.swipe_badge_snooze,
                        selectedSnoozeDuration.label,
                    ),
                    color = snoozeBadgeColor,
                    alpha = upBadgeAlpha,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 20.dp),
                )
            }

            if (isZoomed) {
                val formattedZoom = String.format(
                    Locale.forLanguageTag("ru-RU"),
                    "%.1f",
                    zoomScale.value,
                )
                Surface(
                    onClick = {
                        coroutineScope.launch {
                            launch { zoomScale.animateTo(1f, tween(200)) }
                            launch { panX.animateTo(0f, tween(200)) }
                            launch { panY.animateTo(0f, tween(200)) }
                        }
                    },
                    shape = RoundedCornerShape(16.dp),
                    color = Color.Black.copy(alpha = 0.72f),
                    contentColor = Color.White,
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f)),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(14.dp),
                ) {
                    Text(
                        text = stringResource(R.string.swipe_zoom_reset, formattedZoom),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }

            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.78f)),
                        ),
                    )
                    .padding(horizontal = 16.dp, vertical = 14.dp),
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    val reasonText = when (deckType) {
                        DeckType.CAMERA_OLD -> stringResource(
                            R.string.swipe_reason_camera,
                            relativeDate,
                        )
                        DeckType.EXPIRED_TTL -> stringResource(
                            R.string.swipe_reason_expired,
                            relativeDate,
                        )
                        DeckType.SCREENSHOTS -> stringResource(
                            R.string.swipe_reason_screenshot,
                            relativeDate,
                        )
                        DeckType.MESSENGERS -> stringResource(
                            R.string.swipe_reason_messenger,
                            relativeDate,
                        )
                    }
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
                            text = item.bucketName.ifBlank {
                                stringResource(R.string.default_bucket_name)
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 12.dp),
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
