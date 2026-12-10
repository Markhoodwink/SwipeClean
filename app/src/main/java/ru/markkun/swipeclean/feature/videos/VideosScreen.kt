package ru.markkun.swipeclean.feature.videos

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ru.markkun.swipeclean.core.format.FileSizeFormatter
import ru.markkun.swipeclean.core.mediastore.TrashRequestHelper
import ru.markkun.swipeclean.core.permissions.MediaPermissionState
import ru.markkun.swipeclean.core.videos.VideoItem
import ru.markkun.swipeclean.core.videos.VideoPermissionHelper
import ru.markkun.swipeclean.ui.components.openAppSettings

/**
 * Экран просмотра и пакетного удаления самых крупных видеофайлов на устройстве.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideosScreen(
    viewModel: VideosViewModel,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        viewModel.syncPermissionState(VideoPermissionHelper.checkState(context), forceReload = true)
    }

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
                    trashLauncher.launch(TrashRequestHelper.createTrashIntentSenderRequest(context.contentResolver, uris))
                } catch (t: Throwable) {
                    viewModel.onTrashLaunchFailed(t)
                }
            }
        }
    }

    val playVideo = remember(context, viewModel) {
        { video: VideoItem ->
            val intent = Intent(Intent.ACTION_VIEW)
                .setDataAndType(video.contentUri, video.mimeType.ifBlank { "video/*" })
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            try {
                context.startActivity(intent)
            } catch (_: ActivityNotFoundException) {
                viewModel.notifyNoPlayerFound()
            }
        }
    }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.syncPermissionState(VideoPermissionHelper.checkState(context))
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            val message = when (event) {
                is VideosEvent.ShowTrashConfirmed ->
                    "Перемещено в корзину: ${event.count} видео (${event.formattedSize})"
                VideosEvent.ShowTrashCancelled -> "Удаление отменено"
                is VideosEvent.ShowTrashError ->
                    "Не удалось отправить видео в корзину: ${event.details}"
                is VideosEvent.ShowLoadError ->
                    "Не удалось загрузить видео: ${event.details}"
                VideosEvent.ShowNoPlayerFound -> "На устройстве не найден видеоплеер"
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
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Назад")
                    }
                },
                title = { Text("Крупные видео") },
                actions = {
                    if (uiState.isLoading) {
                        Box(Modifier.padding(end = 16.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                        }
                    } else {
                        IconButton(
                            onClick = viewModel::refreshVideos,
                            enabled = uiState.permissionState != MediaPermissionState.DENIED,
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Обновить")
                        }
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        bottomBar = {
            VideosTrashSelectionBar(
                selectedCount = uiState.selectedCount,
                selectedTotalBytes = uiState.selectedTotalBytes,
                onClearSelection = viewModel::clearSelection,
                onMoveToTrash = launchTrashRequest,
            )
        },
    ) { innerPadding ->
        if (uiState.permissionState == MediaPermissionState.DENIED) {
            Box(
                modifier = Modifier.fillMaxSize().padding(innerPadding).padding(16.dp),
                contentAlignment = Alignment.Center,
            ) {
                VideoAccessDeniedCard(
                    onGrantAccess = { permissionLauncher.launch(VideoPermissionHelper.permissionsToRequest()) },
                    onOpenSettings = { openAppSettings(context) },
                )
            }
            return@Scaffold
        }

        Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            if (uiState.permissionState == MediaPermissionState.PARTIAL_ACCESS) {
                PartialVideoAccessBanner(
                    onRequestFullAccess = {
                        permissionLauncher.launch(VideoPermissionHelper.fullAccessPermissionsToRequest())
                    },
                    onOpenSettings = { openAppSettings(context) },
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                VideoSizeFilter.entries.forEach { filter ->
                    FilterChip(
                        selected = uiState.selectedFilter == filter,
                        onClick = { viewModel.selectFilter(filter) },
                        label = { Text(filter.label) },
                    )
                }
            }

            val videos = uiState.filteredVideos
            when {
                uiState.isLoading && !uiState.hasLoadedOnce && uiState.allVideos.isEmpty() -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            CircularProgressIndicator()
                            Text(
                                text = "Загружаем список видео…",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                videos.isEmpty() -> {
                    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.VideoLibrary,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(44.dp),
                            )
                            Text(
                                text = "Подходящих видео не найдено",
                                style = MaterialTheme.typography.titleMedium,
                                textAlign = TextAlign.Center,
                            )
                            Text(
                                text = if (uiState.allVideos.isNotEmpty()) {
                                    "Попробуйте выбрать другой фильтр по размеру или обновить список."
                                } else {
                                    "На устройстве не найдено доступных видеофайлов."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }

                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(items = videos, key = { it.mediaId }) { video ->
                            VideoListCard(
                                video = video,
                                isSelected = video.mediaId in uiState.selectedIds,
                                onToggleSelect = { viewModel.toggleSelection(video.mediaId) },
                                onPlay = { playVideo(video) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VideoAccessDeniedCard(
    onGrantAccess: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    ElevatedCard(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.VideoLibrary,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(44.dp),
            )
            Text("Нужен доступ к видео", style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
            Text(
                text = "SwipeClean покажет самые тяжёлые ролики на устройстве, чтобы вы могли посмотреть их и быстро освободить память.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(4.dp))
            Button(onClick = onGrantAccess, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text("Разрешить доступ к видео")
            }
            OutlinedButton(onClick = onOpenSettings, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text("Открыть настройки")
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PartialVideoAccessBanner(
    onRequestFullAccess: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    ElevatedCard(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
            contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
        ),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.WarningAmber, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text("Разрешён доступ только к выбранным видео", style = MaterialTheme.typography.titleSmall)
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(onClick = onRequestFullAccess, modifier = Modifier.heightIn(min = 40.dp)) {
                    Text("Дать полный доступ")
                }
                OutlinedButton(onClick = onOpenSettings, modifier = Modifier.heightIn(min = 40.dp)) {
                    Text("Настройки")
                }
            }
        }
    }
}

@Composable
private fun VideosTrashSelectionBar(
    selectedCount: Int,
    selectedTotalBytes: Long,
    onClearSelection: () -> Unit,
    onMoveToTrash: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = selectedCount >= 1,
        enter = slideInVertically { it },
        exit = slideOutVertically { it },
        modifier = modifier,
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 6.dp,
            shadowElevation = 8.dp,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "Выбрано: $selectedCount видео (${FileSizeFormatter.format(selectedTotalBytes)})",
                    style = MaterialTheme.typography.titleMedium,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(onClick = onClearSelection, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text("Сбросить")
                    }
                    Button(
                        onClick = onMoveToTrash,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError,
                        ),
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.padding(end = 6.dp))
                        Text("В корзину")
                    }
                }
            }
        }
    }
}
