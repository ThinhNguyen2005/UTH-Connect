package com.giathinh.uthconnect.presentation.eventdetail

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.progressSemantics
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import coil3.compose.AsyncImage
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.component.BadgeTone
import com.giathinh.uthconnect.core.designsystem.component.UthBrandTopBar
import com.giathinh.uthconnect.core.designsystem.component.UthInlineProgress
import com.giathinh.uthconnect.core.designsystem.component.UthSkeletonBlock
import com.giathinh.uthconnect.core.designsystem.component.UthStatusBadge
import com.giathinh.uthconnect.core.designsystem.component.rememberUthSkeletonProgress
import com.giathinh.uthconnect.core.designsystem.theme.UthDimens
import com.giathinh.uthconnect.domain.model.Event
import com.giathinh.uthconnect.domain.model.EventStatus
import com.giathinh.uthconnect.domain.model.checkInClosesAt
import com.giathinh.uthconnect.domain.model.checkInOpensAt
import com.giathinh.uthconnect.domain.model.effectiveStatus
import com.giathinh.uthconnect.domain.model.registrationEndsAt
import com.giathinh.uthconnect.presentation.common.messageText
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val detailDateFormatter = DateTimeFormatter.ofPattern("HH:mm · dd/MM/yyyy")
    .withZone(ZoneId.of("Asia/Ho_Chi_Minh"))

/**
 * Bài viết chi tiết một sự kiện: ảnh bìa, thông tin tổ chức, mô tả đầy đủ và nút tham gia.
 * Không có bình luận — sinh viên chỉ đọc và đăng ký.
 */
@Composable
fun EventDetailScreen(
    state: EventDetailUiState,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onRegister: () -> Unit,
    onCancelRegistration: () -> Unit,
    modifier: Modifier = Modifier,
    onFindRide: (String, Long) -> Unit = { _, _ -> },
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(0),
        topBar = {
            UthBrandTopBar(
                title = stringResource(R.string.event_details),
                onNavigateBack = onBack,
            )
        },
    ) { innerPadding ->
        val event = state.event
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            when {
                state.loading && event == null -> EventDetailSkeleton()

                event == null -> Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .navigationBarsPadding()
                        .padding(UthDimens.Spacing.Xl),
                    verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Md),
                ) {
                    Text(
                        text = state.errorCode?.messageText(state.error)
                            ?: state.error
                            ?: stringResource(R.string.event_detail_load_failed),
                        color = MaterialTheme.colorScheme.error,
                    )
                    OutlinedButton(onClick = onRetry) { Text(stringResource(R.string.event_detail_retry)) }
                }

                else -> {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(bottom = UthDimens.Spacing.Xl),
                    ) {
                        item { EventBanner(event) }
                        item { EventArticleBody(event) }
                        event.rideCampus()?.let { campus ->
                            item {
                                OutlinedButton(
                                    onClick = { onFindRide(campus.name, event.startAt) },
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = UthDimens.Spacing.Xl),
                                ) { Text(stringResource(R.string.ride_event)) }
                            }
                        }
                    }
                    state.errorCode?.messageText(state.error)?.let { message ->
                        Text(
                            text = message,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(horizontal = UthDimens.Spacing.Xl),
                        )
                    }
                    JoinBar(
                        event = event,
                        registered = state.registered,
                        submitting = state.submitting,
                        onRegister = onRegister,
                        onCancelRegistration = onCancelRegistration,
                    )
                }
            }
        }
    }
}

@Composable
private fun EventDetailSkeleton() {
    val progress = rememberUthSkeletonProgress()
    Column(Modifier.fillMaxWidth().progressSemantics()) {
        UthSkeletonBlock(progress, Modifier.fillMaxWidth().height(UthDimens.Size.EventDetailCover))
        Column(
            modifier = Modifier.padding(horizontal = UthDimens.Spacing.Xl, vertical = UthDimens.Spacing.Lg),
            verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Md),
        ) {
            UthSkeletonBlock(
                progress,
                Modifier.fillMaxWidth(UthDimens.Layout.HomeSkeletonTitleFraction).height(UthDimens.Spacing.Md),
            )
            UthSkeletonBlock(progress, Modifier.fillMaxWidth().height(UthDimens.Spacing.Xl))
            UthSkeletonBlock(progress, Modifier.fillMaxWidth().height(UthDimens.Size.ButtonHeight))
        }
    }
}

@Composable
private fun EventBanner(event: Event) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(UthDimens.Size.EventDetailCover)
            .background(
                Brush.linearGradient(
                    listOf(
                        MaterialTheme.colorScheme.primary,
                        MaterialTheme.colorScheme.primaryContainer,
                    ),
                ),
            ),
    ) {
        if (!event.coverUrl.isNullOrBlank()) {
            AsyncImage(
                model = event.coverUrl,
                contentDescription = event.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
private fun EventArticleBody(event: Event) {
    Column(
        modifier = Modifier.padding(horizontal = UthDimens.Spacing.Xl, vertical = UthDimens.Spacing.Lg),
        verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Md),
    ) {
        val displayStatus = event.effectiveStatus()
        Row(horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm)) {
            UthStatusBadge(text = statusLabel(displayStatus), tone = statusTone(displayStatus))
            if (event.points > 0) {
                UthStatusBadge(
                    text = stringResource(R.string.home_event_points, event.points),
                    tone = BadgeTone.Warning,
                )
            }
            if (event.campus.isNotBlank()) {
                UthStatusBadge(text = event.campus, tone = BadgeTone.Neutral)
            }
        }
        Text(
            text = event.title,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
        )
        if (event.orgName.isNotBlank()) {
            Text(
                text = stringResource(R.string.event_organizer, event.orgName),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        EventTimeInfo(event)
        val place = listOfNotNull(
            event.location.takeIf { it.isNotBlank() },
            event.campus.takeIf { it.isNotBlank() },
        ).joinToString(" · ")
        if (place.isNotBlank()) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.Default.LocationOn,
                    contentDescription = null,
                    modifier = Modifier.size(UthDimens.Size.IconCompact),
                    tint = MaterialTheme.colorScheme.primary,
                )
                Text(text = place, style = MaterialTheme.typography.bodyMedium)
            }
        }
        Text(
            text = if (event.capacity > 0) {
                stringResource(
                    R.string.home_event_slots,
                    (event.capacity - event.registeredCount).coerceAtLeast(0),
                    event.capacity,
                )
            } else {
                stringResource(R.string.home_event_unlimited)
            },
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        HorizontalDivider()
        Text(
            text = stringResource(R.string.event_detail_about),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            text = event.description.ifBlank { stringResource(R.string.event_detail_no_description) },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun EventTimeInfo(event: Event) {
    val now = System.currentTimeMillis()
    val registrationOpen =
        event.effectiveStatus(now) == EventStatus.PUBLISHED && event.registrationEndsAt() > now
    val deadlineText = event.registrationDeadline?.let { deadline ->
        stringResource(
            R.string.event_detail_registration_until,
            detailDateFormatter.format(Instant.ofEpochMilli(deadline)),
        )
    } ?: stringResource(R.string.event_detail_registration_until_start)
    Column(verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm)) {
        TimeInfoRow(
            text = deadlineText,
            stateText = stringResource(
                if (registrationOpen) {
                    R.string.event_detail_registration_open
                } else {
                    R.string.event_detail_registration_closed
                },
            ),
            stateColor = if (registrationOpen) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.error
            },
        )
        TimeInfoRow(
            text = stringResource(
                R.string.event_detail_time_start,
                detailDateFormatter.format(Instant.ofEpochMilli(event.startAt)),
            ),
        )
        TimeInfoRow(
            text = stringResource(
                R.string.event_detail_checkin_window,
                detailDateFormatter.format(Instant.ofEpochMilli(event.checkInOpensAt())),
                detailDateFormatter.format(Instant.ofEpochMilli(event.checkInClosesAt())),
            ),
        )
    }
}

@Composable
private fun TimeInfoRow(
    text: String,
    stateText: String? = null,
    stateColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.Default.DateRange,
            contentDescription = null,
            modifier = Modifier.size(UthDimens.Size.IconCompact),
            tint = MaterialTheme.colorScheme.primary,
        )
        Column {
            Text(text = text, style = MaterialTheme.typography.bodyMedium)
            if (stateText != null) {
                Text(
                    text = stateText,
                    style = MaterialTheme.typography.labelSmall,
                    color = stateColor,
                )
            }
        }
    }
}

@Composable
private fun JoinBar(
    event: Event,
    registered: Boolean,
    submitting: Boolean,
    onRegister: () -> Unit,
    onCancelRegistration: () -> Unit,
) {
    val now = System.currentTimeMillis()
    val closed =
        event.effectiveStatus(now) != EventStatus.PUBLISHED || event.registrationEndsAt() <= now
    val full = event.capacity > 0 && event.registeredCount >= event.capacity
    Surface(shadowElevation = UthDimens.Elevation.BottomBar) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(UthDimens.Spacing.Lg),
        ) {
            when {
                registered -> OutlinedButton(
                    onClick = onCancelRegistration,
                    enabled = !submitting,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    if (submitting) UthInlineProgress(Modifier.padding(end = UthDimens.Spacing.Sm))
                    Text(stringResource(R.string.event_detail_cancel_registration))
                }

                closed -> Button(
                    onClick = {},
                    enabled = false,
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(stringResource(R.string.event_detail_closed)) }

                full -> Button(
                    onClick = {},
                    enabled = false,
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(stringResource(R.string.event_detail_full)) }

                else -> Button(
                    onClick = onRegister,
                    enabled = !submitting,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    if (submitting) UthInlineProgress(Modifier.padding(end = UthDimens.Spacing.Sm))
                    Text(stringResource(R.string.event_detail_join))
                }
            }
        }
    }
}

@Composable
private fun statusLabel(status: EventStatus): String = when (status) {
    EventStatus.DRAFT -> stringResource(R.string.events_status_draft)
    EventStatus.HAPPENING -> stringResource(R.string.home_event_happening)
    EventStatus.COMPLETED -> stringResource(R.string.events_status_completed)
    EventStatus.CANCELLED -> stringResource(R.string.events_status_cancelled)
    EventStatus.PUBLISHED -> stringResource(R.string.home_event_upcoming)
}

private fun statusTone(status: EventStatus): BadgeTone = when (status) {
    EventStatus.HAPPENING, EventStatus.CANCELLED -> BadgeTone.Danger
    EventStatus.PUBLISHED -> BadgeTone.Info
    else -> BadgeTone.Neutral
}
