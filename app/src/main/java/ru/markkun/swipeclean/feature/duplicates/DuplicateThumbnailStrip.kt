package ru.markkun.swipeclean.feature.duplicates

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Size
import ru.markkun.swipeclean.R
import ru.markkun.swipeclean.core.database.MediaIndexEntity

private val StripKeepColor = Color(0xFF2E7D32)
private val StripTrashColor = Color(0xFFD32F2F)

@Composable
fun DuplicateThumbnailStrip(
    items: List<MediaIndexEntity>,
    bestMediaId: Long,
    focusedMediaId: Long,
    keepIds: Set<Long>,
    onSelectPhoto: (Long) -> Unit,
    onToggleKeep: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()

    LaunchedEffect(focusedMediaId, items) {
        val index = items.indexOfFirst { it.mediaId == focusedMediaId }
        if (index >= 0) {
            val visibleIndices = listState.layoutInfo.visibleItemsInfo.map { it.index }
            if (index !in visibleIndices) {
                listState.animateScrollToItem(index)
            }
        }
    }

    LazyRow(
        state = listState,
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(
            items = items,
            key = { it.mediaId },
        ) { item ->
            DuplicateThumbnailItem(
                item = item,
                isBest = item.mediaId == bestMediaId,
                isFocused = item.mediaId == focusedMediaId,
                isKept = item.mediaId in keepIds,
                onSelect = { onSelectPhoto(item.mediaId) },
                onToggleKeep = { onToggleKeep(item.mediaId) },
            )
        }
    }
}

@Composable
private fun DuplicateThumbnailItem(
    item: MediaIndexEntity,
    isBest: Boolean,
    isFocused: Boolean,
    isKept: Boolean,
    onSelect: () -> Unit,
    onToggleKeep: () -> Unit,
) {
    val context = LocalContext.current
    val request = remember(item.contentUri) {
        ImageRequest.Builder(context)
            .data(item.contentUri.toUri())
            .size(Size(320, 320))
            .crossfade(true)
            .build()
    }
    val border = if (isFocused) {
        BorderStroke(3.dp, MaterialTheme.colorScheme.primary)
    } else {
        BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        border = border,
        tonalElevation = if (isFocused) 4.dp else 1.dp,
        modifier = Modifier.size(84.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clickable(onClick = onSelect),
        ) {
            AsyncImage(
                model = request,
                contentDescription = item.bucketName.ifBlank { stringResource(R.string.default_bucket_name) },
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )

            if (!isKept) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(StripTrashColor.copy(alpha = 0.28f)),
                )
            }

            if (isBest) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = StripKeepColor.copy(alpha = 0.92f),
                    contentColor = Color.White,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(4.dp),
                ) {
                    Text(
                        text = stringResource(R.string.duplicates_best_badge),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                    )
                }
            }

            Surface(
                onClick = onToggleKeep,
                shape = CircleShape,
                color = if (isKept) StripKeepColor else StripTrashColor,
                contentColor = Color.White,
                border = BorderStroke(1.5.dp, Color.White),
                shadowElevation = 2.dp,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(4.dp)
                    .size(28.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (isKept) {
                            Icons.Rounded.Check
                        } else {
                            Icons.Rounded.DeleteOutline
                        },
                        contentDescription = stringResource(
                            if (isKept) {
                                R.string.duplicates_status_keep
                            } else {
                                R.string.duplicates_status_trash
                            },
                        ),
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    }
}
