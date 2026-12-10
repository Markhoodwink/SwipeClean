package ru.markkun.swipeclean.feature.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BurstMode
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.DateRange
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Screenshot
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ru.markkun.swipeclean.R
import ru.markkun.swipeclean.core.domain.DeckSummary
import ru.markkun.swipeclean.core.domain.DeckType
import ru.markkun.swipeclean.core.duplicates.DuplicatesSummary
import ru.markkun.swipeclean.core.format.FileSizeFormatter
import ru.markkun.swipeclean.core.format.MediaDateFormatter
import ru.markkun.swipeclean.core.settings.AppSettings

@Composable
fun DeckCard(
    summary: DeckSummary,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    ageThresholdDays: Int = AppSettings.DEFAULT_AGE_THRESHOLD_DAYS,
) {
    val hasItems = summary.count > 0
    val (titleRes, subtitleRes, icon) = deckPresentation(summary.deckType)
    val title = when (summary.deckType) {
        DeckType.RECENT_WEEK -> stringResource(
            R.string.deck_recent_days_title,
            MediaDateFormatter.formatDays(ageThresholdDays.toLong()),
        )
        DeckType.CAMERA_OLD -> stringResource(
            R.string.deck_camera_old_days_title,
            formatDaysGenitive(ageThresholdDays),
        )
        else -> stringResource(titleRes)
    }
    BaseDeckCard(
        title = title,
        subtitle = stringResource(subtitleRes),
        icon = icon,
        hasItems = hasItems,
        isSmartHero = summary.deckType == DeckType.SMART_FEED && hasItems,
        isTtlHighlight = summary.deckType == DeckType.EXPIRED_TTL && hasItems,
        badgeText = stringResource(R.string.deck_count_badge, summary.count),
        sizeBytes = summary.totalSizeBytes,
        onClick = onClick,
        modifier = modifier,
    )
}

@Composable
fun VideosDeckCard(
    summary: VideosHomeSummary,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val hasVideos = !summary.hasAccess || summary.count > 0
    val subtitle = if (summary.hasAccess) {
        stringResource(R.string.deck_videos_subtitle_active)
    } else {
        stringResource(R.string.deck_videos_subtitle_no_access)
    }
    val badgeText = if (summary.hasAccess && summary.count > 0) {
        stringResource(R.string.deck_videos_badge, summary.count)
    } else {
        stringResource(R.string.deck_videos_title)
    }
    BaseDeckCard(
        title = stringResource(R.string.deck_videos_title),
        subtitle = subtitle,
        icon = Icons.Rounded.VideoLibrary,
        hasItems = hasVideos,
        isSmartHero = false,
        isTtlHighlight = false,
        badgeText = if (summary.hasAccess) badgeText else "Открыть",
        sizeBytes = if (summary.hasAccess) summary.totalSizeBytes else null,
        enabled = true,
        onClick = onClick,
        modifier = modifier,
    )
}

@Composable
fun DuplicatesDeckCard(
    summary: DuplicatesSummary,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val hasItems = summary.seriesCount > 0
    val seriesLabel = stringResource(
        R.string.duplicates_series_badge,
        summary.seriesCount,
        russianPlural(summary.seriesCount, "серия", "серии", "серий"),
    )
    val subtitle = if (hasItems) {
        stringResource(
            R.string.deck_duplicates_subtitle_active,
            summary.extraPhotoCount,
            russianPlural(summary.extraPhotoCount, "лишний", "лишних", "лишних"),
        )
    } else {
        stringResource(R.string.deck_duplicates_subtitle_idle)
    }

    BaseDeckCard(
        title = stringResource(R.string.deck_duplicates_title),
        subtitle = subtitle,
        icon = Icons.Rounded.BurstMode,
        hasItems = hasItems,
        isSmartHero = false,
        isTtlHighlight = false,
        badgeText = seriesLabel,
        sizeBytes = summary.reclaimableBytes,
        onClick = onClick,
        modifier = modifier,
    )
}

@Composable
private fun BaseDeckCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    hasItems: Boolean,
    isSmartHero: Boolean,
    isTtlHighlight: Boolean,
    badgeText: String,
    sizeBytes: Long?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = hasItems,
) {
    val cardContainerColor = when {
        isSmartHero -> MaterialTheme.colorScheme.primaryContainer
        isTtlHighlight -> MaterialTheme.colorScheme.tertiaryContainer
        else -> MaterialTheme.colorScheme.surfaceContainerLow
    }
    val cardContentColor = when {
        isSmartHero -> MaterialTheme.colorScheme.onPrimaryContainer
        isTtlHighlight -> MaterialTheme.colorScheme.onTertiaryContainer
        else -> MaterialTheme.colorScheme.onSurface
    }
    val subtitleColor = when {
        isSmartHero -> MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
        isTtlHighlight -> MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.85f)
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    val iconContainerColor = when {
        isSmartHero -> MaterialTheme.colorScheme.primary
        isTtlHighlight -> MaterialTheme.colorScheme.tertiary
        hasItems -> MaterialTheme.colorScheme.primaryContainer
        else -> MaterialTheme.colorScheme.surfaceContainerHighest
    }
    val iconTintColor = when {
        isSmartHero -> MaterialTheme.colorScheme.onPrimary
        isTtlHighlight -> MaterialTheme.colorScheme.onTertiary
        hasItems -> MaterialTheme.colorScheme.onPrimaryContainer
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    ElevatedCard(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 72.dp),
        colors = CardDefaults.elevatedCardColors(
            containerColor = cardContainerColor,
            contentColor = cardContentColor,
            disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            disabledContentColor = MaterialTheme.colorScheme.onSurface,
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                color = iconContainerColor,
                contentColor = iconTintColor,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.size(48.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = subtitleColor,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (hasItems) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Column(
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Surface(
                            color = when {
                                isSmartHero -> MaterialTheme.colorScheme.primary
                                isTtlHighlight -> MaterialTheme.colorScheme.tertiary
                                else -> MaterialTheme.colorScheme.primaryContainer
                            },
                            contentColor = when {
                                isSmartHero -> MaterialTheme.colorScheme.onPrimary
                                isTtlHighlight -> MaterialTheme.colorScheme.onTertiary
                                else -> MaterialTheme.colorScheme.onPrimaryContainer
                            },
                            shape = MaterialTheme.shapes.small,
                        ) {
                            Text(
                                text = badgeText,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                        }
                        if (sizeBytes != null) {
                            Text(
                                text = stringResource(
                                    R.string.deck_size_estimate,
                                    FileSizeFormatter.format(sizeBytes),
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = subtitleColor,
                            )
                        }
                    }

                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = null,
                        tint = subtitleColor,
                    )
                }
            } else {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    shape = MaterialTheme.shapes.small,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircleOutline,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = stringResource(R.string.deck_all_clean),
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                }
            }
        }
    }
}

private fun formatDaysGenitive(days: Int): String {
    val absDays = kotlin.math.abs(days)
    val unit = if (absDays % 100 in 11..14 || absDays % 10 != 1) "дней" else "дня"
    return "$days $unit"
}

private fun russianPlural(count: Int, one: String, few: String, many: String): String {
    val absCount = kotlin.math.abs(count)
    val mod100 = absCount % 100
    val mod10 = absCount % 10
    return when {
        mod100 in 11..14 -> many
        mod10 == 1 -> one
        mod10 in 2..4 -> few
        else -> many
    }
}

private data class DeckPresentation(
    val titleRes: Int,
    val subtitleRes: Int,
    val icon: ImageVector,
)

private fun deckPresentation(deckType: DeckType): DeckPresentation {
    return when (deckType) {
        DeckType.SMART_FEED -> DeckPresentation(
            titleRes = R.string.deck_smart_feed_title,
            subtitleRes = R.string.deck_smart_feed_subtitle,
            icon = Icons.Rounded.AutoAwesome,
        )
        DeckType.RECENT_WEEK -> DeckPresentation(
            titleRes = R.string.deck_recent_week_title,
            subtitleRes = R.string.deck_recent_week_subtitle,
            icon = Icons.Rounded.DateRange,
        )
        DeckType.STUDY_TEXT -> DeckPresentation(
            titleRes = R.string.deck_study_text_title,
            subtitleRes = R.string.deck_study_text_subtitle,
            icon = Icons.Rounded.Description,
        )
        DeckType.EXPIRED_TTL -> DeckPresentation(
            titleRes = R.string.deck_expired_ttl_title,
            subtitleRes = R.string.deck_expired_ttl_subtitle,
            icon = Icons.Rounded.Schedule,
        )
        DeckType.SCREENSHOTS -> DeckPresentation(
            titleRes = R.string.deck_screenshots_title,
            subtitleRes = R.string.deck_screenshots_subtitle,
            icon = Icons.Rounded.Screenshot,
        )
        DeckType.MESSENGERS -> DeckPresentation(
            titleRes = R.string.deck_messengers_title,
            subtitleRes = R.string.deck_messengers_subtitle,
            icon = Icons.Rounded.Forum,
        )
        DeckType.CAMERA_OLD -> DeckPresentation(
            titleRes = R.string.deck_camera_old_title,
            subtitleRes = R.string.deck_camera_old_subtitle,
            icon = Icons.Rounded.PhotoCamera,
        )
    }
}
