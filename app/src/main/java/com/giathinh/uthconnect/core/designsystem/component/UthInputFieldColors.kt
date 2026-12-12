package com.giathinh.uthconnect.core.designsystem.component

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.runtime.Composable
import com.giathinh.uthconnect.core.designsystem.theme.UthDimens
import com.giathinh.uthconnect.core.designsystem.theme.UthTheme

/**
 * Màu chuẩn cho `OutlinedTextField`: nền `surfaceSubtle` đồng nhất cả khi có lỗi,
 * viền `outline` đạt chuẩn tương phản WCAG 1.4.11 (>= 3:1) khi chưa focus và nổi `primary`
 * khi đang nhập (đồng bộ màn Đăng nhập, Hồ sơ và Đăng tin).
 */
@Composable
fun uthInputFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedContainerColor = UthTheme.extendedColors.surfaceSubtle,
    unfocusedContainerColor = UthTheme.extendedColors.surfaceSubtle,
    disabledContainerColor = UthTheme.extendedColors.surfaceSubtle.copy(
        alpha = UthDimens.Opacity.SubtleDivider,
    ),
    errorContainerColor = UthTheme.extendedColors.surfaceSubtle,
    focusedBorderColor = MaterialTheme.colorScheme.primary,
    unfocusedBorderColor = MaterialTheme.colorScheme.outline,
    focusedLeadingIconColor = MaterialTheme.colorScheme.primary,
    unfocusedLeadingIconColor = UthTheme.extendedColors.textSecondary,
)
