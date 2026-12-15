package com.giathinh.uthconnect.presentation.events

import android.net.Uri
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.progressSemantics
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import coil3.compose.AsyncImage
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.component.BadgeTone
import com.giathinh.uthconnect.core.designsystem.component.UthBrandTopBar
import com.giathinh.uthconnect.core.designsystem.component.UthEmptyState
import com.giathinh.uthconnect.core.designsystem.component.UthEventCard
import com.giathinh.uthconnect.core.designsystem.component.UthEventCardSkeleton
import com.giathinh.uthconnect.core.designsystem.component.UthFormBottomSheet
import com.giathinh.uthconnect.core.designsystem.component.UthPillTab
import com.giathinh.uthconnect.core.designsystem.component.UthPrimaryButton
import com.giathinh.uthconnect.core.designsystem.component.UthPullToRefreshBox
import com.giathinh.uthconnect.core.designsystem.component.UthSnackbarHost
import com.giathinh.uthconnect.core.designsystem.component.UthStatusBadge
import com.giathinh.uthconnect.core.designsystem.component.rememberUthSkeletonProgress
import com.giathinh.uthconnect.core.designsystem.theme.UthDimens
import com.giathinh.uthconnect.core.designsystem.theme.UthTheme
import com.giathinh.uthconnect.domain.model.Event
import com.giathinh.uthconnect.domain.model.EventCategory
import com.giathinh.uthconnect.domain.model.EventDraft
import com.giathinh.uthconnect.domain.model.EventStatus
import com.giathinh.uthconnect.domain.model.UserRole
import com.giathinh.uthconnect.presentation.common.EventCategoryPicker
import com.giathinh.uthconnect.presentation.common.messageText
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

private val eventDateFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy · HH:mm")
    .withZone(ZoneId.of("Asia/Ho_Chi_Minh"))

/** `null` = toàn bộ cơ sở; các giá trị khớp `Event.campus` do admin nhập. */
private val CAMPUS_FILTERS = listOf(null, "Cơ sở 1", "Cơ sở 2", "Cơ sở 3")

@Composable
fun EventsScreen(
    state: EventsUiState,
    onRefresh: () -> Unit,
    onSave: (String?, EventDraft) -> Unit,
    onSetStatus: (String, EventStatus) -> Unit,
    onOpenAttendance: (String) -> Unit,
    modifier: Modifier = Modifier,
    onOpenEventQr: (Event) -> Unit = {},
    onOpenDetail: (String) -> Unit = {},
    onSelectCampus: (String?) -> Unit = {},
    onNavigateBack: () -> Unit = {},
    bannerPreviewUri: Uri? = null,
    bannerError: String? = null,
    onPickBanner: () -> Unit = {},
    onRefreshSuccessShown: () -> Unit = {},
) {
    val listState = rememberLazyListState()
    val snackbars = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val updatedLabel = stringResource(R.string.common_refresh_updated)
    LaunchedEffect(state.refreshSucceeded) {
        if (state.refreshSucceeded) {
            onRefreshSuccessShown()
            scope.launch { snackbars.showSnackbar(updatedLabel) }
        }
    }
    var editor by remember { mutableStateOf<EventEditorTarget?>(null) }
    var cancelEvent by remember { mutableStateOf<Event?>(null) }
    LaunchedEffect(state.message) {
        if (state.message == "Đã lưu sự kiện") editor = null
    }
    val isOrganizer = state.role.canManageEvents
    val visibleEvents = visibleEventsFor(
        events = state.events,
        role = state.role,
        campus = state.selectedCampus,
        nowMillis = System.currentTimeMillis(),
    )
    editor?.let { target ->
        EventEditorBottomSheet(
            event = target.event,
            busy = state.busyEvent != null,
            error = state.error,
            bannerPreviewUri = bannerPreviewUri,
            bannerError = bannerError,
            onPickBanner = onPickBanner,
            onDismiss = { editor = null },
            onSave = { onSave(target.event?.id, it) },
        )
    }
    cancelEvent?.let { event ->
        AlertDialog(
            onDismissRequest = { cancelEvent = null },
            title = { Text("Hủy sự kiện?") },
            text = { Text("Người tham gia sẽ không thể đăng ký hoặc điểm danh sự kiện ${event.title}.") },
            confirmButton = {
                Button(onClick = {
                    onSetStatus(event.id, EventStatus.CANCELLED)
                    cancelEvent = null
                }) {
                    Text("Xác nhận hủy")
                }
            },
            dismissButton = { OutlinedButton(onClick = { cancelEvent = null }) { Text("Quay lại") } },
        )
    }
    Scaffold(
        modifier = modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(0),
        snackbarHost = { UthSnackbarHost(snackbars) },
        topBar = {
            UthBrandTopBar(
                title = stringResource(R.string.module_events_title),
                subtitle = stringResource(R.string.events_header_subtitle),
                onNavigateBack = onNavigateBack,
            )
        },
    ) { innerPadding ->
        val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        // Ưu tiên câu dịch theo mã server; chuỗi thô chỉ còn dùng khi mã không nhận diện được.
        val resolvedError = state.errorCode?.messageText(state.error) ?: state.error
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            EventsCampusFilterBar(
                selectedCampus = state.selectedCampus,
                onSelectCampus = onSelectCampus,
            )
            state.message?.let {
                Text(
                    text = it,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = UthDimens.Spacing.Lg),
                )
            }
            if (resolvedError != null && visibleEvents.isNotEmpty()) {
                Text(
                    text = resolvedError,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(horizontal = UthDimens.Spacing.Lg),
                )
            }
            val eventPadding = PaddingValues(
                start = UthDimens.Spacing.Lg,
                end = UthDimens.Spacing.Lg,
                top = UthDimens.Spacing.Sm,
                bottom = UthDimens.Spacing.Xl + navBarBottom,
            )
            val progress = if (state.loading) rememberUthSkeletonProgress() else null
            UthPullToRefreshBox(
                isRefreshing = state.refreshing,
                onRefresh = onRefresh,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                when {
                    state.loading && state.events.isEmpty() -> LazyColumn(
                        modifier = Modifier.fillMaxSize().progressSemantics(),
                        userScrollEnabled = false,
                        contentPadding = eventPadding,
                        verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Lg),
                    ) {
                        items(UthDimens.Layout.HomeSkeletonRowCount) { UthEventCardSkeleton(progress) }
                    }

                    visibleEvents.isEmpty() && resolvedError != null -> UthEmptyState(
                        title = stringResource(R.string.events_load_error_title),
                        body = resolvedError,
                        icon = Icons.Filled.Warning,
                        actionLabel = stringResource(R.string.common_retry),
                        onAction = onRefresh,
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(bottom = navBarBottom),
                    )

                    visibleEvents.isEmpty() -> EventsEmptyState(
                        selectedCampus = state.selectedCampus,
                        onClearCampusFilter = { onSelectCampus(null) },
                        onRefresh = onRefresh,
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(bottom = navBarBottom),
                    )

                    else -> LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = eventPadding,
                        verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Lg),
                    ) {
                        items(visibleEvents, key = { it.id }) { event ->
                            val registered = event.id in state.registeredIds
                            val canManageEvent = isOrganizer &&
                                (state.role == UserRole.ADMIN || event.orgId == state.currentUserId)
                            EventCard(
                                event = event,
                                registered = registered,
                                busy = state.busyEvent != null,
                                canManage = canManageEvent,
                                onOpen = { onOpenDetail(event.id) },
                                onEdit = { editor = EventEditorTarget(event) },
                                onOpenAttendance = { onOpenAttendance(event.id) },
                                onShowEventQr = { onOpenEventQr(event) },
                                onSetStatus = { status ->
                                    if (status == EventStatus.CANCELLED) {
                                        cancelEvent = event
                                    } else {
                                        onSetStatus(event.id, status)
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EventsCampusFilterBar(
    selectedCampus: String?,
    onSelectCampus: (String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = UthDimens.Spacing.Lg, vertical = UthDimens.Spacing.Sm),
        horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
    ) {
        CAMPUS_FILTERS.forEach { campus ->
            val isSelected = campus == selectedCampus
            UthPillTab(
                label = campusFilterLabel(campus),
                selected = isSelected,
                onClick = { onSelectCampus(campus) },
            )
        }
    }
}

@Composable
private fun EventsEmptyState(
    selectedCampus: String?,
    onClearCampusFilter: () -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val extended = UthTheme.extendedColors
    val title = if (selectedCampus != null) {
        stringResource(R.string.events_empty_campus_title, campusFilterLabel(selectedCampus))
    } else {
        stringResource(R.string.events_empty_open_title)
    }
    val body = stringResource(
        if (selectedCampus != null) R.string.events_empty_campus_body else R.string.events_empty_open_body,
    )

    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = UthDimens.Spacing.Xl, vertical = UthDimens.Spacing.Xxl),
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(UthDimens.Size.Thumbnail),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Filled.DateRange,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(UthDimens.Size.UtilityFeatureIcon),
                    )
                }
            }
            Spacer(Modifier.height(UthDimens.Spacing.Lg))
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(UthDimens.Spacing.Sm))
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium,
                color = extended.textSecondary,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(UthDimens.Spacing.Xl))
            if (selectedCampus != null) {
                OutlinedButton(
                    onClick = onClearCampusFilter,
                    shape = MaterialTheme.shapes.small,
                ) {
                    Text(stringResource(R.string.events_empty_show_all_campuses))
                }
            } else {
                UthPrimaryButton(
                    text = stringResource(R.string.events_empty_refresh),
                    onClick = onRefresh,
                    leadingIcon = Icons.Filled.Refresh,
                )
            }
        }
    }
}

@Composable
private fun campusFilterLabel(campus: String?): String = when (campus) {
    null -> stringResource(R.string.home_campus_all)
    "Cơ sở 1" -> stringResource(R.string.home_campus_1)
    "Cơ sở 2" -> stringResource(R.string.home_campus_2)
    "Cơ sở 3" -> stringResource(R.string.home_campus_3)
    else -> campus
}

@Composable
private fun EventCard(
    event: Event,
    registered: Boolean,
    busy: Boolean,
    canManage: Boolean,
    onOpen: () -> Unit,
    onEdit: () -> Unit,
    onOpenAttendance: () -> Unit,
    onShowEventQr: () -> Unit = {},
    onSetStatus: (EventStatus) -> Unit,
) {
    val eventInstant = Instant.ofEpochMilli(event.startAt)
    val zonedDateTime = eventInstant.atZone(ZoneId.of("Asia/Ho_Chi_Minh"))
    val statusLabel = when (event.status) {
        EventStatus.DRAFT -> stringResource(R.string.events_status_draft)
        EventStatus.HAPPENING -> stringResource(R.string.home_event_happening)
        EventStatus.COMPLETED -> stringResource(R.string.events_status_completed)
        EventStatus.CANCELLED -> stringResource(R.string.events_status_cancelled)
        EventStatus.PUBLISHED -> stringResource(R.string.home_event_upcoming)
    }
    val statusTone = when (event.status) {
        EventStatus.HAPPENING, EventStatus.CANCELLED -> BadgeTone.Danger
        EventStatus.PUBLISHED -> BadgeTone.Info
        else -> BadgeTone.Neutral
    }
    val isTerminal = event.status == EventStatus.CANCELLED || event.status == EventStatus.COMPLETED

    UthEventCard(
        title = event.title,
        orgName = event.orgName,
        dateText = eventDateFormatter.format(eventInstant),
        locationText = listOfNotNull(
            event.campus.takeIf { it.isNotBlank() },
            event.location.takeIf { it.isNotBlank() },
        ).joinToString(" · "),
        coverUrl = event.coverUrl,
        dayOfMonth = zonedDateTime.dayOfMonth.toString(),
        monthLabel = "T${zonedDateTime.monthValue}",
        statusText = statusLabel,
        statusTone = statusTone,
        pointsText = if (event.points > 0) stringResource(R.string.home_event_points, event.points) else null,
        footer = {
            when {
                canManage && !isTerminal -> Column(
                    verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm)) {
                        OutlinedButton(
                            onClick = onEdit,
                            enabled = !busy,
                            shape = MaterialTheme.shapes.small,
                        ) { Text("Sửa") }
                        when (event.status) {
                            EventStatus.DRAFT -> Button(
                                onClick = { onSetStatus(EventStatus.PUBLISHED) },
                                enabled = !busy,
                                shape = MaterialTheme.shapes.small,
                            ) { Text("Xuất bản") }

                            EventStatus.PUBLISHED -> Button(
                                onClick = { onSetStatus(EventStatus.HAPPENING) },
                                enabled = !busy,
                                shape = MaterialTheme.shapes.small,
                            ) { Text("Bắt đầu") }

                            EventStatus.HAPPENING -> Button(
                                onClick = { onSetStatus(EventStatus.COMPLETED) },
                                enabled = !busy,
                                shape = MaterialTheme.shapes.small,
                            ) { Text("Kết thúc") }

                            else -> Unit
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm)) {
                        Button(
                            onClick = onShowEventQr,
                            shape = MaterialTheme.shapes.small,
                        ) { Text(stringResource(R.string.event_qr_open)) }
                        OutlinedButton(
                            onClick = onOpenAttendance,
                            shape = MaterialTheme.shapes.small,
                        ) { Text(stringResource(R.string.attendance_open)) }
                    }
                    OutlinedButton(
                        onClick = { onSetStatus(EventStatus.CANCELLED) },
                        enabled = !busy,
                        shape = MaterialTheme.shapes.small,
                    ) {
                        Text("Hủy sự kiện")
                    }
                }

                canManage && event.status == EventStatus.COMPLETED -> OutlinedButton(
                    onClick = onOpenAttendance,
                    shape = MaterialTheme.shapes.small,
                ) {
                    Text(stringResource(R.string.attendance_open))
                }

                else -> Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (registered) {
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
            }
        },
        onClick = onOpen,
        modifier = Modifier.fillMaxWidth(),
    )
}

private data class EventEditorTarget(val event: Event?)

// Các hàm quy đổi thời gian của editor để `internal` cho unit test chống tái diễn lỗi mặc định sai ngày.
internal val editableDateFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")

/**
 * Độ rộng cửa sổ điểm danh quanh sự kiện, khớp khoảng trừ trong các RPC quét QR:
 * quét sớm nhất `start_at - 30 phút`, muộn nhất `start_at + 30 phút`.
 */
private const val CHECKIN_EARLY_MINUTES = 30L
private const val CHECKIN_LATE_MINUTES = 30L

/** Sự kiện mới phải bắt đầu tối thiểu chừng này giây nữa, khớp điều kiện `p_start_at > now()`. */
private const val MIN_LEAD_SECONDS = 60L

/**
 * Mặc định của sự kiện mới: bắt đầu sau 60 phút (làm tròn lên bội số 5 phút), kéo dài 120 phút.
 * Mặc định cũ là "bây giờ + 24 giờ" nên người tạo chỉ sửa giờ mà quên sửa ngày: sự kiện rơi
 * sang hôm sau, vé vẫn hợp lệ nhưng mọi lần quét đều nhận CHECKIN_NOT_OPEN không lời giải thích.
 */
internal fun defaultEventWindow(zone: ZoneId): Pair<LocalDateTime, LocalDateTime> {
    val base = LocalDateTime.now(zone).plusMinutes(60).truncatedTo(ChronoUnit.MINUTES)
    val start = base.plusMinutes((5L - base.minute % 5L) % 5L)
    return start to start.plusMinutes(120)
}

internal fun parseEditableDateTime(text: String): LocalDateTime? = runCatching { LocalDateTime.parse(text, editableDateFormatter) }.getOrNull()

internal fun editableDateTime(millis: Long, zone: ZoneId): String = Instant.ofEpochMilli(millis).atZone(zone).toLocalDateTime().format(editableDateFormatter)

@Composable
private fun EventEditorBottomSheet(
    event: Event?,
    busy: Boolean,
    error: String?,
    bannerPreviewUri: Uri?,
    bannerError: String?,
    onPickBanner: () -> Unit,
    onDismiss: () -> Unit,
    onSave: (EventDraft) -> Unit,
) {
    val localZone = ZoneId.of("Asia/Ho_Chi_Minh")
    val errTitle = stringResource(R.string.events_editor_err_title)
    val errPlace = stringResource(R.string.events_editor_err_place)
    val errFormat = stringResource(R.string.events_editor_err_format)
    val errOrder = stringResource(R.string.events_editor_err_order)
    val errFuture = stringResource(R.string.events_editor_err_future)
    val errCapacity = stringResource(R.string.events_editor_err_capacity)
    var title by remember(event?.id) { mutableStateOf(event?.title.orEmpty()) }
    var description by remember(event?.id) { mutableStateOf(event?.description.orEmpty()) }
    var location by remember(event?.id) { mutableStateOf(event?.location.orEmpty()) }
    var campus by remember(event?.id) { mutableStateOf(event?.campus.orEmpty()) }
    val initialCategory = event?.category ?: EventCategory.OTHER
    var category by remember(event?.id) { mutableStateOf(initialCategory) }
    val defaults = remember(event?.id) { defaultEventWindow(localZone) }
    var startsAt by remember(event?.id) {
        val fromEvent = event?.let { editableDateTime(it.startAt, localZone) }
        mutableStateOf(fromEvent ?: defaults.first.format(editableDateFormatter))
    }
    var endsAt by remember(event?.id) {
        val fromEvent = event?.let { editableDateTime(it.endAt, localZone) }
        mutableStateOf(fromEvent ?: defaults.second.format(editableDateFormatter))
    }
    var deadlineAt by remember(event?.id) {
        mutableStateOf(
            event?.registrationDeadline?.let { editableDateTime(it, localZone) }.orEmpty(),
        )
    }
    var capacity by remember(event?.id) { mutableStateOf((event?.capacity ?: 0).toString()) }
    var validationError by remember(event?.id) { mutableStateOf<String?>(null) }
    val parsedStart = parseEditableDateTime(startsAt.trim())
    val openFrom = parsedStart?.minusMinutes(CHECKIN_EARLY_MINUTES)
    val closeAfter = parsedStart?.plusMinutes(CHECKIN_LATE_MINUTES)
    val showWindow = openFrom != null && closeAfter != null && closeAfter.isAfter(openFrom)
    UthFormBottomSheet(
        title = if (event == null) "Tạo bản nháp sự kiện" else "Chỉnh sửa sự kiện",
        onDismiss = onDismiss,
        dismissEnabled = !busy,
        footer = {
            OutlinedButton(
                onClick = onDismiss,
                enabled = !busy,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = UthDimens.Size.ButtonHeight),
            ) {
                Text("Đóng")
            }
            Button(
                shape = MaterialTheme.shapes.small,
                onClick = {
                    val count = capacity.trim().toIntOrNull()
                    val start = parseEditableDateTime(startsAt.trim())
                    val end = parseEditableDateTime(endsAt.trim())
                    val deadlineText = deadlineAt.trim()
                    val deadline = if (deadlineText.isEmpty()) null else parseEditableDateTime(deadlineText)
                    val startsTooSoon = start?.atZone(localZone)?.toInstant()
                        ?.isBefore(Instant.now().plusSeconds(MIN_LEAD_SECONDS)) == true
                    validationError = when {
                        title.trim().length < 3 -> errTitle

                        location.isBlank() || campus.isBlank() -> errPlace

                        start == null || end == null -> errFormat

                        deadlineText.isNotEmpty() && deadline == null ->
                            "Hạn đăng ký không hợp lệ (dd/MM/yyyy HH:mm)."

                        !end.isAfter(start) -> errOrder

                        deadline != null && !deadline.isBefore(start) ->
                            "Hạn đăng ký phải trước thời gian bắt đầu."

                        count == null || count < 0 -> errCapacity

                        event == null && startsTooSoon -> errFuture

                        else -> null
                    }
                    if (validationError == null && start != null && end != null && count != null) {
                        onSave(
                            EventDraft(
                                title.trim(),
                                description.trim(),
                                location.trim(),
                                campus.trim(),
                                start.atZone(localZone).toInstant().toEpochMilli(),
                                end.atZone(localZone).toInstant().toEpochMilli(),
                                count,
                                registrationDeadline = deadline
                                    ?.atZone(localZone)
                                    ?.toInstant()
                                    ?.toEpochMilli(),
                                category = category.takeIf { it != initialCategory },
                            ),
                        )
                    }
                },
                enabled = !busy,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = UthDimens.Size.ButtonHeight),
            ) {
                Text("Lưu")
            }
        },
    ) {
        OutlinedTextField(
            value = title,
            onValueChange = { title = it },
            label = { Text("Tên sự kiện") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = description,
            onValueChange = { description = it },
            label = { Text("Mô tả") },
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = location,
            onValueChange = { location = it },
            label = { Text("Địa điểm") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = campus,
            onValueChange = { campus = it },
            label = { Text("Cơ sở") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
            modifier = Modifier.fillMaxWidth(),
        )
        EventCategoryPicker(
            category = category,
            onSelect = { if (it != null) category = it },
            enabled = !busy,
        )
        Text(
            text = stringResource(R.string.events_editor_banner_label),
            style = MaterialTheme.typography.titleSmall,
        )
        val bannerModel: Any? = bannerPreviewUri ?: event?.coverUrl
        if (bannerModel != null) {
            AsyncImage(
                model = bannerModel,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxWidth().height(UthDimens.Size.EventCover),
            )
        }
        OutlinedButton(
            onClick = onPickBanner,
            enabled = !busy,
            shape = MaterialTheme.shapes.small,
        ) {
            Text(
                stringResource(
                    if (bannerModel == null) {
                        R.string.events_editor_banner_pick
                    } else {
                        R.string.events_editor_banner_change
                    },
                ),
            )
        }
        Text(
            text = stringResource(R.string.events_editor_banner_hint),
            style = MaterialTheme.typography.bodySmall,
        )
        OutlinedTextField(
            value = startsAt,
            onValueChange = { startsAt = it },
            label = { Text("Bắt đầu (dd/MM/yyyy HH:mm)") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = endsAt,
            onValueChange = { endsAt = it },
            label = { Text("Kết thúc (dd/MM/yyyy HH:mm)") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = deadlineAt,
            onValueChange = { deadlineAt = it },
            label = { Text("Hạn đăng ký (dd/MM/yyyy HH:mm)") },
            placeholder = { Text("Để trống = đăng ký đến khi bắt đầu") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = capacity,
            onValueChange = { capacity = it },
            label = { Text("Sức chứa (0 = không giới hạn)") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Number,
                imeAction = ImeAction.Done,
            ),
            modifier = Modifier.fillMaxWidth(),
        )
        if (showWindow) {
            val now = LocalDateTime.now(localZone)
            val minutesToOpen = ChronoUnit.MINUTES.between(now, openFrom)
            val minutesFromClose = ChronoUnit.MINUTES.between(closeAfter, now)
            val windowHint = when {
                minutesToOpen > 0 -> stringResource(
                    R.string.events_editor_window_future,
                    stringResource(R.string.events_editor_left, minutesToOpen / 60, minutesToOpen % 60),
                )

                minutesFromClose > 0 -> stringResource(R.string.events_editor_window_past)

                else -> stringResource(R.string.events_editor_window_open)
            }
            HorizontalDivider()
            Text(
                text = stringResource(
                    R.string.events_editor_window,
                    openFrom.format(editableDateFormatter),
                    closeAfter.format(editableDateFormatter),
                ),
                style = MaterialTheme.typography.bodySmall,
            )
            Text(
                text = windowHint,
                style = MaterialTheme.typography.bodySmall,
                color = if (minutesToOpen > 0 || minutesFromClose > 0) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.primary
                },
            )
        }
        if (event == null) {
            Text(
                stringResource(R.string.events_editor_draft_note),
                style = MaterialTheme.typography.bodySmall,
            )
        }
        (validationError ?: bannerError ?: error)?.let {
            Text(it, color = MaterialTheme.colorScheme.error)
        }
    }
}
