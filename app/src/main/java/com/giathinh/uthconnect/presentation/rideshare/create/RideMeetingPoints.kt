package com.giathinh.uthconnect.presentation.rideshare.create

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.theme.UthDimens
import com.giathinh.uthconnect.domain.model.GeoPoint
import com.giathinh.uthconnect.domain.model.RideDirection
import com.giathinh.uthconnect.domain.model.RideShareRules
import com.giathinh.uthconnect.domain.model.RideTiming
import com.giathinh.uthconnect.domain.model.UthCampus
import java.time.Instant
import java.time.temporal.ChronoUnit

// Approximate meeting areas, not addresses. The map picker remains available for fine tuning.
// OSM nodes 2899907852, 11586280334 and Vietmap (Ga Metro Bến Thành).
private val meetingPoints = mapOf(
    "Hàng Xanh" to GeoPoint(10.80139, 106.71139),
    "Ga Bến xe Suối Tiên" to GeoPoint(10.87961, 106.81407),
    "Ga Bến Thành" to GeoPoint(10.770372, 106.696895),
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RideMeetingPoints(state: CreateRidePostUiState, onAction: (CreateRidePostAction) -> Unit) {
    Text(stringResource(R.string.ride_spots), style = MaterialTheme.typography.labelLarge)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm)) {
        meetingPoints.forEach { (name, point) ->
            FilterChip(
                selected = state.pickedLocation == point,
                onClick = {
                    onAction(CreateRidePostAction.ChangeLocation(point.latitude, point.longitude, name))
                    onAction(CreateRidePostAction.ChangeAreaLabel(name))
                },
                label = { Text(name) },
            )
        }
    }
}

internal fun CreateRidePostUiState.withRideDestination(
    campus: String?,
    eventStart: Long,
    now: Instant,
    directionArg: String? = null,
): CreateRidePostUiState {
    val target = UthCampus.entries.find { it.name == campus }
    val route = RideDirection.entries.find { it.name == directionArg } ?: direction
    val preset = when (route) {
        RideDirection.TO_CAMPUS -> copy(direction = route, destinationCampus = target ?: destinationCampus)

        RideDirection.FROM_CAMPUS -> copy(direction = route, originCampus = target ?: originCampus)

        RideDirection.CAMPUS_TO_CAMPUS -> copy(
            direction = route,
            originCampus = target ?: originCampus,
            destinationCampus = UthCampus.entries.first { it != (target ?: originCampus) },
        )
    }
    val departure = Instant.ofEpochMilli(eventStart).minus(1, ChronoUnit.HOURS)
    if (departure <= now || !RideShareRules.isDepartureAllowed(RideTiming.SCHEDULED, departure, now)) return preset
    val local = departure.atZone(RideShareRules.HO_CHI_MINH_ZONE)
    return preset.copy(
        timing = RideTiming.SCHEDULED,
        dayOffset = if (local.toLocalDate() == now.atZone(local.zone).toLocalDate()) 0 else 1,
        hour = local.hour,
        minute = local.minute,
    )
}
