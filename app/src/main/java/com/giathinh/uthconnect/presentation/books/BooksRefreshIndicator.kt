package com.giathinh.uthconnect.presentation.books

import android.animation.ValueAnimator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.component.UthStaticRefreshIndicator
import com.giathinh.uthconnect.core.designsystem.component.uthRefreshFeedback

internal const val BOOKS_REFRESH_INDICATOR_TAG = "books_refresh_indicator"

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun BooksRefreshIndicator(
    state: PullToRefreshState,
    isRefreshing: Boolean,
    modifier: Modifier = Modifier,
) {
    val refreshingLabel = stringResource(R.string.books_refreshing)
    val indicatorModifier = modifier.uthRefreshFeedback(isRefreshing, refreshingLabel).then(
        if (isRefreshing || state.distanceFraction > 0f) Modifier.testTag(BOOKS_REFRESH_INDICATOR_TAG) else Modifier,
    )
    val colors = MaterialTheme.colorScheme
    if (ValueAnimator.areAnimatorsEnabled()) {
        PullToRefreshDefaults.LoadingIndicator(
            state = state,
            isRefreshing = isRefreshing,
            modifier = indicatorModifier,
            containerColor = colors.primary,
            color = colors.onPrimary,
        )
    } else {
        UthStaticRefreshIndicator(state, isRefreshing, modifier = indicatorModifier)
    }
}

internal fun BooksFailure.booksLoadFailureLabel(): Int = when (this) {
    BooksFailure.LOAD_NETWORK -> R.string.books_load_network
    BooksFailure.LOAD_FORBIDDEN -> R.string.books_load_forbidden
    BooksFailure.LOAD_SERVER -> R.string.books_load_server
    else -> R.string.books_error_title
}
