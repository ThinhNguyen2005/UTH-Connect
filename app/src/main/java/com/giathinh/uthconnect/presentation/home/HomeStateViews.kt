package com.giathinh.uthconnect.presentation.home

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Warning
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.component.UthEmptyState
import com.giathinh.uthconnect.core.designsystem.component.UthSkeletonBlock
import com.giathinh.uthconnect.core.designsystem.component.rememberUthSkeletonProgress
import com.giathinh.uthconnect.core.designsystem.theme.UthDimens

/**
 * Skeleton theo mục 4.2: khối `SurfaceSubtle` đúng kích thước nội dung thật (ảnh bìa +
 * 3 dòng tin) để layout không nhảy khi dữ liệu về, cộng shimmer `Motion.ShimmerMillis`.
 * Nhịp shimmer do cha giữ để mọi khối sáng cùng lúc thay vì lệch pha. Nhãn cho TalkBack
 * để cả khối không thành một vùng vô nghĩa.
 */
@Composable
internal fun HomeLoading(modifier: Modifier = Modifier) {
    val label = stringResource(R.string.home_loading)
    val shimmerProgress = rememberUthSkeletonProgress()

    Column(
        modifier = modifier
            .fillMaxWidth()
            .semantics { contentDescription = label }
            .padding(
                start = UthDimens.Spacing.Xl,
                end = UthDimens.Spacing.Xl,
                top = UthDimens.Spacing.Xl,
                bottom = UthDimens.Spacing.Xl,
            ),
    ) {
        UthSkeletonBlock(
            progress = shimmerProgress,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(UthDimens.Layout.CoverAspectRatio),
        )
        Spacer(Modifier.height(UthDimens.Spacing.Xl))
        // Shimmer cho Khối Sự kiện
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            UthSkeletonBlock(
                progress = shimmerProgress,
                modifier = Modifier
                    .fillMaxWidth(UthDimens.Layout.HomeSkeletonMetadataFraction)
                    .height(UthDimens.Spacing.Lg),
            )
            UthSkeletonBlock(
                progress = shimmerProgress,
                modifier = Modifier
                    .fillMaxWidth(UthDimens.Layout.HomeSkeletonMetadataFraction)
                    .height(UthDimens.Spacing.Md),
            )
        }
        Spacer(Modifier.height(UthDimens.Spacing.Sm))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Md),
        ) {
            repeat(2) {
                UthSkeletonBlock(
                    progress = shimmerProgress,
                    modifier = Modifier
                        .weight(1f)
                        .aspectRatio(UthDimens.Layout.CoverAspectRatio),
                )
            }
        }
        Spacer(Modifier.height(UthDimens.Spacing.Xl))
        repeat(UthDimens.Layout.HomeSkeletonRowCount) { index ->
            if (index > 0) Spacer(Modifier.height(UthDimens.Spacing.Lg))
            Row(modifier = Modifier.fillMaxWidth()) {
                UthSkeletonBlock(
                    progress = shimmerProgress,
                    modifier = Modifier.size(UthDimens.Size.Thumbnail),
                )
                Spacer(Modifier.width(UthDimens.Spacing.Md))
                Column(modifier = Modifier.weight(1f)) {
                    UthSkeletonBlock(
                        progress = shimmerProgress,
                        modifier = Modifier
                            .fillMaxWidth(UthDimens.Layout.HomeSkeletonTitleFraction)
                            .height(UthDimens.Spacing.Md),
                    )
                    Spacer(Modifier.height(UthDimens.Spacing.Sm))
                    UthSkeletonBlock(
                        progress = shimmerProgress,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(UthDimens.Spacing.Md),
                    )
                    Spacer(Modifier.height(UthDimens.Spacing.Sm))
                    UthSkeletonBlock(
                        progress = shimmerProgress,
                        modifier = Modifier
                            .fillMaxWidth(UthDimens.Layout.HomeSkeletonMetadataFraction)
                            .height(UthDimens.Spacing.Sm),
                    )
                }
            }
        }
    }
}

/** enum → chuỗi đặt ở UI: ViewModel không được cầm `@StringRes`. */
@Composable
internal fun HomeError(onRetry: () -> Unit, modifier: Modifier = Modifier) {
    UthEmptyState(
        title = stringResource(R.string.home_error_title),
        body = stringResource(R.string.home_error_body),
        icon = Icons.Filled.Warning,
        actionLabel = stringResource(R.string.common_retry),
        onAction = onRetry,
        modifier = modifier,
    )
}

@Composable
internal fun HomeEmpty(modifier: Modifier = Modifier) {
    UthEmptyState(
        title = stringResource(R.string.home_empty_title),
        body = stringResource(R.string.home_empty_body),
        icon = Icons.Filled.Notifications,
        modifier = modifier,
    )
}
