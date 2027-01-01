package com.giathinh.uthconnect.presentation.rideshare.tracking

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.location.LocationManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.giathinh.uthconnect.BuildConfig
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.theme.UthDimens
import com.giathinh.uthconnect.data.ride.RideLocationService
import com.giathinh.uthconnect.domain.model.RideOperation
import com.giathinh.uthconnect.domain.model.RideUpdate
import com.giathinh.uthconnect.presentation.common.map.UthOsmConfig
import com.giathinh.uthconnect.presentation.rideshare.match.RideTripShare
import kotlinx.coroutines.launch

@Composable
private fun ObserveTrips(vm: RideTrackingViewModel) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(vm, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            launch { vm.poll() }
            launch { vm.watch() }
        }
    }
}

@Composable
fun CurrentRidesRoute(open: (String) -> Unit, vm: RideTrackingViewModel = hiltViewModel()) {
    ObserveTrips(vm)
    val state by vm.uiState.collectAsStateWithLifecycle()
    state.items.forEach { trip ->
        FilledTonalButton(
            onClick = { open(trip.id) },
            modifier = Modifier.fillMaxWidth().padding(horizontal = UthDimens.Spacing.Lg),
        ) { Text(stringResource(trip.phase.label()) + " · " + trip.name) }
    }
}

@Composable
fun RideTrackingRoute(
    back: () -> Unit,
    openMatch: (String) -> Unit,
    vm: RideTrackingViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val state by vm.uiState.collectAsStateWithLifecycle()
    var pending by remember { mutableStateOf<RideUpdate?>(null) }
    val contract = ActivityResultContracts.RequestMultiplePermissions()
    val permissions = rememberLauncherForActivityResult(contract) { grants ->
        if (grants.values.any { it } && context.getSystemService(LocationManager::class.java).isLocationEnabled) {
            pending?.let(vm::act)
        } else {
            Toast.makeText(context, R.string.rt_permission, Toast.LENGTH_LONG).show()
        }
        pending = null
    }
    ObserveTrips(vm)
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(vm, lifecycle) {
        UthOsmConfig.ensure(context)
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            vm.effects.collect {
                when (it) {
                    is TrackingEffect.Locate -> locationService(context, vm, it.action)
                    is TrackingEffect.Navigate -> it.child?.let(openMatch) ?: back()
                    is TrackingEffect.Share -> share(context, it.token)
                }
            }
        }
    }
    TrackingScreen(state, back, { openMatch(checkNotNull(vm.id)) }) { update ->
        when (update.operation) {
            RideOperation.GPS, RideOperation.HELP, RideOperation.ONCE -> {
                pending = update
                val fine = Manifest.permission.ACCESS_FINE_LOCATION
                permissions.launch(arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION, fine))
            }

            RideOperation.STOP_HELP, RideOperation.STOP_GPS -> {
                locationService(context, vm, update.operation)
                vm.act(update)
            }

            else -> vm.act(update)
        }
    }
}

private fun locationService(context: Context, vm: RideTrackingViewModel, action: RideOperation) {
    val help = action != RideOperation.GPS && action != RideOperation.STOP_GPS
    val intent = Intent(context, RideLocationService::class.java)
        .putExtra("id", vm.id).putExtra("user", vm.user)
        .putExtra("help", help).putExtra("once", action == RideOperation.ONCE)
    try {
        if (action == RideOperation.STOP_HELP || action == RideOperation.STOP_GPS) {
            context.startService(intent.setAction("stop"))
        } else {
            context.startForegroundService(intent)
        }
    } catch (ignored: IllegalStateException) {
        Toast.makeText(context, R.string.rt_permission, Toast.LENGTH_LONG).show()
        vm.act(RideUpdate(if (help) RideOperation.STOP_HELP else RideOperation.STOP_GPS))
    }
}

private fun share(context: Context, token: String) {
    val url = RideTripShare.link(BuildConfig.WEB_BASE_URL, token) ?: return
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, url)
    }
    try {
        context.startActivity(Intent.createChooser(intent, context.getString(R.string.rt_share_title)))
    } catch (ignored: ActivityNotFoundException) {
        Toast.makeText(context, R.string.rideshare_match_no_app, Toast.LENGTH_SHORT).show()
    }
}
