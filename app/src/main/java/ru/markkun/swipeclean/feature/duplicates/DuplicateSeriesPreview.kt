package ru.markkun.swipeclean.feature.duplicates

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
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
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import ru.markkun.swipeclean.R
import ru.markkun.swipeclean.core.database.MediaIndexEntity
import ru.markkun.swipeclean.core.format.FileSizeFormatter
import ru.markkun.swipeclean.core.format.MediaDateFormatter

private val PreviewCardBackgroundDark = Color(0xFF101316)
private val StatusKeepColor = Color(0xFF2E7D32)
private val StatusTrashColor = Color(0xFFD32F2F)
private const val ZOOM_ACTIVE_THRESHOLD = 1.02f
private const val ZOOM_CHIP_THRESHOLD = 1.05f
private const val DOUBLE_TAP_ZOOM_SCALE = 2.5f
private const val MAX_ZOOM_SCALE = 4f

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DuplicateSeriesPreview(
    photo: MediaIndexEntity,
    bucketName: String,
    isBest: Boolean,
    isKept: Boolean,
    onToggleKeep: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    val zoomScale = remember(photo.mediaId) { Animatable(1f) }
    val panX = remember(photo.mediaId) { Animatable(0f) }
    val panY = remember(photo.mediaId) { Animatable(0f) }

    val imageRequest = remember(photo.contentUri) {
        ImageRequest.Builder(context)
            .data(photo.contentUri.toUri())
            .size(Size(1600, 1600))
            .crossfade(true)
            .build()
    }
    val formattedSize = remember(photo.sizeBytes) { FileSizeFormatter.format(photo.sizeBytes) }
    val relativeDate = remember(photo.dateTaken) { MediaDateFormatter.formatRelative(photo.dateTaken) }
    val displayBucket = bucketName.ifBlank { photo.bucketName }
        .ifBlank { stringResource(R.string.default_bucket_name) }

    Card(
        modifier = modifier,
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = PreviewCardBackgroundDark),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(24.dp))
                .pointerInput(photo.mediaId) {
                    detectTapGestures(
                        onDoubleTap = { tapOffset ->
                            val w = size.width.toFloat().coerceAtLeast(1f)
                            val h = size.height.toFloat().coerceAtLeast(1f)
                            if (zoomScale.value > ZOOM_ACTIVE_THRESHOLD) {
                                animateZoomReset(coroutineScope, zoomScale, panX, panY)
                            } else {
                                val targetPan = clampPan(
                                    rawPan = Offset(
                                        x = -(tapOffset.x - w / 2f) * (DOUBLE_TAP_ZOOM_SCALE - 1f),
                                        y = -(tapOffset.y - h / 2f) * (DOUBLE_TAP_ZOOM_SCALE - 1f),
                                    ),
                                    scale = DOUBLE_TAP_ZOOM_SCALE,
                                    width = w,
                                    height = h,
                                )
                                coroutineScope.launch {
                                    launch { zoomScale.animateTo(DOUBLE_TAP_ZOOM_SCALE, tween(220)) }
                                    launch { panX.animateTo(targetPan.x, tween(220)) }
                                    launch { panY.animateTo(targetPan.y, tween(220)) }
                                }
                            }
                        },
                    )
                }
                .pointerInput(photo.mediaId) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        val w = size.width.toFloat().coerceAtLeast(1f)
                        val h = size.height.toFloat().coerceAtLeast(1f)
                        var isPinching = false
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
                                event.changes.forEach { it.consume() }
                                coroutineScope.launch {
                                    zoomScale.snapTo(scale)
                                    panX.snapTo(pan.x)
                                    panY.snapTo(pan.y)
                                }
                            } else if (scale > ZOOM_ACTIVE_THRESHOLD && panChange != Offset.Zero) {
                                pan = clampPan(pan + panChange, scale, w, h)
                                event.changes.forEach { it.consume() }
                                coroutineScope.launch {
                                    panX.snapTo(pan.x)
                                    panY.snapTo(pan.y)
                                }
                            }
                        } while (event.changes.any { it.pressed })

                        if (isPinching && scale <= ZOOM_ACTIVE_THRESHOLD) {
                            coroutineScope.launch {
                                zoomScale.snapTo(1f)
                                panX.snapTo(0f)
                                panY.snapTo(0f)
                            }
                        }
                    }
                },
        ) {
            AsyncImage(
                model = imageRequest,
                contentDescription = displayBucket,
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

            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Black.copy(alpha = 0.72f), Color.Transparent),
                        ),
                    )
                    .padding(horizontal = 14.dp, vertical = 12.dp),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top,
                    ) {
                        FlowRow(
                            modifier = Modifier.weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            if (isBest) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = StatusKeepColor.copy(alpha = 0.92f),
                                    contentColor = Color.White,
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Star,
                                            contentDescription = null,
                                            modifier = Modifier.size(14.dp),
                                        )
                                        Text(
                                            text = stringResource(R.string.duplicates_best_badge),
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                    }
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = Color.Black.copy(alpha = 0.56f),
                                contentColor = Color.White,
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f)),
                            ) {
                                Text(
                                    text = stringResource(
                                        if (isBest) {
                                            R.string.duplicates_sharpest_hint
                                        } else {
                                            R.string.duplicates_less_sharp_hint
                                        },
                                    ),
                                    style = MaterialTheme.typography.labelMedium,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                )
                            }
                        }

                        if (zoomScale.value > ZOOM_CHIP_THRESHOLD) {
                            val formattedZoom = String.format(
                                Locale.forLanguageTag("ru-RU"),
                                "%.1f",
                                zoomScale.value,
                            )
                            Surface(
                                onClick = { animateZoomReset(coroutineScope, zoomScale, panX, panY) },
                                shape = RoundedCornerShape(16.dp),
                                color = Color.Black.copy(alpha = 0.72f),
                                contentColor = Color.White,
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f)),
                                modifier = Modifier.padding(start = 8.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.swipe_zoom_reset, formattedZoom),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                )
                            }
                        }
                    }

                    Text(
                        text = "$formattedSize · $displayBucket · $relativeDate",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White.copy(alpha = 0.92f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, Color.Black.copy(alpha = 0.65f)),
                        ),
                    )
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                Surface(
                    onClick = onToggleKeep,
                    shape = RoundedCornerShape(24.dp),
                    color = if (isKept) StatusKeepColor else StatusTrashColor,
                    contentColor = Color.White,
                    border = BorderStroke(1.5.dp, Color.White.copy(alpha = 0.85f)),
                    shadowElevation = 4.dp,
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = if (isKept) {
                                Icons.Rounded.CheckCircle
                            } else {
                                Icons.Rounded.DeleteOutline
                            },
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = stringResource(
                                if (isKept) {
                                    R.string.duplicates_status_keep
                                } else {
                                    R.string.duplicates_status_trash
                                },
                            ),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }
    }
}

private fun clampPan(
    rawPan: Offset,
    scale: Float,
    width: Float,
    height: Float,
): Offset {
    val maxPanX = ((scale - 1f) * width) / 2f
    val maxPanY = ((scale - 1f) * height) / 2f
    return Offset(
        x = rawPan.x.coerceIn(-maxPanX, maxPanX),
        y = rawPan.y.coerceIn(-maxPanY, maxPanY),
    )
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
