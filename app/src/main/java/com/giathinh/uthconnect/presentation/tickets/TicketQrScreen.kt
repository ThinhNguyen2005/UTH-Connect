package com.giathinh.uthconnect.presentation.tickets

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Place
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.component.UthBrandTopBar
import com.giathinh.uthconnect.core.designsystem.component.UthCard
import com.giathinh.uthconnect.core.designsystem.component.UthPrimaryButton
import com.giathinh.uthconnect.core.designsystem.component.UthStatusBadge
import com.giathinh.uthconnect.core.designsystem.theme.UthDimens
import com.giathinh.uthconnect.core.designsystem.theme.UthPreview
import com.giathinh.uthconnect.core.designsystem.theme.UthTheme
import com.giathinh.uthconnect.domain.model.Ticket

/**
 * Màn chi tiết vé dạng boarding pass: nửa trên là thông tin sự kiện + sinh viên, đường xé có
 * khuyết tròn, nửa dưới là khung QR ổn định do server ký.
 *
 * Screen **stateless**: chỉ render [Ticket] đang mở trong state, không tự gọi repository.
 */
@Composable
@Suppress("UnusedParameter")
fun TicketQrScreen(
    ticket: Ticket?,
    studentName: String?,
    secondsRemaining: Int,
    onBack: () -> Unit,
    onCopy: (String) -> Unit,
    modifier: Modifier = Modifier,
    qrToken: String? = null,
    qrError: String? = null,
    onOpenEventDetail: ((String) -> Unit)? = null,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        UthBrandTopBar(
            title = stringResource(R.string.tickets_qr_title),
            onNavigateBack = onBack,
        )

        if (ticket == null) {
            TicketMissing(onBack = onBack)
            return@Column
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = UthDimens.Spacing.Xl, vertical = UthDimens.Spacing.Lg),
        ) {
            TicketPassCard(
                ticket = ticket,
                studentName = studentName,
                qrToken = qrToken,
                qrError = qrError,
            )
            if (onOpenEventDetail != null && ticket.eventId.isNotBlank()) {
                Spacer(Modifier.height(UthDimens.Spacing.Md))
                OutlinedButton(
                    onClick = { onOpenEventDetail(ticket.eventId) },
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = UthDimens.Size.ButtonHeight),
                ) {
                    Text(
                        text = stringResource(R.string.event_details),
                        style = MaterialTheme.typography.labelLarge,
                    )
                    Spacer(Modifier.width(UthDimens.Spacing.Xs))
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = null,
                        modifier = Modifier.size(UthDimens.Size.IconInline),
                    )
                }
            }
            Spacer(Modifier.height(UthDimens.Spacing.Xl))
        }
    }
}

/** Vé không còn trong state (mở lại route sau khi state bị dọn) — vẫn phải có lối thoát. */
@Composable
private fun TicketMissing(onBack: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(UthDimens.Spacing.Xl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = stringResource(R.string.tickets_qr_missing),
            style = MaterialTheme.typography.bodyMedium,
            color = UthTheme.extendedColors.textSecondary,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(UthDimens.Spacing.Xl))
        UthPrimaryButton(text = stringResource(R.string.common_back), onClick = onBack)
    }
}

/**
 * Thẻ vé hoàn chỉnh: khối thông tin ở trên, đường xé ở giữa, khối QR ở dưới — cùng một `UthCard`
 * nên hai nửa không thể lệch viền.
 */
@Composable
private fun TicketPassCard(
    ticket: Ticket,
    studentName: String?,
    modifier: Modifier = Modifier,
    qrToken: String? = null,
    qrError: String? = null,
) {
    UthCard(modifier = modifier.fillMaxWidth(), contentPadding = false) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(UthDimens.Spacing.Xl),
                verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Lg),
            ) {
                TicketDetailHeadline(ticket)
                TicketDetailGrid(ticket = ticket, studentName = studentName)
            }
            TicketNotchDivider()
            Column(
                modifier = Modifier.padding(
                    start = UthDimens.Spacing.Xl,
                    end = UthDimens.Spacing.Xl,
                    top = UthDimens.Spacing.Xs,
                    bottom = UthDimens.Spacing.Xl,
                ),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Md),
            ) {
                if (!qrToken.isNullOrBlank()) {
                    LiveTicketQrPanel(qrToken)
                } else {
                    Box(
                        Modifier
                            .size(UthDimens.Size.QrMin)
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = qrError ?: stringResource(R.string.tickets_qr_issuing),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
                Text(stringResource(R.string.tickets_qr_stable_notice), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

/** Scannable ZXing matrix rendered once to an [ImageBitmap] so scrolling stays 60fps. */
@Composable
private fun LiveTicketQrPanel(token: String, modifier: Modifier = Modifier) {
    val qrBitmap = remember(token) { createLiveQrBitmap(token) }
    Image(
        bitmap = qrBitmap,
        contentDescription = stringResource(R.string.tickets_qr_title),
        contentScale = ContentScale.Fit,
        filterQuality = FilterQuality.None,
        modifier = modifier.size(UthDimens.Size.QrMin),
    )
}

/** Badge trạng thái, tên sự kiện và đơn vị tổ chức (dấu tick = đơn vị đã xác thực). */
@Composable
private fun TicketDetailHeadline(ticket: Ticket, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm)) {
        UthStatusBadge(text = ticketStatusLabel(ticket.status), tone = ticketStatusTone(ticket.status))
        Text(
            text = ticket.eventTitle,
            style = MaterialTheme.typography.headlineSmall,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )
        ticket.organizerName?.let { organizer ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Filled.CheckCircle,
                    contentDescription = null,
                    tint = colors.primary,
                    modifier = Modifier.size(UthDimens.Size.IconBadge),
                )
                Text(
                    text = organizer,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * Lưới thông tin 2 cột: thời gian · chỗ ngồi, rồi địa điểm và sinh viên chiếm trọn hàng —
 * đúng thứ tự người soát vé đọc trên vé giấy.
 */
@Composable
private fun TicketDetailGrid(
    ticket: Ticket,
    studentName: String?,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.small)
            .background(UthTheme.extendedColors.surfaceSubtle)
            .padding(UthDimens.Spacing.Lg),
        verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Lg),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Md)) {
            TicketDetailCell(
                icon = Icons.Filled.DateRange,
                label = stringResource(R.string.tickets_detail_time),
                value = ticket.eventStartsAt,
                modifier = Modifier.weight(1f),
            )
            ticket.seatLabel?.takeIf(String::isNotBlank)?.let { seatLabel ->
                TicketDetailCell(
                    icon = Icons.Filled.Place,
                    label = stringResource(R.string.tickets_detail_seat),
                    value = seatLabel,
                    emphasize = true,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        TicketDetailCell(
            icon = Icons.Filled.LocationOn,
            label = stringResource(R.string.tickets_detail_location),
            value = ticket.eventLocation,
        )
        HorizontalDivider(color = colors.outlineVariant)
        TicketDetailCell(
            icon = Icons.Filled.Person,
            label = stringResource(R.string.tickets_detail_student),
            value = studentName,
            trailing = ticket.studentId.takeIf(String::isNotBlank)?.let {
                stringResource(R.string.tickets_detail_student_id, it)
            },
        )
    }
}

/** Một ô thông tin: nhãn nhỏ có icon, giá trị đậm và chip phụ tuỳ chọn bên phải. */
@Composable
private fun TicketDetailCell(
    icon: ImageVector,
    label: String,
    value: String?,
    modifier: Modifier = Modifier,
    emphasize: Boolean = false,
    trailing: String? = null,
) {
    val colors = MaterialTheme.colorScheme

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xs)) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = colors.onSurfaceVariant,
                modifier = Modifier.size(UthDimens.Size.IconBadge),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = colors.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (value != null || trailing != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (value != null) {
                    Text(
                        text = value,
                        style = MaterialTheme.typography.titleMedium,
                        color = if (emphasize) colors.primary else colors.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                }
                if (trailing != null) {
                    Spacer(Modifier.width(UthDimens.Spacing.Sm))
                    Text(
                        text = trailing,
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.onPrimaryContainer,
                        maxLines = 1,
                        modifier = Modifier
                            .clip(MaterialTheme.shapes.extraSmall)
                            .background(colors.primaryContainer)
                            .padding(horizontal = UthDimens.Spacing.Sm, vertical = UthDimens.Spacing.Xxs),
                    )
                }
            }
        }
    }
}

/**
 * Đường xé giữa hai nửa vé: hai khuyết tròn khoét đúng màu nền màn hình và một nét đứt ở giữa —
 * vẽ bằng [Canvas] nên không cần shape riêng cho khuyết.
 */
@Composable
private fun TicketNotchDivider(modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(UthDimens.Size.TicketNotchHeight),
    ) {
        val notch = UthDimens.Size.TicketNotchWidth.toPx()
        val middle = size.height / 2f
        drawCircle(color = colors.background, radius = notch, center = Offset(0f, middle))
        drawCircle(color = colors.background, radius = notch, center = Offset(size.width, middle))
        val gap = notch + UthDimens.Spacing.Sm.toPx()
        drawLine(
            color = colors.outlineVariant,
            start = Offset(gap, middle),
            end = Offset(size.width - gap, middle),
            strokeWidth = UthDimens.Size.Stroke.toPx(),
            pathEffect = PathEffect.dashPathEffect(
                intervals = floatArrayOf(UthDimens.Spacing.Sm.toPx(), UthDimens.Spacing.Sm.toPx()),
            ),
        )
    }
}

@Preview(name = "QR light", showBackground = true)
@Composable
private fun TicketQrScreenLightPreview() = UthPreview {
    TicketQrScreen(PreviewTicket, PREVIEW_STUDENT_NAME, 60, onBack = {}, onCopy = {})
}

@Preview(name = "QR dark", showBackground = true)
@Composable
private fun TicketQrScreenDarkPreview() = UthPreview(darkTheme = true) {
    TicketQrScreen(PreviewTicket, PREVIEW_STUDENT_NAME, 60, onBack = {}, onCopy = {})
}
