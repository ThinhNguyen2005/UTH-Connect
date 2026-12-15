package com.giathinh.uthconnect.presentation.schedule

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.progressSemantics
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.component.BadgeTone
import com.giathinh.uthconnect.core.designsystem.component.UthBrandTopBar
import com.giathinh.uthconnect.core.designsystem.component.UthEmptyState
import com.giathinh.uthconnect.core.designsystem.component.UthPillTab
import com.giathinh.uthconnect.core.designsystem.component.UthSkeletonBlock
import com.giathinh.uthconnect.core.designsystem.component.UthSkeletonText
import com.giathinh.uthconnect.core.designsystem.component.UthStatusBadge
import com.giathinh.uthconnect.core.designsystem.component.rememberUthSkeletonProgress
import com.giathinh.uthconnect.core.designsystem.component.uthCardShadow
import com.giathinh.uthconnect.core.designsystem.theme.LocalUthBottomBarPadding
import com.giathinh.uthconnect.core.designsystem.theme.UthDimens
import com.giathinh.uthconnect.core.designsystem.theme.UthPreview
import com.giathinh.uthconnect.core.designsystem.theme.UthTheme
import com.giathinh.uthconnect.core.designsystem.theme.tabularFigures
import com.giathinh.uthconnect.domain.model.EventCategory
import com.giathinh.uthconnect.domain.model.EventStatus
import com.giathinh.uthconnect.domain.model.Ticket
import com.giathinh.uthconnect.domain.model.TicketStatus
import com.giathinh.uthconnect.presentation.common.messageText
import com.giathinh.uthconnect.presentation.tickets.TicketQrScreen
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

/**
 * Tab "Thời khoá biểu": header thương hiệu gradient + lịch tuần vuốt ngang + danh sách
 * sự kiện trong ngày, nhóm theo ca.
 *
 * Toàn bộ màu/kích thước/bo góc lấy từ design token (`Color.kt`, `Dimens.kt`, `Theme.kt`),
 * trạng thái diễn đạt bằng [UthStatusBadge] nên màu không phải tín hiệu duy nhất
 * (`docs/UI-UX.md`). Gradient header dùng `headerGradientStart → headerGradientEnd` với
 * chữ `headerOnGradient` — cặp đã đo AAA ở cả hai scheme, xem [UthTheme.extendedColors].
 */
@Composable
fun ScheduleScreen(
    uiState: ScheduleUiState,
    onAction: (ScheduleAction) -> Unit,
    modifier: Modifier = Modifier,
    onOpenEventDetail: (String) -> Unit = {},
    onBack: (() -> Unit)? = null,
) {
    val selectedTicket = uiState.selectedEvent?.toTicket(uiState.studentId.orEmpty())
    val bottomBarPadding = LocalUthBottomBarPadding.current

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        UthBrandTopBar(
            title = stringResource(R.string.timetable_title),
            onNavigateBack = onBack ?: {},
            trailingAction = {
                Surface(
                    onClick = { onAction(ScheduleAction.JumpToToday) },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .height(UthDimens.Size.PillTabHeight),
                    shape = UthDimens.Radius.PillShape,
                    color = MaterialTheme.colorScheme.onPrimary.copy(alpha = UthDimens.Opacity.HeaderActionFill),
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = UthDimens.Spacing.Md),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = stringResource(R.string.timetable_jump_today),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            },
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(top = UthDimens.Spacing.Sm, bottom = UthDimens.Spacing.Xxl + bottomBarPadding),
        ) {
            WeekPicker(uiState, onAction)
            ScheduleCategoryPills(
                selectedCategory = uiState.selectedCategory,
                onSelect = { onAction(ScheduleAction.FilterCategory(it)) },
                modifier = Modifier.padding(vertical = UthDimens.Spacing.Sm),
            )
            ScheduleEventList(uiState, onAction, onOpenEventDetail)
        }
    }

    selectedTicket?.let { ticket ->
        Dialog(
            onDismissRequest = { onAction(ScheduleAction.CloseTicket) },
            properties = DialogProperties(
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false,
            ),
        ) {
            TicketQrScreen(
                ticket = ticket,
                studentName = uiState.studentName,
                secondsRemaining = 60,
                qrToken = uiState.ticketQrToken,
                qrError = if (uiState.ticketQrFailed) stringResource(R.string.tickets_qr_issue_failed) else null,
                onBack = { onAction(ScheduleAction.CloseTicket) },
                onCopy = {},
                onOpenEventDetail = { eventId ->
                    onAction(ScheduleAction.CloseTicket)
                    onOpenEventDetail(eventId)
                },
            )
        }
    }
}

@Composable
private fun ScheduleEventList(
    state: ScheduleUiState,
    onAction: (ScheduleAction) -> Unit,
    onOpenEventDetail: (String) -> Unit,
) {
    val events = state.filteredEvents
    val retry = { onAction(ScheduleAction.RetrySchedule) }
    Column(
        modifier = Modifier.padding(horizontal = UthDimens.Spacing.Lg),
        verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Md),
    ) {
        state.registrationErrorCode?.let { errorCode ->
            Text(errorCode.messageText(state.registrationError), color = MaterialTheme.colorScheme.error)
        }
        if (state.eventsLoadFailed || state.registrationsLoadFailed) {
            val failureTitle = if (state.eventsLoadFailed) {
                R.string.schedule_events_load_failed
            } else {
                R.string.schedule_registrations_load_failed
            }
            UthEmptyState(
                title = stringResource(failureTitle),
                body = stringResource(R.string.schedule_load_retry_body),
                actionLabel = stringResource(R.string.common_retry),
                onAction = retry,
            )
        }
        when {
            state.isEventsLoading && state.events.isEmpty() -> ScheduleCardsSkeleton()

            events.isEmpty() && !state.eventsLoadFailed -> ScheduleEmpty(state, onAction)

            else -> {
                val groups = events.sortedBy { it.startAt }.groupBy { event ->
                    if (event.startAt.toLocalDate() < state.selectedDate) SchedulePeriod.MORNING else event.session
                }
                groups.forEach { (period, items) ->
                    SessionHeader(stringResource(period.eventLabel()))
                    items.forEach { event ->
                        CampusEventCard(
                            event = event,
                            now = state.now,
                            registrationStatusAvailable = state.registrationStatusAvailable,
                            onAction = onAction,
                            onOpenDetails = { onOpenEventDetail(event.id) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ScheduleEmpty(state: ScheduleUiState, onAction: (ScheduleAction) -> Unit) {
    val categoryEmpty = state.eventsForDate.isNotEmpty()
    val hint = if (categoryEmpty) R.string.schedule_clear_category_hint else R.string.schedule_empty_date_hint
    UthEmptyState(
        title = stringResource(if (categoryEmpty) R.string.schedule_category_empty else R.string.no_events_for_date),
        body = stringResource(hint),
        icon = Icons.Filled.DateRange,
        actionLabel = if (categoryEmpty) stringResource(R.string.notification_clear_filter) else null,
        actionIcon = Icons.Filled.Close,
        onAction = if (categoryEmpty) ({ onAction(ScheduleAction.FilterCategory(null)) }) else null,
    )
}

private fun SchedulePeriod.eventLabel(): Int = when (this) {
    SchedulePeriod.MORNING -> R.string.event_session_morning
    SchedulePeriod.AFTERNOON -> R.string.event_session_afternoon
    SchedulePeriod.EVENING -> R.string.event_session_evening
    SchedulePeriod.ALL -> R.string.schedule_session_default
}

@Composable
private fun ScheduleCategoryPills(
    selectedCategory: EventCategory?,
    onSelect: (EventCategory?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val categories: List<EventCategory?> = listOf(null) + EventCategory.entries
    LazyRow(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = UthDimens.Spacing.Lg),
        horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
    ) {
        items(items = categories, key = { it?.name ?: "all" }) { category ->
            val labelRes = when (category) {
                null -> R.string.schedule_category_all_label
                EventCategory.WORKSHOP -> R.string.schedule_category_workshops
                EventCategory.CULTURE_SPORTS -> R.string.schedule_category_culture
                EventCategory.CAREER -> R.string.schedule_category_career
                EventCategory.OTHER -> R.string.schedule_category_other
            }
            UthPillTab(
                label = stringResource(labelRes),
                selected = selectedCategory == category,
                onClick = { onSelect(category) },
            )
        }
    }
}

/**
 * Lịch tuần: ô đang chọn = `primary`/`onPrimary`, ô thường = `surfaceSubtle` + viền
 * `outlineVariant`; mỗi ô cao tối thiểu [UthDimens.Size.MinTouchTarget] vì vuốt/tap lịch
 * là thao tác chính của màn này.
 */
@Composable
private fun WeekPicker(
    state: ScheduleUiState,
    onAction: (ScheduleAction) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val ext = UthTheme.extendedColors
    val baseEpochDay = rememberSaveable { state.selectedDate.with(DayOfWeek.MONDAY).toEpochDay() }
    val baseMonday = LocalDate.ofEpochDay(baseEpochDay)
    val basePage = 1000
    val pageCount = 2000

    val selectedMonday = state.selectedDate.with(DayOfWeek.MONDAY)
    val initialWeekOffset = ChronoUnit.WEEKS.between(baseMonday, selectedMonday).toInt()
    val pagerState = rememberPagerState(
        initialPage = basePage + initialWeekOffset,
        pageCount = { pageCount },
    )

    // Khi người dùng vuốt sang trái/phải, đồng bộ ngày chọn sang tuần mới
    LaunchedEffect(pagerState.settledPage) {
        val pageMonday = baseMonday.plusWeeks((pagerState.settledPage - basePage).toLong())
        val pageSunday = pageMonday.plusDays(6)
        if (state.selectedDate.isBefore(pageMonday) || state.selectedDate.isAfter(pageSunday)) {
            val currentDayOfWeek = state.selectedDate.dayOfWeek
            val targetDate = pageMonday.with(currentDayOfWeek)
            onAction(ScheduleAction.SelectDate(targetDate))
        }
    }

    // Khi state.selectedDate thay đổi (ví dụ bấm HÔM NAY), cuộn pager đến đúng tuần
    LaunchedEffect(state.selectedDate) {
        val curMonday = state.selectedDate.with(DayOfWeek.MONDAY)
        val expectedOffset = ChronoUnit.WEEKS.between(baseMonday, curMonday).toInt()
        val targetPage = (basePage + expectedOffset).coerceIn(0, pageCount - 1)
        if (pagerState.currentPage != targetPage) {
            pagerState.scrollToPage(targetPage)
        }
    }

    WeekControls(
        selectedMonday = selectedMonday,
        onPrevious = { onAction(ScheduleAction.SelectDate(state.selectedDate.minusWeeks(1))) },
        onNext = { onAction(ScheduleAction.SelectDate(state.selectedDate.plusWeeks(1))) },
        canGoPrevious = initialWeekOffset > -basePage,
        canGoNext = initialWeekOffset < pageCount - basePage - 1,
    )
    val stripShape = MaterialTheme.shapes.medium
    Surface(
        modifier = Modifier
            .padding(horizontal = UthDimens.Spacing.Lg)
            .uthCardShadow(stripShape),
        shape = stripShape,
        color = colors.surface,
    ) {
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxWidth(),
        ) { page ->
            val weekMonday = baseMonday.plusWeeks((page - basePage).toLong())
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = UthDimens.Spacing.Sm, vertical = UthDimens.Spacing.Sm),
                horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xs),
            ) {
                repeat(7) { offset ->
                    val day = weekMonday.plusDays(offset.toLong())
                    val selected = day == state.selectedDate
                    val hasEvent = state.events.any { it.takesPlaceOn(day) }

                    Surface(
                        selected = selected,
                        onClick = { onAction(ScheduleAction.SelectDate(day)) },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = UthDimens.Size.MinTouchTarget),
                        shape = MaterialTheme.shapes.small,
                        color = if (selected) ext.brandVibrant else Color.Transparent,
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = UthDimens.Spacing.Sm),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xxs),
                        ) {
                            Text(
                                text = dayOfWeekLabel(day.dayOfWeek),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = if (selected) ext.brandInk else ext.textSecondary,
                                maxLines = 1,
                            )
                            Text(
                                text = day.format(DateTimeFormatter.ofPattern("dd/MM")),
                                style = MaterialTheme.typography.tabularFigures,
                                fontWeight = FontWeight.Bold,
                                color = if (selected) ext.brandInk else colors.onSurface,
                                maxLines = 1,
                            )
                            // Chấm "ngày này có lịch": chỉ là gợi ý, ngày đã là nhãn đọc được.
                            Box(
                                modifier = Modifier
                                    .size(UthDimens.Size.IndicatorDot)
                                    .background(
                                        when {
                                            selected && hasEvent -> ext.brandInk
                                            hasEvent -> ext.brandVibrant
                                            else -> Color.Transparent
                                        },
                                        CircleShape,
                                    ),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WeekControls(
    selectedMonday: LocalDate,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    canGoPrevious: Boolean,
    canGoNext: Boolean,
) {
    val date = DateTimeFormatter.ofPattern("dd/MM")
    val lastDay = selectedMonday.plusDays(6)
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = UthDimens.Spacing.Sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onPrevious, enabled = canGoPrevious) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, stringResource(R.string.timetable_previous_week))
        }
        Text(
            text = stringResource(
                R.string.timetable_time_range,
                selectedMonday.format(date),
                lastDay.format(DateTimeFormatter.ofPattern("dd/MM/yyyy")),
            ),
            modifier = Modifier.weight(1f),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            style = MaterialTheme.typography.labelLarge,
        )
        IconButton(onClick = onNext, enabled = canGoNext) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, stringResource(R.string.timetable_next_week))
        }
    }
}

/** Nhãn ca (Sáng/Chiều/Tối): chữ `onPrimary` trên nền `primary` + kẻ ngang `outlineVariant`. */
@Composable
private fun SessionHeader(name: String) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = UthDimens.Spacing.Md, bottom = UthDimens.Spacing.Xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
    ) {
        Surface(
            color = colors.primary,
            contentColor = colors.onPrimary,
            shape = MaterialTheme.shapes.extraSmall,
        ) {
            Text(
                text = name.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.padding(horizontal = UthDimens.Spacing.Sm, vertical = UthDimens.Spacing.Xxs),
            )
        }
        HorizontalDivider(
            modifier = Modifier.weight(1f),
            color = colors.outlineVariant,
            thickness = UthDimens.Size.Stroke,
        )
    }
}

/**
 * Thẻ sự kiện: dải màu trái + khối nội dung cân bằng chiều cao hàng qua
 * [IntrinsicSize.Min] nên hai nhãn dài không làm thẻ lệch đáy (idiom giống thẻ vé ở
 * `TicketsScreen`). Trạng thái dùng [UthStatusBadge] — nền/chữ đã đo tương phản theo tone,
 * không tự phối tay.
 */
@Composable
private fun ScheduleCardsSkeleton() {
    val progress = rememberUthSkeletonProgress()
    val typography = MaterialTheme.typography
    Column(
        modifier = Modifier.fillMaxWidth().progressSemantics(),
        verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Md),
    ) {
        UthSkeletonText(progress, typography.labelLarge, Modifier.fillMaxWidth(0.35f))
        repeat(UthDimens.Layout.HomeSkeletonRowCount) {
            Surface(shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.height(IntrinsicSize.Min)) {
                    UthSkeletonBlock(
                        progress,
                        Modifier.padding(vertical = UthDimens.Spacing.Md)
                            .width(UthDimens.Size.TimelineStripe).fillMaxHeight(),
                    )
                    Column(
                        modifier = Modifier.weight(1f).padding(UthDimens.Spacing.Lg),
                        verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Md),
                    ) {
                        UthSkeletonText(progress, typography.labelLarge, Modifier.fillMaxWidth(0.65f))
                        UthSkeletonText(progress, typography.titleMedium, Modifier.fillMaxWidth(), lines = 2)
                        UthSkeletonText(progress, typography.bodySmall, Modifier.fillMaxWidth(0.75f))
                    }
                }
            }
        }
    }
}

@Composable
private fun CampusEventCard(
    event: ScheduleEvent,
    now: LocalDateTime,
    registrationStatusAvailable: Boolean,
    onAction: (ScheduleAction) -> Unit,
    onOpenDetails: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val ext = UthTheme.extendedColors

    val status = event.statusAt(now)
    val isCancelled = status == EventStatus.CANCELLED
    val isEnded = status == EventStatus.COMPLETED
    val isInactive = isCancelled || isEnded
    val isOngoing = status == EventStatus.HAPPENING
    val isRegistered = event.registration != EventRegistration.NOT_REGISTERED
    val isPrimaryAccent = isRegistered || event.accent == EventAccent.PRIMARY
    val isWarningAccent = event.accent == EventAccent.WARNING

    val stripeColor = when {
        isInactive -> colors.outlineVariant
        isOngoing -> ext.success
        isWarningAccent -> ext.warning
        else -> ext.brandVibrant
    }

    val cardShape = MaterialTheme.shapes.medium
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (isInactive) Modifier else Modifier.uthCardShadow(cardShape)),
        shape = cardShape,
        color = if (isInactive) colors.surfaceVariant else colors.surface,
        shadowElevation = UthDimens.Elevation.None,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min),
        ) {
            Box(
                Modifier
                    .padding(vertical = UthDimens.Spacing.Md)
                    .width(UthDimens.Size.TimelineStripe)
                    .fillMaxHeight()
                    .clip(UthDimens.Radius.SmShape)
                    .background(stripeColor),
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(UthDimens.Spacing.Lg),
                verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Md),
            ) {
                // Hàng trên: khung giờ tabular + 1 badge trạng thái gọn gàng
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(
                            R.string.timetable_time_range,
                            event.startAt.format(eventTimeFormatter(event)),
                            event.endAt.format(eventTimeFormatter(event)),
                        ),
                        style = MaterialTheme.typography.tabularFigures,
                        fontWeight = FontWeight.Bold,
                        color = if (isInactive) colors.onSurfaceVariant else colors.primary,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Spacer(Modifier.width(UthDimens.Spacing.Sm))

                    when {
                        isCancelled -> UthStatusBadge(
                            text = stringResource(R.string.tickets_status_cancelled),
                            tone = BadgeTone.Neutral,
                        )

                        isEnded -> UthStatusBadge(
                            text = stringResource(R.string.event_ended),
                            tone = BadgeTone.Neutral,
                        )

                        isOngoing -> UthStatusBadge(
                            text = stringResource(R.string.event_ongoing),
                            tone = BadgeTone.Success,
                        )

                        isPrimaryAccent -> UthStatusBadge(
                            text = stringResource(R.string.event_upcoming),
                            tone = BadgeTone.Info,
                        )

                        else -> UthStatusBadge(
                            text = stringResource(R.string.event_upcoming),
                            tone = BadgeTone.Warning,
                        )
                    }
                }

                // Tiêu đề & đơn vị tổ chức
                Column(verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xs)) {
                    Text(
                        text = event.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (isInactive) colors.onSurfaceVariant else colors.onSurface,
                    )
                    Text(
                        text = stringResource(R.string.event_organizer, event.organizer),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isInactive) colors.onSurfaceVariant else ext.textSecondary,
                    )
                }

                HorizontalDivider(color = colors.outlineVariant, thickness = UthDimens.Size.Stroke)

                // Địa điểm & điểm rèn luyện
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        modifier = Modifier.weight(1f, fill = false),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.LocationOn,
                            contentDescription = null,
                            tint = if (isInactive) colors.onSurfaceVariant else colors.primary,
                            modifier = Modifier.size(UthDimens.Size.IconCompact),
                        )
                        Spacer(Modifier.width(UthDimens.Spacing.Xs))
                        Text(
                            text = listOf(event.campus, event.location).filter(String::isNotBlank).joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = colors.onSurfaceVariant,
                        )
                    }

                    val displayPoints = event.trainingPoints
                    if (displayPoints.isNotBlank()) {
                        UthStatusBadge(
                            text = displayPoints,
                            tone = if (isInactive) {
                                BadgeTone.Neutral
                            } else if (isWarningAccent && !isRegistered) {
                                BadgeTone.Warning
                            } else {
                                BadgeTone.Info
                            },
                            icon = null,
                        )
                    }
                }

                if (!isInactive) {
                    EventRegistrationMetadata(event)
                }
                ScheduleCardActions(event, now, registrationStatusAvailable, onAction, onOpenDetails)
            }
        }
    }
}

@Composable
private fun EventRegistrationMetadata(event: ScheduleEvent) {
    val colors = MaterialTheme.colorScheme
    Text(
        text = stringResource(
            R.string.schedule_registration_deadline,
            event.registrationEndsAt.format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")),
        ),
        style = MaterialTheme.typography.bodySmall,
        color = colors.onSurfaceVariant,
    )
    event.remainingSeats?.let { seats ->
        Text(stringResource(R.string.schedule_remaining_seats, seats), style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun ScheduleCardActions(
    event: ScheduleEvent,
    now: LocalDateTime,
    registrationStatusAvailable: Boolean,
    onAction: (ScheduleAction) -> Unit,
    onOpenDetails: () -> Unit,
) {
    val status = event.statusAt(now)
    val label = when {
        event.registration == EventRegistration.CHECKED_IN -> R.string.event_checked_in
        event.registration == EventRegistration.REGISTERED -> R.string.event_registered
        !registrationStatusAvailable -> null
        status != EventStatus.PUBLISHED || now >= event.registrationEndsAt -> R.string.event_registration_closed
        event.remainingSeats == 0 -> R.string.schedule_event_full
        else -> R.string.event_not_registered
    }
    if (label != null) {
        val icon = when (event.registration) {
            EventRegistration.CHECKED_IN -> Icons.Filled.Check
            EventRegistration.REGISTERED -> Icons.Filled.CheckCircle
            EventRegistration.NOT_REGISTERED -> Icons.Filled.DateRange
        }
        RegistrationHint(icon, stringResource(label), MaterialTheme.colorScheme.onSurfaceVariant)
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm)) {
        EventDetailsButton(onClick = onOpenDetails)
        if (event.canOpenTicketAt(now)) {
            Button(
                onClick = { onAction(ScheduleAction.OpenTicket(event.id)) },
                shape = MaterialTheme.shapes.small,
            ) {
                Text(stringResource(R.string.schedule_open_ticket))
            }
        } else if (registrationStatusAvailable && event.canRegisterAt(now)) {
            Button(
                onClick = { onAction(ScheduleAction.RegisterEvent(event.id)) },
                shape = MaterialTheme.shapes.small,
            ) {
                Text(stringResource(R.string.event_register))
            }
        }
    }
}

/** Trạng thái đăng ký ở chân thẻ: icon và chữ cùng màu `onContainer` đã đo AA. */
@Composable
private fun RegistrationHint(
    icon: ImageVector,
    label: String,
    tint: Color,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(UthDimens.Size.IconBadge),
        )
        Spacer(Modifier.width(UthDimens.Spacing.Xs))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = tint,
        )
    }
}

/** Nút "Chi tiết sự kiện": viền `outline`, chữ `primary`; icon trang trí vì nhãn đã đủ nghĩa. */
@Composable
private fun EventDetailsButton(onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    OutlinedButton(
        onClick = onClick,
        shape = MaterialTheme.shapes.small,
        border = BorderStroke(UthDimens.Size.Stroke, colors.outline),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.primary),
        contentPadding = PaddingValues(
            horizontal = UthDimens.Spacing.Md,
            vertical = UthDimens.Spacing.Xs,
        ),
    ) {
        Text(
            text = stringResource(R.string.event_details),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.width(UthDimens.Spacing.Xs))
        Icon(
            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
            contentDescription = null,
            modifier = Modifier.size(UthDimens.Size.IconBadge),
        )
    }
}

/** Tên viết tắt thứ trong tuần — lấy từ `strings.xml` để dịch sang tiếng Anh được. */
@Composable
private fun dayOfWeekLabel(day: DayOfWeek): String = when (day) {
    DayOfWeek.MONDAY -> stringResource(R.string.schedule_day_mon)
    DayOfWeek.TUESDAY -> stringResource(R.string.schedule_day_tue)
    DayOfWeek.WEDNESDAY -> stringResource(R.string.schedule_day_wed)
    DayOfWeek.THURSDAY -> stringResource(R.string.schedule_day_thu)
    DayOfWeek.FRIDAY -> stringResource(R.string.schedule_day_fri)
    DayOfWeek.SATURDAY -> stringResource(R.string.schedule_day_sat)
    DayOfWeek.SUNDAY -> stringResource(R.string.schedule_day_sun)
}

/** Creates the 24-hour time formatter used for event cards. */
private fun eventTimeFormatter(event: ScheduleEvent): DateTimeFormatter {
    val format = if (event.startAt.toLocalDate() == event.endAt.toLocalDate()) "HH:mm" else "dd/MM HH:mm"
    return DateTimeFormatter.ofPattern(format)
}

/** Renders an empty schedule in the light preview theme. */
@Preview(showBackground = true)
@Composable
private fun LightPreview() = UthPreview {
    val now = LocalDateTime.now()
    ScheduleScreen(
        uiState = ScheduleUiState(
            now = now,
            selectedDate = now.toLocalDate(),
            isLoading = false,
            isEventsLoading = false,
            isRegistrationsLoading = false,
        ),
        onAction = {},
    )
}

/** Renders an empty schedule in the dark preview theme. */
@Preview(showBackground = true)
@Composable
private fun DarkPreview() = UthPreview(darkTheme = true) {
    val now = LocalDateTime.now()
    ScheduleScreen(
        uiState = ScheduleUiState(
            now = now,
            selectedDate = now.toLocalDate(),
            isLoading = false,
            isEventsLoading = false,
            isRegistrationsLoading = false,
        ),
        onAction = {},
    )
}

/** Converts a registered schedule event into the ticket view model. */
private fun ScheduleEvent.toTicket(studentId: String): Ticket = Ticket(
    id = "ticket-$id",
    studentId = studentId,
    eventId = id,
    eventTitle = title,
    eventLocation = location.removePrefix("Địa điểm: ").removePrefix("Hội trường: "),
    eventStartsAt = "${startAt.format(DateTimeFormatter.ofPattern("dd/MM/yyyy"))} · ${startAt.format(DateTimeFormatter.ofPattern("HH:mm"))}",
    status = if (registration == EventRegistration.CHECKED_IN) TicketStatus.CHECKED_IN else TicketStatus.VALID,
    fallbackCode = "",
    organizerName = organizer,
    seatLabel = null,
)
