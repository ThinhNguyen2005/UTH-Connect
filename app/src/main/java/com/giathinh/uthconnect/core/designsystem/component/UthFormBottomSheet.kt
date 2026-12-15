package com.giathinh.uthconnect.core.designsystem.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.theme.UthDimens
import com.giathinh.uthconnect.core.designsystem.theme.UthPreview

/**
 * Sheet chuẩn để điền thông tin (`docs/Design-system.md` mục 4.10):
 * - Mở thẳng toàn phần (`skipPartiallyExpanded = true`).
 * - Header và hàng nút [footer] cố định bên ngoài vùng cuộn, kết hợp
 *   `navigationBarsPadding().imePadding()` để bàn phím ảo không che nội dung hoặc nút bấm.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UthFormBottomSheet(
    title: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    dismissEnabled: Boolean = true,
    closeContentDescription: String = stringResource(R.string.common_close),
    footerBanner: (@Composable () -> Unit)? = null,
    footer: @Composable RowScope.() -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val currentDismissEnabled by rememberUpdatedState(dismissEnabled)
    val sheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = { targetValue ->
            currentDismissEnabled || targetValue != SheetValue.Hidden
        },
    )

    ModalBottomSheet(
        onDismissRequest = { if (dismissEnabled) onDismiss() },
        modifier = modifier,
        sheetState = sheetState,
        properties = ModalBottomSheetProperties(shouldDismissOnBackPress = dismissEnabled),
        shape = MaterialTheme.shapes.large,
        containerColor = MaterialTheme.colorScheme.surface,
        dragHandle = { BottomSheetDefaults.DragHandle() },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        start = UthDimens.Spacing.Xl,
                        end = UthDimens.Spacing.Md,
                        bottom = UthDimens.Spacing.Sm,
                    ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.semantics { heading() },
                    )
                    if (!subtitle.isNullOrBlank()) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                IconButton(
                    enabled = dismissEnabled,
                    onClick = onDismiss,
                    modifier = Modifier.size(UthDimens.Size.MinTouchTarget),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = closeContentDescription,
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(
                        horizontal = UthDimens.Spacing.Xl,
                        vertical = UthDimens.Spacing.Sm,
                    ),
                verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Md),
                content = content,
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            if (footerBanner != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            start = UthDimens.Spacing.Xl,
                            end = UthDimens.Spacing.Xl,
                            top = UthDimens.Spacing.Sm,
                        ),
                ) {
                    footerBanner()
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        horizontal = UthDimens.Spacing.Xl,
                        vertical = UthDimens.Spacing.Md,
                    ),
                horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Md),
                verticalAlignment = Alignment.CenterVertically,
                content = footer,
            )
        }
    }
}

@Preview(name = "form bottom sheet light", showBackground = true)
@Composable
internal fun UthFormBottomSheetLightPreview() = UthPreview(darkTheme = false) {
    UthFormBottomSheet(
        title = "Khôi phục mật khẩu",
        subtitle = "Nhập email sinh viên để nhận liên kết đặt lại",
        onDismiss = {},
        footer = {
            OutlinedButton(
                onClick = {},
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = UthDimens.Size.ButtonHeight),
            ) {
                Text("Hủy")
            }
            Button(
                onClick = {},
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = UthDimens.Size.ButtonHeight),
            ) {
                Text("Gửi")
            }
        },
    ) {
        OutlinedTextField(
            value = "sinhvien@ut.edu.vn",
            onValueChange = {},
            label = { Text("Email sinh viên") },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Preview(name = "form bottom sheet dark", showBackground = true)
@Composable
internal fun UthFormBottomSheetDarkPreview() = UthPreview(darkTheme = true) {
    UthFormBottomSheet(
        title = "Báo cáo sự cố",
        onDismiss = {},
        footer = {
            Button(
                onClick = {},
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = UthDimens.Size.ButtonHeight),
            ) {
                Text("Gửi báo cáo")
            }
        },
    ) {
        OutlinedTextField(
            value = "",
            onValueChange = {},
            label = { Text("Tiêu đề sự cố") },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
