@file:Suppress("TooManyFunctions")

package com.giathinh.uthconnect.presentation.rideshare.match

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.component.UthCard
import com.giathinh.uthconnect.core.designsystem.component.UthEmptyState
import com.giathinh.uthconnect.core.designsystem.component.UthSnackbarHost
import com.giathinh.uthconnect.core.designsystem.component.UthStatusBadge
import com.giathinh.uthconnect.core.designsystem.theme.UthDimens
import com.giathinh.uthconnect.core.designsystem.theme.UthTheme
import com.giathinh.uthconnect.domain.model.CampusReference
import com.giathinh.uthconnect.domain.model.GeoPoint
import com.giathinh.uthconnect.domain.model.RideMatchDetails
import com.giathinh.uthconnect.domain.model.RideMatchStatus
import com.giathinh.uthconnect.domain.model.RideMatchSummary
import com.giathinh.uthconnect.domain.model.RideMessage
import com.giathinh.uthconnect.domain.model.RideReportReason
import com.giathinh.uthconnect.domain.model.RideRole
import com.giathinh.uthconnect.domain.model.UthCampus
import com.giathinh.uthconnect.presentation.common.map.MapPin
import com.giathinh.uthconnect.presentation.common.map.MapPinKind
import com.giathinh.uthconnect.presentation.common.map.UthOsmMapCanvas
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList

private const val MESSAGE_BUBBLE_MAX_WIDTH_FRACTION = 0.85f

@Composable
fun RideMatchScreen(
    uiState: RideMatchUiState,
    onAction: (RideMatchAction) -> Unit,
    onNavigateBack: () -> Unit,
    snackbarHostState: SnackbarHostState,
    ratingCard: @Composable (Boolean) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(0),
        snackbarHost = { UthSnackbarHost(hostState = snackbarHostState) },
        topBar = {
            RideMatchHeader(
                match = uiState.match,
                canShare = uiState.canShareTrip,
                onNavigateBack = onNavigateBack,
                onAction = onAction,
            )
        },
        bottomBar = {
            val hasLoadProblem = uiState.isLoading || uiState.notFound || uiState.loadFailure != null
            if (uiState.match != null && !hasLoadProblem) {
                RideMatchBottomArea(
                    uiState = uiState,
                    onAction = onAction,
                )
            }
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            when {
                uiState.isLoading -> RideMatchLoadingState()

                uiState.notFound -> UthEmptyState(
                    title = stringResource(R.string.rideshare_match_not_found_title),
                    body = stringResource(R.string.rideshare_match_not_found_body),
                    icon = Icons.Filled.Warning,
                    actionLabel = stringResource(R.string.rideshare_back),
                    onAction = onNavigateBack,
                )

                uiState.loadFailure != null -> UthEmptyState(
                    title = stringResource(R.string.rideshare_match_error_title),
                    body = stringResource(uiState.loadFailure.labelRes()),
                    icon = Icons.Filled.Warning,
                    actionLabel = stringResource(R.string.rideshare_retry),
                    onAction = { onAction(RideMatchAction.Retry) },
                )

                uiState.match != null -> RideMatchContent(
                    ratingCard = ratingCard,
                    uiState = uiState,
                    match = uiState.match,
                    onAction = onAction,
                )
            }
        }
    }

    RideMatchDialogs(uiState = uiState, onAction = onAction)
}

@Composable
private fun RideMatchLoadingState(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(UthDimens.Size.Progress),
            strokeWidth = UthDimens.Size.ProgressStroke,
        )
    }
}

@Composable
private fun RideMatchHeader(
    match: RideMatchSummary?,
    canShare: Boolean,
    onNavigateBack: () -> Unit,
    onAction: (RideMatchAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme

    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.primary)
            .statusBarsPadding()
            .padding(horizontal = UthDimens.Spacing.Sm, vertical = UthDimens.Spacing.Sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onNavigateBack) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = stringResource(R.string.rideshare_back),
                tint = colors.onPrimary,
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xs),
            ) {
                Text(
                    text = match?.counterpartName?.takeIf { it.isNotBlank() }
                        ?: stringResource(R.string.rideshare_match_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = colors.onPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (match?.counterpartVerified == true) {
                    Icon(
                        painter = painterResource(R.drawable.ic_verified_shield),
                        contentDescription = stringResource(R.string.rideshare_verified_badge),
                        tint = colors.secondary,
                        modifier = Modifier.size(UthDimens.Size.IconCompact),
                    )
                }
            }
            if (match != null) {
                Text(
                    text = stringResource(match.status.labelRes()),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onPrimary.copy(alpha = UthDimens.Opacity.HeaderMetadata),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (match != null) {
            Box {
                IconButton(onClick = { menuExpanded = true }) {
                    Icon(
                        painter = painterResource(R.drawable.ic_ride_more),
                        contentDescription = stringResource(R.string.rideshare_match_menu_cd),
                        tint = colors.onPrimary,
                    )
                }
                RideMatchOverflowMenu(
                    expanded = menuExpanded,
                    canShare = canShare,
                    onDismiss = { menuExpanded = false },
                    onAction = { action ->
                        menuExpanded = false
                        onAction(action)
                    },
                )
            }
        }
    }
}

@Composable
private fun RideMatchOverflowMenu(
    expanded: Boolean,
    canShare: Boolean,
    onDismiss: () -> Unit,
    onAction: (RideMatchAction) -> Unit,
) {
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        if (canShare) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.rideshare_match_menu_share)) },
                leadingIcon = {
                    Icon(
                        painter = painterResource(R.drawable.ic_ride_share),
                        contentDescription = null,
                        modifier = Modifier.size(UthDimens.Size.IconInline),
                    )
                },
                onClick = { onAction(RideMatchAction.ShareTrip) },
            )
        }
        DropdownMenuItem(
            text = { Text(stringResource(R.string.rideshare_match_menu_report)) },
            leadingIcon = {
                Icon(
                    painter = painterResource(R.drawable.ic_ride_flag),
                    contentDescription = null,
                    modifier = Modifier.size(UthDimens.Size.IconInline),
                )
            },
            onClick = { onAction(RideMatchAction.OpenReportDialog) },
        )
        DropdownMenuItem(
            text = { Text(stringResource(R.string.rideshare_match_menu_block)) },
            leadingIcon = {
                Icon(
                    painter = painterResource(R.drawable.ic_ride_block),
                    contentDescription = null,
                    tint = UthTheme.extendedColors.danger,
                    modifier = Modifier.size(UthDimens.Size.IconInline),
                )
            },
            onClick = { onAction(RideMatchAction.OpenBlockDialog) },
        )
    }
}

@Composable
private fun RideMatchContent(
    ratingCard: @Composable (Boolean) -> Unit,
    uiState: RideMatchUiState,
    match: RideMatchSummary,
    onAction: (RideMatchAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()
    LaunchedEffect(uiState.messages.size) {
        if (uiState.messages.isNotEmpty() && match.status != RideMatchStatus.COMPLETED) {
            val total = listState.layoutInfo.totalItemsCount
            if (total > 0) {
                listState.animateScrollToItem(total - 1)
            }
        }
    }

    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            horizontal = UthDimens.Spacing.Lg,
            vertical = UthDimens.Spacing.Md,
        ),
        verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
    ) {
        if (uiState.showReconnectedNotice) {
            item(key = "reconnected_notice") {
                ReconnectedNoticeBanner(
                    onDismiss = { onAction(RideMatchAction.DismissReconnectedNotice) },
                )
            }
        }
        item(key = "match_summary") {
            MatchSummaryCard(
                match = match,
                isSubmitting = uiState.isSubmittingAction,
                onAction = onAction,
            )
        }
        item(key = "rating") { ratingCard(match.status == RideMatchStatus.COMPLETED) }
        if (uiState.showRevealedDetails) {
            item(key = "revealed_details") {
                RevealedDetailsCard(
                    match = match,
                    details = uiState.revealedDetails,
                    routeGeometry = uiState.routeGeometry,
                    validZaloUrl = uiState.validZaloUrl,
                    isLoading = uiState.isLoadingDetails,
                    isSubmitting = uiState.isSubmittingAction,
                    failureRes = uiState.detailsFailure?.labelRes(),
                    onAction = onAction,
                )
            }
        }
        item(key = "chat_header") {
            ChatSectionHeader(isPending = match.status == RideMatchStatus.PENDING)
        }
        if (uiState.messages.isEmpty()) {
            item(key = "chat_empty") {
                Text(
                    text = stringResource(R.string.rideshare_match_chat_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = UthTheme.extendedColors.textSecondary,
                    modifier = Modifier.padding(vertical = UthDimens.Spacing.Md),
                )
            }
        } else {
            items(items = uiState.messages, key = { it.id }) { message ->
                val isMine = resolveIsMine(message, match, uiState.currentUserId)
                RideMessageBubble(message = message, isMine = isMine)
            }
        }
    }
}

@Composable
private fun ReconnectedNoticeBanner(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val ext = UthTheme.extendedColors
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.small,
        color = ext.infoContainer,
        contentColor = ext.onInfoContainer,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = UthDimens.Spacing.Md, vertical = UthDimens.Spacing.Xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.rideshare_match_reconnected),
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.weight(1f),
            )
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.size(UthDimens.Size.HeaderAction),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_ride_close),
                    contentDescription = stringResource(R.string.rideshare_close),
                    modifier = Modifier.size(UthDimens.Size.IconCompact),
                )
            }
        }
    }
}

@Composable
private fun MatchSummaryCard(
    match: RideMatchSummary,
    isSubmitting: Boolean,
    onAction: (RideMatchAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val routeText = remember(match, context) {
        formatRideRoute(
            context = context,
            direction = match.direction,
            originCampus = match.originCampus,
            destinationCampus = match.destinationCampus,
            areaLabel = match.areaLabel,
        )
    }

    UthCard(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
        ) {
            UthStatusBadge(
                text = stringResource(match.status.labelRes()),
                tone = match.status.badgeTone(),
            )
            match.departureAt?.let { departure ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xs),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_ride_schedule),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(UthDimens.Size.IconBadge),
                    )
                    Text(
                        text = formatRideDateTime(departure),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        Spacer(Modifier.height(UthDimens.Spacing.Sm))
        Text(
            text = routeText,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(UthDimens.Spacing.Xs))
        Text(
            text = stringResource(R.string.rideshare_seats_count, match.seatsRequested),
            style = MaterialTheme.typography.bodySmall,
            color = UthTheme.extendedColors.textSecondary,
        )

        if (match.status == RideMatchStatus.PENDING) {
            Spacer(Modifier.height(UthDimens.Spacing.Md))
            PendingMatchActions(
                match = match,
                isSubmitting = isSubmitting,
                onAction = onAction,
            )
        } else if (match.status == RideMatchStatus.CANCELLED && !match.cancelReason.isNullOrBlank()) {
            Spacer(Modifier.height(UthDimens.Spacing.Sm))
            Text(
                text = stringResource(R.string.rideshare_match_cancelled_reason, match.cancelReason),
                style = MaterialTheme.typography.bodySmall,
                color = UthTheme.extendedColors.danger,
            )
        }
    }
}

@Composable
private fun PendingMatchActions(
    match: RideMatchSummary,
    isSubmitting: Boolean,
    onAction: (RideMatchAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
    ) {
        if (match.isTargetAuthor) {
            Text(
                text = stringResource(
                    R.string.rideshare_match_incoming_banner,
                    match.counterpartName,
                    match.seatsRequested,
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
            ) {
                Button(
                    onClick = { onAction(RideMatchAction.AcceptMatch) },
                    enabled = !isSubmitting,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(stringResource(R.string.rideshare_match_action_accept))
                }
                OutlinedButton(
                    onClick = { onAction(RideMatchAction.RejectMatch) },
                    enabled = !isSubmitting,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(stringResource(R.string.rideshare_match_action_reject))
                }
            }
        } else {
            Text(
                text = stringResource(R.string.rideshare_match_waiting_host_banner),
                style = MaterialTheme.typography.bodyMedium,
                color = UthTheme.extendedColors.textSecondary,
            )
            OutlinedButton(
                onClick = { onAction(RideMatchAction.CancelPendingRequest) },
                enabled = !isSubmitting,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.rideshare_match_action_cancel_request))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RevealedDetailsCard(
    match: RideMatchSummary,
    details: RideMatchDetails?,
    routeGeometry: ImmutableList<GeoPoint>,
    validZaloUrl: String?,
    isLoading: Boolean,
    isSubmitting: Boolean,
    failureRes: Int?,
    onAction: (RideMatchAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    UthCard(modifier = modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.rideshare_match_revealed_title),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(UthDimens.Spacing.Sm))

        when {
            isLoading && details == null -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = UthDimens.Spacing.Md),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(UthDimens.Size.ProgressInline),
                        strokeWidth = UthDimens.Size.ProgressInlineStroke,
                    )
                }
            }

            failureRes != null && details == null -> Text(
                text = stringResource(failureRes),
                style = MaterialTheme.typography.bodySmall,
                color = UthTheme.extendedColors.danger,
            )

            details != null -> {
                RevealedDetailsBody(
                    match = match,
                    details = details,
                    routeGeometry = routeGeometry,
                    validZaloUrl = validZaloUrl,
                    onAction = onAction,
                )
            }
        }

        Spacer(Modifier.height(UthDimens.Spacing.Md))
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
            verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
        ) {
            OutlinedButton(
                onClick = { onAction(RideMatchAction.ShareTrip) },
                enabled = !isSubmitting,
                shape = MaterialTheme.shapes.small,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_ride_share),
                    contentDescription = null,
                    modifier = Modifier.size(UthDimens.Size.IconCompact),
                )
                Spacer(Modifier.width(UthDimens.Spacing.Xs))
                Text(stringResource(R.string.rideshare_match_action_share))
            }
            if (match.status == RideMatchStatus.CONFIRMED) {
                Button(
                    onClick = { onAction(RideMatchAction.CompleteMatch) },
                    enabled = !isSubmitting,
                    shape = MaterialTheme.shapes.small,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_ride_check),
                        contentDescription = null,
                        modifier = Modifier.size(UthDimens.Size.IconCompact),
                    )
                    Spacer(Modifier.width(UthDimens.Spacing.Xs))
                    Text(stringResource(R.string.rideshare_match_action_complete))
                }
                OutlinedButton(
                    onClick = { onAction(RideMatchAction.OpenCancelDialog) },
                    enabled = !isSubmitting,
                    shape = MaterialTheme.shapes.small,
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = UthTheme.extendedColors.danger,
                    ),
                ) {
                    Text(stringResource(R.string.rideshare_match_action_cancel))
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RevealedDetailsBody(
    match: RideMatchSummary,
    details: RideMatchDetails,
    routeGeometry: ImmutableList<GeoPoint>,
    validZaloUrl: String?,
    onAction: (RideMatchAction) -> Unit,
) {
    val exactLocation = details.exactLocation
    if (exactLocation != null) {
        val campus = match.destinationCampus ?: match.originCampus
        val pins = remember(exactLocation, campus, match.targetRole) {
            buildConfirmedPins(exactLocation, campus, match.targetRole)
        }
        UthOsmMapCanvas(
            pins = pins,
            route = routeGeometry,
            privacyCircles = persistentListOf(),
            center = exactLocation,
            onPinClick = {},
            modifier = Modifier
                .fillMaxWidth()
                .height(UthDimens.Size.MapPreviewHeight)
                .clip(MaterialTheme.shapes.small),
        )
        Spacer(Modifier.height(UthDimens.Spacing.Md))
    }

    if (details.exactAddress.isNotBlank()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_ride_location),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(UthDimens.Size.IconInline),
            )
            Spacer(Modifier.width(UthDimens.Spacing.Sm))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.rideshare_match_exact_pickup),
                    style = MaterialTheme.typography.labelSmall,
                    color = UthTheme.extendedColors.textSecondary,
                )
                Text(
                    text = details.exactAddress,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            IconButton(onClick = { onAction(RideMatchAction.CopyAddress) }) {
                Icon(
                    painter = painterResource(R.drawable.ic_ticket_copy),
                    contentDescription = stringResource(R.string.rideshare_match_action_copy_address),
                    modifier = Modifier.size(UthDimens.Size.IconInline),
                )
            }
        }
        Spacer(Modifier.height(UthDimens.Spacing.Sm))
    }

    if (!details.vehiclePlate.isNullOrBlank()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_ride_motorbike),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(UthDimens.Size.IconInline),
            )
            Text(
                text = stringResource(R.string.rideshare_match_plate_label),
                style = MaterialTheme.typography.bodySmall,
                color = UthTheme.extendedColors.textSecondary,
            )
            Text(
                text = details.vehiclePlate,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        Spacer(Modifier.height(UthDimens.Spacing.Md))
    }

    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
        verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
    ) {
        if (exactLocation != null || details.exactAddress.isNotBlank()) {
            OutlinedButton(
                onClick = { onAction(RideMatchAction.OpenDirections) },
                shape = MaterialTheme.shapes.small,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_ride_directions),
                    contentDescription = null,
                    modifier = Modifier.size(UthDimens.Size.IconCompact),
                )
                Spacer(Modifier.width(UthDimens.Spacing.Xs))
                Text(stringResource(R.string.rideshare_match_action_directions))
            }
        }
        if (details.contactPhone.isNotBlank()) {
            OutlinedButton(
                onClick = { onAction(RideMatchAction.CallCounterpart) },
                shape = MaterialTheme.shapes.small,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_ride_phone),
                    contentDescription = null,
                    modifier = Modifier.size(UthDimens.Size.IconCompact),
                )
                Spacer(Modifier.width(UthDimens.Spacing.Xs))
                Text(stringResource(R.string.rideshare_match_action_call))
            }
        }
        if (validZaloUrl != null) {
            OutlinedButton(
                onClick = { onAction(RideMatchAction.OpenZalo) },
                shape = MaterialTheme.shapes.small,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_ride_chat),
                    contentDescription = null,
                    modifier = Modifier.size(UthDimens.Size.IconCompact),
                )
                Spacer(Modifier.width(UthDimens.Spacing.Xs))
                Text(stringResource(R.string.rideshare_match_action_zalo))
            }
        }
    }
}

@Composable
private fun ChatSectionHeader(
    isPending: Boolean,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = UthDimens.Spacing.Sm),
        verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xxs),
    ) {
        Text(
            text = stringResource(R.string.rideshare_match_chat_header),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (isPending) {
            Text(
                text = stringResource(R.string.rideshare_match_chat_pending_limit_hint),
                style = MaterialTheme.typography.bodySmall,
                color = UthTheme.extendedColors.textTertiary,
            )
        }
    }
}

@Composable
private fun RideMessageBubble(
    message: RideMessage,
    isMine: Boolean,
    modifier: Modifier = Modifier,
) {
    val ext = UthTheme.extendedColors
    val alignment = if (isMine) Alignment.End else Alignment.Start
    val container = if (isMine) MaterialTheme.colorScheme.primaryContainer else ext.surfaceSubtle
    val contentColor = if (isMine) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
    val shape = if (isMine) UthDimens.Radius.ChatUserBubbleShape else UthDimens.Radius.ChatAssistantBubbleShape

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = alignment,
    ) {
        Box(
            modifier = Modifier.fillMaxWidth(MESSAGE_BUBBLE_MAX_WIDTH_FRACTION),
            contentAlignment = if (isMine) Alignment.CenterEnd else Alignment.CenterStart,
        ) {
            Surface(
                color = container,
                contentColor = contentColor,
                shape = shape,
            ) {
                Column(
                    modifier = Modifier.padding(
                        horizontal = UthDimens.Spacing.Md,
                        vertical = UthDimens.Spacing.Sm,
                    ),
                ) {
                    Text(
                        text = message.content,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Spacer(Modifier.height(UthDimens.Spacing.Xxs))
                    Text(
                        text = formatRideClock(message.createdAt),
                        style = MaterialTheme.typography.labelSmall,
                        color = contentColor.copy(alpha = UthDimens.Opacity.HeaderMetadata),
                    )
                }
            }
        }
    }
}

@Composable
private fun RideMatchBottomArea(
    uiState: RideMatchUiState,
    onAction: (RideMatchAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = UthDimens.Elevation.Card,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(vertical = UthDimens.Spacing.Sm),
            verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
        ) {
            if (uiState.isChatClosed) {
                Text(
                    text = stringResource(R.string.rideshare_match_chat_closed_banner),
                    style = MaterialTheme.typography.bodyMedium,
                    color = UthTheme.extendedColors.textSecondary,
                    modifier = Modifier.padding(
                        horizontal = UthDimens.Spacing.Lg,
                        vertical = UthDimens.Spacing.Xs,
                    ),
                )
            } else {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = UthDimens.Spacing.Lg),
                    horizontalArrangement = Arrangement.spacedBy(UthDimens.RideShare.QuickReplyChipSpacing),
                ) {
                    items(items = RideQuickReplies.all, key = { it.code }) { reply ->
                        val label = stringResource(reply.labelRes)
                        AssistChip(
                            onClick = { onAction(RideMatchAction.SendQuickReply(reply.code, label)) },
                            enabled = !uiState.isSendingMessage,
                            label = { Text(label) },
                        )
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = UthDimens.Spacing.Lg),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
                ) {
                    OutlinedTextField(
                        value = uiState.draftMessage,
                        onValueChange = { onAction(RideMatchAction.DraftMessageChanged(it)) },
                        placeholder = { Text(stringResource(R.string.rideshare_match_chat_placeholder)) },
                        shape = UthDimens.Radius.ChatComposerInputShape,
                        maxLines = 3,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(
                        onClick = { onAction(RideMatchAction.SendDraftMessage) },
                        enabled = !uiState.isSendingMessage && uiState.draftMessage.isNotBlank(),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_ride_send),
                            contentDescription = stringResource(R.string.rideshare_match_chat_send_cd),
                            tint = if (uiState.draftMessage.isNotBlank()) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                UthTheme.extendedColors.textTertiary
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RideMatchDialogs(
    uiState: RideMatchUiState,
    onAction: (RideMatchAction) -> Unit,
) {
    if (uiState.showCancelDialog) {
        CancelMatchDialog(
            onDismiss = { onAction(RideMatchAction.DismissCancelDialog) },
            onConfirm = { reason -> onAction(RideMatchAction.ConfirmCancelMatch(reason)) },
        )
    }
    if (uiState.showReportDialog) {
        ReportRideUserDialog(
            onDismiss = { onAction(RideMatchAction.DismissReportDialog) },
            onSubmit = { reason, details -> onAction(RideMatchAction.SubmitReport(reason, details)) },
        )
    }
    if (uiState.showBlockDialog) {
        BlockRideUserDialog(
            onDismiss = { onAction(RideMatchAction.DismissBlockDialog) },
            onConfirm = { onAction(RideMatchAction.ConfirmBlockUser) },
        )
    }
}

@Composable
private fun CancelMatchDialog(
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var reason by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.rideshare_match_cancel_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm)) {
                Text(stringResource(R.string.rideshare_match_cancel_body))
                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it },
                    label = { Text(stringResource(R.string.rideshare_match_cancel_reason_label)) },
                    placeholder = { Text(stringResource(R.string.rideshare_match_cancel_reason_hint)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(reason) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = UthTheme.extendedColors.danger,
                    contentColor = MaterialTheme.colorScheme.onError,
                ),
            ) {
                Text(stringResource(R.string.rideshare_match_cancel_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.rideshare_cancel))
            }
        },
    )
}

@Composable
private fun ReportRideUserDialog(
    onDismiss: () -> Unit,
    onSubmit: (RideReportReason, String) -> Unit,
) {
    var selectedReason by remember { mutableStateOf(RideReportReason.NO_SHOW) }
    var details by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.rideshare_report_title)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xs),
            ) {
                Text(
                    text = stringResource(R.string.rideshare_report_reason_label),
                    style = MaterialTheme.typography.labelLarge,
                )
                Column(modifier = Modifier.selectableGroup()) {
                    RideReportReason.entries.forEach { reason ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .selectable(
                                    selected = selectedReason == reason,
                                    onClick = { selectedReason = reason },
                                    role = Role.RadioButton,
                                )
                                .padding(vertical = UthDimens.Spacing.Xs),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(
                                selected = selectedReason == reason,
                                onClick = null,
                            )
                            Spacer(Modifier.width(UthDimens.Spacing.Sm))
                            Text(
                                text = stringResource(reason.labelRes()),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(UthDimens.Spacing.Xs))
                OutlinedTextField(
                    value = details,
                    onValueChange = { details = it },
                    label = { Text(stringResource(R.string.rideshare_report_details_label)) },
                    placeholder = { Text(stringResource(R.string.rideshare_report_details_hint)) },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(onClick = { onSubmit(selectedReason, details) }) {
                Text(stringResource(R.string.rideshare_report_submit))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.rideshare_cancel))
            }
        },
    )
}

@Composable
private fun BlockRideUserDialog(
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.rideshare_block_title)) },
        text = { Text(stringResource(R.string.rideshare_block_body)) },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = UthTheme.extendedColors.danger,
                    contentColor = MaterialTheme.colorScheme.onError,
                ),
            ) {
                Text(stringResource(R.string.rideshare_block_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.rideshare_cancel))
            }
        },
    )
}

private fun resolveIsMine(
    message: RideMessage,
    match: RideMatchSummary,
    currentUserId: String?,
): Boolean = when {
    currentUserId != null -> message.senderId == currentUserId
    match.counterpartId.isNotBlank() -> message.senderId != match.counterpartId
    else -> false
}

private fun buildConfirmedPins(
    exactLocation: GeoPoint,
    campus: UthCampus?,
    targetRole: RideRole?,
): ImmutableList<MapPin> {
    val pickupKind = if (targetRole == RideRole.DRIVER) MapPinKind.DRIVER else MapPinKind.PASSENGER
    val list = mutableListOf(
        MapPin(id = "exact_pickup", point = exactLocation, kind = pickupKind, selected = true),
    )
    if (campus != null) {
        val (lat, lng) = CampusReference.of(campus)
        list += MapPin(id = "campus", point = GeoPoint(lat, lng), kind = MapPinKind.CAMPUS)
    }
    return list.toImmutableList()
}
