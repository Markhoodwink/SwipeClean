package ru.markkun.swipeclean.feature.swipe

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import ru.markkun.swipeclean.R

private val TrashButtonColor = Color(0xFFD32F2F)
private val KeepButtonColor = Color(0xFF2E7D32)
private val SnoozeSevenContainerColor = Color(0xFFE1F5FE)
private val SnoozeSevenContentColor = Color(0xFF01579B)
private val SnoozeFourteenContainerColor = Color(0xFFFFF3E0)
private val SnoozeFourteenContentColor = Color(0xFFE65100)

@Composable
fun SwipeControlsBar(
    selectedSnoozeDuration: SnoozeDuration,
    canUndo: Boolean,
    actionsEnabled: Boolean,
    onSelectSnoozeDuration: (SnoozeDuration) -> Unit,
    onUndo: () -> Unit,
    onTrash: () -> Unit,
    onSnooze: () -> Unit,
    onKeep: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SnoozeDuration.entries.forEach { duration ->
                FilterChip(
                    selected = duration == selectedSnoozeDuration,
                    onClick = { onSelectSnoozeDuration(duration) },
                    label = {
                        Text(
                            text = duration.label,
                            style = MaterialTheme.typography.labelMedium,
                        )
                    },
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 4.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TonalControlActionButton(
                icon = Icons.AutoMirrored.Rounded.Undo,
                label = stringResource(R.string.swipe_action_undo),
                enabled = canUndo,
                buttonSize = 50.dp,
                onClick = onUndo,
            )

            FilledControlActionButton(
                icon = Icons.Rounded.DeleteOutline,
                label = stringResource(R.string.swipe_action_trash),
                containerColor = TrashButtonColor,
                contentColor = Color.White,
                enabled = actionsEnabled,
                buttonSize = 58.dp,
                onClick = onTrash,
            )

            val (snoozeBg, snoozeFg) = when (selectedSnoozeDuration) {
                SnoozeDuration.SEVEN_DAYS -> SnoozeSevenContainerColor to SnoozeSevenContentColor
                SnoozeDuration.FOURTEEN_DAYS -> SnoozeFourteenContainerColor to SnoozeFourteenContentColor
            }
            TonalControlActionButton(
                icon = Icons.Rounded.Schedule,
                label = stringResource(R.string.swipe_action_snooze),
                containerColor = snoozeBg,
                contentColor = snoozeFg,
                enabled = actionsEnabled,
                buttonSize = 52.dp,
                onClick = onSnooze,
            )

            FilledControlActionButton(
                icon = Icons.Rounded.Check,
                label = stringResource(R.string.swipe_action_keep),
                containerColor = KeepButtonColor,
                contentColor = Color.White,
                enabled = actionsEnabled,
                buttonSize = 58.dp,
                onClick = onKeep,
            )
        }
    }
}

@Composable
private fun FilledControlActionButton(
    icon: ImageVector,
    label: String,
    containerColor: Color,
    contentColor: Color,
    enabled: Boolean,
    buttonSize: Dp,
    onClick: () -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        FilledIconButton(
            onClick = onClick,
            enabled = enabled,
            colors = IconButtonDefaults.filledIconButtonColors(
                containerColor = containerColor,
                contentColor = contentColor,
            ),
            modifier = Modifier.size(buttonSize),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun TonalControlActionButton(
    icon: ImageVector,
    label: String,
    enabled: Boolean,
    buttonSize: Dp,
    onClick: () -> Unit,
    containerColor: Color = MaterialTheme.colorScheme.secondaryContainer,
    contentColor: Color = MaterialTheme.colorScheme.onSecondaryContainer,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        FilledTonalIconButton(
            onClick = onClick,
            enabled = enabled,
            colors = IconButtonDefaults.filledTonalIconButtonColors(
                containerColor = containerColor,
                contentColor = contentColor,
            ),
            modifier = Modifier.size(buttonSize),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (enabled) {
                MaterialTheme.colorScheme.onSurfaceVariant
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
            },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
