package com.giathinh.uthconnect.core.designsystem.component

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics

internal fun Modifier.uthRefreshFeedback(isRefreshing: Boolean, label: String): Modifier = semantics {
    if (isRefreshing) {
        contentDescription = label
        liveRegion = LiveRegionMode.Polite
    }
}

@Composable
internal fun UthStaticRefreshIndicator(
    state: PullToRefreshState,
    isRefreshing: Boolean,
    modifier: Modifier = Modifier,
) {
    PullToRefreshDefaults.IndicatorBox(
        state = state,
        isRefreshing = isRefreshing,
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.primary,
    ) {
        Text("…", color = MaterialTheme.colorScheme.onPrimary)
    }
}
