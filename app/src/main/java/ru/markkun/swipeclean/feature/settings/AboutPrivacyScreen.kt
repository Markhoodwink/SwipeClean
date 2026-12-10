package ru.markkun.swipeclean.feature.settings

import android.content.Intent
import androidx.core.net.toUri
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
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import ru.markkun.swipeclean.BuildConfig
import ru.markkun.swipeclean.R

private const val REPOSITORY_URL = "https://github.com/Markhoodwink/SwipeClean"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AboutPrivacyScreen(
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val openRepository: () -> Unit = {
        val intent = Intent(Intent.ACTION_VIEW, REPOSITORY_URL.toUri())
        try {
            context.startActivity(intent)
        } catch (_: Exception) {
            scope.launch {
                snackbarHostState.currentSnackbarData?.dismiss()
                snackbarHostState.showSnackbar("Не удалось открыть браузер")
            }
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
                    Text(
                        text = "О приложении и приватность",
                        style = MaterialTheme.typography.titleLarge,
                    )
                },
            )
        },
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item(key = "app_header") {
                ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.headlineSmall,
                        )
                        Text(
                            text = "Версия v${BuildConfig.VERSION_NAME}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = "Локальная очистка галереи, разбор похожих кадров, поиск по конспектам и крупных видео без облака.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                }
            }

            item(key = "offline_only") {
                PrivacyInfoCard(
                    icon = Icons.Rounded.Lock,
                    title = "100% оффлайн-работа",
                    body = "Весь анализ — поиск текста на фото, защита снимков с лицами и сравнение похожих кадров — выполняется локально на вашем устройстве. В приложении нет серверов, аккаунтов, телеметрии, аналитики и рекламы. Ваши фотографии и видео никуда не отправляются.",
                )
            }

            item(key = "permissions") {
                PrivacyInfoCard(
                    icon = Icons.Rounded.Security,
                    title = "Зачем нужны разрешения",
                    body = buildString {
                        append("• Фотографии — для показа галереи, умных подборок, поиска текста и похожих кадров.\n")
                        append("• Видео (опционально) — только для раздела «Крупные видео».\n")
                        append("• Уведомления (опционально) — только если вы сами включили тихие еженедельные напоминания.\n\n")
                        append("Приложение корректно работает даже при отказе от необязательных разрешений.")
                    },
                )
            }

            item(key = "safe_trash") {
                PrivacyInfoCard(
                    icon = Icons.Rounded.DeleteOutline,
                    title = "Безопасное удаление",
                    body = "SwipeClean никогда не удаляет файлы безвозвратно в обход системы. Все удаления проходят через стандартный системный запрос Android с перемещением в 30-дневную корзину, откуда любой снимок или ролик можно восстановить.",
                )
            }

            item(key = "local_data") {
                PrivacyInfoCard(
                    icon = Icons.Rounded.Storage,
                    title = "Управление локальными данными",
                    body = "Индекс метаданных, отметки «Оставлено», распознанный текст и настройки хранятся только во внутренней памяти устройства и полностью удаляются при очистке данных или удалении приложения.",
                )
            }

            item(key = "source_code") {
                OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Code,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                text = "Исходный код и обратная связь",
                                style = MaterialTheme.typography.titleMedium,
                            )
                        }
                        Text(
                            text = "SwipeClean — проект с открытым исходным кодом. Вы можете проверить код, сообщить об ошибке или предложить улучшение на GitHub.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        OutlinedButton(
                            onClick = openRepository,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                contentDescription = null,
                                modifier = Modifier.padding(end = 8.dp),
                            )
                            Text(text = "Открыть GitHub")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PrivacyInfoCard(
    icon: ImageVector,
    title: String,
    body: String,
) {
    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
