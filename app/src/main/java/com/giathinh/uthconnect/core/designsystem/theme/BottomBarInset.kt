package com.giathinh.uthconnect.core.designsystem.theme

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.unit.dp

/**
 * Khoảng đệm đáy dành riêng cho nội dung cuộn của 4 tab cấp 1 để thẻ cuối
 * cuộn thoát hoàn toàn lên trên thanh điều hướng kính mờ nổi (`UthFrostedBottomBar`),
 * trong khi nội dung phía trên vẫn trượt mượt bên dưới lớp kính bán trong suốt.
 */
val LocalUthBottomBarPadding = compositionLocalOf { 0.dp }
