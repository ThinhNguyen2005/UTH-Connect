package com.giathinh.uthconnect.core.designsystem.component

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import com.giathinh.uthconnect.core.designsystem.theme.UthDimens
import com.giathinh.uthconnect.core.designsystem.theme.UthPreview
import com.giathinh.uthconnect.core.designsystem.theme.UthTheme

/**
 * Pill Tab hiện đại chuẩn Material 3 (`docs/Design-system.md` mục 4.4):
 * - Chiều cao hiển thị gọn `36.dp` ([UthDimens.Size.PillTabHeight]), tách riêng vùng chạm `48×48dp`
 *   qua [minimumInteractiveComponentSize] để không phình viên thuốc to thô.
 * - Không viền ngoài: chưa chọn dùng nền [UthExtendedColors.surfaceSubtle], đang chọn chuyển mượt
 *   (`180ms`) sang `primary` + `onPrimary` + icon `✓` + `semantics { selected }` (WCAG AA).
 */
@Composable
fun UthPillTab(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val ext = UthTheme.extendedColors

    val containerColor by animateColorAsState(
        targetValue = if (selected) colors.primary else ext.surfaceSubtle,
        animationSpec = tween(durationMillis = UthDimens.Motion.PillSelectMillis),
        label = "PillTabContainerColor",
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) colors.onPrimary else ext.textSecondary,
        animationSpec = tween(durationMillis = UthDimens.Motion.PillSelectMillis),
        label = "PillTabContentColor",
    )

    Surface(
        selected = selected,
        onClick = onClick,
        shape = UthDimens.Radius.PillShape,
        color = containerColor,
        contentColor = contentColor,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .height(UthDimens.Size.PillTabHeight)
            .semantics { this.selected = selected },
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(
                start = if (selected) UthDimens.Spacing.Md else UthDimens.Spacing.Lg,
                end = UthDimens.Spacing.Lg,
            ),
        ) {
            if (selected) {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = null,
                    modifier = Modifier.size(UthDimens.Size.IconCompact),
                )
                Spacer(Modifier.width(UthDimens.Spacing.Xs))
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

@Preview(name = "pill tabs light", showBackground = true)
@Composable
internal fun UthPillTabLightPreview() = UthPreview(darkTheme = false) {
    Row(
        modifier = Modifier.padding(UthDimens.Spacing.Lg),
        horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
    ) {
        UthPillTab(label = "Tất cả", selected = true, onClick = {})
        UthPillTab(label = "Đào tạo", selected = false, onClick = {})
        UthPillTab(label = "Đoàn – Hội", selected = false, onClick = {})
    }
}

@Preview(name = "pill tabs dark", showBackground = true)
@Composable
internal fun UthPillTabDarkPreview() = UthPreview(darkTheme = true) {
    Row(
        modifier = Modifier.padding(UthDimens.Spacing.Lg),
        horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
    ) {
        UthPillTab(label = "Tất cả", selected = true, onClick = {})
        UthPillTab(label = "Đào tạo", selected = false, onClick = {})
    }
}
