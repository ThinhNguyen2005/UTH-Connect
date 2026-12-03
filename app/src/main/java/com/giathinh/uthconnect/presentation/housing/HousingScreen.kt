package com.giathinh.uthconnect.presentation.housing

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import coil3.compose.AsyncImage
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.component.BadgeTone
import com.giathinh.uthconnect.core.designsystem.component.UthCard
import com.giathinh.uthconnect.core.designsystem.component.UthEmptyState
import com.giathinh.uthconnect.core.designsystem.component.UthPrimaryButton
import com.giathinh.uthconnect.core.designsystem.component.UthSkeletonBlock
import com.giathinh.uthconnect.core.designsystem.component.UthStatusBadge
import com.giathinh.uthconnect.core.designsystem.component.rememberUthSkeletonProgress
import com.giathinh.uthconnect.core.designsystem.theme.UthDimens
import com.giathinh.uthconnect.core.designsystem.theme.UthPreview
import com.giathinh.uthconnect.core.designsystem.theme.UthTheme
import com.giathinh.uthconnect.domain.model.GenderPreference
import com.giathinh.uthconnect.domain.model.HousingListing
import com.giathinh.uthconnect.domain.model.HousingListingType
import com.giathinh.uthconnect.domain.model.HousingPriceRange
import com.giathinh.uthconnect.domain.model.RoomAmenity
import com.giathinh.uthconnect.domain.model.UthCampus
import kotlinx.coroutines.flow.distinctUntilChanged
import java.text.NumberFormat
import java.util.Locale

private const val GRID_COLUMNS = 2
private const val LOAD_MORE_PREFETCH = 4
private const val SKELETON_GRID_ITEMS = 6
private const val GRID_TITLE_LINES = 2
private const val SKELETON_PRICE_FRACTION = 0.65f
private const val METERS_PER_KM = 1_000
private val HOUSING_POSTAL_REGEX = Regex("^\\d{5,6}$")
private val HOUSING_TRAILING_POSTAL_REGEX = Regex("\\s+\\d{5,6}$")
private val HOUSING_WHITESPACE_OR_DOT_REGEX = Regex("[\\s.]+")
private val REDUNDANT_COUNTRY_SUFFIXES = setOf("việt nam", "viet nam", "vietnam", "vn")
private val REDUNDANT_HCMC_SUFFIXES = setOf(
    "hồ chí minh",
    "ho chi minh",
    "ho chi minh city",
    "tp hồ chí minh",
    "tp ho chi minh",
    "thành phố hồ chí minh",
    "thanh pho ho chi minh",
    "tp hcm",
    "tphcm",
    "hcm",
)

/**
 * Feed Ghép trọ — stateless, nhận [HousingUiState] và phát [HousingAction]
 * (docs/CODING_STANDARDS.md mục 3.2). Header thương hiệu nền xanh chuẩn UTH,
 * thanh tìm kiếm + nút mở bộ lọc đầy đủ, card phòng hiển thị rõ tiêu đề và thông tin.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HousingScreen(
    uiState: HousingUiState,
    onAction: (HousingAction) -> Unit,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
    onListingClick: (String) -> Unit = {},
    onCreatePost: () -> Unit = {},
    onMyListings: () -> Unit = {},
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = { HousingHeader(onNavigateBack = onNavigateBack) },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onCreatePost,
                shape = UthDimens.Radius.PillShape,
                containerColor = MaterialTheme.colorScheme.secondary,
                contentColor = MaterialTheme.colorScheme.onSecondary,
                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                text = { Text(stringResource(R.string.housing_action_create), fontWeight = FontWeight.Bold) },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            HousingSearchBar(
                input = uiState.searchInput,
                hasSubmittedQuery = uiState.searchQuery.isNotBlank(),
                hasActiveFilters = uiState.hasActiveFilters,
                onInputChange = { onAction(HousingAction.SearchInputChanged(it)) },
                onSubmitSearch = { onAction(HousingAction.SubmitSearch) },
                onClearSearch = { onAction(HousingAction.ClearSearch) },
                onOpenFilters = { onAction(HousingAction.OpenFilters) },
            )
            FeedHeader(
                visibleCount = uiState.visibleCount,
                hasActiveFilters = uiState.hasActiveFilters,
                onClearFilters = { onAction(HousingAction.ClearFilters) },
                onMyListings = onMyListings,
            )
            PullToRefreshBox(
                isRefreshing = uiState.isRefreshing,
                onRefresh = { onAction(HousingAction.PullToRefresh) },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                when {
                    uiState.isLoading && uiState.listings.isEmpty() -> HousingSkeletonList()

                    uiState.failure != null -> UthEmptyState(
                        title = stringResource(R.string.housing_load_error_title),
                        body = stringResource(R.string.housing_load_error_body),
                        icon = Icons.Filled.Warning,
                        actionLabel = stringResource(R.string.common_retry),
                        onAction = { onAction(HousingAction.Retry) },
                    )

                    uiState.isEmptyBecauseOfFilters && uiState.isLoadingMore -> HousingSkeletonList()

                    uiState.isEmptyBecauseOfFilters -> UthEmptyState(
                        title = stringResource(R.string.housing_empty_filtered_title),
                        body = stringResource(R.string.housing_empty_filtered_body),
                        icon = Icons.Filled.Search,
                        actionLabel = stringResource(R.string.housing_clear_filters),
                        onAction = { onAction(HousingAction.ClearFilters) },
                    )

                    uiState.isEmpty -> UthEmptyState(
                        title = stringResource(R.string.housing_empty_title),
                        body = stringResource(R.string.housing_empty_body),
                        icon = Icons.Filled.Search,
                    )

                    else -> {
                        val gridState = rememberLazyGridState()
                        LaunchedEffect(
                            gridState,
                            uiState.filteredListings.size,
                            uiState.hasMore,
                            uiState.isLoadingMore,
                            uiState.loadMoreError,
                        ) {
                            snapshotFlow {
                                gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
                            }
                                .distinctUntilChanged()
                                .collect { lastIndex ->
                                    val total = uiState.filteredListings.size
                                    val nearEnd = total > 0 && lastIndex >= total - LOAD_MORE_PREFETCH
                                    if (nearEnd && uiState.canAutoLoadMore) {
                                        onAction(HousingAction.LoadMore)
                                    }
                                }
                        }
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(GRID_COLUMNS),
                            state = gridState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(
                                start = UthDimens.Spacing.Md,
                                end = UthDimens.Spacing.Md,
                                top = UthDimens.Spacing.Sm,
                                bottom = UthDimens.Size.ButtonHeight + UthDimens.Spacing.Xl,
                            ),
                            horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
                            verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
                        ) {
                            items(items = uiState.filteredListings, key = { it.id }) { listing ->
                                HousingListingCard(
                                    listing = listing,
                                    onClick = { onListingClick(listing.id) },
                                )
                            }
                            if (uiState.isLoadingMore) {
                                item(span = { GridItemSpan(GRID_COLUMNS) }) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = UthDimens.Spacing.Md),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(UthDimens.Size.Icon),
                                            strokeWidth = UthDimens.Size.ProgressInlineStroke,
                                        )
                                    }
                                }
                            } else if (uiState.loadMoreError) {
                                item(span = { GridItemSpan(GRID_COLUMNS) }) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = UthDimens.Spacing.Sm),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        TextButton(onClick = { onAction(HousingAction.RetryLoadMore) }) {
                                            Text(text = stringResource(R.string.common_retry))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (uiState.isFilterDialogOpen) {
        HousingFilterBottomSheet(uiState = uiState, onAction = onAction)
    }
    if (uiState.isReportDialogOpen) {
        HousingReportBottomSheet(
            selectedReason = uiState.reportingReason,
            onSelectReason = { onAction(HousingAction.SelectReportReason(it)) },
            onDismiss = { onAction(HousingAction.CloseReport) },
            onConfirm = { onAction(HousingAction.ConfirmReport) },
        )
    }
}

/** Header nền xanh thương hiệu UTH: nút Back + Logo UTH + tiêu đề Ghép trọ thu gọn trên một hàng. */
@Composable
private fun HousingHeader(
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .background(colors.primary)
            .drawBehind {
                val ringRadius = size.width * UthDimens.Layout.HomeRingRadiusFraction
                val ringStroke = size.width * UthDimens.Layout.HomeRingStrokeFraction
                drawCircle(
                    color = colors.onPrimary.copy(alpha = UthDimens.Opacity.HomeHeaderRing),
                    radius = ringRadius,
                    center = Offset(size.width + ringRadius * UthDimens.Layout.HomeRingOffsetFraction, size.height),
                    style = Stroke(width = ringStroke),
                )
                drawCircle(
                    color = colors.secondary.copy(alpha = UthDimens.Opacity.HomeHeaderAccentRing),
                    radius = ringRadius * UthDimens.Layout.HomeAccentRingRadiusFactor,
                    center = Offset(size.width * UthDimens.Layout.HomeAccentRingCenterFraction, 0f),
                    style = Stroke(width = ringStroke * UthDimens.Layout.HomeAccentRingStrokeFactor),
                )
            }
            .padding(
                start = UthDimens.Spacing.Sm,
                end = UthDimens.Spacing.Lg,
                top = UthDimens.Spacing.Sm,
                bottom = UthDimens.Spacing.Sm,
            ),
    ) {
        IconButton(
            onClick = onNavigateBack,
            modifier = Modifier.size(UthDimens.Size.Avatar),
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = stringResource(R.string.nav_back),
                tint = colors.onPrimary,
            )
        }
        Spacer(Modifier.width(UthDimens.Spacing.Sm))
        Box(
            modifier = Modifier
                .size(UthDimens.Size.Avatar)
                .clip(MaterialTheme.shapes.small)
                .background(colors.onPrimary),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = stringResource(R.string.home_logo_abbr),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = colors.primary,
            )
        }
        Spacer(Modifier.width(UthDimens.Spacing.Md))
        Text(
            text = stringResource(R.string.housing_title),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = colors.onPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun HousingSearchBar(
    input: String,
    hasSubmittedQuery: Boolean,
    hasActiveFilters: Boolean,
    onInputChange: (String) -> Unit,
    onSubmitSearch: () -> Unit,
    onClearSearch: () -> Unit,
    onOpenFilters: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val keyboardController = LocalSoftwareKeyboardController.current

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = UthDimens.Spacing.Lg, vertical = UthDimens.Spacing.Sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
    ) {
        OutlinedTextField(
            value = input,
            onValueChange = onInputChange,
            placeholder = {
                Text(stringResource(R.string.housing_search_hint), style = MaterialTheme.typography.bodyMedium)
            },
            trailingIcon = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (input.isNotEmpty() || hasSubmittedQuery) {
                        IconButton(onClick = onClearSearch) {
                            Icon(
                                imageVector = Icons.Filled.Clear,
                                contentDescription = stringResource(R.string.housing_search_clear),
                            )
                        }
                    }
                    IconButton(
                        onClick = {
                            keyboardController?.hide()
                            onSubmitSearch()
                        },
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Search,
                            contentDescription = stringResource(R.string.housing_search_hint),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(
                onSearch = {
                    keyboardController?.hide()
                    onSubmitSearch()
                },
            ),
            modifier = Modifier.weight(1f),
            shape = MaterialTheme.shapes.medium,
            singleLine = true,
        )
        Surface(
            onClick = onOpenFilters,
            modifier = Modifier.size(UthDimens.Size.ButtonHeight),
            shape = MaterialTheme.shapes.medium,
            color = if (hasActiveFilters) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                UthTheme.extendedColors.surfaceSubtle
            },
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    painter = painterResource(R.drawable.ic_housing_filter),
                    contentDescription = stringResource(R.string.housing_filter_trigger),
                    tint = if (hasActiveFilters) {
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
private fun HousingFilterChip(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label, style = MaterialTheme.typography.labelMedium) },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ),
    )
}

@Composable
private fun FeedHeader(
    visibleCount: Int,
    hasActiveFilters: Boolean,
    onClearFilters: () -> Unit,
    onMyListings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = UthDimens.Spacing.Lg),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = pluralStringResource(R.plurals.housing_open_count, visibleCount, visibleCount),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        if (hasActiveFilters) {
            TextButton(onClick = onClearFilters) {
                Text(stringResource(R.string.housing_clear_filters))
            }
        }
        TextButton(onClick = onMyListings) {
            Text(stringResource(R.string.housing_my_listings_title))
        }
    }
}

/**
 * Skeleton khi tải feed (mục 4.2 Design-system): khối `surfaceSubtle` đúng cấu trúc card thật
 * để layout không nhảy khi dữ liệu về, cộng shimmer `Motion.ShimmerMillis`. Nhịp shimmer do
 * cha giữ để mọi khối sáng cùng lúc; hệ thống tắt animation thì skeleton đứng yên.
 */
@Composable
private fun HousingSkeletonList(modifier: Modifier = Modifier) {
    val loadingLabel = stringResource(R.string.housing_loading)
    val shimmerProgress = rememberUthSkeletonProgress()
    LazyVerticalGrid(
        columns = GridCells.Fixed(GRID_COLUMNS),
        userScrollEnabled = false,
        modifier = modifier
            .fillMaxSize()
            .semantics { contentDescription = loadingLabel },
        contentPadding = PaddingValues(UthDimens.Spacing.Md),
        horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
        verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
    ) {
        items(SKELETON_GRID_ITEMS) {
            HousingSkeletonCard(progress = shimmerProgress)
        }
    }
}

@Composable
private fun HousingSkeletonCard(progress: State<Float>?, modifier: Modifier = Modifier) {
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
                    .fillMaxWidth(SKELETON_PRICE_FRACTION)
                    .height(UthDimens.Size.IconInline),
            )
            UthSkeletonBlock(
                progress = progress,
                modifier = Modifier
                    .fillMaxWidth()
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

/** Card lưới 2 cột kiểu Shopee: gọn, đồng đều chiều cao để xem 4–6 tin trên một màn hình. */
@Composable
private fun HousingListingCard(
    listing: HousingListing,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    UthCard(onClick = onClick, modifier = modifier.fillMaxWidth(), contentPadding = false) {
        HousingCoverMedia(listing = listing)
        Column(
            modifier = Modifier.padding(UthDimens.Spacing.Sm),
            verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xs),
        ) {
            Text(
                text = stringResource(R.string.housing_price_per_month, formatVnd(listing.monthlyRentVnd)),
                style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = listing.title,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = GRID_TITLE_LINES,
                minLines = GRID_TITLE_LINES,
                overflow = TextOverflow.Ellipsis,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                HousingCardSpecTag(
                    text = listing.genderPreference.label(),
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (listing.areaM2 != null && listing.areaM2 > 0) {
                    HousingCardSpecTag(
                        text = stringResource(R.string.housing_area_sqm, listing.areaM2),
                    )
                }
            }
            val campusText = stringResource(listing.campus.labelRes())
            val proximityText = if (listing.distanceToCampusM > 0) {
                stringResource(
                    R.string.housing_card_distance,
                    campusText,
                    distanceText(listing.distanceToCampusM),
                )
            } else {
                campusText
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_utilities_campuses),
                    contentDescription = null,
                    modifier = Modifier.size(UthDimens.Size.IconBadge),
                    tint = MaterialTheme.colorScheme.primary,
                )
                Spacer(modifier = Modifier.width(UthDimens.Spacing.Xxs))
                Text(
                    text = proximityText,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            val cleanedAddress = formatHousingAddress(listing.addressLabel)
            if (cleanedAddress.isNotBlank()) {
                Row(
                    verticalAlignment = Alignment.Top,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(
                        imageVector = Icons.Filled.LocationOn,
                        contentDescription = null,
                        modifier = Modifier
                            .padding(top = UthDimens.Spacing.Xxs)
                            .size(UthDimens.Size.IconBadge),
                        tint = UthTheme.extendedColors.textSecondary,
                    )
                    Spacer(modifier = Modifier.width(UthDimens.Spacing.Xxs))
                    Text(
                        text = cleanedAddress,
                        style = MaterialTheme.typography.labelSmall,
                        color = UthTheme.extendedColors.textSecondary,
                    )
                }
            }
        }
    }
}

@Composable
private fun HousingCardSpecTag(text: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.extraSmall,
        color = UthTheme.extendedColors.surfaceSubtle,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(
                horizontal = UthDimens.Spacing.Xs,
                vertical = UthDimens.Spacing.Xxs,
            ),
        )
    }
}

/** Ảnh bìa 4:3 cho card lưới: hiển thị ảnh phòng và badge loại tin. */
@Composable
private fun HousingCoverMedia(
    listing: HousingListing,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(UthDimens.Layout.HousingGalleryAspectRatio)
            .clip(MaterialTheme.shapes.small)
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
            painter = painterResource(R.drawable.ic_utilities_housing),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .align(Alignment.Center)
                .size(UthDimens.Size.Avatar),
        )
        AsyncImage(
            model = listing.images.firstOrNull(),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        UthStatusBadge(
            text = stringResource(listing.type.labelRes()),
            tone = BadgeTone.Info,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(UthDimens.Spacing.Xs),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun HousingFilterBottomSheet(uiState: HousingUiState, onAction: (HousingAction) -> Unit) {
    ModalBottomSheet(
        onDismissRequest = { onAction(HousingAction.CloseFilters) },
        shape = MaterialTheme.shapes.large,
        containerColor = MaterialTheme.colorScheme.surface,
        dragHandle = { BottomSheetDefaults.DragHandle() },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = UthDimens.Spacing.Lg)
                .padding(bottom = UthDimens.Spacing.Xl),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.housing_filter_dialog_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (uiState.hasActiveFilters) {
                    TextButton(
                        onClick = { onAction(HousingAction.ClearFilters) },
                    ) {
                        Text(
                            text = stringResource(R.string.housing_clear_filters),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }

            Spacer(Modifier.height(UthDimens.Spacing.Md))

            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Lg),
            ) {
                FilterGroup(label = stringResource(R.string.housing_filter_campus_label)) {
                    HousingFilterChip(
                        label = stringResource(R.string.housing_filter_all),
                        selected = uiState.selectedCampus == null,
                        onClick = { onAction(HousingAction.SelectCampus(null)) },
                    )
                    UthCampus.entries.forEach { campus ->
                        HousingFilterChip(
                            label = stringResource(campus.labelRes()),
                            selected = uiState.selectedCampus == campus,
                            onClick = { onAction(HousingAction.SelectCampus(campus)) },
                        )
                    }
                }
                FilterGroup(label = stringResource(R.string.housing_filter_type_label)) {
                    HousingFilterChip(
                        label = stringResource(R.string.housing_filter_all),
                        selected = uiState.selectedType == null,
                        onClick = { onAction(HousingAction.SelectType(null)) },
                    )
                    HousingListingType.entries.forEach { type ->
                        HousingFilterChip(
                            label = stringResource(type.labelRes()),
                            selected = uiState.selectedType == type,
                            onClick = { onAction(HousingAction.SelectType(type)) },
                        )
                    }
                }
                FilterGroup(label = stringResource(R.string.housing_filter_price_range_label)) {
                    HousingPriceRange.entries.forEach { range ->
                        HousingFilterChip(
                            label = stringResource(range.labelRes()),
                            selected = uiState.priceRange == range,
                            onClick = { onAction(HousingAction.SelectPriceRange(range)) },
                        )
                    }
                }
                FilterGroup(label = stringResource(R.string.housing_filter_rent_label)) {
                    HousingFilterChip(
                        label = stringResource(R.string.housing_filter_all),
                        selected = uiState.maxRentVnd == null,
                        onClick = { onAction(HousingAction.SelectMaxRent(null)) },
                    )
                    RentPresets.forEach { rent ->
                        HousingFilterChip(
                            label = stringResource(R.string.housing_filter_rent_option, formatVnd(rent)),
                            selected = uiState.maxRentVnd == rent,
                            onClick = { onAction(HousingAction.SelectMaxRent(rent)) },
                        )
                    }
                }
                FilterGroup(label = stringResource(R.string.housing_filter_distance_label)) {
                    HousingFilterChip(
                        label = stringResource(R.string.housing_filter_all),
                        selected = uiState.maxDistanceM == null,
                        onClick = { onAction(HousingAction.SelectMaxDistance(null)) },
                    )
                    DistancePresetsM.forEach { distanceM ->
                        val label = if (distanceM >= 1_000) {
                            stringResource(R.string.housing_filter_distance_option_km, distanceM / 1_000)
                        } else {
                            stringResource(R.string.housing_filter_distance_option_m, distanceM)
                        }
                        HousingFilterChip(
                            label = label,
                            selected = uiState.maxDistanceM == distanceM,
                            onClick = { onAction(HousingAction.SelectMaxDistance(distanceM)) },
                        )
                    }
                }
                FilterGroup(label = stringResource(R.string.housing_filter_gender_label)) {
                    HousingFilterChip(
                        label = stringResource(R.string.housing_filter_all),
                        selected = uiState.genderPreference == null,
                        onClick = { onAction(HousingAction.SelectGender(null)) },
                    )
                    listOf(GenderPreference.MALE, GenderPreference.FEMALE).forEach { gender ->
                        HousingFilterChip(
                            label = gender.label(),
                            selected = uiState.genderPreference == gender,
                            onClick = { onAction(HousingAction.SelectGender(gender)) },
                        )
                    }
                }
                FilterGroup(label = stringResource(R.string.housing_filter_sort_label)) {
                    HousingSort.entries.forEach { sort ->
                        HousingFilterChip(
                            label = stringResource(sort.labelRes()),
                            selected = uiState.sort == sort,
                            onClick = { onAction(HousingAction.SelectSort(sort)) },
                        )
                    }
                }
            }

            Spacer(Modifier.height(UthDimens.Spacing.Lg))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Md),
            ) {
                OutlinedButton(
                    onClick = {
                        onAction(HousingAction.ClearFilters)
                        onAction(HousingAction.CloseFilters)
                    },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = UthDimens.Size.ButtonHeight),
                    shape = MaterialTheme.shapes.small,
                ) {
                    Text(stringResource(R.string.housing_clear_filters))
                }
                UthPrimaryButton(
                    text = stringResource(R.string.housing_filter_done),
                    onClick = { onAction(HousingAction.CloseFilters) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FilterGroup(label: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xs)) {
        Text(text = label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
            verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xs),
        ) {
            content()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HousingReportBottomSheet(
    selectedReason: HousingReportReason?,
    onSelectReason: (HousingReportReason) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        shape = MaterialTheme.shapes.large,
        containerColor = MaterialTheme.colorScheme.surface,
        dragHandle = { BottomSheetDefaults.DragHandle() },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = UthDimens.Spacing.Lg)
                .padding(bottom = UthDimens.Spacing.Xl),
        ) {
            // Danh sách lý do dài hoặc chữ phóng to có thể tràn màn hình: nội dung
            // cuộn được, hàng nút luôn ghim đáy như sheet bộ lọc.
            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
            ) {
                Text(
                    text = stringResource(R.string.housing_report_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = stringResource(R.string.housing_report_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = UthTheme.extendedColors.textSecondary,
                    modifier = Modifier.padding(top = UthDimens.Spacing.Xs),
                )

                Spacer(Modifier.height(UthDimens.Spacing.Lg))

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .selectableGroup(),
                    verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xs),
                ) {
                    HousingReportReason.entries.forEach { reason ->
                        val isSelected = selectedReason == reason
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MaterialTheme.shapes.small)
                                .selectable(
                                    selected = isSelected,
                                    onClick = { onSelectReason(reason) },
                                    role = Role.RadioButton,
                                )
                                .padding(vertical = UthDimens.Spacing.Sm, horizontal = UthDimens.Spacing.Xs),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
                        ) {
                            RadioButton(selected = isSelected, onClick = null)
                            Text(
                                text = stringResource(reason.labelRes()),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }

                Spacer(Modifier.height(UthDimens.Spacing.Xl))
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Md),
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = UthDimens.Size.ButtonHeight),
                    shape = MaterialTheme.shapes.small,
                ) {
                    Text(stringResource(R.string.housing_report_cancel))
                }
                UthPrimaryButton(
                    text = stringResource(R.string.housing_report_submit),
                    onClick = onConfirm,
                    enabled = selectedReason != null,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

/**
 * Rút gọn hậu tố hành chính thừa (HCM, Việt Nam, mã bưu điện) ở cuối địa chỉ
 * để hiển thị đầy đủ phần đường/phường/quận.
 */
internal fun formatHousingAddress(raw: String): String {
    val segments = raw.split(",")
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .toMutableList()
    while (segments.size > 1 && isRedundantAddressSuffix(segments.last())) {
        segments.removeAt(segments.lastIndex)
    }
    return segments.joinToString(", ").ifBlank { raw.trim() }
}

private fun isRedundantAddressSuffix(segment: String): Boolean {
    val trimmed = segment.trim()
    if (HOUSING_POSTAL_REGEX.matches(trimmed)) return true
    val withoutPostal = trimmed.replace(HOUSING_TRAILING_POSTAL_REGEX, "").trim()
    val normalized = withoutPostal
        .replace(HOUSING_WHITESPACE_OR_DOT_REGEX, " ")
        .trim()
        .lowercase(Locale.ROOT)
    return normalized in REDUNDANT_COUNTRY_SUFFIXES || normalized in REDUNDANT_HCMC_SUFFIXES
}

@Composable
private fun distanceText(distanceM: Int): String = if (distanceM >= METERS_PER_KM) {
    stringResource(R.string.housing_distance_km, distanceM / METERS_PER_KM.toFloat())
} else {
    stringResource(R.string.housing_distance_m, distanceM)
}

@Composable
private fun GenderPreference.label(): String = when (this) {
    GenderPreference.ANY -> stringResource(R.string.housing_gender_any)
    GenderPreference.MALE -> stringResource(R.string.housing_gender_male)
    GenderPreference.FEMALE -> stringResource(R.string.housing_gender_female)
}

@StringRes
fun HousingListingType.labelRes(): Int = when (this) {
    HousingListingType.ROOM_FOR_RENT -> R.string.housing_type_room_for_rent
    HousingListingType.LOOKING_FOR_ROOMMATE -> R.string.housing_type_looking_for_roommate
    HousingListingType.LOOKING_FOR_ROOM -> R.string.housing_type_looking_for_room
}

@StringRes
fun UthCampus.labelRes(): Int = when (this) {
    UthCampus.CS1_QUANG_TRUNG -> R.string.housing_campus_cs1
    UthCampus.CS2_THU_DUC -> R.string.housing_campus_cs2
    UthCampus.CS3_TO_KY -> R.string.housing_campus_cs3
}

@StringRes
fun HousingSort.labelRes(): Int = when (this) {
    HousingSort.NEWEST -> R.string.housing_sort_newest
    HousingSort.NEAREST_CAMPUS -> R.string.housing_sort_nearest
    HousingSort.CHEAPEST -> R.string.housing_sort_cheapest
}

@StringRes
fun HousingReportReason.labelRes(): Int = when (this) {
    HousingReportReason.FAKE_INFO -> R.string.housing_report_reason_fake
    HousingReportReason.BROKER_SPAM -> R.string.housing_report_reason_broker
    HousingReportReason.WRONG_PRICE -> R.string.housing_report_reason_wrong_price
    HousingReportReason.ALREADY_FULL -> R.string.housing_report_reason_full
    HousingReportReason.OFFENSIVE_CONTENT -> R.string.housing_report_reason_offensive
}

@StringRes
fun HousingPriceRange.labelRes(): Int = when (this) {
    HousingPriceRange.ALL -> R.string.housing_price_all
    HousingPriceRange.UNDER_2M -> R.string.housing_price_under_2m
    HousingPriceRange.FROM_2M_TO_3_5M -> R.string.housing_price_2m_to_3_5m
    HousingPriceRange.OVER_3_5M -> R.string.housing_price_over_3_5m
}

@StringRes
fun RoomAmenity.labelRes(): Int = when (this) {
    RoomAmenity.MEZZANINE -> R.string.housing_amenity_mezzanine
    RoomAmenity.AIR_CONDITIONER -> R.string.housing_amenity_air_conditioner
    RoomAmenity.MACHINE_WASH -> R.string.housing_amenity_machine_wash
    RoomAmenity.FREE_HOURS -> R.string.housing_amenity_free_hours
    RoomAmenity.GOVERNMENT_UTILITY_RATES -> R.string.housing_amenity_government_utility_rates
    RoomAmenity.SECURED_PARKING -> R.string.housing_amenity_secured_parking
    RoomAmenity.COOKING -> R.string.housing_amenity_cooking
    RoomAmenity.HIGH_SPEED_WIFI -> R.string.housing_amenity_wifi
    RoomAmenity.HOT_WATER -> R.string.housing_amenity_hot_water
    RoomAmenity.BALCONY -> R.string.housing_amenity_balcony
    RoomAmenity.KEY_CARD -> R.string.housing_amenity_key_card
}

private fun formatVnd(amount: Int): String {
    val formatter = NumberFormat.getIntegerInstance(Locale.forLanguageTag("vi-VN"))
    return formatter.format(amount)
}

private val RentPresets = listOf(1_500_000, 2_000_000, 2_500_000, 3_000_000)
private val DistancePresetsM = listOf(500, 1_000, 2_000, 3_000)

@Preview
@Composable
private fun HousingScreenContentPreview() {
    UthPreview {
        HousingScreen(
            uiState = HousingUiState(
                listings = listOf(
                    HousingListing(
                        id = "PREVIEW-1",
                        type = HousingListingType.ROOM_FOR_RENT,
                        campus = UthCampus.CS1_QUANG_TRUNG,
                        title = "Phòng gác lửng gần CS1, giờ giấc tự do, có máy lạnh",
                        description = "Phòng đẹp sạch sẽ.",
                        hostName = "Trần Hưng",
                        hostStudentId = "2151050012",
                        monthlyRentVnd = 2_800_000,
                        depositVnd = 2_000_000,
                        utilitiesIncluded = false,
                        availableSlots = 1,
                        genderPreference = GenderPreference.MALE,
                        scheduleNote = "Giờ giấc tự do, có máy lạnh, nấu ăn riêng.",
                        addressLabel = "Đường D2 (Nguyễn Gia Trí)",
                        latitude = 10.8,
                        longitude = 106.6,
                        distanceToCampusM = 1_200,
                        verified = true,
                        areaM2 = 22,
                    ),
                ),
            ),
            onAction = {},
            onNavigateBack = {},
        )
    }
}
