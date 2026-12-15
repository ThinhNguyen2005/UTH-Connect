package com.giathinh.uthconnect.core.designsystem.component

import android.animation.ValueAnimator
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.giathinh.uthconnect.R

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun UthPullToRefreshBox(
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    refreshingLabel: String = stringResource(R.string.common_refreshing),
    indicatorTestTag: String? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val state = rememberPullToRefreshState()
    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = onRefresh,
        modifier = modifier,
        state = state,
        indicator = {
            val testTag = if (indicatorTestTag != null && (isRefreshing || state.distanceFraction > 0f)) {
                Modifier.testTag(indicatorTestTag)
            } else {
                Modifier
            }
            val anchor = Modifier
                .align(Alignment.TopCenter)
                .uthRefreshFeedback(isRefreshing, refreshingLabel)
                .then(testTag)
            if (ValueAnimator.areAnimatorsEnabled()) {
                PullToRefreshDefaults.LoadingIndicator(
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
