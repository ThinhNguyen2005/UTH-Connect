package com.giathinh.uthconnect.presentation.events

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.theme.UthDimens
import com.giathinh.uthconnect.core.designsystem.theme.UthTheme
import com.giathinh.uthconnect.domain.repository.EventCheckInQr
import com.giathinh.uthconnect.presentation.tickets.encodeTicketQr
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.OffsetDateTime
import java.time.temporal.ChronoUnit

private const val AUTO_REFRESH_THRESHOLD_SECONDS = 5
private const val COUNTDOWN_TICK_MS = 1_000L

@Composable
fun EventCheckInQrDialog(
    eventTitle: String,
    qr: EventCheckInQr?,
    loading: Boolean,
    errorMessage: String?,
    onRefresh: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val currentLoading by rememberUpdatedState(loading)
    val currentOnRefresh by rememberUpdatedState(onRefresh)
    var secondsRemaining by remember(qr?.token) { mutableIntStateOf(qr?.ttlSeconds ?: 0) }
    var autoRefreshed by remember(qr?.token) { mutableStateOf(false) }

    LaunchedEffect(qr?.token) {
        val current = qr ?: return@LaunchedEffect
        val expiresAt = runCatching { OffsetDateTime.parse(current.expiresAt).toInstant() }.getOrNull()
        if (expiresAt == null) {
            secondsRemaining = current.ttlSeconds
            return@LaunchedEffect
        }
        var keepTicking = true
        while (keepTicking) {
            val remaining = ChronoUnit.SECONDS.between(Instant.now(), expiresAt)
                .toInt()
                .coerceAtLeast(0)
            secondsRemaining = remaining
            if (remaining <= AUTO_REFRESH_THRESHOLD_SECONDS && !autoRefreshed && !currentLoading) {
                autoRefreshed = true
                currentOnRefresh()
                keepTicking = false
            } else if (remaining == 0) {
                keepTicking = false
            } else {
                delay(COUNTDOWN_TICK_MS)
            }
        }
    }

    AlertDialog(
        modifier = modifier,
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xs)) {
                Text(
                    text = stringResource(R.string.event_qr_dialog_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = eventTitle,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Md),
            ) {
                Text(
                    text = stringResource(R.string.event_qr_dialog_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                when {
                    loading && qr == null -> {
                        Spacer(Modifier.height(UthDimens.Spacing.Sm))
                        CircularProgressIndicator(modifier = Modifier.size(UthDimens.Size.Progress))
                        Text(
                            text = stringResource(R.string.event_qr_loading),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }

                    errorMessage != null && qr == null -> {
                        Text(
                            text = errorMessage,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                            textAlign = TextAlign.Center,
                        )
                        Button(onClick = onRefresh, enabled = !loading) {
                            Text(stringResource(R.string.common_retry))
                        }
                    }

                    qr != null -> {
                        EventQrMatrixBox(payload = qr.token)
                        EventQrCountdownRibbon(secondsRemaining = secondsRemaining)
                        errorMessage?.let { msg ->
                            Text(
                                text = msg,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (qr != null) {
                OutlinedButton(onClick = onRefresh, enabled = !loading) {
                    Text(stringResource(R.string.event_qr_refresh))
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.event_close))
            }
        },
    )
}

@Composable
private fun EventQrMatrixBox(
    payload: String,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val light = UthTheme.extendedColors.isLight
    val paper = if (light) colors.surface else colors.onSurface
    val ink = if (light) colors.onSurface else colors.surface
    val matrix = remember(payload) { encodeTicketQr(payload) }

    Box(
        modifier = modifier
            .size(UthDimens.Size.QrMin)
            .clip(MaterialTheme.shapes.medium)
            .background(paper)
            .border(UthDimens.Size.Stroke, colors.outlineVariant, MaterialTheme.shapes.medium),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawEventQrCorners(
                color = colors.primary,
                inset = UthDimens.Spacing.Sm.toPx(),
                arm = UthDimens.Size.QrDesignator.toPx(),
                stroke = UthDimens.Size.StrokeFocused.toPx(),
            )
        }
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .padding(UthDimens.Spacing.Xl),
        ) {
            drawRect(paper)
            val cell = size.minDimension / matrix.width
            val left = (size.width - matrix.width * cell) / 2f
            val top = (size.height - matrix.height * cell) / 2f
            for (row in 0 until matrix.height) {
                for (column in 0 until matrix.width) {
                    if (matrix[column, row]) {
                        drawRect(ink, Offset(left + column * cell, top + row * cell), Size(cell, cell))
                    }
                }
            }
        }
    }
}

@Composable
private fun EventQrCountdownRibbon(
    secondsRemaining: Int,
    modifier: Modifier = Modifier,
) {
    val extended = UthTheme.extendedColors
    Row(
        modifier = modifier
            .clip(MaterialTheme.shapes.extraSmall)
            .background(extended.surfaceSubtle)
            .padding(horizontal = UthDimens.Spacing.Md, vertical = UthDimens.Spacing.Xs),
        horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(UthDimens.Size.IndicatorDot)
                .clip(MaterialTheme.shapes.extraSmall)
                .background(extended.success),
        )
        Text(
            text = stringResource(R.string.event_qr_countdown, secondsRemaining),
            style = MaterialTheme.typography.labelSmall,
            color = extended.textSecondary,
            maxLines = 1,
        )
    }
}

private fun DrawScope.drawEventQrCorners(
    color: Color,
    inset: Float,
    arm: Float,
    stroke: Float,
) {
    val corners = listOf(
        Triple(Offset(inset, inset), 1f, 1f),
        Triple(Offset(size.width - inset, inset), -1f, 1f),
        Triple(Offset(inset, size.height - inset), 1f, -1f),
        Triple(Offset(size.width - inset, size.height - inset), -1f, -1f),
    )
    corners.forEach { (origin, stepX, stepY) ->
        drawLine(color, origin, Offset(origin.x + stepX * arm, origin.y), strokeWidth = stroke)
        drawLine(color, origin, Offset(origin.x, origin.y + stepY * arm), strokeWidth = stroke)
    }
}
