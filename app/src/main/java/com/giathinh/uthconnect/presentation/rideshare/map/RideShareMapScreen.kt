package com.giathinh.uthconnect.presentation.rideshare.map

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.component.BadgeTone
import com.giathinh.uthconnect.core.designsystem.component.UthCard
import com.giathinh.uthconnect.core.designsystem.component.UthEmptyState
import com.giathinh.uthconnect.core.designsystem.component.UthFormBottomSheet
import com.giathinh.uthconnect.core.designsystem.component.UthPrimaryButton
import com.giathinh.uthconnect.core.designsystem.component.UthStatusBadge
import com.giathinh.uthconnect.core.designsystem.theme.UthDimens
import com.giathinh.uthconnect.core.designsystem.theme.UthTheme
import com.giathinh.uthconnect.domain.model.RideCandidate
import com.giathinh.uthconnect.domain.model.RideDirection
import com.giathinh.uthconnect.domain.model.RideMatchStatus
import com.giathinh.uthconnect.domain.model.RideRole
import com.giathinh.uthconnect.domain.model.RideShareRules
import com.giathinh.uthconnect.domain.model.RideVehicle
import com.giathinh.uthconnect.domain.model.UthCampus
import com.giathinh.uthconnect.presentation.common.map.MapPin
import com.giathinh.uthconnect.presentation.common.map.MapPinKind
import com.giathinh.uthconnect.presentation.common.map.UthOsmMapCanvas
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList

private const val ME_PIN_ID = "ride_pin_me"
private const val CAMPUS_PIN_PREFIX = "ride_pin_campus_"

@Composable
fun RideShareMapScreen(
    uiState: RideShareMapUiState,
    onAction: (RideShareMapAction) -> Unit,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val history = rememberSaveable { mutableStateOf(false) }
    Column(
        modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
            .statusBarsPadding().navigationBarsPadding(),
    ) {
        RideToolbar(uiState, onAction, onNavigateBack)
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(UthDimens.Spacing.Lg),
            verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Md),
        ) {
            if (uiState.loadState == RideShareMapLoadState.Content) {
                if (!uiState.connected) item { SearchHeader(uiState, onAction) }
                tripSections(uiState, onAction)
                if (!uiState.connected) {
                    if (!uiState.isListExpanded) item { RouteMap(uiState, onAction) }
                    candidateRows(uiState, onAction)
                }
                recentTrips(uiState, onAction, history.value) { history.value = !history.value }
            } else {
                item { RideLoadPanel(uiState, onAction) }
            }
        }
        if (!uiState.connected && uiState.myOpenPost == null && uiState.loadState == RideShareMapLoadState.Content) {
            val role = uiState.myRole
            UthPrimaryButton(
                text = stringResource(
                    if (role == RideRole.DRIVER) R.string.ride_post_driver else R.string.ride_post_passenger,
                ),
                modifier = Modifier.fillMaxWidth()
                    .padding(horizontal = UthDimens.Spacing.Lg, vertical = UthDimens.Spacing.Sm),
                onClick = { onAction(RideShareMapAction.OpenCreatePost(role)) },
            )
        }
    }
    RideFinderDialogs(uiState, onAction)
}

@Composable
private fun RideToolbar(state: RideShareMapUiState, act: (RideShareMapAction) -> Unit, back: () -> Unit) {
    val conversations = state.matches.filter { it.status == RideMatchStatus.CONFIRMED }
    var showChats by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface).padding(UthDimens.Spacing.Xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = back) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.rideshare_back))
        }
        Text(
            stringResource(R.string.rideshare_map_title),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.weight(1f),
        )
        IconButton(onClick = { act(RideShareMapAction.Refresh) }) {
            Icon(Icons.Filled.Refresh, stringResource(R.string.ride_refresh))
        }
        IconButton(onClick = { showChats = true }) {
            Icon(painterResource(R.drawable.ic_ride_chat), stringResource(R.string.ride_chats))
        }
        IconButton(onClick = { act(RideShareMapAction.OpenMyActivity) }) {
            Icon(painterResource(R.drawable.ic_ride_list), stringResource(R.string.rideshare_action_my_activity))
        }
    }
    if (showChats) {
        AlertDialog(
            onDismissRequest = { showChats = false },
            title = { Text(stringResource(R.string.ride_chats)) },
            text = {
                Column {
                    if (conversations.isEmpty()) Text(stringResource(R.string.ride_wait_chat))
                    conversations.forEach { match ->
                        TextButton(onClick = {
                            showChats = false
                            act(RideShareMapAction.OpenChat(match.id))
                        }) { Text(match.counterpartName.ifBlank { match.areaLabel }) }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showChats = false }) { Text(stringResource(R.string.rideshare_close)) }
            },
        )
    }
}

@Composable
private fun RideLoadPanel(state: RideShareMapUiState, act: (RideShareMapAction) -> Unit) {
    val error = state.loadState as? RideShareMapLoadState.Error
    if (error == null) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CircularProgressIndicator(Modifier.size(UthDimens.Size.IconInline))
            Text(stringResource(R.string.rideshare_map_loading))
        }
    } else {
        UthEmptyState(
            title = stringResource(R.string.rideshare_map_error_title),
            body = stringResource(error.failure.messageRes()),
            actionLabel = stringResource(R.string.rideshare_retry),
            onAction = { act(RideShareMapAction.Retry) },
        )
    }
}

@Composable
private fun RouteMap(uiState: RideShareMapUiState, onAction: (RideShareMapAction) -> Unit) {
    val pins = remember(uiState) { buildMapPins(uiState) }
    val circles = remember(uiState.candidates) { uiState.candidates.map { it.post.publicLocation }.toImmutableList() }
    Box(Modifier.fillMaxWidth().height(UthDimens.RideShare.MapMinHeight)) {
        UthOsmMapCanvas(
            pins = pins,
            route = uiState.routePoints,
            privacyCircles = circles,
            center = uiState.mapCenter,
            onPinClick = { id ->
                if (id != ME_PIN_ID && !id.startsWith(CAMPUS_PIN_PREFIX)) onAction(RideShareMapAction.SelectPin(id))
            },
            modifier = Modifier.fillMaxSize(),
        )
        FilledTonalButton(
            onClick = { onAction(RideShareMapAction.RecenterMap) },
            modifier = Modifier.align(Alignment.TopEnd).padding(UthDimens.Spacing.Sm),
        ) { Text(stringResource(R.string.rideshare_action_recenter)) }
    }
}

private fun LazyListScope.candidateRows(state: RideShareMapUiState, act: (RideShareMapAction) -> Unit) {
    val driving = state.myRole == RideRole.DRIVER
    item {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(if (driving) R.string.ride_riders else R.string.ride_drivers),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f),
            )
            if (state.candidates.isNotEmpty()) {
                TextButton(onClick = { act(RideShareMapAction.ToggleList) }) {
                    Text(stringResource(if (state.isListExpanded) R.string.ride_map else R.string.ride_list))
                }
            }
        }
    }
    if (state.candidates.isEmpty()) {
        item {
            UthCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    stringResource(if (driving) R.string.ride_no_rider else R.string.ride_no_driver),
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    stringResource(if (state.myOpenPost == null) R.string.ride_no_result else R.string.ride_watching),
                    style = MaterialTheme.typography.bodyMedium,
                    color = UthTheme.extendedColors.textSecondary,
                    modifier = Modifier.padding(top = UthDimens.Spacing.Sm),
                )
            }
        }
    }
    items(state.candidates, key = { it.post.id }) { candidate ->
        Surface(shape = MaterialTheme.shapes.medium) {
            RideCandidateRow(candidate, state.selectedPostId == candidate.post.id) {
                act(RideShareMapAction.SelectPin(candidate.post.id))
            }
        }
    }
}

@Composable
private fun RideFinderDialogs(uiState: RideShareMapUiState, onAction: (RideShareMapAction) -> Unit) {
    if (uiState.canRefreshCandidates && uiState.suggestion != null && !uiState.showUnverifiedDialog) {
        val post = uiState.suggestion.post
        val dismiss = { onAction(RideShareMapAction.DismissSuggestion) }
        AlertDialog(
            onDismissRequest = dismiss,
            title = { Text(stringResource(R.string.ride_suggest)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm)) {
                    Text(post.author.displayName, style = MaterialTheme.typography.titleMedium)
                    Text(post.areaLabel + " · " + formatRideDeparture(post.departureAt))
                    uiState.myOpenPost?.let { own ->
                        val meters = RideShareRules.haversineMeters(own.publicLocation, post.publicLocation)
                        Text(stringResource(R.string.ride_nearby, meters / 1000.0))
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { onAction(RideShareMapAction.SelectPin(post.id)) }) {
                    Text(stringResource(R.string.ride_view_person))
                }
            },
            dismissButton = { TextButton(onClick = dismiss) { Text(stringResource(R.string.ride_later)) } },
        )
    }
    uiState.selectedCandidate?.let { selected ->
        RidePostDetailSheet(
            candidate = selected,
            displayDirection = uiState.displayDirection,
            displayOriginCampus = uiState.displayOriginCampus,
            displayDestinationCampus = uiState.displayDestinationCampus,
            isOwnPost = uiState.isSelectedOwnPost,
            requestSeats = uiState.requestSeats,
            isSendingRequest = uiState.isSendingRequest,
            requestError = uiState.requestError,
            onSeatsChange = { onAction(RideShareMapAction.ChangeRequestSeats(it)) },
            onSendRequest = { onAction(RideShareMapAction.RequestMatch) },
            onManageOwnPost = {
                onAction(RideShareMapAction.DismissDetail)
                onAction(RideShareMapAction.OpenMyActivity)
            },
            onDismiss = { onAction(RideShareMapAction.DismissDetail) },
        )
    }

    if (uiState.isFilterSheetOpen) {
        RideFilterSheet(
            initialFilters = uiState.filters,
            onApply = { onAction(RideShareMapAction.ApplyFilters(it)) },
            onReset = { onAction(RideShareMapAction.ResetFilters) },
            onDismiss = { onAction(RideShareMapAction.DismissFilterSheet) },
        )
    }

    if (uiState.showUnverifiedDialog) {
        UnverifiedStudentDialog(
            needsStudentRole = uiState.studentRoleRequired,
            onConfirm = { onAction(RideShareMapAction.ConfirmVerification) },
            onDismiss = { onAction(RideShareMapAction.DismissUnverifiedDialog) },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RideCandidateRow(
    candidate: RideCandidate,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val post = candidate.post
    val bgColor = if (selected) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surface
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(bgColor)
            .clickable(onClick = onClick)
            .padding(horizontal = UthDimens.Spacing.Lg, vertical = UthDimens.Spacing.Md),
        verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xs),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
        ) {
            Text(
                text = post.author.displayName.ifBlank { stringResource(post.role.shortLabelRes()) },
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (post.author.studentVerified) {
                Icon(
                    painter = painterResource(R.drawable.ic_verified_shield),
                    contentDescription = stringResource(R.string.rideshare_verified_badge),
                    tint = UthTheme.extendedColors.success,
                    modifier = Modifier.size(UthDimens.Size.IconCompact),
                )
            }
            UthStatusBadge(
                text = stringResource(post.role.shortLabelRes()),
                tone = if (post.role == RideRole.DRIVER) BadgeTone.Info else BadgeTone.Warning,
                icon = null,
            )
        }
        Text(
            text = listOfNotNull(
                post.areaLabel.takeIf { it.isNotBlank() },
                formatRideDeparture(post.departureAt),
            ).joinToString(" · "),
            style = MaterialTheme.typography.bodySmall,
            color = UthTheme.extendedColors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        candidate.estimate?.let { estimate ->
            val km = estimate.extraMeters / 1000.0
            val textRes = if (estimate.isEstimateFallback) {
                R.string.rideshare_detour_fallback
            } else {
                R.string.rideshare_detour_estimate
            }
            Text(
                text = stringResource(textRes, km, estimate.extraMinutes),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xs),
            verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xs),
        ) {
            UthStatusBadge(
                text = post.seatsLabel(),
                tone = BadgeTone.Neutral,
                icon = null,
            )
            UthStatusBadge(
                text = stringResource(post.cost.labelRes()),
                tone = BadgeTone.Accent,
                icon = null,
            )
            if (post.role == RideRole.DRIVER && post.vehicle == RideVehicle.MOTORBIKE && post.hasSpareHelmet) {
                UthStatusBadge(
                    text = stringResource(R.string.rideshare_spare_helmet_badge),
                    tone = BadgeTone.Success,
                    icon = null,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RideFilterSheet(
    initialFilters: RideMapFilters,
    onApply: (RideMapFilters) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit,
) {
    var draft by remember(initialFilters) { mutableStateOf(initialFilters) }

    UthFormBottomSheet(
        title = stringResource(R.string.rideshare_filter_title),
        onDismiss = onDismiss,
        footer = {
            OutlinedButton(
                onClick = onReset,
                modifier = Modifier.weight(1f),
            ) {
                Text(stringResource(R.string.rideshare_filter_reset))
            }
            Button(
                onClick = { onApply(draft) },
                modifier = Modifier.weight(1f),
            ) {
                Text(stringResource(R.string.rideshare_filter_apply))
            }
        },
    ) {
        Text(
            text = stringResource(R.string.rideshare_filter_direction),
            style = MaterialTheme.typography.labelLarge,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
            verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xs),
        ) {
            RideDirection.entries.forEach { direction ->
                FilterChip(
                    selected = draft.direction == direction,
                    onClick = { draft = draft.copy(direction = direction) },
                    label = { Text(stringResource(direction.labelRes())) },
                )
            }
        }
        Spacer(Modifier.height(UthDimens.Spacing.Xs))
        Text(
            text = stringResource(R.string.rideshare_filter_campus),
            style = MaterialTheme.typography.labelLarge,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
            verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xs),
        ) {
            UthCampus.entries.forEach { campus ->
                FilterChip(
                    selected = draft.campus == campus,
                    onClick = { draft = draft.copy(campus = campus) },
                    label = { Text(stringResource(campus.rideShortLabelRes())) },
                )
            }
        }
    }
}

@Composable
private fun UnverifiedStudentDialog(
    needsStudentRole: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            val title = if (needsStudentRole) R.string.ride_student_only_title else R.string.rideshare_unverified_title
            Text(stringResource(title))
        },
        text = {
            val body = if (needsStudentRole) R.string.ride_student_only_body else R.string.rideshare_unverified_body
            Text(stringResource(body))
        },
        confirmButton = {
            if (!needsStudentRole) {
                Button(onClick = onConfirm) {
                    Text(stringResource(R.string.rideshare_unverified_cta))
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                val label = if (needsStudentRole) R.string.common_close else R.string.rideshare_unverified_dismiss
                Text(stringResource(label))
            }
        },
    )
}

private fun buildMapPins(uiState: RideShareMapUiState): ImmutableList<MapPin> {
    val result = mutableListOf<MapPin>()
    val campuses = buildSet {
        uiState.myOpenPost?.let { post ->
            post.originCampus?.let(::add)
            post.destinationCampus?.let(::add)
        } ?: add(uiState.filters.campus)
    }
    campuses.forEach { campus ->
        result += MapPin(
            id = CAMPUS_PIN_PREFIX + campus.name,
            point = campusGeoPoint(campus),
            kind = MapPinKind.CAMPUS,
        )
    }
    uiState.myOpenPost?.let { openPost ->
        if (RideShareRules.isValidCoordinate(openPost.publicLocation)) {
            result += MapPin(
                id = ME_PIN_ID,
                point = openPost.publicLocation,
                kind = MapPinKind.ME,
            )
        }
    }
    uiState.candidates.forEach { candidate ->
        val kind = if (candidate.post.role == RideRole.DRIVER) MapPinKind.DRIVER else MapPinKind.PASSENGER
        result += MapPin(
            id = candidate.post.id,
            point = candidate.post.publicLocation,
            kind = kind,
            selected = candidate.post.id == uiState.selectedPostId,
        )
    }
    return result.toImmutableList()
}
