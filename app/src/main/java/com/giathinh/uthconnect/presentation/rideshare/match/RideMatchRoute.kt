package com.giathinh.uthconnect.presentation.rideshare.match

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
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
import com.giathinh.uthconnect.domain.model.RideMatchDetails
import com.giathinh.uthconnect.domain.model.RideMatchSummary
import com.giathinh.uthconnect.domain.model.RideRole
import com.giathinh.uthconnect.domain.model.ZaloLink
import com.giathinh.uthconnect.presentation.common.map.UthOsmConfig

@Composable
fun RideMatchRoute(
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

    RideMatchScreen(
        ratingCard = { completed -> RideRatingCard(rating, completed, ratings::load) },
        uiState = uiState,
        onAction = viewModel::onAction,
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

        is RideMatchUiEvent.ShareTrip -> shareTrip(context, event.match, event.details, snackbars)

        RideMatchUiEvent.ReportSubmitted -> {
            snackbars.showSnackbar(context.getString(R.string.rideshare_report_success))
        }

        RideMatchUiEvent.UserBlocked -> {
            snackbars.showSnackbar(context.getString(R.string.rideshare_block_success))
            onNavigateBack()
        }
    }
}

private suspend fun shareTrip(
    context: Context,
    match: RideMatchSummary,
    details: RideMatchDetails?,
    snackbars: SnackbarHostState,
) {
    val companionRole = resolveCompanionRole(match)
    val routeLabel = formatRideRoute(
        context = context,
        direction = match.direction,
        originCampus = match.originCampus,
        destinationCampus = match.destinationCampus,
        areaLabel = match.areaLabel,
    )
    val shareText = RideTripShare.buildText(
        counterpartName = match.counterpartName,
        roleLabel = companionRole?.let { context.getString(it.shortLabelRes()) }.orEmpty(),
        vehiclePlate = details?.vehiclePlate,
        plateFallback = context.getString(R.string.rideshare_share_plate_unknown),
        pickupLabel = details?.exactAddress.orEmpty().ifBlank { match.areaLabel },
        routeLabel = routeLabel,
        departureAt = match.departureAt,
        template = context.getString(R.string.rideshare_share_template),
    )
    val sendIntent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, shareText)
    }
    val chooser = Intent.createChooser(sendIntent, context.getString(R.string.rideshare_share_sheet_title))
    openExternal(context, chooser, snackbars)
}

private fun resolveCompanionRole(match: RideMatchSummary): RideRole? {
    val targetRole = match.targetRole ?: return null
    return if (match.isTargetAuthor) {
        if (targetRole == RideRole.DRIVER) RideRole.PASSENGER else RideRole.DRIVER
    } else {
        targetRole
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
