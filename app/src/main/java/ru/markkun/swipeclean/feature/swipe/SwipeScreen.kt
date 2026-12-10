package ru.markkun.swipeclean.feature.swipe

import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.imageLoader
import coil.request.ImageRequest
import coil.size.Size
import ru.markkun.swipeclean.R
import ru.markkun.swipeclean.core.domain.DeckItemUi
import ru.markkun.swipeclean.core.domain.DeckType
import ru.markkun.swipeclean.core.format.MediaDateFormatter
import ru.markkun.swipeclean.core.mediastore.TrashRequestHelper
import ru.markkun.swipeclean.ui.components.TrashQueueBar

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SwipeScreen(
    viewModel: SwipeViewModel,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    val trashLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult(),
    ) { result ->
        viewModel.onTrashRequestResult(isConfirmed = result.resultCode == Activity.RESULT_OK)
    }

    val launchTrashRequest = remember(viewModel, context, trashLauncher) {
        {
            val uris = viewModel.prepareTrashUris()
            if (uris.isNotEmpty()) {
                try {
                    val request = TrashRequestHelper.createTrashIntentSenderRequest(
                        contentResolver = context.contentResolver,
                        uris = uris,
                    )
                    trashLauncher.launch(request)
                } catch (t: Throwable) {
                    viewModel.onTrashLaunchFailed(t)
                }
            }
        }
    }

    LaunchedEffect(uiState.nextItemsToPrefetch) {
        val imageLoader = context.imageLoader
        uiState.nextItemsToPrefetch.forEach { nextItem ->
            val request = ImageRequest.Builder(context)
                .data(nextItem.entity.contentUri.toUri())
                .size(Size(1600, 1600))
                .build()
            imageLoader.enqueue(request)
        }
    }

    LaunchedEffect(viewModel, context) {
        viewModel.events.collect { event ->
            val message = when (event) {
                is SwipeEvent.ShowTrashConfirmed -> context.getString(
                    R.string.snackbar_trashed,
                    event.count,
                    event.formattedSize,
                )
                SwipeEvent.ShowTrashCancelled -> context.getString(R.string.snackbar_trash_cancelled)
                is SwipeEvent.ShowTrashError -> context.getString(
                    R.string.snackbar_trash_error,
                    event.details,
                )
                is SwipeEvent.ShowQueueCleared -> context.getString(
                    R.string.snackbar_queue_cleared,
                    event.restoredCount,
                )
                SwipeEvent.ShowUndone -> context.getString(R.string.snackbar_action_undone)
            }
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(message)
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.action_back),
                        )
                    }
                },
                title = {
                    val titleText = when (uiState.deckType) {
                        DeckType.RECENT_WEEK -> stringResource(
                            R.string.deck_recent_days_title,
                            MediaDateFormatter.formatDays(uiState.ageThresholdDays.toLong()),
                        )
                        DeckType.CAMERA_OLD -> stringResource(
                            R.string.deck_camera_old_days_title,
                            formatDaysGenitive(uiState.ageThresholdDays),
                        )
                        else -> stringResource(deckTitleRes(uiState.deckType))
                    }
                    Column {
                        Text(
                            text = titleText,
                            style = MaterialTheme.typography.titleMedium,
                        )
                        if (uiState.initialTotalCount > 0) {
                            Text(
                                text = stringResource(
                                    R.string.swipe_progress,
                                    uiState.currentStepIndex,
                                    uiState.initialTotalCount,
                                ),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                },
                actions = {
                    IconButton(
                        onClick = viewModel::undoLastAction,
                        enabled = uiState.canUndo,
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Undo,
                            contentDescription = stringResource(R.string.action_undo),
                        )
                    }
                },
            )
        },
        snackbarHost = {
            SnackbarHost(hostState = snackbarHostState)
        },
        bottomBar = {
            TrashQueueBar(
                trashQueueCount = uiState.trashQueueCount,
                trashQueueSizeBytes = uiState.trashQueueSizeBytes,
                onClearQueue = viewModel::clearTrashQueue,
                onMoveToTrash = launchTrashRequest,
            )
        },
    ) { innerPadding ->
        val currentItem = uiState.currentItem
        when {
            uiState.isLoading && uiState.items.isEmpty() -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        CircularProgressIndicator()
                        Text(
                            text = stringResource(R.string.swipe_loading),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            currentItem != null -> {
                var swipeProgress by remember(currentItem.entity.mediaId) { mutableFloatStateOf(0f) }
                var pendingSwipeDirection by remember(currentItem.entity.mediaId) {
                    mutableStateOf<SwipeDirection?>(null)
                }

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                    ) {
                        val nextItem = uiState.items.getOrNull(1)
                        if (nextItem != null) {
                            val clampedProgress = swipeProgress.coerceIn(0f, 1f)
                            StackedNextCardPreview(
                                item = nextItem,
                                swipeProgress = clampedProgress,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer {
                                        val nextScale = 0.94f + 0.06f * clampedProgress
                                        scaleX = nextScale
                                        scaleY = nextScale
                                        translationY = 14.dp.toPx() * (1f - clampedProgress)
                                    },
                            )
                        }

                        key(currentItem.entity.mediaId) {
                            ZoomableSwipeCard(
                                item = currentItem,
                                selectedSnoozeDuration = uiState.selectedSnoozeDuration,
                                programmaticSwipeDirection = pendingSwipeDirection,
                                onSwipeLeft = viewModel::trashCurrent,
                                onSwipeRight = viewModel::keepCurrent,
                                onSwipeUp = viewModel::snoozeCurrent,
                                onSwipeProgressChanged = { swipeProgress = it },
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    SwipeControlsBar(
                        selectedSnoozeDuration = uiState.selectedSnoozeDuration,
                        canUndo = uiState.canUndo,
                        actionsEnabled = pendingSwipeDirection == null,
                        onSelectSnoozeDuration = viewModel::selectSnoozeDuration,
                        onUndo = viewModel::undoLastAction,
                        onTrash = { pendingSwipeDirection = SwipeDirection.LEFT },
                        onSnooze = { pendingSwipeDirection = SwipeDirection.UP },
                        onKeep = { pendingSwipeDirection = SwipeDirection.RIGHT },
                    )
                }
            }

            else -> {
                DeckCompletedState(
                    stats = uiState.sessionStats,
                    trashQueueCount = uiState.trashQueueCount,
                    onReturnHome = onNavigateBack,
                    onEmptyQueueNow = launchTrashRequest,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .padding(24.dp),
                )
            }
        }
    }
}

@Composable
private fun StackedNextCardPreview(
    item: DeckItemUi,
    swipeProgress: Float,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val previewRequest = remember(item.entity.contentUri) {
        ImageRequest.Builder(context)
            .data(item.entity.contentUri.toUri())
            .size(Size(1600, 1600))
            .build()
    }
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF101316)),
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            AsyncImage(
                model = previewRequest,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.34f * (1f - swipeProgress))),
            )
        }
    }
}

@Composable
private fun DeckCompletedState(
    stats: SwipeSessionStats,
    trashQueueCount: Int,
    onReturnHome: () -> Unit,
    onEmptyQueueNow: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center,
    ) {
        ElevatedCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(56.dp),
                )
                Text(
                    text = stringResource(R.string.swipe_completed_title),
                    style = MaterialTheme.typography.headlineSmall,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = stringResource(R.string.swipe_completed_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        StatLine(text = stringResource(R.string.swipe_completed_kept, stats.keptCount))
                        StatLine(text = stringResource(R.string.swipe_completed_snoozed, stats.snoozedCount))
                        StatLine(text = stringResource(R.string.swipe_completed_queued, stats.trashedCount))
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                Button(
                    onClick = onReturnHome,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(text = stringResource(R.string.swipe_return_home))
                }

                if (trashQueueCount > 0) {
                    OutlinedButton(
                        onClick = onEmptyQueueNow,
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.error,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = null,
                            )
                            Text(
                                text = stringResource(
                                    R.string.swipe_empty_queue_now,
                                    trashQueueCount,
                                ),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatLine(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurface,
    )
}

private fun formatDaysGenitive(days: Int): String {
    val absDays = kotlin.math.abs(days)
    val unit = if (absDays % 100 in 11..14 || absDays % 10 != 1) "дней" else "дня"
    return "$days $unit"
}

@StringRes
private fun deckTitleRes(deckType: DeckType): Int = when (deckType) {
    DeckType.SMART_FEED -> R.string.deck_smart_feed_title
    DeckType.RECENT_WEEK -> R.string.deck_recent_week_title
    DeckType.STUDY_TEXT -> R.string.deck_study_text_title
    DeckType.EXPIRED_TTL -> R.string.deck_expired_ttl_title
    DeckType.SCREENSHOTS -> R.string.deck_screenshots_title
    DeckType.MESSENGERS -> R.string.deck_messengers_title
    DeckType.CAMERA_OLD -> R.string.deck_camera_old_title
}
