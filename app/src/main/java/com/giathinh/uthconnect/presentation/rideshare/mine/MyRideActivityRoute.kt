package com.giathinh.uthconnect.presentation.rideshare.mine

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.presentation.rideshare.match.labelRes
import kotlinx.coroutines.flow.merge

@Composable
fun MyRideActivityRoute(
    onNavigateBack: () -> Unit,
    onOpenMatch: (matchId: String) -> Unit,
    onExploreMap: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: MyRideActivityViewModel = hiltViewModel(),
) {
    val weekly: WeeklyRideViewModel = hiltViewModel()
    val schedules by weekly.schedules.collectAsStateWithLifecycle()
    val busy by weekly.busy.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<String?>(null) }
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbars = remember { SnackbarHostState() }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        weekly.refresh()
        viewModel.onAction(MyRideActivityAction.Refresh)
    }

    LaunchedEffect(viewModel, context) {
        merge(viewModel.events, weekly.results).collect { event ->
            when (event) {
                MyRideActivityEvent.TripPublished -> {
                    viewModel.onAction(MyRideActivityAction.Refresh)
                    snackbars.showSnackbar(context.getString(R.string.ride_published))
                }

                MyRideActivityEvent.PostCancelled -> {
                    snackbars.showSnackbar(context.getString(R.string.rideshare_activity_cancel_post_success))
                }

                is MyRideActivityEvent.ShowFailure -> {
                    snackbars.showSnackbar(context.getString(event.failure.labelRes()))
                }
            }
        }
    }

    editing?.let { postId ->
        RideWeekdayDialog(
            initial = schedules.find { it.postId == postId }?.days.orEmpty(),
            dismiss = { editing = null },
            save = {
                editing = null
                weekly.setDays(postId, it)
            },
        )
    }
    MyRideActivityScreen(
        schedules = schedules,
        busy = busy,
        onEdit = { editing = it },
        onPublish = weekly::publish,
        uiState = uiState,
        onAction = viewModel::onAction,
        onNavigateBack = onNavigateBack,
        onOpenMatch = onOpenMatch,
        onExploreMap = onExploreMap,
        snackbarHostState = snackbars,
        modifier = modifier,
    )
}
