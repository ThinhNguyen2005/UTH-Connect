package com.giathinh.uthconnect.presentation.rideshare.mine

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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.component.BadgeTone
import com.giathinh.uthconnect.core.designsystem.component.UthCard
import com.giathinh.uthconnect.core.designsystem.component.UthEmptyState
import com.giathinh.uthconnect.core.designsystem.component.UthPillTab
import com.giathinh.uthconnect.core.designsystem.component.UthSnackbarHost
import com.giathinh.uthconnect.core.designsystem.component.UthStatusBadge
import com.giathinh.uthconnect.core.designsystem.theme.UthDimens
import com.giathinh.uthconnect.core.designsystem.theme.UthTheme
import com.giathinh.uthconnect.domain.model.RideMatchStatus
import com.giathinh.uthconnect.domain.model.RideMatchSummary
import com.giathinh.uthconnect.domain.model.RidePostStatus
import com.giathinh.uthconnect.domain.model.RidePostSummary
import com.giathinh.uthconnect.domain.model.WeeklyRide
import com.giathinh.uthconnect.presentation.rideshare.map.seatsLabel
import com.giathinh.uthconnect.presentation.rideshare.match.badgeTone
import com.giathinh.uthconnect.presentation.rideshare.match.formatRideDateTime
import com.giathinh.uthconnect.presentation.rideshare.match.formatRideRoute
import com.giathinh.uthconnect.presentation.rideshare.match.labelRes
import com.giathinh.uthconnect.presentation.rideshare.match.shortLabelRes
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

@Composable
fun MyRideActivityScreen(
    uiState: MyRideActivityUiState,
    onAction: (MyRideActivityAction) -> Unit,
    onNavigateBack: () -> Unit,
    onOpenMatch: (String) -> Unit,
    onExploreMap: () -> Unit,
    snackbarHostState: SnackbarHostState,
    schedules: ImmutableList<WeeklyRide> = persistentListOf(),
    busy: Boolean = false,
    onEdit: (String) -> Unit = {},
    onPublish: (WeeklyRide) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(0),
        snackbarHost = { UthSnackbarHost(hostState = snackbarHostState) },
        topBar = {
            MyRideActivityHeader(
                selectedTab = uiState.selectedTab,
                onSelectTab = { onAction(MyRideActivityAction.SelectTab(it)) },
                onNavigateBack = onNavigateBack,
            )
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding(),
        ) {
            when {
                uiState.isLoading -> Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(UthDimens.Size.Progress),
                        strokeWidth = UthDimens.Size.ProgressStroke,
                    )
                }

                uiState.failure != null && uiState.posts.isEmpty() && uiState.matches.isEmpty() -> UthEmptyState(
                    title = stringResource(R.string.rideshare_activity_error_title),
                    body = stringResource(uiState.failure.labelRes()),
                    icon = Icons.Filled.Warning,
                    actionLabel = stringResource(R.string.rideshare_retry),
                    onAction = { onAction(MyRideActivityAction.Refresh) },
                )

                uiState.isCurrentTabEmpty -> MyRideEmptyTabState(
                    selectedTab = uiState.selectedTab,
                    onExploreMap = onExploreMap,
                )

                uiState.selectedTab == MyRideActivityTab.POSTS -> LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(UthDimens.Spacing.Lg),
                    verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Md),
                ) {
                    items(items = schedules, key = { "schedule-" + it.postId }) { schedule ->
                        WeeklyRideCard(
                            schedule = schedule,
                            busy = busy || uiState.matches.any { it.status == RideMatchStatus.CONFIRMED },
                            onEdit = { onEdit(schedule.postId) },
                            onPublish = { onPublish(schedule) },
                        )
                    }
                    items(items = uiState.posts, key = { it.id }) { post ->
                        MyRidePostCard(
                            post = post,
                            isCancelling = uiState.isCancellingPost,
                            busy = busy || uiState.matches.any { it.status == RideMatchStatus.CONFIRMED },
                            onRepeat = { onEdit(post.id) },
                            onExploreMap = onExploreMap,
                            onCancelClick = { onAction(MyRideActivityAction.RequestCancelPost(post.id)) },
                        )
                    }
                }

                else -> LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(UthDimens.Spacing.Lg),
                    verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Md),
                ) {
                    items(items = uiState.matches, key = { it.id }) { match ->
                        MyRideMatchCard(
                            match = match,
                            onClick = { onOpenMatch(match.id) },
                        )
                    }
                }
            }
        }
    }

    if (uiState.pendingCancelPostId != null) {
        CancelPostConfirmDialog(
            onDismiss = { onAction(MyRideActivityAction.DismissCancelPostDialog) },
            onConfirm = { onAction(MyRideActivityAction.ConfirmCancelPost) },
        )
    }
}

@Composable
private fun MyRideActivityHeader(
    selectedTab: MyRideActivityTab,
    onSelectTab: (MyRideActivityTab) -> Unit,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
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
            Text(
                text = stringResource(R.string.rideshare_activity_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = colors.onPrimary,
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.surface)
                .padding(horizontal = UthDimens.Spacing.Lg, vertical = UthDimens.Spacing.Sm),
            horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
        ) {
            UthPillTab(
                label = stringResource(R.string.rideshare_activity_tab_posts),
                selected = selectedTab == MyRideActivityTab.POSTS,
                onClick = { onSelectTab(MyRideActivityTab.POSTS) },
            )
            UthPillTab(
                label = stringResource(R.string.rideshare_activity_tab_matches),
                selected = selectedTab == MyRideActivityTab.MATCHES,
                onClick = { onSelectTab(MyRideActivityTab.MATCHES) },
            )
        }
    }
}

@Composable
private fun MyRideEmptyTabState(
    selectedTab: MyRideActivityTab,
    onExploreMap: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val titleRes = if (selectedTab == MyRideActivityTab.POSTS) {
        R.string.rideshare_activity_empty_posts_title
    } else {
        R.string.rideshare_activity_empty_matches_title
    }
    val bodyRes = if (selectedTab == MyRideActivityTab.POSTS) {
        R.string.rideshare_activity_empty_posts_body
    } else {
        R.string.rideshare_activity_empty_matches_body
    }
    UthEmptyState(
        title = stringResource(titleRes),
        body = stringResource(bodyRes),
        actionLabel = stringResource(R.string.rideshare_activity_action_explore),
        onAction = onExploreMap,
        modifier = modifier,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MyRidePostCard(
    post: RidePostSummary,
    isCancelling: Boolean,
    busy: Boolean,
    onRepeat: () -> Unit,
    onExploreMap: () -> Unit,
    onCancelClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val routeText = remember(post, context) {
        formatRideRoute(
            context = context,
            direction = post.direction,
            originCampus = post.originCampus,
            destinationCampus = post.destinationCampus,
            areaLabel = post.areaLabel,
        )
    }

    UthCard(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
        ) {
            Text(
                text = routeText,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            UthStatusBadge(
                text = stringResource(post.status.labelRes()),
                tone = post.status.badgeTone(),
            )
        }
        Spacer(Modifier.height(UthDimens.Spacing.Xs))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
        ) {
            Text(
                text = stringResource(post.role.shortLabelRes()),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                text = "·",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.outline,
            )
            Text(
                text = stringResource(post.direction.labelRes()),
                style = MaterialTheme.typography.bodySmall,
                color = UthTheme.extendedColors.textSecondary,
            )
        }
        Spacer(Modifier.height(UthDimens.Spacing.Xs))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_ride_schedule),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(UthDimens.Size.IconBadge),
            )
            Text(
                text = formatRideDateTime(post.departureAt),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = "·",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.outline,
            )
            Text(
                text = post.seatsLabel(),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        TextButton(enabled = !busy, onClick = onRepeat) {
            Text(stringResource(R.string.ride_weekly))
        }
        if (post.status == RidePostStatus.OPEN) {
            Spacer(Modifier.height(UthDimens.Spacing.Md))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
                verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
            ) {
                Button(
                    onClick = onExploreMap,
                    shape = MaterialTheme.shapes.small,
                ) {
                    Text(stringResource(R.string.rideshare_activity_action_find_matches))
                }
                OutlinedButton(
                    onClick = onCancelClick,
                    enabled = !isCancelling,
                    shape = MaterialTheme.shapes.small,
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = UthTheme.extendedColors.danger,
                    ),
                ) {
                    Text(stringResource(R.string.rideshare_activity_action_cancel_post))
                }
            }
        }
    }
}

@Composable
internal fun MyRideMatchCard(
    match: RideMatchSummary,
    onClick: () -> Unit,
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
    val directionBadgeText = if (match.isTargetAuthor) {
        stringResource(R.string.rideshare_activity_role_incoming)
    } else {
        stringResource(R.string.rideshare_activity_role_outgoing)
    }
    val directionBadgeTone = if (match.isTargetAuthor) BadgeTone.Accent else BadgeTone.Neutral

    UthCard(onClick = onClick, modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xs),
            ) {
                Text(
                    text = match.counterpartName.ifBlank { stringResource(R.string.rideshare_match_title) },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (match.counterpartVerified) {
                    Icon(
                        painter = painterResource(R.drawable.ic_verified_shield),
                        contentDescription = stringResource(R.string.rideshare_verified_badge),
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(UthDimens.Size.IconCompact),
                    )
                }
            }
            UthStatusBadge(
                text = stringResource(match.status.labelRes()),
                tone = match.status.badgeTone(),
            )
        }
        Spacer(Modifier.height(UthDimens.Spacing.Xs))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
        ) {
            UthStatusBadge(text = directionBadgeText, tone = directionBadgeTone, icon = null)
            Text(
                text = routeText,
                style = MaterialTheme.typography.bodySmall,
                color = UthTheme.extendedColors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }
        match.departureAt?.let { departure ->
            Spacer(Modifier.height(UthDimens.Spacing.Xs))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    painter = painterResource(R.drawable.ic_ride_schedule),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(UthDimens.Size.IconBadge),
                )
                Spacer(Modifier.width(UthDimens.Spacing.Xs))
                Text(
                    text = formatRideDateTime(departure),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.height(UthDimens.Spacing.Sm))
        OutlinedButton(
            onClick = onClick,
            shape = MaterialTheme.shapes.small,
        ) {
            Text(stringResource(R.string.rideshare_activity_action_open_match))
        }
    }
}

@Composable
private fun CancelPostConfirmDialog(
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.rideshare_activity_cancel_post_title)) },
        text = { Text(stringResource(R.string.rideshare_activity_cancel_post_body)) },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = UthTheme.extendedColors.danger,
                    contentColor = MaterialTheme.colorScheme.onError,
                ),
            ) {
                Text(stringResource(R.string.rideshare_activity_cancel_post_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.rideshare_cancel))
            }
        },
    )
}
