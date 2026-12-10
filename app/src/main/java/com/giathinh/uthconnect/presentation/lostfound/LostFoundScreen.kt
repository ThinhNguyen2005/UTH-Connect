@file:Suppress("TooManyFunctions") // Screen composables + state/theme/fontScale @Preview functions

package com.giathinh.uthconnect.presentation.lostfound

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
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import coil3.compose.AsyncImage
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.component.BadgeTone
import com.giathinh.uthconnect.core.designsystem.component.UthBrandTopBar
import com.giathinh.uthconnect.core.designsystem.component.UthCard
import com.giathinh.uthconnect.core.designsystem.component.UthEmptyState
import com.giathinh.uthconnect.core.designsystem.component.UthPillTab
import com.giathinh.uthconnect.core.designsystem.component.UthPrimaryButton
import com.giathinh.uthconnect.core.designsystem.component.UthSkeletonBlock
import com.giathinh.uthconnect.core.designsystem.component.UthStatusBadge
import com.giathinh.uthconnect.core.designsystem.component.rememberUthSkeletonProgress
import com.giathinh.uthconnect.core.designsystem.theme.UthDimens
import com.giathinh.uthconnect.core.designsystem.theme.UthPreview
import com.giathinh.uthconnect.core.designsystem.theme.UthTheme
import com.giathinh.uthconnect.core.designsystem.theme.tabular
import com.giathinh.uthconnect.domain.model.ItemCategory
import com.giathinh.uthconnect.domain.model.ListingKind
import com.giathinh.uthconnect.domain.model.LostFoundListing

private const val GRID_COLUMNS = 2
private const val SKELETON_GRID_ITEMS = 6
private const val GRID_TITLE_LINES = 2
private const val SKELETON_PRIMARY_FRACTION = 0.65f
private const val RESOLVED_CONTENT_ALPHA = 0.6f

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

    val messageText = uiState.userMessage?.let { stringResource(it.messageRes) }
    LaunchedEffect(uiState.userMessage) {
        if (uiState.userMessage != null && messageText != null) {
            snackbarHostState.showSnackbar(messageText)
            onAction(LostFoundAction.DismissMessage)
        }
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
                shape = UthDimens.Radius.PillShape,
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                icon = { Icon(imageVector = Icons.Filled.Add, contentDescription = null) },
                text = {
                    Text(
                        text = stringResource(R.string.lostfound_post_action),
                        fontWeight = FontWeight.Bold,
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

            LostFoundFeedHeader(
                visibleCount = uiState.filteredListings.size,
                hasActiveFilters = uiState.hasActiveFilters,
                canToggleOnlyMine = uiState.currentUserId != null,
                onlyMine = uiState.onlyMine,
                onResetFilters = { onAction(LostFoundAction.ResetFilters) },
                onToggleOnlyMine = { onAction(LostFoundAction.SetOnlyMine(!uiState.onlyMine)) },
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
                        fontWeight = if (onlyMine) FontWeight.Bold else FontWeight.Medium,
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

    PullToRefreshBox(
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
                    GRID_COLUMNS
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

@Composable
private fun LostFoundGridCard(
    listing: LostFoundListing,
    isOwner: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val contentAlpha = if (listing.isResolved) RESOLVED_CONTENT_ALPHA else 1f
    UthCard(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        contentPadding = false,
    ) {
        LostFoundCoverMedia(
            listing = listing,
            mediaAlpha = contentAlpha,
        )
        Column(
            modifier = Modifier
                .padding(UthDimens.Spacing.Sm)
                .alpha(contentAlpha),
            verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xs),
        ) {
            Text(
                text = listing.title,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = GRID_TITLE_LINES,
                minLines = GRID_TITLE_LINES,
                overflow = TextOverflow.Ellipsis,
            )

            if (listing.category != ItemCategory.ALL || isOwner) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xs),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (listing.category != ItemCategory.ALL) {
                        LostFoundSpecTag(
                            text = stringResource(listing.category.labelRes()),
                            modifier = Modifier.weight(1f, fill = false),
                        )
                    }
                    if (isOwner) {
                        LostFoundSpecTag(
                            text = stringResource(R.string.lostfound_owner_badge),
                            highlighted = true,
                        )
                    }
                }
            }

            if (listing.location.isNotBlank()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics(mergeDescendants = true) {},
                ) {
                    Icon(
                        imageVector = Icons.Filled.LocationOn,
                        contentDescription = null,
                        modifier = Modifier.size(UthDimens.Size.IconBadge),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(modifier = Modifier.width(UthDimens.Spacing.Xxs))
                    Text(
                        text = listing.location,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Text(
                text = listing.date,
                style = MaterialTheme.typography.labelSmall.tabular(),
                color = UthTheme.extendedColors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun LostFoundCoverMedia(
    listing: LostFoundListing,
    mediaAlpha: Float,
    modifier: Modifier = Modifier,
) {
    val badgeSpec = listing.kind.statusBadgeSpec()
    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(UthDimens.Layout.HousingGalleryAspectRatio)
            .clip(MaterialTheme.shapes.small),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .alpha(mediaAlpha)
                .background(
                    Brush.linearGradient(
                        listOf(
                            MaterialTheme.colorScheme.primaryContainer,
                            UthTheme.extendedColors.surfaceSubtle,
                        ),
                    ),
                ),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_utilities_lost_found),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(UthDimens.Size.Avatar),
            )
            if (listing.imageUrl.isTrustedLostFoundImageUrl()) {
                AsyncImage(
                    model = listing.imageUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        UthStatusBadge(
            text = stringResource(badgeSpec.labelRes),
            tone = badgeSpec.tone,
            icon = badgeSpec.icon,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(UthDimens.Spacing.Xs),
        )
        if (listing.isResolved) {
            UthStatusBadge(
                text = stringResource(badgeSpec.resolvedLabelRes),
                tone = BadgeTone.Success,
                icon = Icons.Filled.CheckCircle,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(UthDimens.Spacing.Xs),
            )
        }
    }
}

@Composable
private fun LostFoundSpecTag(
    text: String,
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.extraSmall,
        color = if (highlighted) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            UthTheme.extendedColors.surfaceSubtle
        },
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (highlighted) FontWeight.SemiBold else FontWeight.Normal,
            color = if (highlighted) {
                MaterialTheme.colorScheme.onPrimaryContainer
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(
                horizontal = UthDimens.Spacing.Xs,
                vertical = UthDimens.Spacing.Xxs,
            ),
        )
    }
}

@Composable
private fun LostFoundSkeletonGrid(modifier: Modifier = Modifier) {
    val loadingLabel = stringResource(R.string.lostfound_loading)
    val shimmerProgress = rememberUthSkeletonProgress()
    val columns = if (LocalDensity.current.fontScale >= UthDimens.Layout.LargeTextScale) 1 else GRID_COLUMNS
    LazyVerticalGrid(
        columns = GridCells.Fixed(columns),
        userScrollEnabled = false,
        modifier = modifier
            .fillMaxSize()
            .semantics { contentDescription = loadingLabel },
        contentPadding = PaddingValues(UthDimens.Spacing.Md),
        horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
        verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
    ) {
        items(SKELETON_GRID_ITEMS) {
            LostFoundSkeletonCard(progress = shimmerProgress)
        }
    }
}

@Composable
private fun LostFoundSkeletonCard(
    progress: State<Float>?,
    modifier: Modifier = Modifier,
) {
    UthCard(modifier = modifier.fillMaxWidth(), contentPadding = false) {
        UthSkeletonBlock(
            progress = progress,
            shape = MaterialTheme.shapes.small,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(UthDimens.Layout.HousingGalleryAspectRatio),
        )
        Column(
            modifier = Modifier.padding(UthDimens.Spacing.Sm),
            verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xs),
        ) {
            UthSkeletonBlock(
                progress = progress,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(UthDimens.Size.IconInline),
            )
            UthSkeletonBlock(
                progress = progress,
                modifier = Modifier
                    .fillMaxWidth(SKELETON_PRIMARY_FRACTION)
                    .height(UthDimens.Size.IconInline),
            )
            UthSkeletonBlock(
                progress = progress,
                modifier = Modifier
                    .fillMaxWidth(UthDimens.Layout.HousingSkeletonBadgeFraction)
                    .height(UthDimens.Size.IconBadge),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun LostFoundFilterBottomSheet(
    uiState: LostFoundUiState,
    onAction: (LostFoundAction) -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = { onAction(LostFoundAction.CloseFilters) },
        shape = MaterialTheme.shapes.large,
        containerColor = MaterialTheme.colorScheme.surface,
        dragHandle = { BottomSheetDefaults.DragHandle() },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = UthDimens.Spacing.Lg)
                .padding(bottom = UthDimens.Spacing.Xl),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.lostfound_filter_dialog_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                if (uiState.hasActiveFilters) {
                    TextButton(onClick = { onAction(LostFoundAction.ResetFilters) }) {
                        Text(
                            text = stringResource(R.string.lostfound_reset_filters),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(UthDimens.Spacing.Md))

            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Lg),
            ) {
                LostFoundFilterGroup(label = stringResource(R.string.lostfound_filter_section_kind)) {
                    UthPillTab(
                        label = stringResource(R.string.lostfound_tab_lost, uiState.lostCount),
                        selected = uiState.selectedKind == ListingKind.LOST,
                        onClick = { onAction(LostFoundAction.SelectKind(ListingKind.LOST)) },
                    )
                    UthPillTab(
                        label = stringResource(R.string.lostfound_tab_found, uiState.foundCount),
                        selected = uiState.selectedKind == ListingKind.FOUND,
                        onClick = { onAction(LostFoundAction.SelectKind(ListingKind.FOUND)) },
                    )
                }

                LostFoundFilterGroup(label = stringResource(R.string.lostfound_filter_section_category)) {
                    ItemCategory.entries.forEach { category ->
                        UthPillTab(
                            label = stringResource(category.labelRes()),
                            selected = uiState.selectedCategory == category,
                            onClick = { onAction(LostFoundAction.SelectCategory(category)) },
                        )
                    }
                }

                LostFoundFilterGroup(label = stringResource(R.string.lostfound_filter_section_scope)) {
                    UthPillTab(
                        label = stringResource(R.string.lostfound_filter_hide_resolved),
                        selected = !uiState.showResolved,
                        onClick = { onAction(LostFoundAction.SetShowResolved(!uiState.showResolved)) },
                    )
                    if (uiState.currentUserId != null) {
                        UthPillTab(
                            label = stringResource(R.string.lostfound_filter_only_mine),
                            selected = uiState.onlyMine,
                            onClick = { onAction(LostFoundAction.SetOnlyMine(!uiState.onlyMine)) },
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(UthDimens.Spacing.Lg))

            val isLargeText = LocalDensity.current.fontScale >= UthDimens.Layout.LargeTextScale
            if (isLargeText) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
                ) {
                    UthPrimaryButton(
                        text = stringResource(R.string.lostfound_filter_apply),
                        onClick = { onAction(LostFoundAction.CloseFilters) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedButton(
                        onClick = { onAction(LostFoundAction.ResetFilters) },
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = UthDimens.Size.ButtonHeight),
                    ) {
                        Text(stringResource(R.string.lostfound_reset_filters))
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Md),
                ) {
                    OutlinedButton(
                        onClick = { onAction(LostFoundAction.ResetFilters) },
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = UthDimens.Size.ButtonHeight),
                    ) {
                        Text(stringResource(R.string.lostfound_reset_filters))
                    }
                    UthPrimaryButton(
                        text = stringResource(R.string.lostfound_filter_apply),
                        onClick = { onAction(LostFoundAction.CloseFilters) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LostFoundFilterGroup(
    label: String,
    content: @Composable () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm)) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
            verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
            content = { content() },
        )
    }
}

private val PreviewListings = listOf(
    LostFoundListing(
        id = "1",
        title = "Thẻ sinh viên UTH kèm thẻ gửi xe",
        description = "Rơi gần khu vực thư viện CS1 vào buổi sáng, có bọc nhựa trong suốt.",
        kind = ListingKind.LOST,
        category = ItemCategory.STUDENT_CARD,
        location = "Thư viện CS1",
        date = "10/12/2026",
        contactName = "Nguyễn Văn A",
        contactPhone = "0912345678",
        userId = "owner-1",
    ),
    LostFoundListing(
        id = "2",
        title = "Ví da đen có thẻ ngân hàng và giấy tờ",
        description = "Đã tìm lại được tại phòng công tác sinh viên cơ sở Bình Thạnh.",
        kind = ListingKind.LOST,
        category = ItemCategory.WALLET_PAPERS,
        location = "Phòng CTSV CS1",
        date = "09/12/2026",
        contactName = "Trần Minh Tú",
        contactPhone = "0912345678",
        isResolved = true,
        userId = "other-user",
    ),
    LostFoundListing(
        id = "3",
        title = "Sạc MacBook Type-C 67W màu trắng",
        description = "Bỏ quên ở hàng ghế cuối giảng đường B204 sau ca chiều.",
        kind = ListingKind.LOST,
        category = ItemCategory.ELECTRONICS,
        location = "Phòng B204 CS1",
        date = "10/12/2026",
        contactName = "Lê Hoàng Nam",
        contactPhone = "0987654321",
        userId = "other-user",
    ),
    LostFoundListing(
        id = "4",
        title = "Bình giữ nhiệt Lock&Lock màu xanh navy",
        description = "Để quên gần khu vực căn tin tầng trệt CS2.",
        kind = ListingKind.LOST,
        category = ItemCategory.PERSONAL_ITEMS,
        location = "Căn tin CS2",
        date = "08/12/2026",
        contactName = "Phạm Quỳnh Anh",
        contactPhone = "0909111222",
        userId = "other-user",
    ),
    LostFoundListing(
        id = "5",
        title = "Tai nghe AirPods Pro hộp màu xanh",
        description = "Nhặt được tại giảng đường A102 sau tiết 3.",
        kind = ListingKind.FOUND,
        category = ItemCategory.ELECTRONICS,
        location = "Phòng A102 CS1",
        date = "10/12/2026",
        contactName = "Trần Thị B",
        contactPhone = "0987654321",
        userId = "other-user",
    ),
)

@Suppress("UnusedPrivateMember")
@Preview(name = "Grid Light", showBackground = true)
@Composable
private fun LostFoundScreenLightPreview() {
    UthPreview(darkTheme = false) {
        LostFoundScreen(
            uiState = LostFoundUiState(
                currentUserId = "owner-1",
                listings = PreviewListings,
            ),
            onAction = {},
            onNavigateBack = {},
            onListingClick = {},
        )
    }
}

@Suppress("UnusedPrivateMember")
@Preview(name = "Grid Dark", showBackground = true)
@Composable
private fun LostFoundScreenDarkPreview() {
    UthPreview(darkTheme = true) {
        LostFoundScreen(
            uiState = LostFoundUiState(
                currentUserId = "owner-1",
                listings = PreviewListings,
            ),
            onAction = {},
            onNavigateBack = {},
            onListingClick = {},
        )
    }
}

@Suppress("UnusedPrivateMember")
@Preview(name = "Loading Light", showBackground = true)
@Composable
private fun LostFoundScreenLoadingPreview() {
    UthPreview(darkTheme = false) {
        LostFoundScreen(
            uiState = LostFoundUiState(isLoading = true),
            onAction = {},
            onNavigateBack = {},
            onListingClick = {},
        )
    }
}

@Suppress("UnusedPrivateMember")
@Preview(name = "Empty Filtered", showBackground = true)
@Composable
private fun LostFoundScreenEmptyPreview() {
    UthPreview(darkTheme = false) {
        LostFoundScreen(
            uiState = LostFoundUiState(
                searchQuery = "MacBook",
                listings = emptyList(),
            ),
            onAction = {},
            onNavigateBack = {},
            onListingClick = {},
        )
    }
}

@Suppress("UnusedPrivateMember")
@Preview(name = "Error Light", showBackground = true)
@Composable
private fun LostFoundScreenErrorPreview() {
    UthPreview(darkTheme = false) {
        LostFoundScreen(
            uiState = LostFoundUiState(isError = true),
            onAction = {},
            onNavigateBack = {},
            onListingClick = {},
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
            onListingClick = {},
        )
    }
}
