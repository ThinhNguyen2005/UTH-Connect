package com.giathinh.uthconnect.core.designsystem.component

import android.animation.ValueAnimator
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.giathinh.uthconnect.R

@Composable
internal fun UthPullToRefreshBox(
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val state = rememberPullToRefreshState()
    val label = stringResource(R.string.common_refreshing)
    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = onRefresh,
        modifier = modifier,
        state = state,
        indicator = {
            val anchor = Modifier.align(Alignment.TopCenter).uthRefreshFeedback(isRefreshing, label)
            if (ValueAnimator.areAnimatorsEnabled()) {
                PullToRefreshDefaults.Indicator(
                    state = state,
                    isRefreshing = isRefreshing,
                    containerColor = MaterialTheme.colorScheme.primary,
                    color = MaterialTheme.colorScheme.onPrimary,
                    modifier = anchor,
                )
            } else {
                UthStaticRefreshIndicator(state, isRefreshing, modifier = anchor)
            }
        },
        content = content,
    )
}
