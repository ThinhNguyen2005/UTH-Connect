package com.giathinh.uthconnect.presentation.rideshare.mine

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.presentation.rideshare.match.labelRes

@Composable
fun MyRideActivityRoute(
    onNavigateBack: () -> Unit,
    onOpenMatch: (matchId: String) -> Unit,
    onExploreMap: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: MyRideActivityViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbars = remember { SnackbarHostState() }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.onAction(MyRideActivityAction.Refresh)
    }

    LaunchedEffect(viewModel, context) {
        viewModel.events.collect { event ->
            when (event) {
                MyRideActivityEvent.PostCancelled -> {
                    snackbars.showSnackbar(context.getString(R.string.rideshare_activity_cancel_post_success))
                }

                is MyRideActivityEvent.ShowFailure -> {
                    snackbars.showSnackbar(context.getString(event.failure.labelRes()))
                }
            }
        }
    }

    MyRideActivityScreen(
        uiState = uiState,
        onAction = viewModel::onAction,
        onNavigateBack = onNavigateBack,
        onOpenMatch = onOpenMatch,
        onExploreMap = onExploreMap,
        snackbarHostState = snackbars,
        modifier = modifier,
    )
}
