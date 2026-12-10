package ru.markkun.swipeclean.feature.search

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.net.toUri
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Size
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import ru.markkun.swipeclean.core.format.MediaDateFormatter
import ru.markkun.swipeclean.core.search.SearchResultItem

private val PreviewBackgroundDark = Color(0xFF0B0E11)
private val PanelBackgroundDark = Color(0xFF151A20)
private const val ZOOM_ACTIVE_THRESHOLD = 1.02f
private const val ZOOM_CHIP_THRESHOLD = 1.05f
private const val DOUBLE_TAP_ZOOM_SCALE = 2.5f
private const val MAX_ZOOM_SCALE = 4f

/**
 * Full-screen dark zoomable modal showing the note image, recognized text, and quick actions.
 */
@Composable
fun NotePreviewDialog(
    item: SearchResultItem,
    onDismiss: () -> Unit,
    onCopied: () -> Unit,
    onOpenGalleryFailed: () -> Unit,
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val entity = item.entity

    val zoomScale = remember(entity.mediaId) { Animatable(1f) }
    val panX = remember(entity.mediaId) { Animatable(0f) }
    val panY = remember(entity.mediaId) { Animatable(0f) }

    val imageRequest = remember(entity.contentUri) {
        ImageRequest.Builder(context)
            .data(entity.contentUri.toUri())
            .size(Size(1600, 1600))
            .crossfade(true)
            .build()
    }
    val folderName = remember(entity.bucketName) { entity.bucketName.ifBlank { "Галерея" } }
    val relativeDate = remember(entity.dateTaken) { MediaDateFormatter.formatRelative(entity.dateTaken) }
    val recognizedText = remember(entity.recognizedText) { entity.recognizedText.orEmpty().trim() }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(PreviewBackgroundDark),
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .pointerInput(entity.mediaId) {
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
                    .pointerInput(entity.mediaId) {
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
                    contentDescription = folderName,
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

                Row(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Black.copy(alpha = 0.78f), Color.Transparent),
                            ),
                        )
                        .statusBarsPadding()
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Закрыть",
                            tint = Color.White,
                        )
                    }
                    Text(
                        text = "$folderName · $relativeDate",
                        style = MaterialTheme.typography.titleSmall,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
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
                        ) {
                            Text(
                                text = "${formattedZoom}× · Сброс",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            )
                        }
                    }
                }
            }

            Surface(
                color = PanelBackgroundDark,
                contentColor = Color.White,
                shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = "Распознанный текст",
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White.copy(alpha = 0.72f),
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 44.dp, max = 160.dp)
                            .verticalScroll(rememberScrollState()),
                    ) {
                        Text(
                            text = recognizedText.ifEmpty { "Распознанный текст отсутствует" },
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (recognizedText.isNotEmpty()) {
                                Color.White
                            } else {
                                Color.White.copy(alpha = 0.56f)
                            },
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Button(
                            onClick = {
                                copyRecognizedText(context, recognizedText, onCopied)
                            },
                            enabled = recognizedText.isNotEmpty(),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                            ),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ContentCopy,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Скопировать текст",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                openInGallery(context, entity.contentUri, onOpenGalleryFailed)
                            },
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.3f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Открыть в галерее",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun copyRecognizedText(
    context: Context,
    text: String,
    onCopied: () -> Unit,
) {
    if (text.isEmpty()) return
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    clipboard.setPrimaryClip(ClipData.newPlainText("Распознанный текст", text))
    onCopied()
}

private fun openInGallery(
    context: Context,
    contentUri: String,
    onOpenGalleryFailed: () -> Unit,
) {
    val intent = Intent(Intent.ACTION_VIEW)
        .setDataAndType(contentUri.toUri(), "image/*")
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    try {
        context.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        onOpenGalleryFailed()
    } catch (_: SecurityException) {
        onOpenGalleryFailed()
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
