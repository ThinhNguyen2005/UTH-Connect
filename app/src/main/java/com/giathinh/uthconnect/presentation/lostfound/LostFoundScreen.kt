package com.giathinh.uthconnect.presentation.lostfound

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.component.UthBrandTopBar
import com.giathinh.uthconnect.core.designsystem.component.UthEmptyState
import com.giathinh.uthconnect.core.designsystem.component.UthPillTab
import com.giathinh.uthconnect.core.designsystem.component.UthPullToRefreshBox
import com.giathinh.uthconnect.core.designsystem.component.UthSnackbarHost
import com.giathinh.uthconnect.core.designsystem.theme.UthDimens
import com.giathinh.uthconnect.core.designsystem.theme.UthTheme
import com.giathinh.uthconnect.core.designsystem.theme.tabular
import com.giathinh.uthconnect.domain.model.ListingKind
import kotlinx.coroutines.launch

internal const val LOST_FOUND_GRID_COLUMNS = 2

/**
 * Màn hình Đồ thất lạc — tái sử dụng layout lưới 2 cột chuẩn cộng đồng từ Ghép trọ
 * (UthBrandTopBar, thanh tìm kiếm + nút bộ lọc, FeedHeader, thẻ ảnh 4:3 đồng đều chiều cao).
 */
@Composable
fun LostFoundScreen(
    uiState: LostFoundUiState,
    onAction: (LostFoundAction) -> Unit,
    onNavigateBack: () -> Unit,
    onListingClick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val snackbarHostState = remember { SnackbarHostState() }

    val scope = rememberCoroutineScope()
    val retryLabel = stringResource(R.string.common_retry)
    val message = uiState.userMessage
    val messageText = message?.let { stringResource(it.messageRes) }
    LaunchedEffect(message) {
        if (messageText != null) {
            onAction(LostFoundAction.DismissMessage)
            scope.launch {
                val result = snackbarHostState.showSnackbar(
                    message = messageText,
                    actionLabel = retryLabel.takeIf { message == UserMessage.RefreshFailed },
                )
                if (result == SnackbarResult.ActionPerformed) onAction(LostFoundAction.Refresh)
            }
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(0),
        snackbarHost = { UthSnackbarHost(hostState = snackbarHostState) },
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
                shape = UthDimens.Radius.PillShape,
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                icon = { Icon(imageVector = Icons.Filled.Add, contentDescription = null) },
                text = {
                    Text(
                        text = stringResource(R.string.lostfound_post_action),
                        style = MaterialTheme.typography.labelLarge,
                    )
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            LostFoundSearchBar(
                query = uiState.searchQuery,
                selectedKind = uiState.selectedKind,
                hasSheetFilters = uiState.hasSheetFilters,
                onQueryChange = { onAction(LostFoundAction.UpdateSearchQuery(it)) },
                onOpenFilters = { onAction(LostFoundAction.OpenFilters) },
            )

            LostFoundKindRow(
                selectedKind = uiState.selectedKind,
                lostCount = uiState.lostCount,
                foundCount = uiState.foundCount,
                onSelectKind = { onAction(LostFoundAction.SelectKind(it)) },
            )

            LostFoundBody(
                uiState = uiState,
                onAction = onAction,
                onListingClick = onListingClick,
                modifier = Modifier.weight(1f),
            )
        }
    }

    if (uiState.isFilterDialogOpen) {
        LostFoundFilterBottomSheet(
            uiState = uiState,
            onAction = onAction,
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
private fun LostFoundSearchBar(
    query: String,
    selectedKind: ListingKind,
    hasSheetFilters: Boolean,
    onQueryChange: (String) -> Unit,
    onOpenFilters: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val keyboardController = LocalSoftwareKeyboardController.current
    val hintRes = if (selectedKind == ListingKind.LOST) {
        R.string.lostfound_search_hint_lost
    } else {
        R.string.lostfound_search_hint_found
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = UthDimens.Spacing.Lg, vertical = UthDimens.Spacing.Sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
    ) {
        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            placeholder = {
                Text(
                    text = stringResource(hintRes),
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            trailingIcon = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { onQueryChange("") }) {
                            Icon(
                                imageVector = Icons.Filled.Clear,
                                contentDescription = stringResource(R.string.lostfound_clear_search),
                            )
                        }
                    }
                    IconButton(onClick = { keyboardController?.hide() }) {
                        Icon(
                            imageVector = Icons.Filled.Search,
                            contentDescription = stringResource(R.string.lostfound_search_desc),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { keyboardController?.hide() }),
            modifier = Modifier.weight(1f),
            shape = MaterialTheme.shapes.medium,
            singleLine = true,
        )

        Surface(
            onClick = onOpenFilters,
            modifier = Modifier.size(UthDimens.Size.ButtonHeight),
            shape = MaterialTheme.shapes.medium,
            color = if (hasSheetFilters) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                UthTheme.extendedColors.surfaceSubtle
            },
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    painter = painterResource(R.drawable.ic_housing_filter),
                    contentDescription = stringResource(R.string.lostfound_filter_trigger),
                    tint = if (hasSheetFilters) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.primary
                    },
                    modifier = Modifier.size(UthDimens.Size.Icon),
                )
            }
        }
    }
}

@Composable
private fun LostFoundKindRow(
    selectedKind: ListingKind,
    lostCount: Int,
    foundCount: Int,
    onSelectKind: (ListingKind) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyRow(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = UthDimens.Spacing.Lg),
        horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        item(key = ListingKind.LOST.name) {
            UthPillTab(
                label = stringResource(R.string.lostfound_tab_lost, lostCount),
                selected = selectedKind == ListingKind.LOST,
                onClick = { onSelectKind(ListingKind.LOST) },
            )
        }
        item(key = ListingKind.FOUND.name) {
            UthPillTab(
                label = stringResource(R.string.lostfound_tab_found, foundCount),
                selected = selectedKind == ListingKind.FOUND,
                onClick = { onSelectKind(ListingKind.FOUND) },
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LostFoundFeedHeader(
    visibleCount: Int,
    hasActiveFilters: Boolean,
    canToggleOnlyMine: Boolean,
    onlyMine: Boolean,
    onResetFilters: () -> Unit,
    onToggleOnlyMine: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isLargeText = LocalDensity.current.fontScale >= UthDimens.Layout.LargeTextScale
    FlowRow(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = UthDimens.Spacing.Lg),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.Center,
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = pluralStringResource(R.plurals.lostfound_visible_count, visibleCount, visibleCount),
            style = MaterialTheme.typography.labelMedium.tabular(),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = if (isLargeText) Modifier.fillMaxWidth() else Modifier,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xs),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            if (hasActiveFilters) {
                TextButton(onClick = onResetFilters) {
                    Text(stringResource(R.string.lostfound_reset_filters))
                }
            }
            if (canToggleOnlyMine) {
                TextButton(
                    onClick = onToggleOnlyMine,
                    modifier = Modifier.semantics { selected = onlyMine },
                ) {
                    if (onlyMine) {
                        Icon(
                            imageVector = Icons.Filled.Check,
                            contentDescription = null,
                            modifier = Modifier.size(UthDimens.Size.IconCompact),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(modifier = Modifier.width(UthDimens.Spacing.Xs))
                    }
                    Text(
                        text = stringResource(R.string.lostfound_filter_only_mine),
                        style = MaterialTheme.typography.labelLarge,
                        color = if (onlyMine) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LostFoundBody(
    uiState: LostFoundUiState,
    onAction: (LostFoundAction) -> Unit,
    onListingClick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val bottomClearance = UthDimens.Size.FabBottomClearance + navBarBottom

    UthPullToRefreshBox(
        isRefreshing = uiState.isRefreshing,
        onRefresh = { onAction(LostFoundAction.Refresh) },
        modifier = modifier.fillMaxWidth(),
    ) {
        when {
            uiState.isLoading && uiState.listings.isEmpty() -> {
                LostFoundSkeletonGrid(modifier = Modifier.navigationBarsPadding())
            }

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
                    icon = Icons.Filled.Search,
                    actionLabel = emptyActionLabel,
                    onAction = emptyOnAction,
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(bottom = bottomClearance),
                )
            }

            else -> {
                val columns = if (LocalDensity.current.fontScale >= UthDimens.Layout.LargeTextScale) {
                    1
                } else {
                    LOST_FOUND_GRID_COLUMNS
                }
                LazyVerticalGrid(
                    columns = GridCells.Fixed(columns),
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = UthDimens.Spacing.Md,
                        end = UthDimens.Spacing.Md,
                        top = UthDimens.Spacing.Sm,
                        bottom = bottomClearance,
                    ),
                    horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
                    verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
                ) {
                    items(
                        count = 1,
                        span = { GridItemSpan(maxLineSpan) },
                        key = { "feed_header" },
                    ) {
                        LostFoundFeedHeader(
                            visibleCount = uiState.filteredListings.size,
                            hasActiveFilters = uiState.hasActiveFilters,
                            canToggleOnlyMine = uiState.currentUserId != null,
                            onlyMine = uiState.onlyMine,
                            onResetFilters = { onAction(LostFoundAction.ResetFilters) },
                            onToggleOnlyMine = { onAction(LostFoundAction.SetOnlyMine(!uiState.onlyMine)) },
                        )
                    }
                    items(
                        items = uiState.filteredListings,
                        key = { it.id },
                    ) { listing ->
                        val isOwner = listing.userId != null && listing.userId == uiState.currentUserId
                        LostFoundGridCard(
                            listing = listing,
                            isOwner = isOwner,
                            onClick = { onListingClick(listing.id) },
                        )
                    }
                }
            }
        }
    }
}
