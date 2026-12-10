package ru.markkun.swipeclean.feature.duplicates

import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.imageLoader
import coil.request.ImageRequest
import coil.size.Size
import ru.markkun.swipeclean.R
import ru.markkun.swipeclean.core.duplicates.DuplicateSeries
import ru.markkun.swipeclean.core.mediastore.TrashRequestHelper
import ru.markkun.swipeclean.ui.components.TrashQueueBar

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DuplicatesScreen(
    viewModel: DuplicatesViewModel,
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

    val activeSeries = uiState.activeSeries
    LaunchedEffect(activeSeries?.seriesId) {
        val series = activeSeries ?: return@LaunchedEffect
        val imageLoader = context.imageLoader
        series.items.forEach { photo ->
            val request = ImageRequest.Builder(context)
                .data(photo.contentUri.toUri())
                .size(Size(1600, 1600))
                .build()
            imageLoader.enqueue(request)
        }
    }

    LaunchedEffect(viewModel, context) {
        viewModel.events.collect { event ->
            val message = when (event) {
                is DuplicatesEvent.ShowTrashConfirmed -> context.getString(
                    R.string.snackbar_trashed,
                    event.count,
                    event.formattedSize,
                )
                DuplicatesEvent.ShowTrashCancelled -> context.getString(R.string.snackbar_trash_cancelled)
                is DuplicatesEvent.ShowTrashError -> context.getString(
                    R.string.snackbar_trash_error,
                    event.details,
                )
                is DuplicatesEvent.ShowQueueCleared -> context.getString(
                    R.string.snackbar_queue_cleared,
                    event.restoredCount,
                )
                DuplicatesEvent.ShowUndone -> context.getString(R.string.snackbar_action_undone)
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
                    Column {
                        Text(
                            text = stringResource(R.string.duplicates_title),
                            style = MaterialTheme.typography.titleMedium,
                        )
                        if (activeSeries != null) {
                            Text(
                                text = stringResource(
                                    R.string.duplicates_progress,
                                    uiState.currentSeriesPosition,
                                    uiState.totalSeriesInSession,
                                ),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                },
                actions = {
                    IconButton(
                        onClick = viewModel::undoLastSeries,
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
        val focusedPhoto = uiState.focusedPhoto
        when {
            uiState.isLoading && activeSeries == null -> {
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
                            text = stringResource(R.string.duplicates_loading),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            activeSeries != null && focusedPhoto != null -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    DuplicateSeriesPreview(
                        photo = focusedPhoto,
                        bucketName = activeSeries.bucketName,
                        isBest = focusedPhoto.mediaId == activeSeries.bestMediaId,
                        isKept = focusedPhoto.mediaId in uiState.keepIds,
                        onToggleKeep = { viewModel.togglePhotoKeep(focusedPhoto.mediaId) },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    DuplicateThumbnailStrip(
                        items = activeSeries.items,
                        bestMediaId = activeSeries.bestMediaId,
                        focusedMediaId = focusedPhoto.mediaId,
                        keepIds = uiState.keepIds,
                        onSelectPhoto = viewModel::selectPhoto,
                        onToggleKeep = viewModel::togglePhotoKeep,
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    DuplicatesActionRow(
                        series = activeSeries,
                        keepIds = uiState.keepIds,
                        onApplySelection = viewModel::applyCurrentSelection,
                        onKeepAll = viewModel::keepAllInCurrentSeries,
                    )
                }
            }

            else -> {
                DuplicatesCompletedState(
                    keptCount = uiState.sessionKeptCount,
                    queuedCount = uiState.sessionQueuedCount,
                    onReturnHome = onNavigateBack,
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
private fun DuplicatesActionRow(
    series: DuplicateSeries,
    keepIds: Set<Long>,
    onApplySelection: () -> Unit,
    onKeepAll: () -> Unit,
) {
    val totalCount = series.items.size
    val keepCount = series.items.count { it.mediaId in keepIds }
    val trashCount = totalCount - keepCount
    val isDefaultBestOnly = keepIds == setOf(series.bestMediaId) && trashCount > 0

    val primaryLabel = when {
        isDefaultBestOnly -> stringResource(R.string.duplicates_action_keep_best, trashCount)
        keepCount == 0 -> stringResource(R.string.duplicates_action_all_trash, trashCount)
        trashCount == 0 -> stringResource(R.string.duplicates_action_keep_all_count, keepCount)
        else -> stringResource(R.string.duplicates_action_custom, keepCount, trashCount)
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Button(
            onClick = onApplySelection,
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 48.dp),
        ) {
            Text(
                text = primaryLabel,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        FilledTonalButton(
            onClick = onKeepAll,
            modifier = Modifier.heightIn(min = 48.dp),
        ) {
            Text(
                text = stringResource(R.string.duplicates_action_keep_all),
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun DuplicatesCompletedState(
    keptCount: Int,
    queuedCount: Int,
    onReturnHome: () -> Unit,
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
                    text = stringResource(R.string.duplicates_completed_title),
                    style = MaterialTheme.typography.headlineSmall,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = stringResource(R.string.duplicates_completed_subtitle),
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
                        Text(
                            text = stringResource(R.string.duplicates_completed_kept, keptCount),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = stringResource(R.string.duplicates_completed_queued, queuedCount),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                Button(
                    onClick = onReturnHome,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                ) {
                    Text(text = stringResource(R.string.duplicates_return_home))
                }
            }
        }
    }
}
