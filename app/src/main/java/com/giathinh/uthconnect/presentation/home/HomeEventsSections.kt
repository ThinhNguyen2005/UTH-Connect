package com.giathinh.uthconnect.presentation.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.component.BadgeTone
import com.giathinh.uthconnect.core.designsystem.component.UthCard
import com.giathinh.uthconnect.core.designsystem.component.UthEventCard
import com.giathinh.uthconnect.core.designsystem.component.UthStatusBadge
import com.giathinh.uthconnect.core.designsystem.theme.UthDimens
import com.giathinh.uthconnect.domain.model.Event
import com.giathinh.uthconnect.domain.model.EventStatus
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

internal val CAMPUS_OPTIONS = listOf(null, "Cơ sở 1", "Cơ sở 2", "Cơ sở 3")
internal val EVENT_CARD_DATE_FORMATTER: DateTimeFormatter =
    DateTimeFormatter.ofPattern("dd/MM/yyyy · HH:mm").withZone(ZoneId.of("Asia/Ho_Chi_Minh"))

/**
 * Khối hiển thị các sự kiện sắp diễn ra trên trang chủ.
 * Hỗ trợ bộ lọc cơ sở nhanh và dẫn sang màn hình Sự kiện chi tiết.
 */
@Composable
internal fun HomeEventsSection(
    events: List<Event>,
    registeredIds: Set<String>,
    selectedCampus: String?,
    onSelectCampus: (String?) -> Unit,
    onOpenEvent: (String) -> Unit,
    onOpenAllEvents: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = UthDimens.Spacing.Xl),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
            ) {
                Icon(
                    imageVector = Icons.Default.DateRange,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(UthDimens.Size.IconBadge),
                )
                Text(
                    text = stringResource(R.string.home_section_upcoming),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                )
            }
            TextButton(
                onClick = onOpenAllEvents,
                contentPadding = PaddingValues(horizontal = UthDimens.Spacing.Sm),
                modifier = Modifier.defaultMinSize(minHeight = UthDimens.Size.MinTouchTarget, minWidth = 0.dp),
            ) {
                Text(
                    text = stringResource(R.string.home_see_all),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold,
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    modifier = Modifier.size(UthDimens.Size.IconCompact),
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
        }

        // Campus Filter Chips (bộ lọc cơ sở chuẩn SQL)
        LazyRow(
            contentPadding = PaddingValues(horizontal = UthDimens.Spacing.Xl),
            horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = UthDimens.Spacing.Sm),
        ) {
            items(CAMPUS_OPTIONS, key = { it ?: "all_campus" }) { campus ->
                val isSelected = (campus == null && selectedCampus == null) || (campus == selectedCampus)
                FilterChip(
                    selected = isSelected,
                    onClick = { onSelectCampus(campus) },
                    label = {
                        Text(
                            text = when (campus) {
                                null -> stringResource(R.string.home_campus_all)
                                "Cơ sở 1" -> stringResource(R.string.home_campus_1)
                                "Cơ sở 2" -> stringResource(R.string.home_campus_2)
                                "Cơ sở 3" -> stringResource(R.string.home_campus_3)
                                else -> campus
                            },
                            style = MaterialTheme.typography.labelSmall,
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = isSelected,
                        borderColor = MaterialTheme.colorScheme.outlineVariant,
                    ),
                )
            }
        }

        if (events.isEmpty()) {
            HomeEventsEmpty(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = UthDimens.Spacing.Xl, vertical = UthDimens.Spacing.Sm),
            )
        } else {
            LazyRow(
                contentPadding = PaddingValues(horizontal = UthDimens.Spacing.Xl),
                horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Md),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = UthDimens.Spacing.Sm),
            ) {
                items(events, key = { it.id }) { event ->
                    HomeEventCard(
                        event = event,
                        isRegistered = event.id in registeredIds,
                        onOpen = { onOpenEvent(event.id) },
                        modifier = Modifier.width(280.dp),
                    )
                }
            }
        }
    }
}

/** Thẻ sự kiện nổi bật trong carousel ngang trang chủ. */
@Composable
internal fun HomeEventCard(
    event: Event,
    isRegistered: Boolean,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val eventInstant = Instant.ofEpochMilli(event.startAt)
    val zonedDateTime = eventInstant.atZone(ZoneId.of("Asia/Ho_Chi_Minh"))
    val isHappening = event.status == EventStatus.HAPPENING
    val locationDisplay = listOfNotNull(
        event.campus.takeIf { it.isNotBlank() },
        event.location.takeIf { it.isNotBlank() },
    ).joinToString(" · ")

    UthEventCard(
        title = event.title,
        orgName = event.orgName,
        dateText = EVENT_CARD_DATE_FORMATTER.format(eventInstant),
        locationText = locationDisplay,
        coverUrl = event.coverUrl,
        dayOfMonth = zonedDateTime.dayOfMonth.toString(),
        monthLabel = "T${zonedDateTime.monthValue}",
        statusText = stringResource(
            if (isHappening) R.string.home_event_happening else R.string.home_event_upcoming,
        ),
        statusTone = if (isHappening) BadgeTone.Danger else BadgeTone.Info,
        pointsText = if (event.points > 0) stringResource(R.string.home_event_points, event.points) else null,
        footer = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (isRegistered) {
                    UthStatusBadge(
                        text = stringResource(R.string.home_event_registered),
                        tone = BadgeTone.Success,
                    )
                } else {
                    val slotText = if (event.capacity > 0) {
                        val remaining = (event.capacity - event.registeredCount).coerceAtLeast(0)
                        stringResource(R.string.home_event_slots, remaining, event.capacity)
                    } else {
                        stringResource(R.string.home_event_unlimited)
                    }
                    Text(
                        text = slotText,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
        },
        onClick = onOpen,
        modifier = modifier,
    )
}

/** Trạng thái rỗng nhỏ gọn khi chưa có sự kiện theo bộ lọc. */
@Composable
internal fun HomeEventsEmpty(modifier: Modifier = Modifier) {
    UthCard(
        modifier = modifier,
        contentPadding = true,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Md),
        ) {
            Icon(
                imageVector = Icons.Default.DateRange,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(UthDimens.Size.Avatar),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.home_events_empty_title),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = stringResource(R.string.home_events_empty_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
