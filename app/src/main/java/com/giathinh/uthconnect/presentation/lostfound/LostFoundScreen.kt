@file:Suppress("TooManyFunctions") // Screen composables + 11 state/theme/fontScale @Preview functions

package com.giathinh.uthconnect.presentation.lostfound

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.component.BadgeTone
import com.giathinh.uthconnect.core.designsystem.component.UthBrandTopBar
import com.giathinh.uthconnect.core.designsystem.component.UthCard
import com.giathinh.uthconnect.core.designsystem.component.UthContentSkeleton
import com.giathinh.uthconnect.core.designsystem.component.UthEmptyState
import com.giathinh.uthconnect.core.designsystem.component.UthPrimaryButton
import com.giathinh.uthconnect.core.designsystem.component.UthStatusBadge
import com.giathinh.uthconnect.core.designsystem.theme.UthDimens
import com.giathinh.uthconnect.core.designsystem.theme.UthPreview
import com.giathinh.uthconnect.core.designsystem.theme.UthTheme
import com.giathinh.uthconnect.domain.model.ItemCategory
import com.giathinh.uthconnect.domain.model.ListingKind
import com.giathinh.uthconnect.domain.model.LostFoundListing

private const val RESOLVED_CONTENT_ALPHA = 0.6f
private const val FILTER_KEY_ONLY_MINE = "toggle_only_mine"
private const val FILTER_KEY_HIDE_RESOLVED = "toggle_hide_resolved"
private const val FILTER_KEY_DIVIDER = "filter_group_divider"

/**
 * Main screen for the Lost & Found feature following UTH Design System and accessibility standards.
 */
@Composable
fun LostFoundScreen(
    uiState: LostFoundUiState,
    onAction: (LostFoundAction) -> Unit,
    onNavigateBack: () -> Unit,
    onCallClick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    var detailListingId by rememberSaveable { mutableStateOf<String?>(null) }

    val activeDetail = detailListingId?.let { id ->
        uiState.listings.find { it.id == id }
    }

    val messageText = uiState.userMessage?.let { stringResource(it.messageRes) }
    LaunchedEffect(uiState.userMessage) {
        if (uiState.userMessage != null && messageText != null) {
            snackbarHostState.showSnackbar(messageText)
            onAction(LostFoundAction.DismissMessage)
        }
    }

    val copyPhone: (String) -> Unit = { phone ->
        copyPhoneToClipboard(context, phone)
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(0),
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.navigationBarsPadding(),
            )
        },
        topBar = {
            UthBrandTopBar(
                title = stringResource(R.string.lostfound_title),
                onNavigateBack = onNavigateBack,
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { onAction(LostFoundAction.OpenReportDialog) },
                modifier = Modifier.navigationBarsPadding(),
                icon = { Icon(imageVector = Icons.Filled.Add, contentDescription = null) },
                text = {
                    Text(
                        text = stringResource(R.string.lostfound_post_action),
                        fontWeight = FontWeight.Bold,
                    )
                },
                shape = CircleShape,
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            LostFoundTopControls(
                uiState = uiState,
                onAction = onAction,
            )

            LostFoundBody(
                uiState = uiState,
                onAction = onAction,
                onCallClick = onCallClick,
                onOpenDetail = { detailListingId = it.id },
                modifier = Modifier.weight(1f),
            )
        }
    }

    activeDetail?.let { listing ->
        val isOwner = listing.userId != null && listing.userId == uiState.currentUserId
        LostFoundDetailBottomSheet(
            listing = listing,
            isOwner = isOwner,
            isDeleting = listing.id in uiState.deletingIds,
            onDismiss = { detailListingId = null },
            onCallClick = onCallClick,
            onCopyPhone = copyPhone,
            onToggleResolve = { onAction(LostFoundAction.ToggleResolveListing(listing.id)) },
            onEditClick = {
                detailListingId = null
                onAction(LostFoundAction.OpenEditDialog(listing))
            },
            onDeleteClick = {
                detailListingId = null
                onAction(LostFoundAction.RequestDeleteListing(listing))
            },
        )
    }

    uiState.pendingDeleteListing?.let { pending ->
        DeleteLostFoundDialog(
            listing = pending,
            onDismiss = { onAction(LostFoundAction.CancelDeleteListing) },
            onConfirm = { onAction(LostFoundAction.ConfirmDeleteListing) },
        )
    }

    if (uiState.isReportDialogOpen) {
        ReportItemBottomSheet(
            form = uiState.reportForm,
            onAction = onAction,
            onDismiss = { onAction(LostFoundAction.CloseReportDialog) },
        )
    }
}

@Composable
private fun LostFoundTopControls(
    uiState: LostFoundUiState,
    onAction: (LostFoundAction) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = UthDimens.Spacing.Xs),
        verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xs),
    ) {
        LostFoundSearchBar(
            query = uiState.searchQuery,
            selectedKind = uiState.selectedKind,
            onQueryChange = { onAction(LostFoundAction.UpdateSearchQuery(it)) },
            modifier = Modifier.padding(horizontal = UthDimens.Spacing.Lg),
        )

        KindSegmentedRow(
            selectedKind = uiState.selectedKind,
            lostCount = uiState.lostCount,
            foundCount = uiState.foundCount,
            onSelectKind = { onAction(LostFoundAction.SelectKind(it)) },
            modifier = Modifier.padding(horizontal = UthDimens.Spacing.Lg),
        )

        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = UthDimens.Spacing.Lg),
            horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (uiState.currentUserId != null) {
                item(key = FILTER_KEY_ONLY_MINE) {
                    LostFoundFilterChip(
                        label = stringResource(R.string.lostfound_filter_only_mine),
                        selected = uiState.onlyMine,
                        onClick = { onAction(LostFoundAction.SetOnlyMine(!uiState.onlyMine)) },
                    )
                }
            }

            item(key = FILTER_KEY_HIDE_RESOLVED) {
                LostFoundFilterChip(
                    label = stringResource(R.string.lostfound_filter_hide_resolved),
                    selected = !uiState.showResolved,
                    onClick = { onAction(LostFoundAction.SetShowResolved(!uiState.showResolved)) },
                )
            }

            item(key = FILTER_KEY_DIVIDER) {
                VerticalDivider(
                    modifier = Modifier.height(UthDimens.Size.Badge),
                    thickness = UthDimens.Size.Stroke,
                    color = MaterialTheme.colorScheme.outlineVariant,
                )
            }

            items(
                items = ItemCategory.entries,
                key = { it.name },
            ) { category ->
                LostFoundFilterChip(
                    label = stringResource(category.labelRes()),
                    selected = uiState.selectedCategory == category,
                    onClick = { onAction(LostFoundAction.SelectCategory(category)) },
                )
            }
        }
    }
}

@Composable
private fun LostFoundFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Giữ tương phản WCAG AA trên cả Light (5.46:1) và Dark (8.49:1 với onPrimaryContainer).
    val selectedContentColor = if (UthTheme.extendedColors.isLight) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.onPrimaryContainer
    }

    FilterChip(
        selected = selected,
        onClick = onClick,
        modifier = modifier,
        shape = MaterialTheme.shapes.small,
        leadingIcon = if (selected) {
            {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = null,
                    modifier = Modifier.size(UthDimens.Size.IconCompact),
                )
            }
        } else {
            null
        },
        label = {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
            selectedLabelColor = selectedContentColor,
            selectedLeadingIconColor = selectedContentColor,
            labelColor = UthTheme.extendedColors.textSecondary,
        ),
        border = FilterChipDefaults.filterChipBorder(
            enabled = true,
            selected = selected,
            borderColor = MaterialTheme.colorScheme.outline,
            borderWidth = UthDimens.Size.Stroke,
        ),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LostFoundBody(
    uiState: LostFoundUiState,
    onAction: (LostFoundAction) -> Unit,
    onCallClick: (String) -> Unit,
    onOpenDetail: (LostFoundListing) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (uiState.isLoading && uiState.listings.isEmpty()) {
        UthContentSkeleton(
            modifier = modifier
                .fillMaxSize()
                .navigationBarsPadding(),
        )
        return
    }

    val navBarBottomPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val bottomClearance = UthDimens.Size.FabBottomClearance + navBarBottomPadding

    PullToRefreshBox(
        isRefreshing = uiState.isRefreshing,
        onRefresh = { onAction(LostFoundAction.Refresh) },
        modifier = modifier.fillMaxSize(),
    ) {
        when {
            uiState.isError -> {
                UthEmptyState(
                    title = stringResource(R.string.lostfound_load_error_title),
                    body = stringResource(R.string.lostfound_load_error_desc),
                    icon = Icons.Filled.Warning,
                    actionLabel = stringResource(R.string.common_retry),
                    onAction = { onAction(LostFoundAction.Retry) },
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(bottom = bottomClearance),
                )
            }

            uiState.isEmpty -> {
                val emptyTitle = if (uiState.searchQuery.isNotBlank()) {
                    stringResource(R.string.lostfound_no_results_title)
                } else {
                    stringResource(R.string.lostfound_empty_list)
                }
                val emptyBody = if (uiState.searchQuery.isNotBlank()) {
                    stringResource(R.string.lostfound_no_results_desc, uiState.searchQuery)
                } else {
                    stringResource(R.string.lostfound_empty_desc)
                }
                val emptyActionLabel = if (uiState.hasActiveFilters) {
                    stringResource(R.string.lostfound_reset_filters)
                } else {
                    stringResource(R.string.lostfound_post_action)
                }
                val emptyOnAction: () -> Unit = if (uiState.hasActiveFilters) {
                    { onAction(LostFoundAction.ResetFilters) }
                } else {
                    { onAction(LostFoundAction.OpenReportDialog) }
                }
                UthEmptyState(
                    title = emptyTitle,
                    body = emptyBody,
                    actionLabel = emptyActionLabel,
                    onAction = emptyOnAction,
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(bottom = bottomClearance),
                )
            }

            else -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = UthDimens.Spacing.Lg,
                        end = UthDimens.Spacing.Lg,
                        top = UthDimens.Spacing.Sm,
                        bottom = bottomClearance,
                    ),
                    verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Md),
                ) {
                    items(
                        items = uiState.filteredListings,
                        key = { it.id },
                    ) { item ->
                        val isOwner = item.userId != null && item.userId == uiState.currentUserId
                        LostFoundItemCard(
                            listing = item,
                            isOwner = isOwner,
                            isDeleting = item.id in uiState.deletingIds,
                            onOpenDetail = { onOpenDetail(item) },
                            onToggleResolve = { onAction(LostFoundAction.ToggleResolveListing(item.id)) },
                            onEditClick = { onAction(LostFoundAction.OpenEditDialog(item)) },
                            onDeleteClick = { onAction(LostFoundAction.RequestDeleteListing(item)) },
                            onCallClick = { onCallClick(item.contactPhone) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LostFoundSearchBar(
    query: String,
    selectedKind: ListingKind,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val hintRes = if (selectedKind == ListingKind.LOST) {
        R.string.lostfound_search_hint_lost
    } else {
        R.string.lostfound_search_hint_found
    }
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        placeholder = { Text(stringResource(hintRes), maxLines = 1, overflow = TextOverflow.Ellipsis) },
        leadingIcon = {
            Icon(
                imageVector = Icons.Filled.Search,
                contentDescription = null,
            )
        },
        trailingIcon = if (query.isNotEmpty()) {
            {
                IconButton(
                    onClick = { onQueryChange("") },
                    modifier = Modifier.size(UthDimens.Size.MinTouchTarget),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = stringResource(R.string.lostfound_clear_search),
                    )
                }
            }
        } else {
            null
        },
        singleLine = true,
        shape = MaterialTheme.shapes.small,
        modifier = modifier.fillMaxWidth(),
    )
}

@Composable
private fun KindSegmentedRow(
    selectedKind: ListingKind,
    lostCount: Int,
    foundCount: Int,
    onSelectKind: (ListingKind) -> Unit,
    modifier: Modifier = Modifier,
) {
    val unselectedTabContentColor = if (UthTheme.extendedColors.isLight) {
        MaterialTheme.colorScheme.onSurfaceVariant
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    val tabs = listOf(
        ListingKind.LOST to stringResource(R.string.lostfound_tab_lost, lostCount),
        ListingKind.FOUND to stringResource(R.string.lostfound_tab_found, foundCount),
    )
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .selectableGroup(),
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(UthDimens.Size.Stroke, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
                .padding(UthDimens.Spacing.Xs),
            horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xs),
        ) {
            tabs.forEach { (kind, label) ->
                val selected = selectedKind == kind
                Surface(
                    selected = selected,
                    onClick = { onSelectKind(kind) },
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .heightIn(min = UthDimens.Size.SegmentedControlHeight)
                        .semantics { role = Role.Tab },
                    shape = MaterialTheme.shapes.small,
                    color = if (selected) {
                        MaterialTheme.colorScheme.surface
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    },
                    shadowElevation = if (selected) UthDimens.Elevation.Card else UthDimens.Elevation.None,
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(
                            horizontal = UthDimens.Spacing.Sm,
                            vertical = UthDimens.Spacing.Xs,
                        ),
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                unselectedTabContentColor
                            },
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LostFoundItemCard(
    listing: LostFoundListing,
    isOwner: Boolean,
    isDeleting: Boolean,
    onOpenDetail: () -> Unit,
    onToggleResolve: () -> Unit,
    onEditClick: () -> Unit,
    onDeleteClick: () -> Unit,
    onCallClick: () -> Unit,
) {
    val showContact = shouldShowContactAction(isOwner, listing.isResolved, listing.contactPhone)
    val hasActions = isOwner || showContact
    val imageModifier = if (listing.isResolved) {
        Modifier.alpha(RESOLVED_CONTENT_ALPHA)
    } else {
        Modifier
    }

    UthCard(onClick = onOpenDetail) {
        Column(verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm)) {
            ItemCardHeader(
                listing = listing,
                isOwner = isOwner,
                isDeleting = isDeleting,
                onEditClick = onEditClick,
                onDeleteClick = onDeleteClick,
            )

            Column(
                verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
            ) {
                if (listing.imageUrl.isTrustedLostFoundImageUrl()) {
                    LostFoundListingImage(
                        imageUrl = listing.imageUrl.orEmpty(),
                        contentDescription = listing.title,
                        modifier = imageModifier,
                    )
                }

                Text(
                    text = listing.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )

                if (listing.description.isNotBlank()) {
                    Text(
                        text = listing.description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.semantics(mergeDescendants = true) {},
                ) {
                    Icon(
                        imageVector = Icons.Filled.LocationOn,
                        contentDescription = null,
                        modifier = Modifier.size(UthDimens.Size.IconCompact),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(modifier = Modifier.width(UthDimens.Spacing.Xs))
                    Text(
                        text = listing.location,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                if (listing.contactName.isNotBlank()) {
                    Text(
                        text = stringResource(R.string.lostfound_poster_prefix, listing.contactName),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            if (hasActions) {
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant,
                    thickness = UthDimens.Size.Stroke,
                )

                ItemCardActions(
                    listing = listing,
                    isOwner = isOwner,
                    isDeleting = isDeleting,
                    showContact = showContact,
                    onToggleResolve = onToggleResolve,
                    onCallClick = onCallClick,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ItemCardHeader(
    listing: LostFoundListing,
    isOwner: Boolean,
    isDeleting: Boolean,
    onEditClick: () -> Unit,
    onDeleteClick: () -> Unit,
) {
    var menuExpanded by remember(listing.id) { mutableStateOf(false) }
    val isLargeText = LocalDensity.current.fontScale >= UthDimens.Layout.LargeTextScale

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xs),
            verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xs),
            itemVerticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f),
        ) {
            val badgeSpec = listing.kind.statusBadgeSpec()
            UthStatusBadge(
                text = stringResource(badgeSpec.labelRes),
                tone = badgeSpec.tone,
                icon = badgeSpec.icon,
            )
            if (listing.isResolved) {
                UthStatusBadge(
                    text = stringResource(badgeSpec.resolvedLabelRes),
                    tone = BadgeTone.Success,
                    icon = Icons.Filled.CheckCircle,
                )
            }
            if (listing.category != ItemCategory.ALL) {
                UthStatusBadge(
                    text = stringResource(listing.category.labelRes()),
                    tone = BadgeTone.Neutral,
                    icon = null,
                )
            }
            if (isLargeText) {
                Text(
                    text = listing.date,
                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }

        if (!isLargeText || isOwner) {
            Spacer(modifier = Modifier.width(UthDimens.Spacing.Sm))

            Row(verticalAlignment = Alignment.CenterVertically) {
                if (!isLargeText) {
                    Text(
                        text = listing.date,
                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
                if (isOwner) {
                    Box {
                        IconButton(
                            onClick = { menuExpanded = true },
                            enabled = !isDeleting,
                            modifier = Modifier.size(UthDimens.Size.MinTouchTarget),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.MoreVert,
                                contentDescription = stringResource(R.string.lostfound_action_more_options),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        DropdownMenu(
                            expanded = menuExpanded,
                            onDismissRequest = { menuExpanded = false },
                        ) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.lostfound_action_edit)) },
                                enabled = !isDeleting,
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Filled.Edit,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                    )
                                },
                                onClick = {
                                    menuExpanded = false
                                    onEditClick()
                                },
                            )
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = stringResource(R.string.lostfound_action_delete),
                                        color = MaterialTheme.colorScheme.error,
                                    )
                                },
                                enabled = !isDeleting,
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Filled.Delete,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error,
                                    )
                                },
                                onClick = {
                                    menuExpanded = false
                                    onDeleteClick()
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ItemCardActions(
    listing: LostFoundListing,
    isOwner: Boolean,
    isDeleting: Boolean,
    showContact: Boolean,
    onToggleResolve: () -> Unit,
    onCallClick: () -> Unit,
) {
    val actionPadding = PaddingValues(
        horizontal = UthDimens.Spacing.Md,
        vertical = UthDimens.Spacing.Sm,
    )

    when {
        isOwner -> {
            val toggleLabel = stringResource(resolveToggleActionLabelRes(listing.kind, listing.isResolved))
            if (listing.isResolved) {
                FilledTonalButton(
                    onClick = onToggleResolve,
                    enabled = !isDeleting,
                    shape = MaterialTheme.shapes.small,
                    contentPadding = actionPadding,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = UthDimens.Size.ButtonHeight),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(UthDimens.Size.IconCompact),
                    )
                    Spacer(modifier = Modifier.width(UthDimens.Spacing.Xs))
                    Text(
                        text = toggleLabel,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            } else {
                OutlinedButton(
                    onClick = onToggleResolve,
                    enabled = !isDeleting,
                    shape = MaterialTheme.shapes.small,
                    contentPadding = actionPadding,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = UthDimens.Size.ButtonHeight),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Check,
                        contentDescription = null,
                        modifier = Modifier.size(UthDimens.Size.IconCompact),
                    )
                    Spacer(modifier = Modifier.width(UthDimens.Spacing.Xs))
                    Text(
                        text = toggleLabel,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        showContact -> {
            UthPrimaryButton(
                text = stringResource(R.string.lostfound_call_contact),
                onClick = onCallClick,
                leadingIcon = Icons.Filled.Call,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

private fun copyPhoneToClipboard(context: Context, phone: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    clipboard.setPrimaryClip(ClipData.newPlainText("phone", phone))
}

private val PreviewListings = listOf(
    LostFoundListing(
        id = "1",
        title = "Thẻ sinh viên UTH",
        description = "Rơi gần khu vực thư viện CS1 vào buổi sáng, có bọc nhựa trong suốt.",
        kind = ListingKind.LOST,
        category = ItemCategory.STUDENT_CARD,
        location = "Thư viện CS1",
        date = "26/11/2026",
        contactName = "Nguyễn Văn A",
        contactPhone = "0912345678",
        userId = "owner-1",
    ),
    LostFoundListing(
        id = "2",
        title = "Ví da đen kèm thẻ gửi xe",
        description = "Đã tìm lại được tại phòng công tác sinh viên cơ sở Bình Thạnh.",
        kind = ListingKind.LOST,
        category = ItemCategory.WALLET_PAPERS,
        location = "Phòng CTSV CS1",
        date = "25/11/2026",
        contactName = "Nguyễn Văn A",
        contactPhone = "0912345678",
        isResolved = true,
        userId = "owner-1",
    ),
    LostFoundListing(
        id = "3",
        title = "Tai nghe Bluetooth màu trắng",
        description = "Nhặt được tại giảng đường B204 sau tiết 3.",
        kind = ListingKind.FOUND,
        category = ItemCategory.ELECTRONICS,
        location = "Phòng B204 CS1",
        date = "27/11/2026",
        contactName = "Trần Thị B",
        contactPhone = "0987654321",
        userId = "other-user",
    ),
    LostFoundListing(
        id = "4",
        title = "Bình giữ nhiệt inox xanh đậm",
        description = "Đã trao trả lại cho chủ nhân tại quầy bảo vệ cổng chính.",
        kind = ListingKind.FOUND,
        category = ItemCategory.PERSONAL_ITEMS,
        location = "Cổng chính CS1",
        date = "26/11/2026",
        contactName = "Lê Văn C",
        contactPhone = "0909111222",
        isResolved = true,
        userId = "other-user",
    ),
)

@Suppress("UnusedPrivateMember")
@Preview(name = "Owner - Light", showBackground = true)
@Composable
private fun LostFoundScreenOwnerLightPreview() {
    UthPreview(darkTheme = false) {
        LostFoundScreen(
            uiState = LostFoundUiState(
                currentUserId = "owner-1",
                listings = PreviewListings,
            ),
            onAction = {},
            onNavigateBack = {},
            onCallClick = {},
        )
    }
}

@Suppress("UnusedPrivateMember")
@Preview(name = "Owner - Dark", showBackground = true)
@Composable
private fun LostFoundScreenOwnerDarkPreview() {
    UthPreview(darkTheme = true) {
        LostFoundScreen(
            uiState = LostFoundUiState(
                currentUserId = "owner-1",
                listings = PreviewListings,
            ),
            onAction = {},
            onNavigateBack = {},
            onCallClick = {},
        )
    }
}

@Suppress("UnusedPrivateMember")
@Preview(name = "Guest - Light", showBackground = true)
@Composable
private fun LostFoundScreenGuestLightPreview() {
    UthPreview(darkTheme = false) {
        LostFoundScreen(
            uiState = LostFoundUiState(
                currentUserId = "guest-user",
                selectedKind = ListingKind.FOUND,
                listings = PreviewListings,
            ),
            onAction = {},
            onNavigateBack = {},
            onCallClick = {},
        )
    }
}

@Suppress("UnusedPrivateMember")
@Preview(name = "Guest - Dark", showBackground = true)
@Composable
private fun LostFoundScreenGuestDarkPreview() {
    UthPreview(darkTheme = true) {
        LostFoundScreen(
            uiState = LostFoundUiState(
                currentUserId = "guest-user",
                selectedKind = ListingKind.FOUND,
                listings = PreviewListings,
            ),
            onAction = {},
            onNavigateBack = {},
            onCallClick = {},
        )
    }
}

@Suppress("UnusedPrivateMember")
@Preview(name = "Loading - Light", showBackground = true)
@Composable
private fun LostFoundScreenLoadingLightPreview() {
    UthPreview(darkTheme = false) {
        LostFoundScreen(
            uiState = LostFoundUiState(isLoading = true),
            onAction = {},
            onNavigateBack = {},
            onCallClick = {},
        )
    }
}

@Suppress("UnusedPrivateMember")
@Preview(name = "Loading - Dark", showBackground = true)
@Composable
private fun LostFoundScreenLoadingDarkPreview() {
    UthPreview(darkTheme = true) {
        LostFoundScreen(
            uiState = LostFoundUiState(isLoading = true),
            onAction = {},
            onNavigateBack = {},
            onCallClick = {},
        )
    }
}

@Suppress("UnusedPrivateMember")
@Preview(name = "Empty - Light", showBackground = true)
@Composable
private fun LostFoundScreenEmptyLightPreview() {
    UthPreview(darkTheme = false) {
        LostFoundScreen(
            uiState = LostFoundUiState(
                searchQuery = "MacBook",
                listings = PreviewListings,
            ),
            onAction = {},
            onNavigateBack = {},
            onCallClick = {},
        )
    }
}

@Suppress("UnusedPrivateMember")
@Preview(name = "Empty - Dark", showBackground = true)
@Composable
private fun LostFoundScreenEmptyDarkPreview() {
    UthPreview(darkTheme = true) {
        LostFoundScreen(
            uiState = LostFoundUiState(
                searchQuery = "MacBook",
                listings = PreviewListings,
            ),
            onAction = {},
            onNavigateBack = {},
            onCallClick = {},
        )
    }
}

@Suppress("UnusedPrivateMember")
@Preview(name = "Error - Light", showBackground = true)
@Composable
private fun LostFoundScreenErrorLightPreview() {
    UthPreview(darkTheme = false) {
        LostFoundScreen(
            uiState = LostFoundUiState(isError = true),
            onAction = {},
            onNavigateBack = {},
            onCallClick = {},
        )
    }
}

@Suppress("UnusedPrivateMember")
@Preview(name = "Error - Dark", showBackground = true)
@Composable
private fun LostFoundScreenErrorDarkPreview() {
    UthPreview(darkTheme = true) {
        LostFoundScreen(
            uiState = LostFoundUiState(isError = true),
            onAction = {},
            onNavigateBack = {},
            onCallClick = {},
        )
    }
}

@Suppress("UnusedPrivateMember")
@Preview(name = "FontScale 200%", showBackground = true, fontScale = 2.0f)
@Composable
private fun LostFoundScreenLargeFontPreview() {
    UthPreview(darkTheme = false) {
        LostFoundScreen(
            uiState = LostFoundUiState(
                currentUserId = "owner-1",
                listings = PreviewListings,
            ),
            onAction = {},
            onNavigateBack = {},
            onCallClick = {},
        )
    }
}
