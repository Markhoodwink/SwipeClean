package ru.markkun.swipeclean.feature.home

import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ru.markkun.swipeclean.BuildConfig
import ru.markkun.swipeclean.R
import ru.markkun.swipeclean.core.domain.DeckType
import ru.markkun.swipeclean.core.domain.GalleryStats
import ru.markkun.swipeclean.core.format.FileSizeFormatter
import ru.markkun.swipeclean.core.mediastore.TrashRequestHelper
import ru.markkun.swipeclean.core.permissions.MediaPermissionHelper
import ru.markkun.swipeclean.core.permissions.MediaPermissionState
import ru.markkun.swipeclean.core.videos.VideoPermissionHelper
import ru.markkun.swipeclean.ui.components.DeniedPermissionCard
import ru.markkun.swipeclean.ui.components.PartialAccessBanner
import ru.markkun.swipeclean.ui.components.TrashQueueBar
import ru.markkun.swipeclean.ui.components.openAppSettings

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    onOpenDeck: (DeckType) -> Unit,
    onOpenDuplicates: () -> Unit,
    onOpenVideos: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        viewModel.syncPermissionState(
            newState = MediaPermissionHelper.checkState(context),
            forceSync = true,
        )
    }

    val trashLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult(),
    ) { result ->
        viewModel.onTrashRequestResult(isConfirmed = result.resultCode == Activity.RESULT_OK)
    }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.syncPermissionState(MediaPermissionHelper.checkState(context))
                viewModel.refreshVideosSummary(
                    VideoPermissionHelper.checkState(context) != MediaPermissionState.DENIED,
                )
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(viewModel, context) {
        viewModel.events.collect { event ->
            val message = when (event) {
                is HomeEvent.ShowTrashConfirmed -> context.getString(
                    R.string.snackbar_trashed,
                    event.count,
                    event.formattedSize,
                )
                HomeEvent.ShowTrashCancelled -> context.getString(R.string.snackbar_trash_cancelled)
                is HomeEvent.ShowTrashError -> context.getString(
                    R.string.snackbar_trash_error,
                    event.details,
                )
                is HomeEvent.ShowQueueCleared -> context.getString(
                    R.string.snackbar_queue_cleared,
                    event.restoredCount,
                )
                is HomeEvent.ShowSyncError -> context.getString(
                    R.string.snackbar_sync_error,
                    event.details,
                )
                HomeEvent.ShowRescanStarted -> context.getString(
                    R.string.snackbar_rescan_started,
                )
            }
            snackbarHostState.showSnackbar(message)
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.titleLarge,
                        )
                        Text(
                            text = stringResource(
                                R.string.version_subtitle,
                                BuildConfig.VERSION_NAME,
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                actions = {
                    IconButton(onClick = onOpenSearch) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = stringResource(R.string.action_search),
                        )
                    }
                    if (uiState.isSyncing) {
                        Box(
                            modifier = Modifier.size(48.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.5.dp,
                            )
                        }
                    } else {
                        IconButton(
                            onClick = {
                                val currentPermission = MediaPermissionHelper.checkState(context)
                                viewModel.syncPermissionState(currentPermission, forceSync = true)
                                viewModel.refreshVideosSummary(
                                    VideoPermissionHelper.checkState(context) != MediaPermissionState.DENIED,
                                )
                            },
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = stringResource(R.string.action_refresh),
                            )
                        }
                    }
                    IconButton(onClick = onOpenSettings) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = stringResource(R.string.action_settings),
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
                trashQueueCount = uiState.galleryStats.trashQueueCount,
                trashQueueSizeBytes = uiState.galleryStats.trashQueueSizeBytes,
                onClearQueue = viewModel::clearTrashQueue,
                onMoveToTrash = {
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
                },
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "gallery_summary") {
                GallerySummaryCard(
                    permissionState = uiState.permissionState,
                    stats = uiState.galleryStats,
                )
            }

            if (uiState.permissionState == MediaPermissionState.PARTIAL_ACCESS) {
                item(key = "partial_banner") {
                    PartialAccessBanner(
                        onRequestFullAccess = {
                            permissionLauncher.launch(
                                MediaPermissionHelper.fullAccessPermissionsToRequest(),
                            )
                        },
                        onOpenSettings = {
                            openAppSettings(context)
                        },
                    )
                }
            }

            if (uiState.permissionState == MediaPermissionState.DENIED) {
                item(key = "denied_card") {
                    DeniedPermissionCard(
                        onGrantAccess = {
                            permissionLauncher.launch(
                                MediaPermissionHelper.permissionsToRequest(),
                            )
                        },
                        onOpenSettings = {
                            openAppSettings(context)
                        },
                    )
                }
            } else {
                if (uiState.indexingCounts.totalCount > 0) {
                    item(key = "indexer_status") {
                        IndexerStatusCard(
                            indexingCounts = uiState.indexingCounts,
                            onRescan = viewModel::rescanIndex,
                        )
                    }
                }

                item(key = "decks_header") {
                    Text(
                        text = stringResource(R.string.home_decks_section_title),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }

                if (uiState.isSyncing && !uiState.hasLoadedOnce && uiState.deckSummaries.isEmpty()) {
                    item(key = "syncing_placeholder") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 36.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                CircularProgressIndicator()
                                Text(
                                    text = stringResource(R.string.home_syncing_gallery),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                } else {
                    val smartFeedSummary = uiState.deckSummaries.firstOrNull {
                        it.deckType == DeckType.SMART_FEED
                    }
                    val remainingSummaries = uiState.deckSummaries.filter {
                        it.deckType != DeckType.SMART_FEED
                    }
                    if (smartFeedSummary != null) {
                        item(key = DeckType.SMART_FEED.name) {
                            DeckCard(
                                summary = smartFeedSummary,
                                ageThresholdDays = uiState.ageThresholdDays,
                                onClick = { onOpenDeck(smartFeedSummary.deckType) },
                            )
                        }
                    }
                    item(key = "DUPLICATES_CARD") {
                        DuplicatesDeckCard(
                            summary = uiState.duplicatesSummary,
                            onClick = onOpenDuplicates,
                        )
                    }
                    item(key = "VIDEOS_CARD") {
                        VideosDeckCard(
                            summary = uiState.videosSummary,
                            onClick = onOpenVideos,
                        )
                    }
                    items(
                        items = remainingSummaries,
                        key = { it.deckType.name },
                    ) { summary ->
                        DeckCard(
                            summary = summary,
                            ageThresholdDays = uiState.ageThresholdDays,
                            onClick = { onOpenDeck(summary.deckType) },
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GallerySummaryCard(
    permissionState: MediaPermissionState,
    stats: GalleryStats,
    modifier: Modifier = Modifier,
) {
    val permissionText = when (permissionState) {
        MediaPermissionState.FULL_ACCESS -> stringResource(R.string.status_permission_full)
        MediaPermissionState.PARTIAL_ACCESS -> stringResource(R.string.status_permission_partial)
        MediaPermissionState.DENIED -> stringResource(R.string.status_permission_denied)
    }

    val badgeContainerColor = when (permissionState) {
        MediaPermissionState.FULL_ACCESS -> MaterialTheme.colorScheme.primaryContainer
        MediaPermissionState.PARTIAL_ACCESS -> MaterialTheme.colorScheme.tertiaryContainer
        MediaPermissionState.DENIED -> MaterialTheme.colorScheme.errorContainer
    }
    val badgeContentColor = when (permissionState) {
        MediaPermissionState.FULL_ACCESS -> MaterialTheme.colorScheme.onPrimaryContainer
        MediaPermissionState.PARTIAL_ACCESS -> MaterialTheme.colorScheme.onTertiaryContainer
        MediaPermissionState.DENIED -> MaterialTheme.colorScheme.onErrorContainer
    }

    ElevatedCard(
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.home_summary_title),
                    style = MaterialTheme.typography.titleMedium,
                )
                Surface(
                    color = badgeContainerColor,
                    contentColor = badgeContentColor,
                    shape = MaterialTheme.shapes.small,
                ) {
                    Text(
                        text = permissionText,
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                StatPill(
                    text = stringResource(R.string.home_stat_total_photos, stats.totalCount),
                )
                StatPill(
                    text = stringResource(
                        R.string.home_stat_total_size,
                        FileSizeFormatter.format(stats.totalSizeBytes),
                    ),
                )
                StatPill(
                    text = stringResource(R.string.home_stat_kept, stats.keptCount),
                )
                if (stats.snoozedCount > 0) {
                    StatPill(
                        text = stringResource(R.string.home_stat_snoozed, stats.snoozedCount),
                    )
                }
            }
        }
    }
}

@Composable
private fun StatPill(
    text: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        shape = MaterialTheme.shapes.small,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
        )
    }
}
