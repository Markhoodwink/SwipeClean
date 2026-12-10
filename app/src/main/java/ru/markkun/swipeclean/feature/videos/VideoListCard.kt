package ru.markkun.swipeclean.feature.videos

import android.graphics.Bitmap
import android.util.LruCache
import android.util.Size
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayCircleFilled
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import ru.markkun.swipeclean.core.format.FileSizeFormatter
import ru.markkun.swipeclean.core.format.MediaDateFormatter
import ru.markkun.swipeclean.core.format.VideoDurationFormatter
import ru.markkun.swipeclean.core.videos.VideoItem

/**
 * Ограниченный по памяти LRU-кэш миниатюр видеофайлов.
 */
object VideoThumbnailCache {

    private val cache = LruCache<Long, Bitmap>(24)

    fun get(mediaId: Long): Bitmap? = cache.get(mediaId)

    fun put(mediaId: Long, bitmap: Bitmap) {
        cache.put(mediaId, bitmap)
    }
}

/**
 * Карточка видеоролика с миниатюрой, длительностью, размером и чекбоксом выбора.
 */
@Composable
fun VideoListCard(
    video: VideoItem,
    isSelected: Boolean,
    onToggleSelect: () -> Unit,
    onPlay: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val thumbnail by produceState<Bitmap?>(
        initialValue = VideoThumbnailCache.get(video.mediaId),
        key1 = video.mediaId,
        key2 = video.contentUri,
    ) {
        val cached = VideoThumbnailCache.get(video.mediaId)
        if (cached != null) {
            value = cached
            return@produceState
        }
        val loaded = withContext(Dispatchers.IO) {
            try {
                context.contentResolver.loadThumbnail(video.contentUri, Size(360, 360), null)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                null
            }
        }
        if (loaded != null) {
            VideoThumbnailCache.put(video.mediaId, loaded)
        }
        value = loaded
    }

    val cardColors = if (isSelected) {
        CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
        )
    } else {
        CardDefaults.elevatedCardColors()
    }

    ElevatedCard(
        onClick = onToggleSelect,
        colors = cardColors,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(width = 96.dp, height = 72.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF1A1C1E))
                    .clickable(onClick = onPlay),
            ) {
                val bitmap = thumbnail
                if (bitmap != null) {
                    Image(
                        bitmap = bitmap.asImageBitmap(),
                        contentDescription = video.displayName.ifBlank { video.bucketName },
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.22f)),
                    )
                }

                Icon(
                    imageVector = Icons.Rounded.PlayCircleFilled,
                    contentDescription = "Воспроизвести видео",
                    tint = Color.White.copy(alpha = 0.92f),
                    modifier = Modifier
                        .size(32.dp)
                        .align(Alignment.Center),
                )

                Surface(
                    color = Color.Black.copy(alpha = 0.72f),
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(4.dp),
                ) {
                    Text(
                        text = VideoDurationFormatter.format(video.durationMillis),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    shape = RoundedCornerShape(8.dp),
                ) {
                    Text(
                        text = FileSizeFormatter.format(video.sizeBytes),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }

                Text(
                    text = video.displayName.ifBlank { video.bucketName },
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )

                Text(
                    text = "${video.bucketName} · ${MediaDateFormatter.formatRelative(video.dateTakenMillis)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Checkbox(
                checked = isSelected,
                onCheckedChange = { onToggleSelect() },
            )
        }
    }
}
