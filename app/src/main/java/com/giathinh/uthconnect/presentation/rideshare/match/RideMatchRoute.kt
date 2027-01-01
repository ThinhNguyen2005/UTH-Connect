package com.giathinh.uthconnect.presentation.rideshare.match

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.domain.model.RidePhase
import com.giathinh.uthconnect.domain.model.ZaloLink
import com.giathinh.uthconnect.presentation.common.map.UthOsmConfig
import com.giathinh.uthconnect.presentation.rideshare.tracking.RideTrackingRoute
import com.giathinh.uthconnect.presentation.rideshare.tracking.RideTrackingViewModel

@Composable
fun RideMatchRoute(
    onTrack: () -> Unit,
    onInvitationAccepted: (String) -> Unit,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: RideMatchViewModel = hiltViewModel(),
) {
    val ratings: RideRatingViewModel = hiltViewModel()
    val rating by ratings.uiState.collectAsStateWithLifecycle()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbars = remember { SnackbarHostState() }

    remember(context) { UthOsmConfig.ensure(context) }

    LaunchedEffect(viewModel, context) {
        viewModel.events.collect { event ->
            handleRideMatchEvent(
                event = event,
                context = context,
                snackbars = snackbars,
                onNavigateBack = onNavigateBack,
            )
        }
    }

    if (uiState.notFound) {
        val invitation: RideTrackingViewModel = hiltViewModel()
        val current by invitation.uiState.collectAsStateWithLifecycle()
        LaunchedEffect(invitation) { invitation.refresh() }
        if (!current.failed && current.ride == null) {
            LinearProgressIndicator()
            return
        }
        if (current.ride?.phase == RidePhase.INVITED) {
            RideTrackingRoute(onNavigateBack, onInvitationAccepted, invitation)
            return
        }
    }
    RideMatchScreen(
        ratingCard = { completed -> RideRatingCard(rating, completed, ratings::load) },
        uiState = uiState,
        onAction = { if (it == RideMatchAction.ShareTrip) onTrack() else viewModel.onAction(it) },
        onNavigateBack = onNavigateBack,
        snackbarHostState = snackbars,
        modifier = modifier,
    )
}

private suspend fun handleRideMatchEvent(
    event: RideMatchUiEvent,
    context: Context,
    snackbars: SnackbarHostState,
    onNavigateBack: () -> Unit,
) {
    when (event) {
        is RideMatchUiEvent.ShowFailure -> {
            snackbars.showSnackbar(context.getString(event.failure.labelRes()))
        }

        is RideMatchUiEvent.OpenDirections -> {
            val destination = event.location?.let { "${it.latitude},${it.longitude}" }
                ?: event.address
            val url = "https://www.google.com/maps/dir/?api=1&destination=" + Uri.encode(destination)
            openExternal(context, Intent(Intent.ACTION_VIEW, Uri.parse(url)), snackbars)
        }

        is RideMatchUiEvent.DialPhone -> {
            val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${event.phone}"))
            openExternal(context, intent, snackbars)
        }

        is RideMatchUiEvent.OpenZalo -> {
            if (ZaloLink.isValid(event.url)) {
                openExternal(context, Intent(Intent.ACTION_VIEW, Uri.parse(event.url)), snackbars)
            }
        }

        is RideMatchUiEvent.CopyAddress -> {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            clipboard?.setPrimaryClip(ClipData.newPlainText("ride_pickup_address", event.address))
            snackbars.showSnackbar(context.getString(R.string.rideshare_match_address_copied))
        }

        RideMatchUiEvent.ReportSubmitted -> {
            snackbars.showSnackbar(context.getString(R.string.rideshare_report_success))
        }

        RideMatchUiEvent.UserBlocked -> {
            snackbars.showSnackbar(context.getString(R.string.rideshare_block_success))
            onNavigateBack()
        }
    }
}

private suspend fun openExternal(
    context: Context,
    intent: Intent,
    snackbars: SnackbarHostState,
) {
    try {
        context.startActivity(intent)
    } catch (ignored: ActivityNotFoundException) {
        snackbars.showSnackbar(context.getString(R.string.rideshare_match_no_app))
    }
}
