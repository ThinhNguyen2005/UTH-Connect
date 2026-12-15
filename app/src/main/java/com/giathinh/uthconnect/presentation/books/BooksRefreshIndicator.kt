package com.giathinh.uthconnect.presentation.books

import android.animation.ValueAnimator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.giathinh.uthconnect.R

internal const val BOOKS_REFRESH_INDICATOR_TAG = "books_refresh_indicator"

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun BooksRefreshIndicator(
    state: PullToRefreshState,
    isRefreshing: Boolean,
    modifier: Modifier = Modifier,
) {
    val refreshingLabel = stringResource(R.string.books_refreshing)
    val indicatorModifier = modifier.semantics {
        if (isRefreshing) contentDescription = refreshingLabel
    }.then(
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
        PullToRefreshDefaults.IndicatorBox(
            state = state,
            isRefreshing = isRefreshing,
            modifier = indicatorModifier,
            containerColor = colors.primary,
        ) {
            Text("…", color = colors.onPrimary)
        }
    }
}

internal fun BooksFailure.booksLoadFailureLabel(): Int = when (this) {
    BooksFailure.LOAD_NETWORK -> R.string.books_load_network
    BooksFailure.LOAD_FORBIDDEN -> R.string.books_load_forbidden
    BooksFailure.LOAD_SERVER -> R.string.books_load_server
    else -> R.string.books_error_title
}
