package com.giathinh.uthconnect.presentation.rideshare.map

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.component.BadgeTone
import com.giathinh.uthconnect.core.designsystem.component.UthCard
import com.giathinh.uthconnect.core.designsystem.component.UthStatusBadge
import com.giathinh.uthconnect.core.designsystem.theme.UthDimens
import com.giathinh.uthconnect.core.designsystem.theme.UthTheme
import com.giathinh.uthconnect.domain.model.RideMatchStatus
import com.giathinh.uthconnect.domain.model.RideMatchSummary
import com.giathinh.uthconnect.domain.model.RidePostSummary
import com.giathinh.uthconnect.domain.model.RideRole
import com.giathinh.uthconnect.presentation.rideshare.match.formatRideRoute
import com.giathinh.uthconnect.presentation.rideshare.mine.MyRideMatchCard

@Composable
internal fun SearchHeader(state: RideShareMapUiState, act: (RideShareMapAction) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm)) {
        if (state.myOpenPost == null) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm)) {
                listOf(RideRole.PASSENGER, RideRole.DRIVER).forEach { role ->
                    val driving = role == RideRole.DRIVER
                    val target = if (driving) RideRole.PASSENGER else RideRole.DRIVER
                    FilterChip(
                        modifier = Modifier.weight(1f),
                        selected = state.myRole == role,
                        onClick = { act(RideShareMapAction.ApplyFilters(state.filters.copy(role = target))) },
                        label = {
                            Text(stringResource(if (driving) R.string.ride_driver else R.string.ride_passenger))
                        },
                        leadingIcon = {
                            Icon(
                                painterResource(if (driving) R.drawable.ic_ride_car else R.drawable.ic_ride_location),
                                contentDescription = null,
                                modifier = Modifier.size(UthDimens.Size.IconInline),
                            )
                        },
                    )
                }
            }
            FilterSummary(state, act)
            if (state.myRole == RideRole.DRIVER) {
                Text(
                    stringResource(R.string.ride_route_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = UthTheme.extendedColors.textSecondary,
                )
            }
        } else {
            SearchInProgress(state.myOpenPost, act)
        }
    }
}

@Composable
private fun FilterSummary(state: RideShareMapUiState, act: (RideShareMapAction) -> Unit) {
    Surface(
        onClick = { act(RideShareMapAction.OpenFilterSheet) },
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
    ) {
        Row(
            Modifier.fillMaxWidth().padding(UthDimens.Spacing.Md),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
        ) {
            Icon(
                painterResource(R.drawable.ic_ride_filter),
                contentDescription = stringResource(R.string.rideshare_action_filter),
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(UthDimens.Size.IconInline),
            )
            Column(Modifier.weight(1f)) {
                Text(stringResource(state.filters.direction.labelRes()), style = MaterialTheme.typography.labelLarge)
                Text(
                    stringResource(state.filters.campus.rideFullLabelRes()),
                    style = MaterialTheme.typography.bodyMedium,
                )
                if (state.filters.eventStart != null) {
                    Text(state.mapSubtitle(), style = MaterialTheme.typography.bodySmall)
                }
            }
            Text(
                stringResource(R.string.rideshare_action_filter),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
private fun SearchInProgress(post: RidePostSummary, act: (RideShareMapAction) -> Unit) {
    UthCard(onClick = { act(RideShareMapAction.OpenMyActivity) }, modifier = Modifier.fillMaxWidth()) {
        UthStatusBadge(
            text = stringResource(
                if (post.role == RideRole.DRIVER) R.string.ride_looking_passenger else R.string.ride_looking_driver,
            ),
            tone = BadgeTone.Info,
            icon = null,
        )
        Text(
            listOf(post.areaLabel, stringResource(post.direction.labelRes()))
                .filter(String::isNotBlank).joinToString(" · "),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(vertical = UthDimens.Spacing.Sm),
        )
        Text(formatRideDeparture(post.departureAt), style = MaterialTheme.typography.bodyMedium)
        TextButton(onClick = { act(RideShareMapAction.OpenMyActivity) }) {
            Text(stringResource(R.string.rideshare_action_my_activity))
        }
    }
}

internal fun LazyListScope.tripSections(state: RideShareMapUiState, act: (RideShareMapAction) -> Unit) {
    val active = state.matches.filter { it.status == RideMatchStatus.CONFIRMED }
    val waiting = state.matches.filter { it.status == RideMatchStatus.PENDING }
    if (active.isNotEmpty()) {
        item { Text(stringResource(R.string.ride_connected), style = MaterialTheme.typography.titleLarge) }
        items(active, key = { it.id }) { match ->
            ConnectedTrip(match, act)
        }
    }
    if (waiting.isNotEmpty()) {
        item { Text(stringResource(R.string.ride_invites), style = MaterialTheme.typography.titleMedium) }
        items(waiting, key = { it.id }) { match ->
            MyRideMatchCard(match, onClick = { act(RideShareMapAction.OpenMatch(match.id)) })
        }
    }
}

@Composable
private fun ConnectedTrip(match: RideMatchSummary, act: (RideShareMapAction) -> Unit) {
    val driving = (match.targetRole == RideRole.DRIVER) == match.isTargetAuthor
    UthCard(modifier = Modifier.fillMaxWidth()) {
        UthStatusBadge(
            text = stringResource(if (driving) R.string.ride_match_driver else R.string.ride_match_rider),
            tone = BadgeTone.Success,
            icon = null,
        )
        Text(
            match.counterpartName,
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(vertical = UthDimens.Spacing.Sm),
        )
        Text(
            formatRideRoute(
                LocalContext.current,
                match.direction,
                match.originCampus,
                match.destinationCampus,
                match.areaLabel,
            ),
            style = MaterialTheme.typography.bodyMedium,
        )
        match.departureAt?.let { Text(formatRideDeparture(it), style = MaterialTheme.typography.bodyMedium) }
        Row(
            Modifier.fillMaxWidth().padding(top = UthDimens.Spacing.Md),
            horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
        ) {
            Button(onClick = { act(RideShareMapAction.OpenMatch(match.id)) }, modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.ride_view_match))
            }
            OutlinedButton(onClick = { act(RideShareMapAction.OpenChat(match.id)) }, modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.ride_chat))
            }
        }
    }
}

private const val RECENT_LIMIT = 3

internal fun LazyListScope.recentTrips(
    state: RideShareMapUiState,
    act: (RideShareMapAction) -> Unit,
    expanded: Boolean,
    toggle: () -> Unit,
) {
    val recent = state.matches.filter {
        it.status == RideMatchStatus.COMPLETED || it.status == RideMatchStatus.CANCELLED
    }.sortedByDescending { it.completedAt ?: it.updatedAt }
    if (recent.isEmpty()) return
    item {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.ride_recent),
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.titleMedium,
            )
            if (recent.size > RECENT_LIMIT) {
                TextButton(onClick = toggle) {
                    Text(stringResource(if (expanded) R.string.ride_collapse else R.string.ride_all))
                }
            }
        }
    }
    items(if (expanded) recent else recent.take(RECENT_LIMIT), key = { it.id }) { match ->
        MyRideMatchCard(match, onClick = { act(RideShareMapAction.OpenMatch(match.id)) })
    }
}
