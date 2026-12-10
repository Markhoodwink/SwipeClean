package ru.markkun.swipeclean.feature.settings

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import ru.markkun.swipeclean.core.format.FileSizeFormatter
import ru.markkun.swipeclean.core.notifications.ReminderMessageFormatter
import ru.markkun.swipeclean.core.notifications.ReminderNotificationHelper
import ru.markkun.swipeclean.core.settings.AppSettings

private enum class PendingNotificationAction { ENABLE_WEEKLY_REMINDER, SEND_TEST_NOTIFICATION }
private enum class ConfirmationDialogType { RESET_KEEP, RESCAN_GALLERY }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onNavigateBack: () -> Unit,
    onOpenAbout: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    var pendingNotificationAction by remember { mutableStateOf<PendingNotificationAction?>(null) }
    var activeDialog by remember { mutableStateOf<ConfirmationDialogType?>(null) }

    val showMessage: (String) -> Unit = { message ->
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(message)
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        val action = pendingNotificationAction
        pendingNotificationAction = null
        if (granted) {
            when (action) {
                PendingNotificationAction.ENABLE_WEEKLY_REMINDER -> viewModel.setWeeklyReminderEnabled(true)
                PendingNotificationAction.SEND_TEST_NOTIFICATION -> viewModel.sendTestNotification(context)
                null -> Unit
            }
        } else {
            showMessage("Разрешите уведомления в настройках приложения")
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            val message = when (event) {
                is SettingsEvent.ShowKeepReset -> if (event.count > 0) {
                    "Сброшено отметок «Оставлено»: ${event.count}"
                } else {
                    "Отметок «Оставлено» не найдено"
                }
                SettingsEvent.ShowRescanStarted -> "Пересканирование галереи запущено"
                SettingsEvent.ShowTestNotificationSent -> "Тестовое уведомление отправлено"
                SettingsEvent.ShowNotificationPermissionMissing -> "Разрешите уведомления в настройках приложения"
            }
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(message)
        }
    }

    val requestPermissionOrRun: (PendingNotificationAction, () -> Unit) -> Unit = { action, onGranted ->
        if (
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !ReminderNotificationHelper.hasNotificationPermission(context)
        ) {
            pendingNotificationAction = action
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            onGranted()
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
                title = { Text(text = "Настройки", style = MaterialTheme.typography.titleLarge) },
            )
        },
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
    ) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            if (uiState.isBusy) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                item(key = "lifetime_impact") { LifetimeImpactCard(uiState.settings) }
                item(key = "age_threshold") {
                    AgeThresholdCard(
                        selectedDays = uiState.settings.ageThresholdDays,
                        onSelectDays = viewModel::selectAgeThresholdDays,
                    )
                }
                item(key = "tracked_buckets") {
                    TrackedBucketsCard(
                        buckets = uiState.buckets,
                        onToggleBucket = viewModel::toggleBucketExcluded,
                    )
                }
                item(key = "weekly_reminder") {
                    WeeklyReminderCard(
                        enabled = uiState.settings.weeklyReminderEnabled,
                        isBusy = uiState.isBusy,
                        onToggleEnabled = { checked ->
                            if (checked) {
                                requestPermissionOrRun(PendingNotificationAction.ENABLE_WEEKLY_REMINDER) {
                                    viewModel.setWeeklyReminderEnabled(true)
                                }
                            } else {
                                viewModel.setWeeklyReminderEnabled(false)
                            }
                        },
                        onTestNotification = {
                            requestPermissionOrRun(PendingNotificationAction.SEND_TEST_NOTIFICATION) {
                                viewModel.sendTestNotification(context)
                            }
                        },
                    )
                }
                item(key = "index_maintenance") {
                    IndexMaintenanceCard(
                        isBusy = uiState.isBusy,
                        onRequestResetKeep = { activeDialog = ConfirmationDialogType.RESET_KEEP },
                        onRequestRescan = { activeDialog = ConfirmationDialogType.RESCAN_GALLERY },
                    )
                }
                item(key = "about_privacy") {
                    AboutPrivacyRowCard(onClick = onOpenAbout)
                }
            }
        }
    }

    when (activeDialog) {
        ConfirmationDialogType.RESET_KEEP -> ConfirmationDialog(
            title = "Сбросить отметки «Оставлено»?",
            message = "Все фото, которые вы ранее оставили, снова появятся в подборках для разбора.",
            confirmLabel = "Сбросить",
            onConfirm = {
                activeDialog = null
                viewModel.resetKeepStatuses()
            },
            onDismiss = { activeDialog = null },
        )
        ConfirmationDialogType.RESCAN_GALLERY -> ConfirmationDialog(
            title = "Пересканировать галерею?",
            message = "Локальный ML-индекс будет сброшен и пересчитан заново в фоне.",
            confirmLabel = "Пересканировать",
            onConfirm = {
                activeDialog = null
                viewModel.rescanGallery()
            },
            onDismiss = { activeDialog = null },
        )
        null -> Unit
    }
}

@Composable
private fun LifetimeImpactCard(settings: AppSettings) {
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Rounded.AutoAwesome,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Освобождено за всё время: ${
                        FileSizeFormatter.format(settings.totalFreedBytes)
                    } (${ReminderMessageFormatter.formatFileCount(settings.totalTrashedCount)})",
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = "Учитываются файлы, подтверждённые к удалению через корзину",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AgeThresholdCard(selectedDays: Int, onSelectDays: (Int) -> Unit) {
    val options = AppSettings.ALLOWED_AGE_THRESHOLD_DAYS
    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(text = "Порог давности фото", style = MaterialTheme.typography.titleMedium)
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                options.forEachIndexed { index, days ->
                    SegmentedButton(
                        selected = days == selectedDays,
                        onClick = { onSelectDays(days) },
                        shape = SegmentedButtonDefaults.itemShape(index = index, count = options.size),
                        label = { Text(text = "$days дн.", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    )
                }
            }
            Text(
                text = "Влияет на подборки «Свежие», «Камера» и напоминания",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun TrackedBucketsCard(buckets: List<BucketFilterItem>, onToggleBucket: (String) -> Unit) {
    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(text = "Отслеживаемые папки", style = MaterialTheme.typography.titleMedium)
            if (buckets.isEmpty()) {
                Text(
                    text = "Папки появятся после первого сканирования галереи.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                buckets.forEachIndexed { index, bucket ->
                    if (index > 0) HorizontalDivider()
                    SettingsSwitchRow(
                        title = bucket.bucketName,
                        subtitle = "${bucket.photoCount} фото",
                        checked = !bucket.isExcluded,
                        onCheckedChange = { onToggleBucket(bucket.bucketName) },
                    )
                }
            }
        }
    }
}

@Composable
private fun WeeklyReminderCard(
    enabled: Boolean,
    isBusy: Boolean,
    onToggleEnabled: (Boolean) -> Unit,
    onTestNotification: () -> Unit,
) {
    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SettingsSwitchRow(
                title = "Еженедельное напоминание",
                subtitle = "Тихое уведомление раз в неделю, если накопились фото для разбора",
                checked = enabled,
                onCheckedChange = onToggleEnabled,
            )
            ActionButton(
                label = "Проверить уведомление",
                icon = Icons.Rounded.NotificationsNone,
                enabled = !isBusy,
                onClick = onTestNotification,
            )
        }
    }
}

@Composable
private fun IndexMaintenanceCard(
    isBusy: Boolean,
    onRequestResetKeep: () -> Unit,
    onRequestRescan: () -> Unit,
) {
    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(text = "Обслуживание индекса", style = MaterialTheme.typography.titleMedium)
            ActionButton(
                label = "Сбросить отметки «Оставлено»",
                icon = Icons.Rounded.RestartAlt,
                enabled = !isBusy,
                onClick = onRequestResetKeep,
            )
            ActionButton(
                label = "Пересканировать галерею",
                icon = Icons.Rounded.Refresh,
                enabled = !isBusy,
                onClick = onRequestRescan,
            )
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier.weight(1f).padding(end = 12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun ActionButton(
    label: String,
    icon: ImageVector,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    OutlinedButton(onClick = onClick, enabled = enabled, modifier = Modifier.fillMaxWidth()) {
        Icon(imageVector = icon, contentDescription = null, modifier = Modifier.padding(end = 8.dp))
        Text(text = label)
    }
}

@Composable
private fun AboutPrivacyRowCard(onClick: () -> Unit) {
    OutlinedCard(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Rounded.Info,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = "О приложении и приватность",
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = "100% оффлайн-работа, разрешения и исходный код",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ConfirmationDialog(
    title: String,
    message: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = title) },
        text = { Text(text = message) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(text = confirmLabel) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(text = "Отмена") } },
    )
}
