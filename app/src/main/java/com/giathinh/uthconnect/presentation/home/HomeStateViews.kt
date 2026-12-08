package com.giathinh.uthconnect.presentation.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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

@Composable
internal fun HomeLoading(modifier: Modifier = Modifier) {
    val label = stringResource(R.string.home_loading)
    val shimmerProgress = rememberUthSkeletonProgress()

    Column(
        modifier = modifier
            .fillMaxWidth()
            .semantics { contentDescription = label }
            .padding(vertical = UthDimens.Spacing.Md),
    ) {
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

@Composable
internal fun HomeError(onRetry: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.errorContainer,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = UthDimens.Spacing.Md),
            horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.home_error_title),
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodyMedium,
            )
            TextButton(onClick = onRetry) {
                Text(stringResource(R.string.common_retry), color = MaterialTheme.colorScheme.onErrorContainer)
            }
        }
    }
}

@Composable
internal fun HomeEmpty(filtered: Boolean, onClearFilter: () -> Unit, modifier: Modifier = Modifier) {
    UthEmptyState(
        title = stringResource(if (filtered) R.string.home_empty_category_title else R.string.home_empty_title),
        body = stringResource(if (filtered) R.string.home_empty_category_body else R.string.home_empty_body),
        icon = Icons.Filled.Notifications,
        actionLabel = if (filtered) stringResource(R.string.home_category_all) else null,
        onAction = if (filtered) onClearFilter else null,
        modifier = modifier,
    )
}
