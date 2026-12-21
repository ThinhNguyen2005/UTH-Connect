package com.giathinh.uthconnect.presentation.tickets

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.progressSemantics
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.component.BadgeTone
import com.giathinh.uthconnect.core.designsystem.component.UthBrandTopBar
import com.giathinh.uthconnect.core.designsystem.component.UthCard
import com.giathinh.uthconnect.core.designsystem.component.UthEmptyState
import com.giathinh.uthconnect.core.designsystem.component.UthPrimaryButton
import com.giathinh.uthconnect.core.designsystem.component.UthSkeletonBlock
import com.giathinh.uthconnect.core.designsystem.component.UthSkeletonText
import com.giathinh.uthconnect.core.designsystem.component.UthStatusBadge
import com.giathinh.uthconnect.core.designsystem.component.rememberUthSkeletonProgress
import com.giathinh.uthconnect.core.designsystem.theme.UthDimens
import com.giathinh.uthconnect.core.designsystem.theme.UthPreview
import com.giathinh.uthconnect.core.designsystem.theme.UthTheme
import com.giathinh.uthconnect.core.designsystem.theme.wordmark
import com.giathinh.uthconnect.domain.model.Ticket
import com.giathinh.uthconnect.domain.model.TicketStatus

/**
 * Tab Vé: thanh nhận diện rút gọn kiểu Trang chủ, bộ lọc hai nhóm và danh sách vé dạng
 * boarding pass (dải nhận diện · nội dung · đường xé · cuống vé có QR mini).
 *
 * Screen **stateless**: chỉ render [TicketsUiState] và phát [TicketsAction] — cùng ràng buộc
 * tầng `presentation` như các module khác.
 */
@Composable
fun TicketsScreen(
    uiState: TicketsUiState,
    onAction: (TicketsAction) -> Unit,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
) {
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    Column(
        modifier = modifier
            .fillMaxSize(),
    ) {
        UthBrandTopBar(
            title = stringResource(R.string.tickets_title),
            subtitle = stringResource(R.string.tickets_brand).uppercase(),
            subtitleStyle = MaterialTheme.typography.labelSmall.wordmark(),
            onNavigateBack = onBack ?: {},
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = UthDimens.Spacing.Xl,
                end = UthDimens.Spacing.Xl,
                top = UthDimens.Spacing.Lg,
                bottom = UthDimens.Spacing.Xxl + navBarBottom,
            ),
            verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Md),
        ) {
            val hasTickets = !uiState.isLoading && uiState.failure == null && uiState.tickets.isNotEmpty()
            val ticketCount = if (hasTickets) uiState.visibleTickets.size else null

            item(key = TicketsKey.Intro) {
                TicketsIntro(ticketCount = ticketCount)
            }

            if (uiState.isOrganizer) {
                item {
                    UthPrimaryButton(
                        text = stringResource(R.string.scanner_open),
                        onClick = { onAction(TicketsAction.OpenScanner) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            if (hasTickets) {
                item(key = TicketsKey.Filters) {
                    TicketsFilterTabs(
                        selected = uiState.filter,
                        upcomingCount = uiState.upcomingTickets.size,
                        pastCount = uiState.pastTickets.size,
                        onSelect = { onAction(TicketsAction.SelectFilter(it)) },
                    )
                }
            }

            when {
                uiState.isLoading && uiState.tickets.isEmpty() -> item(key = TicketsKey.Loading) { TicketsLoading() }

                uiState.failure != null -> item(key = TicketsKey.Error) {
                    UthEmptyState(
                        title = stringResource(R.string.tickets_error_title),
                        body = stringResource(R.string.tickets_error_body),
                        icon = Icons.Filled.Warning,
                        actionLabel = stringResource(R.string.common_retry),
                        onAction = { onAction(TicketsAction.Retry) },
                        modifier = Modifier.padding(top = UthDimens.Spacing.Xl),
                    )
                }

                uiState.tickets.isEmpty() -> item(key = TicketsKey.Empty) {
                    UthEmptyState(
                        title = stringResource(R.string.tickets_empty_title),
                        body = stringResource(R.string.tickets_empty_body),
                        icon = Icons.Filled.DateRange,
                        modifier = Modifier.padding(top = UthDimens.Spacing.Xl),
                    )
                }

                uiState.visibleTickets.isEmpty() -> item(key = TicketsKey.FilterEmpty) {
                    // Tab rỗng khác trạng thái rỗng toàn màn: người dùng còn vé ở tab kia.
                    val past = uiState.filter == TicketFilter.Past
                    UthEmptyState(
                        title = stringResource(
                            if (past) R.string.tickets_past_empty_title else R.string.tickets_upcoming_empty_title,
                        ),
                        body = stringResource(
                            if (past) R.string.tickets_past_empty_body else R.string.tickets_upcoming_empty_body,
                        ),
                        icon = Icons.Filled.DateRange,
                        modifier = Modifier.padding(top = UthDimens.Spacing.Xl),
                    )
                }

                else -> items(uiState.visibleTickets, key = Ticket::id) { ticket ->
                    TicketCard(
                        ticket = ticket,
                        onOpenTicket = { onAction(TicketsAction.OpenTicket(ticket.id)) },
                        onOpenEvent = { onAction(TicketsAction.OpenEventDetail(ticket.eventId)) },
                    )
                }
            }
        }
    }
}

/** Dòng mô tả ngắn + số vé của tab đang xem; không lặp lại tiêu đề đã có trên top bar. */
@Composable
private fun TicketsIntro(ticketCount: Int?, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.tickets_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        if (ticketCount != null && ticketCount > 0) {
            Spacer(Modifier.width(UthDimens.Spacing.Sm))
            Text(
                text = pluralStringResource(R.plurals.tickets_count, ticketCount, ticketCount),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                maxLines = 1,
                modifier = Modifier
                    .clip(MaterialTheme.shapes.extraSmall)
                    .background(MaterialTheme.colorScheme.primaryContainer)
                    .padding(horizontal = UthDimens.Spacing.Sm, vertical = UthDimens.Spacing.Xs),
            )
        }
    }
}

/** Segmented control hai nhóm vé; nhóm suy ra từ trạng thái vé nên không cần nút "Lịch sử" riêng. */
@Composable
private fun TicketsFilterTabs(
    selected: TicketFilter,
    upcomingCount: Int,
    pastCount: Int,
    onSelect: (TicketFilter) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.small)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(UthDimens.Spacing.Xs)
            .selectableGroup(),
    ) {
        TicketsFilterTab(
            label = stringResource(R.string.tickets_tab_upcoming),
            icon = Icons.AutoMirrored.Filled.List,
            count = upcomingCount,
            selected = selected == TicketFilter.Upcoming,
            onClick = { onSelect(TicketFilter.Upcoming) },
            modifier = Modifier.weight(1f),
        )
        TicketsFilterTab(
            label = stringResource(R.string.tickets_tab_past),
            icon = Icons.Filled.DateRange,
            count = pastCount,
            selected = selected == TicketFilter.Past,
            onClick = { onSelect(TicketFilter.Past) },
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun TicketsFilterTab(
    label: String,
    icon: ImageVector,
    count: Int,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val contentColor = if (selected) colors.onPrimary else colors.onSurfaceVariant

    Row(
        modifier = modifier
            .height(UthDimens.Size.MinTouchTarget)
            .clip(MaterialTheme.shapes.small)
            .background(if (selected) colors.primary else Color.Transparent)
            .selectable(selected = selected, role = Role.Tab, onClick = onClick)
            .padding(horizontal = UthDimens.Spacing.Sm),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier.size(UthDimens.Size.IconInline),
        )
        Spacer(Modifier.width(UthDimens.Spacing.Xs))
        Text(
            text = label,
            style = MaterialTheme.typography.titleSmall,
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.width(UthDimens.Spacing.Xs))
        Text(
            text = count.toString(),
            style = MaterialTheme.typography.labelSmall,
            color = contentColor,
            maxLines = 1,
            modifier = Modifier
                .clip(MaterialTheme.shapes.extraSmall)
                .background(if (selected) colors.onPrimary.copy(alpha = UthDimens.Opacity.TicketSelectedCount) else colors.surface)
                .padding(horizontal = UthDimens.Spacing.Xs, vertical = UthDimens.Spacing.Xxs),
        )
    }
}

/** Indicator tải danh sách: không phủ overlay, chỉ đặt giữa vùng nội dung. */
@Composable
private fun TicketsLoading(modifier: Modifier = Modifier) {
    val progress = rememberUthSkeletonProgress()
    val typography = MaterialTheme.typography
    Column(
        modifier = modifier.fillMaxWidth().progressSemantics(),
        verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Md),
    ) {
        repeat(UthDimens.Layout.HomeSkeletonRowCount) {
            UthCard(modifier = Modifier.fillMaxWidth(), contentPadding = false) {
                Row(Modifier.height(IntrinsicSize.Min)) {
                    UthSkeletonBlock(progress, Modifier.fillMaxHeight().width(UthDimens.Size.TicketStripe))
                    Column(
                        modifier = Modifier.weight(1f).padding(UthDimens.Spacing.Md),
                        verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xs),
                    ) {
                        UthSkeletonText(progress, typography.labelSmall, Modifier.fillMaxWidth(0.4f))
                        UthSkeletonText(progress, typography.titleMedium, Modifier.fillMaxWidth(), lines = 2)
                        Spacer(Modifier.height(UthDimens.Spacing.Xs))
                        UthSkeletonText(progress, typography.bodySmall, Modifier.fillMaxWidth(0.8f))
                        UthSkeletonText(progress, typography.bodySmall, Modifier.fillMaxWidth(0.7f))
                    }
                    TicketPerforation(modifier = Modifier.fillMaxHeight())
                    Box(
                        Modifier.width(UthDimens.Size.TicketStub).fillMaxHeight(),
                        contentAlignment = Alignment.Center,
                    ) {
                        UthSkeletonBlock(progress, Modifier.size(UthDimens.Size.TicketStubQr))
                    }
                }
            }
        }
    }
}

/**
 * Thẻ vé dạng boarding pass: dải màu trạng thái bên trái, khối nội dung ở giữa, đường xé nét
 * đứt và cuống vé bên phải. Toàn bộ cuống vé là một vùng chạm duy nhất (≥ [UthDimens.Size.MinTouchTarget])
 * nên không cần thêm nút phụ trong khối nội dung.
 */
@Composable
private fun TicketCard(
    ticket: Ticket,
    onOpenTicket: () -> Unit,
    onOpenEvent: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    UthCard(modifier = modifier.fillMaxWidth(), contentPadding = false) {
        Row(Modifier.height(IntrinsicSize.Min)) {
            Box(
                modifier = Modifier
                    .width(UthDimens.Size.TicketStripe)
                    .fillMaxHeight()
                    .background(ticketStripeColor(ticket.status)),
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clickable(
                        enabled = ticket.eventId.isNotBlank(),
                        role = Role.Button,
                        onClick = onOpenEvent,
                    )
                    .padding(UthDimens.Spacing.Md),
                verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xs),
            ) {
                TicketHeadline(ticket)
                HorizontalDivider(
                    modifier = Modifier.padding(vertical = UthDimens.Spacing.Xs),
                    color = MaterialTheme.colorScheme.outlineVariant,
                )
                TicketMetaRow(
                    icon = Icons.Filled.DateRange,
                    text = ticket.eventStartsAt,
                    emphasized = ticket.status == TicketStatus.VALID,
                )
                TicketMetaRow(
                    icon = Icons.Filled.LocationOn,
                    text = ticket.eventLocation,
                    emphasized = false,
                )
                TicketFooter(ticket)
            }
            TicketPerforation(modifier = Modifier.fillMaxHeight())
            TicketStub(onOpenTicket = onOpenTicket, modifier = Modifier.fillMaxHeight())
        }
    }
}

/** Badge trạng thái, tên sự kiện và đơn vị tổ chức — một badge nhấn mỗi thẻ. */
@Composable
private fun TicketHeadline(ticket: Ticket, modifier: Modifier = Modifier) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xs)) {
        UthStatusBadge(text = ticketStatusLabel(ticket.status), tone = ticketStatusTone(ticket.status))
        Text(
            text = ticket.eventTitle,
            style = MaterialTheme.typography.titleMedium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        ticket.organizerName?.let { organizer ->
            Text(
                text = organizer,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Một dòng thông tin sự kiện: icon + chữ, tối đa một dòng để giữ nhịp thẻ vé. */
@Composable
private fun TicketMetaRow(
    icon: ImageVector,
    text: String,
    emphasized: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Row(modifier = modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (emphasized) colors.primary else colors.onSurfaceVariant,
            modifier = Modifier.size(UthDimens.Size.IconInline),
        )
        Spacer(Modifier.width(UthDimens.Spacing.Xs))
        Text(
            text = text,
            style = if (emphasized) MaterialTheme.typography.labelLarge else MaterialTheme.typography.bodySmall,
            color = if (emphasized) colors.onSurface else colors.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Mã vé (monospace) bên trái, chỗ ngồi bên phải khi sự kiện có chia chỗ. */
@Composable
private fun TicketFooter(ticket: Ticket, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val active = ticket.status == TicketStatus.VALID

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = UthDimens.Spacing.Xs),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ticket.fallbackCode.takeIf(String::isNotBlank)?.let { code ->
            Text(
                text = stringResource(R.string.tickets_card_code, code),
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
                color = if (active) colors.onPrimaryContainer else colors.onSurfaceVariant,
                textDecoration = if (active) null else TextDecoration.LineThrough,
                maxLines = 1,
                modifier = Modifier
                    .clip(MaterialTheme.shapes.extraSmall)
                    .background(if (active) colors.primaryContainer else colors.surfaceVariant)
                    .padding(horizontal = UthDimens.Spacing.Sm, vertical = UthDimens.Spacing.Xs),
            )
        }
        ticket.seatLabel?.let { seat ->
            Text(
                text = seat,
                style = MaterialTheme.typography.labelSmall,
                color = colors.onSurfaceVariant,
                maxLines = 1,
                modifier = Modifier
                    .clip(MaterialTheme.shapes.extraSmall)
                    .background(colors.surfaceVariant)
                    .padding(horizontal = UthDimens.Spacing.Sm, vertical = UthDimens.Spacing.Xs),
            )
        }
    }
}

/** Đường xé dọc nét đứt — dấu hiệu "vé" duy nhất, không cần notch để tránh cắt nền phức tạp. */
@Composable
private fun TicketPerforation(modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Canvas(
        modifier = modifier
            .width(UthDimens.Spacing.Sm)
            .padding(vertical = UthDimens.Spacing.Md),
    ) {
        val x = size.width / 2f
        drawLine(
            color = colors.outlineVariant,
            start = Offset(x, 0f),
            end = Offset(x, size.height),
            strokeWidth = UthDimens.Size.Stroke.toPx(),
            pathEffect = PathEffect.dashPathEffect(
                intervals = floatArrayOf(
                    size.width * UthDimens.Layout.TicketDashedLineDashFactor,
                    size.width * UthDimens.Layout.TicketDashedLineGapFactor,
                ),
            ),
        )
    }
}

/** Cuống vé: mã QR chỉ xuất hiện sau khi nhận token hợp lệ từ server. */
@Composable
private fun TicketStub(
    onOpenTicket: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = modifier
            .width(UthDimens.Size.TicketStub)
            .background(colors.surfaceVariant.copy(alpha = UthDimens.Opacity.TicketStub))
            .clickable(role = Role.Button, onClick = onOpenTicket)
            .padding(UthDimens.Spacing.Sm),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xs, Alignment.CenterVertically),
    ) {
        Text(
            text = stringResource(R.string.tickets_stub_label),
            style = MaterialTheme.typography.labelSmall,
            color = colors.onSurfaceVariant,
            textAlign = TextAlign.Center,
            maxLines = 2,
        )
        Box(
            modifier = Modifier.size(UthDimens.Size.TicketStubQr),
            contentAlignment = Alignment.Center,
        ) {
            Text("QR", style = MaterialTheme.typography.titleMedium, color = colors.onSurfaceVariant)
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.extraSmall)
                .background(colors.primary)
                .padding(vertical = UthDimens.Spacing.Xs),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = stringResource(R.string.tickets_stub_open),
                style = MaterialTheme.typography.labelSmall,
                color = colors.onPrimary,
                maxLines = 1,
            )
        }
    }
}

/** Màu dải nhận diện: Navy khi vé còn dùng được, xám khi đã qua, đỏ khi bị hủy. */
@Composable
private fun ticketStripeColor(status: TicketStatus): Color = when (status) {
    TicketStatus.VALID -> MaterialTheme.colorScheme.primary
    TicketStatus.CHECKED_IN, TicketStatus.EXPIRED -> MaterialTheme.colorScheme.outlineVariant
    TicketStatus.CANCELLED -> MaterialTheme.colorScheme.error
}

@Composable
internal fun ticketStatusLabel(status: TicketStatus): String = when (status) {
    TicketStatus.VALID -> stringResource(R.string.tickets_status_valid)
    TicketStatus.CHECKED_IN -> stringResource(R.string.tickets_status_checked_in)
    TicketStatus.CANCELLED -> stringResource(R.string.tickets_status_cancelled)
    TicketStatus.EXPIRED -> stringResource(R.string.tickets_status_expired)
}

internal fun ticketStatusTone(status: TicketStatus): BadgeTone = when (status) {
    TicketStatus.VALID -> BadgeTone.Success
    TicketStatus.CHECKED_IN -> BadgeTone.Info
    TicketStatus.CANCELLED -> BadgeTone.Danger
    TicketStatus.EXPIRED -> BadgeTone.Neutral
}

/**
 * Khoá item của danh sách vé — một chỗ duy nhất thay vì chuỗi rải trong Composable.
 *
 * Suppress `property-naming`: hằng trong object private nhóm theo vai trò, không phải hằng cấp file.
 */
@Suppress("ktlint:standard:property-naming")
private object TicketsKey {
    const val Intro = "tickets-intro"
    const val Filters = "tickets-filters"
    const val Loading = "tickets-loading"
    const val Error = "tickets-error"
    const val Empty = "tickets-empty"
    const val FilterEmpty = "tickets-filter-empty"
}

internal val PreviewTicket = Ticket(
    id = "preview",
    studentId = "2023040123",
    eventId = "event",
    eventTitle = "Hội thao Sinh viên UTH 2026",
    eventLocation = "Sân vận động Cơ sở 2",
    eventStartsAt = "12/11/2026 · 07:00",
    status = TicketStatus.VALID,
    fallbackCode = "482 917",
    organizerName = "CLB Thể Thao UTH",
    seatLabel = "Ghế A-14",
)

private val PreviewPastTicket = Ticket(
    id = "preview-past",
    studentId = "2023040123",
    eventId = "event-past",
    eventTitle = "Giao lưu CLB Ánh Sáng",
    eventLocation = "Hội trường A.102",
    eventStartsAt = "25/10/2026 · 18:30",
    status = TicketStatus.CHECKED_IN,
    fallbackCode = "105 638",
    organizerName = "Đội CTXH Ánh Sáng",
)

private val PreviewTickets = listOf(PreviewTicket, PreviewPastTicket)

/** Tên sinh viên mẫu cho mọi `@Preview` vé — giữ một chỗ để các preview đồng nhất. */
internal const val PREVIEW_STUDENT_NAME = "Nguyễn Minh Anh"

@Preview(name = "Tickets upcoming light", showBackground = true)
@Composable
private fun TicketsPreview() = TicketsStatePreview(TicketsUiState(isLoading = false, tickets = PreviewTickets))

@Preview(name = "Tickets upcoming dark", showBackground = true)
@Composable
private fun TicketsDarkPreview() = TicketsStatePreview(
    TicketsUiState(isLoading = false, tickets = PreviewTickets),
    darkTheme = true,
)

@Preview(name = "Tickets past light", showBackground = true)
@Composable
private fun TicketsPastPreview() = TicketsStatePreview(
    TicketsUiState(isLoading = false, tickets = PreviewTickets, filter = TicketFilter.Past),
)

@Preview(name = "Tickets font scale 1.3", showBackground = true, fontScale = 1.3f)
@Composable
private fun TicketsFontScalePreview() = UthPreview {
    TicketsScreen(TicketsUiState(isLoading = false, tickets = PreviewTickets), onAction = {})
}

@Preview(name = "Tickets loading light", showBackground = true)
@Composable
private fun TicketsLoadingPreview() = TicketsStatePreview(TicketsUiState())

@Preview(name = "Tickets error light", showBackground = true)
@Composable
private fun TicketsErrorPreview() = TicketsStatePreview(
    TicketsUiState(isLoading = false, failure = TicketsFailure.LoadFailed),
)

@Preview(name = "Tickets empty light", showBackground = true)
@Composable
private fun TicketsEmptyPreview() = TicketsStatePreview(TicketsUiState(isLoading = false))

@Composable
private fun TicketsStatePreview(state: TicketsUiState, darkTheme: Boolean = false) = UthPreview(darkTheme = darkTheme) { TicketsScreen(state, onAction = {}) }
