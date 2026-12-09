package ru.markkun.swipeclean.feature.stage0

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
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
import ru.markkun.swipeclean.core.mediastore.TrashRequestHelper
import ru.markkun.swipeclean.core.permissions.MediaPermissionHelper
import ru.markkun.swipeclean.core.permissions.MediaPermissionState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Stage0Screen(
    viewModel: Stage0ViewModel,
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
            forceReload = true,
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
                is Stage0Event.ShowTrashConfirmed -> context.getString(
                    R.string.snackbar_trashed,
                    event.count,
                    event.formattedSize,
                )
                Stage0Event.ShowTrashCancelled -> context.getString(R.string.snackbar_trash_cancelled)
                is Stage0Event.ShowTrashError -> context.getString(
                    R.string.snackbar_trash_error,
                    event.details,
                )
                is Stage0Event.ShowLoadError -> context.getString(
                    R.string.snackbar_load_error,
                    event.details,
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
                            text = stringResource(R.string.stage0_badge, BuildConfig.VERSION_NAME),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            val currentPermission = MediaPermissionHelper.checkState(context)
                            viewModel.syncPermissionState(currentPermission, forceReload = true)
                        },
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = stringResource(R.string.action_refresh),
                        )
                    }
                },
            )
        },
        snackbarHost = {
            SnackbarHost(hostState = snackbarHostState)
        },
        bottomBar = {
            TrashActionBar(
                selectedCount = uiState.selectedCount,
                selectedSizeBytes = uiState.selectedSizeBytes,
                onClearSelection = viewModel::clearSelection,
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
        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }, key = "status_card") {
                GalleryStatusCard(
                    permissionState = uiState.permissionState,
                    totalCount = uiState.totalCount,
                    totalSizeBytes = uiState.totalSizeBytes,
                )
            }

            if (uiState.permissionState == MediaPermissionState.PARTIAL_ACCESS) {
                item(span = { GridItemSpan(maxLineSpan) }, key = "partial_banner") {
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
                item(span = { GridItemSpan(maxLineSpan) }, key = "denied_card") {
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
            } else if (uiState.isLoading && uiState.items.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }, key = "loading") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 48.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            CircularProgressIndicator()
                            Text(
                                text = stringResource(R.string.loading_gallery),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            } else if (uiState.items.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }, key = "empty") {
                    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.empty_gallery_title),
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Text(
                                text = stringResource(R.string.empty_gallery_body),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            } else {
                items(
                    items = uiState.items,
                    key = { it.mediaId },
                    contentType = { "media_item" },
                ) { item ->
                    MediaGridItem(
                        item = item,
                        isSelected = item.mediaId in uiState.selectedIds,
                        onToggleSelection = { viewModel.toggleSelection(item.mediaId) },
                    )
                }
            }
        }
    }
}

private fun openAppSettings(context: Context) {
    val intent = Intent(
        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        Uri.fromParts("package", context.packageName, null),
    ).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    context.startActivity(intent)
}
