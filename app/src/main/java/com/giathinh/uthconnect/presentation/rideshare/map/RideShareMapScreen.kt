package com.giathinh.uthconnect.presentation.rideshare.map

import androidx.annotation.StringRes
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.component.BadgeTone
import com.giathinh.uthconnect.core.designsystem.component.UthEmptyState
import com.giathinh.uthconnect.core.designsystem.component.UthFormBottomSheet
import com.giathinh.uthconnect.core.designsystem.component.UthStatusBadge
import com.giathinh.uthconnect.core.designsystem.component.uthCardShadow
import com.giathinh.uthconnect.core.designsystem.theme.RideCampusPin
import com.giathinh.uthconnect.core.designsystem.theme.RideDriverPin
import com.giathinh.uthconnect.core.designsystem.theme.RideMyPin
import com.giathinh.uthconnect.core.designsystem.theme.RidePassengerPin
import com.giathinh.uthconnect.core.designsystem.theme.UthDimens
import com.giathinh.uthconnect.core.designsystem.theme.UthTheme
import com.giathinh.uthconnect.domain.model.RideCandidate
import com.giathinh.uthconnect.domain.model.RideDirection
import com.giathinh.uthconnect.domain.model.RideMatchSummary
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
    val pins = remember(uiState.myOpenPost, uiState.filters, uiState.candidates, uiState.selectedPostId) {
        buildMapPins(uiState)
    }
    val privacyCircles = remember(uiState.candidates) {
        uiState.candidates.map { it.post.publicLocation }.toImmutableList()
    }

    Box(modifier = modifier.fillMaxSize()) {
        UthOsmMapCanvas(
            pins = pins,
            route = uiState.routePoints,
            privacyCircles = privacyCircles,
            center = uiState.mapCenter,
            onPinClick = { pinId ->
                if (pinId != ME_PIN_ID && !pinId.startsWith(CAMPUS_PIN_PREFIX)) {
                    onAction(RideShareMapAction.SelectPin(pinId))
                }
            },
            modifier = Modifier.fillMaxSize(),
        )

        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(
                    horizontal = UthDimens.Spacing.Md,
                    vertical = UthDimens.RideShare.FilterBarTopPadding,
                ),
            verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
        ) {
            RideMapTopOverlayBar(
                uiState = uiState,
                onAction = onAction,
                onNavigateBack = onNavigateBack,
            )
            uiState.activeMatch?.let { match ->
                ActiveMatchBanner(
                    match = match,
                    onOpen = { onAction(RideShareMapAction.OpenMatch(match.id)) },
                )
            }
        }

        RideMapBottomSheetCard(
            uiState = uiState,
            onAction = onAction,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(UthDimens.Spacing.Sm),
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
            requestIntro = uiState.requestIntro,
            isSendingRequest = uiState.isSendingRequest,
            requestError = uiState.requestError,
            onSeatsChange = { onAction(RideShareMapAction.ChangeRequestSeats(it)) },
            onIntroChange = { onAction(RideShareMapAction.ChangeRequestIntro(it)) },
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

@Composable
private fun RideMapTopOverlayBar(
    uiState: RideShareMapUiState,
    onAction: (RideShareMapAction) -> Unit,
    onNavigateBack: () -> Unit,
) {
    val shape = MaterialTheme.shapes.medium
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .uthCardShadow(shape),
        shape = shape,
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier.padding(
                start = UthDimens.Spacing.Xs,
                end = UthDimens.Spacing.Xs,
                top = UthDimens.Spacing.Xs,
                bottom = UthDimens.Spacing.Sm,
            ),
            verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xs),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = onNavigateBack,
                    modifier = Modifier.size(UthDimens.Size.MinTouchTarget),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.rideshare_back),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.rideshare_map_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = uiState.mapSubtitle(),
                        style = MaterialTheme.typography.labelSmall,
                        color = UthTheme.extendedColors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(
                    onClick = { onAction(RideShareMapAction.RecenterMap) },
                    modifier = Modifier.size(UthDimens.Size.MinTouchTarget),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_ride_my_location),
                        contentDescription = stringResource(R.string.rideshare_action_recenter),
                    )
                }
            }

            LazyRow(
                contentPadding = PaddingValues(horizontal = UthDimens.Spacing.Sm),
                horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                item(key = "create_post") {
                    Button(
                        onClick = { onAction(RideShareMapAction.OpenCreatePost()) },
                        contentPadding = PaddingValues(
                            horizontal = UthDimens.Spacing.Md,
                            vertical = UthDimens.Spacing.Xs,
                        ),
                        modifier = Modifier.heightIn(min = UthDimens.Size.MinTouchTarget),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_ride_add),
                            contentDescription = null,
                            modifier = Modifier.size(UthDimens.Size.IconInline),
                        )
                        Spacer(Modifier.width(UthDimens.Spacing.Xs))
                        Text(
                            text = stringResource(R.string.rideshare_action_create_post),
                            maxLines = 1,
                        )
                    }
                }
                item(key = "my_activity") {
                    FilledTonalButton(
                        onClick = { onAction(RideShareMapAction.OpenMyActivity) },
                        contentPadding = PaddingValues(
                            horizontal = UthDimens.Spacing.Md,
                            vertical = UthDimens.Spacing.Xs,
                        ),
                        modifier = Modifier.heightIn(min = UthDimens.Size.MinTouchTarget),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_ride_list),
                            contentDescription = null,
                            modifier = Modifier.size(UthDimens.Size.IconInline),
                        )
                        Spacer(Modifier.width(UthDimens.Spacing.Xs))
                        Text(
                            text = stringResource(R.string.rideshare_action_my_activity),
                            maxLines = 1,
                        )
                        if (uiState.activeMatchCount > 0) {
                            Spacer(Modifier.width(UthDimens.Spacing.Xs))
                            Badge(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                            ) {
                                Text(text = uiState.activeMatchCount.toString())
                            }
                        }
                    }
                }
                uiState.filters.eventStart?.let { start ->
                    item(key = "event_window") {
                        FilterChip(
                            selected = true,
                            onClick = {
                                onAction(RideShareMapAction.ApplyFilters(uiState.filters.copy(eventStart = null)))
                            },
                            label = {
                                val time = formatRideDeparture(java.time.Instant.ofEpochMilli(start))
                                Text(stringResource(R.string.ride_until, time))
                            },
                        )
                    }
                }
                item(key = "filter_button") {
                    FilterChip(
                        selected = false,
                        onClick = { onAction(RideShareMapAction.OpenFilterSheet) },
                        label = { Text(stringResource(R.string.rideshare_action_filter), maxLines = 1) },
                        leadingIcon = {
                            Icon(
                                painter = painterResource(R.drawable.ic_ride_filter),
                                contentDescription = null,
                                modifier = Modifier.size(UthDimens.Size.IconCompact),
                            )
                        },
                    )
                }
                item(key = "chip_direction") {
                    FilterChip(
                        selected = true,
                        onClick = { onAction(RideShareMapAction.OpenFilterSheet) },
                        label = { Text(stringResource(uiState.displayDirection.labelRes()), maxLines = 1) },
                    )
                }
                item(key = "chip_campus") {
                    val origin = uiState.displayOriginCampus
                    val destination = uiState.displayDestinationCampus
                    val label = if (origin != null && destination != null) {
                        stringResource(
                            R.string.rideshare_route_format,
                            stringResource(origin.rideShortLabelRes()),
                            stringResource(destination.rideShortLabelRes()),
                        )
                    } else {
                        val campus = origin ?: destination ?: uiState.filters.campus
                        stringResource(campus.rideShortLabelRes())
                    }
                    FilterChip(
                        selected = true,
                        onClick = { onAction(RideShareMapAction.OpenFilterSheet) },
                        label = { Text(label, maxLines = 1) },
                    )
                }
                item(key = "chip_role") {
                    val roleLabel = uiState.filters.role?.shortLabelRes() ?: R.string.rideshare_role_all
                    FilterChip(
                        selected = uiState.filters.role != null,
                        onClick = { onAction(RideShareMapAction.OpenFilterSheet) },
                        label = { Text(stringResource(roleLabel), maxLines = 1) },
                    )
                }
            }
        }
    }
}

@Composable
private fun ActiveMatchBanner(
    match: RideMatchSummary,
    onOpen: () -> Unit,
) {
    val label = match.counterpartName.ifBlank { match.areaLabel }
        .ifBlank { stringResource(R.string.rideshare_map_title) }
    val shape = MaterialTheme.shapes.medium
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .uthCardShadow(shape),
        shape = shape,
        color = UthTheme.extendedColors.infoContainer,
        contentColor = UthTheme.extendedColors.onInfoContainer,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = UthDimens.Spacing.Md, vertical = UthDimens.Spacing.Sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_ride_directions),
                contentDescription = null,
                modifier = Modifier.size(UthDimens.Size.IconInline),
            )
            Text(
                text = stringResource(R.string.rideshare_active_match_banner, label),
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onOpen) {
                Text(
                    text = stringResource(R.string.rideshare_active_match_action),
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun RideMapBottomSheetCard(
    uiState: RideShareMapUiState,
    onAction: (RideShareMapAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = MaterialTheme.shapes.large
    val maxHeight = if (uiState.isListExpanded) {
        UthDimens.RideShare.SheetMaxHeight
    } else {
        UthDimens.RideShare.SheetPeekHeight
    }

    Surface(
        modifier = modifier.uthCardShadow(shape),
        shape = shape,
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = UthDimens.Spacing.Lg, vertical = UthDimens.Spacing.Xs),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(
                        if (uiState.mode == RideShareMapMode.MATCHING) {
                            R.string.rideshare_status_matching
                        } else {
                            R.string.rideshare_status_browse
                        },
                    ),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = { onAction(RideShareMapAction.ToggleList) }) {
                    Text(
                        text = stringResource(
                            if (uiState.isListExpanded) {
                                R.string.rideshare_action_toggle_map
                            } else {
                                R.string.rideshare_action_toggle_list
                            },
                        ),
                        maxLines = 1,
                    )
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = maxHeight),
            ) {
                when (val state = uiState.loadState) {
                    RideShareMapLoadState.Loading -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(UthDimens.Spacing.Xl),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(UthDimens.Size.ProgressInline),
                                strokeWidth = UthDimens.Size.ProgressInlineStroke,
                            )
                            Spacer(Modifier.width(UthDimens.Spacing.Md))
                            Text(
                                text = stringResource(R.string.rideshare_map_loading),
                                style = MaterialTheme.typography.bodyMedium,
                                color = UthTheme.extendedColors.textSecondary,
                            )
                        }
                    }

                    is RideShareMapLoadState.Error -> {
                        UthEmptyState(
                            title = stringResource(R.string.rideshare_map_error_title),
                            body = stringResource(state.failure.messageRes()),
                            actionLabel = stringResource(R.string.rideshare_retry),
                            onAction = { onAction(RideShareMapAction.Retry) },
                        )
                    }

                    RideShareMapLoadState.Content -> {
                        if (uiState.candidates.isEmpty()) {
                            UthEmptyState(
                                title = stringResource(R.string.rideshare_map_empty_title),
                                body = stringResource(R.string.rideshare_map_empty_body),
                                actionLabel = stringResource(R.string.rideshare_action_create_post),
                                onAction = { onAction(RideShareMapAction.OpenCreatePost()) },
                            )
                        } else {
                            CandidateListContent(
                                candidates = uiState.candidates,
                                selectedPostId = uiState.selectedPostId,
                                onSelectPin = { onAction(RideShareMapAction.SelectPin(it)) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CandidateListContent(
    candidates: ImmutableList<RideCandidate>,
    selectedPostId: String?,
    onSelectPin: (String) -> Unit,
) {
    LazyColumn(
        contentPadding = PaddingValues(vertical = UthDimens.Spacing.Xs),
    ) {
        item(key = "legend") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = UthDimens.Spacing.Lg, vertical = UthDimens.Spacing.Xs),
                verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xs),
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Md),
                    verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xs),
                ) {
                    LegendDot(color = RideDriverPin, labelRes = R.string.rideshare_legend_driver)
                    LegendDot(color = RidePassengerPin, labelRes = R.string.rideshare_legend_passenger)
                    LegendDot(color = RideCampusPin, labelRes = R.string.rideshare_legend_campus)
                    LegendDot(color = RideMyPin, labelRes = R.string.rideshare_legend_me)
                }
                Text(
                    text = stringResource(R.string.rideshare_privacy_radius_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = UthTheme.extendedColors.textSecondary,
                )
            }
        }
        items(items = candidates, key = { it.post.id }) { candidate ->
            RideCandidateRow(
                candidate = candidate,
                selected = candidate.post.id == selectedPostId,
                onClick = { onSelectPin(candidate.post.id) },
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }
    }
}

@Composable
private fun LegendDot(
    color: Color,
    @StringRes labelRes: Int,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xs),
    ) {
        Box(
            modifier = Modifier
                .size(UthDimens.Size.IndicatorDot)
                .background(color = color, shape = CircleShape),
        )
        Text(
            text = stringResource(labelRes),
            style = MaterialTheme.typography.labelSmall,
            color = UthTheme.extendedColors.textSecondary,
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
                text = stringResource(R.string.rideshare_seats_left_total, post.seatsLeft, post.seatsTotal),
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
        Spacer(Modifier.height(UthDimens.Spacing.Xs))
        Text(
            text = stringResource(R.string.rideshare_filter_role),
            style = MaterialTheme.typography.labelLarge,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
            verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xs),
        ) {
            FilterChip(
                selected = draft.role == null,
                onClick = { draft = draft.copy(role = null) },
                label = { Text(stringResource(R.string.rideshare_role_all)) },
            )
            RideRole.entries.forEach { role ->
                FilterChip(
                    selected = draft.role == role,
                    onClick = { draft = draft.copy(role = role) },
                    label = { Text(stringResource(role.shortLabelRes())) },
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
