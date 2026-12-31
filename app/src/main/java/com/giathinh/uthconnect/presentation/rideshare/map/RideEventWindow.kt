package com.giathinh.uthconnect.presentation.rideshare.map

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.giathinh.uthconnect.R
import java.time.Instant
import java.time.temporal.ChronoUnit

internal fun RideMapFilters.includesDeparture(departure: Instant, now: Instant = Instant.now()): Boolean {
    val start = eventStart?.let(Instant::ofEpochMilli) ?: return true
    return departure >= maxOf(now, start.minus(2, ChronoUnit.HOURS)) && departure < start
}

@Composable
internal fun RideShareMapUiState.mapSubtitle(): String = when {
    filters.eventStart != null -> stringResource(
        R.string.ride_event_window,
        formatRideDeparture(Instant.ofEpochMilli(filters.eventStart)),
    )

    mode == RideShareMapMode.MATCHING -> stringResource(R.string.rideshare_status_matching)

    else -> stringResource(R.string.rideshare_status_browse)
}
