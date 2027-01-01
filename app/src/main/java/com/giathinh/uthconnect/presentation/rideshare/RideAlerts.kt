package com.giathinh.uthconnect.presentation.rideshare

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavHostController
import androidx.navigation.compose.currentBackStackEntryAsState
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.domain.model.RideMatchStatus
import com.giathinh.uthconnect.domain.model.RideMatchSummary
import com.giathinh.uthconnect.presentation.rideshare.map.formatRideDeparture

@Composable
internal fun RideAlerts(
    userId: String,
    navController: NavHostController,
    viewModel: RideAlertViewModel = hiltViewModel(),
) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val entry by navController.currentBackStackEntryAsState()
    val alert by viewModel.current.collectAsStateWithLifecycle()
    DisposableEffect(viewModel, userId) { onDispose { viewModel.clear() } }
    LaunchedEffect(lifecycle, viewModel, userId) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            viewModel.watch(userId) {
                navController.currentBackStackEntry?.let {
                    if (it.destination.hasRoute<RideShareDestination>()) it.savedStateHandle[RIDE_POSTED] = true
                }
            }
        }
    }
    val item = alert?.takeUnless { entry?.destination?.hasRoute<RideTrackingDestination>() == true } ?: return
    if (entry?.arguments?.getString("matchId") == item.id) {
        LaunchedEffect(item) { viewModel.dismiss() }
        return
    }
    RideAlertDialog(item, viewModel::dismiss) {
        viewModel.dismiss()
        navController.navigate(RideMatchDestination(item.id)) { launchSingleTop = true }
    }
}

@Composable
internal fun RideAlertDialog(item: RideMatchSummary, dismiss: () -> Unit, open: () -> Unit) {
    val incoming = item.status == RideMatchStatus.PENDING
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text(stringResource(if (incoming) R.string.ride_incoming else R.string.ride_connected)) },
        text = {
            Text(
                listOfNotNull(item.counterpartName, item.areaLabel, item.departureAt?.let(::formatRideDeparture))
                    .filter(String::isNotBlank).joinToString(" · "),
            )
        },
        confirmButton = {
            TextButton(onClick = open) {
                Text(stringResource(if (incoming) R.string.ride_inspect else R.string.ride_view_match))
            }
        },
        dismissButton = {
            TextButton(onClick = dismiss) { Text(stringResource(R.string.ride_later)) }
        },
    )
}
