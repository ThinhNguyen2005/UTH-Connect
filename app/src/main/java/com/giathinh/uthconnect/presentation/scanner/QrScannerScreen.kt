package com.giathinh.uthconnect.presentation.scanner

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.theme.ScannerNeutralBanner
import com.giathinh.uthconnect.core.designsystem.theme.ScannerPreviewBackground
import com.giathinh.uthconnect.core.designsystem.theme.ScannerTorchActive
import com.giathinh.uthconnect.core.designsystem.theme.UthDimens
import com.giathinh.uthconnect.core.designsystem.theme.UthPreview

private const val CAMERA_HEIGHT_WEIGHT = 0.75f
private const val BOTTOM_HEIGHT_WEIGHT = 0.25f
private const val FRAME_TOP_FRACTION = 0.26f
private const val CORNER_RADIUS_DP = 24f
private const val CORNER_ARM_DP = 36f
private const val CORNER_STROKE_DP = 4f
private const val TOP_CONTROL_SCRIM_ALPHA = 0.45f
private const val ZOOM_PILL_BORDER_ALPHA = 0.28f

/**
 * Máy quét QR phong cách ZaloPay: camera tràn viền chiếm 3/4 trên (không top bar),
 * thanh điều khiển nổi gồm Đóng / Zoom `1x..10x` / Flash tia sét, 4 góc bo tròn
 * đặt xích lên trên, và vùng đen 1/4 dưới hiển thị rõ tài khoản đang quét.
 */
@Composable
fun QrScannerScreen(
    state: QrScannerUiState,
    onAction: (QrScannerAction) -> Unit,
    cameraPreview: @Composable (Modifier) -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier.fillMaxSize().background(Color.Black)) {
        if (state.permissionGranted && state.cameraError == null) {
            Column(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(CAMERA_HEIGHT_WEIGHT),
                ) {
                    cameraPreview(Modifier.fillMaxSize())
                    ScannerViewfinder(active = state.scanning)
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .height(UthDimens.Size.ScannerBottomScrimHeight)
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(Color.Transparent, Color.Black),
                                ),
                            ),
                    )
                    ScannerFloatingControls(
                        state = state,
                        onDismiss = { onAction(QrScannerAction.Dismiss) },
                        onCycleZoom = { onAction(QrScannerAction.CycleZoom) },
                        onToggleTorch = { onAction(QrScannerAction.ToggleTorch) },
                        modifier = Modifier.align(Alignment.TopCenter),
                    )
                }
                ScannerBottomPanel(
                    state = state,
                    onContinue = { onAction(QrScannerAction.ContinueScanning) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(BOTTOM_HEIGHT_WEIGHT),
                )
            }
        }
        when {
            !state.permissionGranted -> ScannerPermissionPanel(
                blocked = state.permissionBlocked,
                onAction = onAction,
            )

            state.cameraError != null -> ScannerCameraErrorPanel(
                message = state.cameraError.orEmpty(),
                onRetry = { onAction(QrScannerAction.RetryCamera) },
                onDismiss = { onAction(QrScannerAction.Dismiss) },
            )

            else -> Unit
        }
    }
}

/**
 * 4 góc bo tròn trắng như ZaloPay đặt ở phần trên của khung camera (không vẽ ô vuông kín).
 */
@Composable
private fun ScannerViewfinder(active: Boolean, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val sweep = remember { Animatable(0f) }
    if (active) {
        LaunchedEffect(Unit) {
            while (true) {
                sweep.snapTo(0f)
                sweep.animateTo(1f, tween(UthDimens.Motion.ScannerSweepMillis, easing = LinearEasing))
            }
        }
    }
    val side = UthDimens.Size.ScannerFrame
    Box(
        modifier = modifier
            .fillMaxSize()
            .drawBehind {
                val frame = side.toPx().coerceAtMost(size.width * 0.78f).coerceAtMost(size.height * 0.58f)
                val inset = ((size.width - frame) / 2f).coerceAtLeast(0f)
                val top = (size.height * FRAME_TOP_FRACTION).coerceAtMost(size.height - frame)
                val armPx = CORNER_ARM_DP.dp.toPx()
                val radiusPx = CORNER_RADIUS_DP.dp.toPx().coerceAtMost(armPx)
                val strokePx = CORNER_STROKE_DP.dp.toPx()

                drawRoundedCornerBrackets(
                    frameRect = Rect(offset = Offset(inset, top), size = Size(frame, frame)),
                    arm = armPx,
                    radius = radiusPx,
                    stroke = strokePx,
                    color = Color.White,
                )
                if (active) {
                    val margin = strokePx * 3f
                    val y = top + margin + (frame - margin * 2f) * sweep.value
                    drawLine(
                        color = colors.primary.copy(alpha = 0.85f),
                        start = Offset(inset + margin, y),
                        end = Offset(inset + frame - margin, y),
                        strokeWidth = strokePx * 0.7f,
                        cap = StrokeCap.Round,
                    )
                }
            },
    )
}

private fun DrawScope.drawRoundedCornerBrackets(
    frameRect: Rect,
    arm: Float,
    radius: Float,
    stroke: Float,
    color: Color,
) {
    val style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round)
    val left = frameRect.left
    val top = frameRect.top
    val right = frameRect.right
    val bottom = frameRect.bottom

    val path = Path().apply {
        // Top-left
        moveTo(left, top + arm)
        lineTo(left, top + radius)
        quadraticTo(left, top, left + radius, top)
        lineTo(left + arm, top)
        // Top-right
        moveTo(right - arm, top)
        lineTo(right - radius, top)
        quadraticTo(right, top, right, top + radius)
        lineTo(right, top + arm)
        // Bottom-left
        moveTo(left, bottom - arm)
        lineTo(left, bottom - radius)
        quadraticTo(left, bottom, left + radius, bottom)
        lineTo(left + arm, bottom)
        // Bottom-right
        moveTo(right - arm, bottom)
        lineTo(right - radius, bottom)
        quadraticTo(right, bottom, right, bottom - radius)
        lineTo(right, bottom - arm)
    }
    drawPath(path = path, color = color, style = style)
}

/** Điều khiển nổi trên camera: Đóng (trái) · Zoom 1x..10x (giữa) · Flash tia sét (phải). */
@Composable
private fun ScannerFloatingControls(
    state: QrScannerUiState,
    onDismiss: () -> Unit,
    onCycleZoom: () -> Unit,
    onToggleTorch: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val zoomLabel = "${state.zoomRatio.toInt().coerceAtLeast(1)}x"
    Row(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = UthDimens.Spacing.Sm, vertical = UthDimens.Spacing.Sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        IconButton(onClick = onDismiss) {
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = stringResource(R.string.scanner_close),
                tint = Color.White,
                modifier = Modifier.size(UthDimens.Size.ScannerCloseIcon),
            )
        }

        Surface(
            shape = RoundedCornerShape(50),
            color = Color.Black.copy(alpha = TOP_CONTROL_SCRIM_ALPHA),
            border = BorderStroke(UthDimens.Size.Stroke, Color.White.copy(alpha = ZOOM_PILL_BORDER_ALPHA)),
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .clickable(role = Role.Button, onClick = onCycleZoom),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = UthDimens.Spacing.Lg, vertical = UthDimens.Spacing.Sm),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_housing_camera),
                    contentDescription = stringResource(R.string.scanner_zoom),
                    tint = Color.White,
                    modifier = Modifier.size(UthDimens.Size.IconInline),
                )
                Text(
                    text = zoomLabel,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                )
            }
        }

        if (state.torchAvailable) {
            IconButton(
                onClick = onToggleTorch,
                modifier = Modifier.size(UthDimens.Size.ScannerIconButton),
            ) {
                Icon(
                    painter = painterResource(
                        if (state.torchOn) R.drawable.ic_scanner_torch_on else R.drawable.ic_scanner_torch_off,
                    ),
                    contentDescription = stringResource(R.string.scanner_torch),
                    tint = if (state.torchOn) ScannerTorchActive else Color.White,
                    modifier = Modifier.size(UthDimens.Size.ScannerTorchIcon),
                )
            }
        } else {
            Spacer(Modifier.size(UthDimens.Size.ScannerIconButton))
        }
    }
}

/** Vùng đen 1/4 phía dưới: hiển thị rõ tài khoản đang quét + gợi ý/đếm lượt hoặc kết quả quét. */
@Composable
private fun ScannerBottomPanel(
    state: QrScannerUiState,
    onContinue: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .background(Color.Black)
            .navigationBarsPadding()
            .padding(horizontal = UthDimens.Spacing.Xl, vertical = UthDimens.Spacing.Md),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        if (state.outcome != QrScannerOutcome.Idle) {
            ScannerResultBanner(state = state, onContinue = onContinue)
        } else {
            val roleLabel = state.accountRoleLabel ?: stringResource(R.string.scanner_role_student)
            Text(
                text = stringResource(R.string.scanner_account_role, roleLabel),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(UthDimens.Spacing.Xs))
            Text(
                text = if (state.checkedInCount > 0) {
                    state.countTextOverride ?: stringResource(R.string.scanner_count, state.checkedInCount)
                } else {
                    state.hintOverride ?: stringResource(R.string.scanner_hint)
                },
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.72f),
                textAlign = TextAlign.Center,
            )
        }
    }
}

/**
 * Bảng kết quả hiển thị trong vùng đen phía dưới khi đang xử lý hoặc đã có phản hồi server.
 */
@Composable
private fun ScannerResultBanner(
    state: QrScannerUiState,
    onContinue: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val container = when (state.outcome) {
        QrScannerOutcome.Success -> colors.secondaryContainer
        QrScannerOutcome.AlreadyCheckedIn -> colors.tertiaryContainer
        QrScannerOutcome.Failure -> colors.errorContainer
        else -> ScannerNeutralBanner
    }
    val onContainer = when (state.outcome) {
        QrScannerOutcome.Success -> colors.onSecondaryContainer
        QrScannerOutcome.AlreadyCheckedIn -> colors.onTertiaryContainer
        QrScannerOutcome.Failure -> colors.onErrorContainer
        else -> Color.White
    }
    val label = when (state.outcome) {
        QrScannerOutcome.Success -> stringResource(R.string.scanner_state_success)
        QrScannerOutcome.AlreadyCheckedIn -> stringResource(R.string.scanner_state_already_checked_in)
        QrScannerOutcome.Failure -> stringResource(R.string.scanner_state_failure)
        QrScannerOutcome.Processing -> stringResource(R.string.scanner_state_processing)
        QrScannerOutcome.Idle -> stringResource(R.string.scanner_state_idle)
    }
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = UthDimens.Radius.LgShape,
        color = container,
    ) {
        Row(
            modifier = Modifier.padding(UthDimens.Spacing.Lg),
            horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            when (state.outcome) {
                QrScannerOutcome.Processing -> CircularProgressIndicator(
                    modifier = Modifier.size(UthDimens.Size.ProgressInline),
                    strokeWidth = UthDimens.Size.ProgressInlineStroke,
                    color = onContainer,
                )

                QrScannerOutcome.Success -> Icon(
                    Icons.Default.Check,
                    contentDescription = null,
                    tint = onContainer,
                    modifier = Modifier.size(UthDimens.Size.Icon),
                )

                else -> Unit
            }
            Column(Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.titleMedium, color = onContainer)
                state.resultText?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = onContainer)
                }
            }
            if (state.outcome == QrScannerOutcome.Success ||
                state.outcome == QrScannerOutcome.AlreadyCheckedIn ||
                state.outcome == QrScannerOutcome.Failure
            ) {
                TextButton(onClick = onContinue) {
                    Text(stringResource(R.string.scanner_next), color = onContainer)
                }
            }
        }
    }
}

/** Toàn màn vì chưa có quyền thì camera chưa chạy, để nền đặc để chữ đủ tương phản. */
@Composable
private fun ScannerPermissionPanel(
    blocked: Boolean,
    onAction: (QrScannerAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(modifier = modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        Column(
            modifier = Modifier.fillMaxSize().padding(UthDimens.Spacing.Xl),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                stringResource(R.string.scanner_permission_title),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(UthDimens.Spacing.Lg))
            Text(
                text = stringResource(
                    if (blocked) R.string.scanner_permission_blocked else R.string.scanner_permission_body,
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(UthDimens.Spacing.Xxl))
            Button(
                onClick = {
                    onAction(if (blocked) QrScannerAction.OpenPermissionSettings else QrScannerAction.RequestPermission)
                },
                modifier = Modifier.fillMaxWidth().height(UthDimens.Size.ButtonHeight),
            ) {
                Text(
                    stringResource(
                        if (blocked) R.string.scanner_permission_settings else R.string.scanner_permission_grant,
                    ),
                )
            }
            TextButton(onClick = { onAction(QrScannerAction.Dismiss) }) { Text(stringResource(R.string.common_back)) }
        }
    }
}

/** Camera tồn tại nhưng từ chối bind (đang bị app khác giữ, thiếu camera sau…). */
@Composable
private fun ScannerCameraErrorPanel(
    message: String,
    onRetry: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(modifier = modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        Column(
            modifier = Modifier.fillMaxSize().padding(UthDimens.Spacing.Xl),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                stringResource(R.string.scanner_camera_error, message),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.error,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(UthDimens.Spacing.Xxl))
            Button(
                onClick = onRetry,
                modifier = Modifier.fillMaxWidth().height(UthDimens.Size.ButtonHeight),
            ) {
                Text(stringResource(R.string.scanner_camera_retry))
            }
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_back)) }
        }
    }
}

@Composable
private fun ScannerPreview(state: QrScannerUiState) = UthPreview {
    QrScannerScreen(
        state = state,
        onAction = {},
        cameraPreview = { previewModifier ->
            Box(
                previewModifier
                    .fillMaxSize()
                    .background(ScannerPreviewBackground),
            )
        },
    )
}

@Preview(name = "Scanner live light", showBackground = true)
@Composable
private fun ScannerLivePreview() = ScannerPreview(
    QrScannerUiState(
        permissionAsked = true,
        permissionGranted = true,
        torchAvailable = true,
        accountRoleLabel = "Sinh viên",
    ),
)

@Preview(name = "Scanner success light", showBackground = true)
@Composable
private fun ScannerSuccessPreview() = ScannerPreview(
    QrScannerUiState(
        permissionAsked = true,
        permissionGranted = true,
        outcome = QrScannerOutcome.Success,
        resultText = "Điểm danh thành công",
        checkedInCount = 7,
        torchAvailable = true,
        torchOn = true,
        zoomRatio = 2f,
        accountRoleLabel = "Admin",
    ),
)

@Preview(name = "Scanner permission light", showBackground = true)
@Composable
private fun ScannerPermissionPreview() = ScannerPreview(QrScannerUiState())
