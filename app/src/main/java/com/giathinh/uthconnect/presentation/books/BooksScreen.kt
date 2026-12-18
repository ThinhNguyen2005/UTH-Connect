package com.giathinh.uthconnect.presentation.books

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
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
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import coil3.compose.AsyncImage
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.component.BadgeTone
import com.giathinh.uthconnect.core.designsystem.component.UthBrandMark
import com.giathinh.uthconnect.core.designsystem.component.UthBrandTopBar
import com.giathinh.uthconnect.core.designsystem.component.UthEmptyState
import com.giathinh.uthconnect.core.designsystem.component.UthPillTab
import com.giathinh.uthconnect.core.designsystem.component.UthPullToRefreshBox
import com.giathinh.uthconnect.core.designsystem.component.UthSnackbarHost
import com.giathinh.uthconnect.core.designsystem.component.UthStatusBadge
import com.giathinh.uthconnect.core.designsystem.component.rememberUthSkeletonProgress
import com.giathinh.uthconnect.core.designsystem.theme.UthDimens
import com.giathinh.uthconnect.core.designsystem.theme.UthPreview
import com.giathinh.uthconnect.core.designsystem.theme.UthTheme
import com.giathinh.uthconnect.core.designsystem.theme.tabular
import com.giathinh.uthconnect.domain.model.BookDealType
import com.giathinh.uthconnect.domain.model.BookListing
import com.giathinh.uthconnect.domain.model.BookListingStatus
import kotlinx.coroutines.launch
import java.util.UUID

private const val BOOKS_GRID_COLUMNS = 2
internal const val BOOKS_GRID_TAG = "books_feed_grid"
private const val BOOKS_SKELETON_ITEMS = 6

@Composable
fun BooksScreen(
    uiState: BooksUiState,
    onAction: (BooksAction) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    initialListingId: String? = null,
    onRefreshSuccessShown: () -> Unit = {},
) {
    var showForm by rememberSaveable { mutableStateOf(false) }
    var editingId by rememberSaveable { mutableStateOf<String?>(null) }
    var newListingId by rememberSaveable { mutableStateOf<String?>(null) }
    var savePending by rememberSaveable { mutableStateOf(false) }
    var saveFailed by rememberSaveable { mutableStateOf(false) }
    var showFilterSheet by rememberSaveable { mutableStateOf(false) }
    var details by remember { mutableStateOf<BookListing?>(null) }
    var initialDetailHandled by rememberSaveable(initialListingId) { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<BookListing?>(null) }
    var showContactError by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    val context = LocalContext.current
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val canCreateListing = uiState.currentUserUid != null
    val useDockedCreateAction = canCreateListing && LocalDensity.current.fontScale >= UthDimens.Layout.LargeTextScale
    val feedBottomPadding = if (useDockedCreateAction) {
        UthDimens.Spacing.Sm
    } else {
        UthDimens.Size.FabBottomClearance + navBarBottom
    }
    val openNewListing = {
        editingId = null
        newListingId = UUID.randomUUID().toString()
        saveFailed = false
        showForm = true
    }

    val editingListing = remember(editingId, uiState.listings) {
        editingId?.let { id -> uiState.listings.firstOrNull { it.id == id } }
    }
    val visibleListings = remember(uiState) { uiState.visibleListings }

    LaunchedEffect(visibleListings, uiState.deepLinkDetail, details?.id) {
        val open = details ?: return@LaunchedEffect
        details = uiState.reconcileOpenDetail(open.id, visibleListings)
    }

    LaunchedEffect(initialListingId, uiState.deepLinkDetail, uiState.isLoading, uiState.loadFailure, uiState.listings) {
        if (initialDetailHandled) return@LaunchedEffect
        val resolved = uiState.deepLinkDetail ?: run {
            if (initialListingId == null || uiState.isLoading || uiState.loadFailure != null) {
                return@LaunchedEffect
            }
            uiState.resolveInitialDetail(initialListingId)
        }
        if (resolved != null) {
            initialDetailHandled = true
            details = resolved
        }
    }

    LaunchedEffect(uiState.isSaving, uiState.saveFailure, uiState.lastSavedId, savePending) {
        if (savePending && !uiState.isSaving) {
            val activeId = editingId ?: newListingId
            if (uiState.saveFailure == null && uiState.lastSavedId == activeId) {
                showForm = false
                editingId = null
                newListingId = null
                saveFailed = false
            } else if (uiState.saveFailure != null) {
                saveFailed = true
            }
            savePending = false
        }
    }

    LaunchedEffect(uiState.refreshSucceeded) {
        if (uiState.refreshSucceeded) {
            onRefreshSuccessShown()
            coroutineScope.launch {
                snackbarHostState.showSnackbar(context.getString(R.string.books_refresh_succeeded))
            }
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(0),
        snackbarHost = { UthSnackbarHost(hostState = snackbarHostState) },
        topBar = {
            UthBrandTopBar(
                title = stringResource(R.string.books_title),
                onNavigateBack = onBack,
                trailingAction = {
                    if (uiState.hasSnapshot) {
                        IconButton(
                            onClick = { onAction(BooksAction.Refresh) },
                            enabled = !uiState.isRefreshing,
                        ) {
                            Icon(
                                Icons.Filled.Refresh,
                                contentDescription = stringResource(R.string.books_refresh),
                                tint = MaterialTheme.colorScheme.onPrimary,
                            )
                        }
                    }
                },
            )
        },
        bottomBar = {
            if (useDockedCreateAction) {
                Surface(color = MaterialTheme.colorScheme.surface) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = UthDimens.Spacing.Md, vertical = UthDimens.Spacing.Sm),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        BooksCreateAction(onClick = openNewListing)
                    }
                }
            }
        },
        floatingActionButton = {
            if (canCreateListing && !useDockedCreateAction) {
                BooksCreateAction(onClick = openNewListing, modifier = Modifier.navigationBarsPadding())
            }
        },
    ) { innerPadding ->
        val activeFilterCount = uiState.activeFilterCount + if (uiState.filter != BooksFilter.ALL) 1 else 0
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            BooksSearchBar(
                query = uiState.query,
                activeFilterCount = activeFilterCount,
                onQueryChange = { onAction(BooksAction.Search(it)) },
                onOpenFilters = { showFilterSheet = true },
            )
            BooksFeedHeader(
                uiState = uiState,
                resultCount = visibleListings.size,
                onAction = onAction,
            )
            if (uiState.saveFailure != null && !showForm) {
                BooksSaveFailureBanner(
                    failure = uiState.saveFailure,
                    onDismiss = { onAction(BooksAction.DismissError) },
                    modifier = Modifier.padding(horizontal = UthDimens.Spacing.Lg, vertical = UthDimens.Spacing.Xs),
                )
            }
            if (uiState.hasSnapshot && uiState.loadFailure != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = UthDimens.Spacing.Lg, vertical = UthDimens.Spacing.Xs)
                        .semantics { liveRegion = LiveRegionMode.Polite },
                ) {
                    Text(stringResource(uiState.loadFailure.booksLoadFailureLabel()), modifier = Modifier.weight(1f))
                    TextButton(
                        onClick = { onAction(BooksAction.Retry) },
                        modifier = Modifier.defaultMinSize(minHeight = UthDimens.Size.MinTouchTarget),
                    ) {
                        Text(stringResource(R.string.common_retry))
                    }
                }
            }
            UthPullToRefreshBox(
                isRefreshing = uiState.isRefreshing,
                onRefresh = { onAction(BooksAction.Refresh) },
                modifier = Modifier.weight(1f).fillMaxWidth(),
                refreshingLabel = stringResource(R.string.books_refreshing),
                indicatorTestTag = BOOKS_REFRESH_INDICATOR_TAG,
            ) {
                BooksFeedBody(
                    uiState = uiState,
                    visibleListings = visibleListings,
                    bottomPadding = feedBottomPadding,
                    onAction = onAction,
                    onOpenDetail = { details = it },
                    onEdit = { listing ->
                        editingId = listing.id
                        newListingId = null
                        saveFailed = false
                        showForm = true
                    },
                    onDelete = { pendingDelete = it },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }

    if (showFilterSheet) {
        BooksFilterBottomSheet(
            uiState = uiState,
            onAction = onAction,
            onDismiss = { showFilterSheet = false },
        )
    }

    if (showForm) {
        BooksFormHost(
            editingId = editingId,
            editingListing = editingListing,
            newListingId = newListingId,
            uiState = uiState,
            saveFailed = saveFailed,
            onUpdateNewListingId = { newListingId = it },
            onDismiss = {
                showForm = false
                editingId = null
                newListingId = null
                savePending = false
                saveFailed = false
            },
            onSave = { listing ->
                savePending = true
                saveFailed = false
                onAction(BooksAction.Save(listing))
            },
        )
    }

    details?.let { listing ->
        val uriHandler = LocalUriHandler.current
        BookDetailBottomSheet(
            listing = listing,
            onDismiss = {
                details = null
                onAction(BooksAction.ClearDeepLink)
            },
            onCopyContact = {
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                clipboard?.setPrimaryClip(ClipData.newPlainText("book_contact", listing.contact))
                coroutineScope.launch {
                    snackbarHostState.showSnackbar(context.getString(R.string.books_contact_copied))
                }
            },
            onContact = {
                val contact = listing.contact.trim()
                runCatching {
                    val uri = if ('@' in contact) {
                        "mailto:${Uri.encode(contact)}"
                    } else {
                        "tel:${Uri.encode(contact)}"
                    }
                    uriHandler.openUri(uri)
                }.onSuccess { details = null }.onFailure { showContactError = true }
            },
        )
    }

    if (showContactError) {
        AlertDialog(
            onDismissRequest = { showContactError = false },
            title = { Text(stringResource(R.string.books_contact_failed_title)) },
            text = { Text(stringResource(R.string.books_contact_failed_body)) },
            confirmButton = {
                TextButton(onClick = { showContactError = false }) {
                    Text(stringResource(R.string.books_close))
                }
            },
        )
    }

    pendingDelete?.let { listing ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text(stringResource(R.string.books_delete_title)) },
            text = { Text(stringResource(R.string.books_delete_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        onAction(BooksAction.Delete(listing.id))
                        pendingDelete = null
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                ) {
                    Text(stringResource(R.string.books_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text(stringResource(R.string.books_cancel))
                }
            },
        )
    }
}

@Composable
private fun BooksFeedBody(
    uiState: BooksUiState,
    visibleListings: List<BookListing>,
    bottomPadding: androidx.compose.ui.unit.Dp,
    onAction: (BooksAction) -> Unit,
    onOpenDetail: (BookListing) -> Unit,
    onEdit: (BookListing) -> Unit,
    onDelete: (BookListing) -> Unit,
    modifier: Modifier = Modifier,
) {
    val columns = if (LocalDensity.current.fontScale >= UthDimens.Layout.LargeTextScale) {
        1
    } else {
        BOOKS_GRID_COLUMNS
    }
    val loadingLabel = stringResource(R.string.books_loading)
    val showSkeleton = uiState.isLoading && !uiState.hasSnapshot
    val progress = if (showSkeleton) rememberUthSkeletonProgress() else null
    val gridState = rememberLazyGridState()
    when {
        !uiState.hasSnapshot && uiState.loadFailure != null -> {
            val isAuthRequired = uiState.currentUserUid == null
            UthEmptyState(
                title = stringResource(
                    if (isAuthRequired) {
                        R.string.books_auth_required_title
                    } else {
                        uiState.loadFailure.booksLoadFailureLabel()
                    },
                ),
                body = stringResource(
                    if (isAuthRequired) R.string.books_auth_required_body else R.string.books_error_body,
                ),
                icon = Icons.Filled.Warning,
                actionLabel = if (isAuthRequired) null else stringResource(R.string.common_retry),
                onAction = if (isAuthRequired) null else ({ onAction(BooksAction.Retry) }),
                modifier = modifier.verticalScroll(rememberScrollState()),
            )
        }

        !showSkeleton && visibleListings.isEmpty() && !uiState.showPaginationFooter -> UthEmptyState(
            title = stringResource(
                if (uiState.listings.isEmpty()) R.string.books_empty_title else R.string.books_no_results_title,
            ),
            body = stringResource(
                if (uiState.listings.isEmpty()) R.string.books_empty_body else R.string.books_no_results_body,
            ),
            icon = Icons.Filled.Search,
            actionLabel = if (uiState.listings.isEmpty()) null else stringResource(R.string.books_clear_filters),
            onAction = if (uiState.listings.isEmpty()) null else ({ onAction(BooksAction.ResetFilters) }),
            modifier = modifier.verticalScroll(rememberScrollState()),
        )

        else -> LazyVerticalGrid(
            state = gridState,
            columns = GridCells.Fixed(columns),
            userScrollEnabled = !showSkeleton,
            modifier = modifier.testTag(BOOKS_GRID_TAG).semantics {
                if (showSkeleton) contentDescription = loadingLabel
            },
            contentPadding = PaddingValues(
                start = UthDimens.Spacing.Md,
                end = UthDimens.Spacing.Md,
                top = UthDimens.Spacing.Sm,
                bottom = bottomPadding,
            ),
            horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
            verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
        ) {
            if (showSkeleton) {
                items(BOOKS_SKELETON_ITEMS) { BookSkeletonCard(progress) }
            }
            items(items = visibleListings, key = { it.id }) { listing ->
                BookGridCard(
                    listing = listing,
                    canManage = listing.ownerUid == uiState.currentUserUid,
                    isMutating = listing.id in uiState.mutatingIds,
                    onOpen = { onOpenDetail(listing) },
                    onEdit = { onEdit(listing) },
                    onDelete = { onDelete(listing) },
                    onSetStatus = { status -> onAction(BooksAction.SetStatus(listing, status)) },
                )
            }
            if (!showSkeleton && visibleListings.isEmpty()) {
                item(key = "books_empty_with_more", span = { GridItemSpan(maxLineSpan) }) {
                    val hasActiveFilters = uiState.listings.isNotEmpty()
                    UthEmptyState(
                        title = stringResource(
                            if (hasActiveFilters) R.string.books_no_results_title else R.string.books_empty_title,
                        ),
                        body = stringResource(
                            if (hasActiveFilters) R.string.books_no_results_body else R.string.books_empty_body,
                        ),
                        icon = Icons.Filled.Search,
                        actionLabel = if (hasActiveFilters) stringResource(R.string.books_clear_filters) else null,
                        onAction = if (hasActiveFilters) ({ onAction(BooksAction.ResetFilters) }) else null,
                    )
                }
            }
            if (uiState.showPaginationFooter) {
                item(key = "books_pagination_footer", span = { GridItemSpan(maxLineSpan) }) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = UthDimens.Spacing.Sm),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TextButton(
                            onClick = { onAction(BooksAction.LoadMore) },
                            enabled = !uiState.isLoadingMore,
                            modifier = Modifier.defaultMinSize(minHeight = UthDimens.Size.ButtonHeight),
                        ) {
                            Text(
                                text = when {
                                    uiState.isLoadingMore -> stringResource(R.string.books_loading_more)
                                    uiState.loadMoreFailed -> stringResource(R.string.books_load_more_error)
                                    else -> stringResource(R.string.books_load_more)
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
private fun BooksCreateAction(onClick: () -> Unit, modifier: Modifier = Modifier) {
    ExtendedFloatingActionButton(
        onClick = onClick,
        modifier = modifier,
        icon = { Icon(Icons.Filled.Add, contentDescription = null) },
        text = { Text(stringResource(R.string.books_create), fontWeight = FontWeight.Bold) },
        shape = UthDimens.Radius.PillShape,
        containerColor = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
    )
}

@Composable
private fun BooksSearchBar(
    query: String,
    activeFilterCount: Int,
    onQueryChange: (String) -> Unit,
    onOpenFilters: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val hasActiveFilters = activeFilterCount > 0
    val keyboardController = LocalSoftwareKeyboardController.current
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
                Text(stringResource(R.string.books_search), style = MaterialTheme.typography.bodyMedium)
            },
            trailingIcon = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { onQueryChange("") }) {
                            Icon(
                                imageVector = Icons.Filled.Clear,
                                contentDescription = stringResource(R.string.books_clear_search),
                            )
                        }
                    }
                    IconButton(onClick = { keyboardController?.hide() }) {
                        Icon(
                            imageVector = Icons.Filled.Search,
                            contentDescription = stringResource(R.string.books_search),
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
            color = if (hasActiveFilters) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                UthTheme.extendedColors.surfaceSubtle
            },
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    painter = painterResource(R.drawable.ic_housing_filter),
                    contentDescription = stringResource(R.string.books_filter_button),
                    tint = if (hasActiveFilters) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.primary
                    },
                    modifier = Modifier.size(UthDimens.Size.Icon),
                )
                if (activeFilterCount > 0) {
                    Surface(
                        color = MaterialTheme.colorScheme.primary,
                        shape = UthDimens.Radius.PillShape,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(UthDimens.Spacing.Xxs),
                    ) {
                        Text(
                            text = activeFilterCount.toString(),
                            style = MaterialTheme.typography.labelSmall.tabular(),
                            color = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.padding(horizontal = UthDimens.Spacing.Xxs),
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BooksFeedHeader(
    uiState: BooksUiState,
    resultCount: Int,
    onAction: (BooksAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val hasAnyFilter = uiState.activeFilterCount > 0 ||
        uiState.onlyMine ||
        uiState.filter != BooksFilter.ALL ||
        uiState.query.isNotBlank()

    val largeText = LocalDensity.current.fontScale >= UthDimens.Layout.LargeTextScale
    FlowRow(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = UthDimens.Spacing.Lg, vertical = UthDimens.Spacing.Xxs),
        horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
        verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xs),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.books_result_count, resultCount),
            style = MaterialTheme.typography.labelMedium.tabular(),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = if (largeText) Modifier else Modifier.weight(1f, fill = true),
        )
        if (hasAnyFilter) {
            TextButton(onClick = { onAction(BooksAction.ResetFilters) }) {
                Text(stringResource(R.string.books_clear_filters))
            }
        }
        if (uiState.currentUserUid != null) {
            UthPillTab(
                label = stringResource(R.string.books_filter_only_mine),
                selected = uiState.onlyMine,
                onClick = { onAction(BooksAction.SetOnlyMine(!uiState.onlyMine)) },
            )
        }
    }
}

@Composable
private fun BookGridCard(
    listing: BookListing,
    canManage: Boolean,
    isMutating: Boolean,
    onOpen: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onSetStatus: (BookListingStatus) -> Unit,
    modifier: Modifier = Modifier,
) {
    BookCardFrame(
        onOpen = onOpen,
        modifier = modifier,
        media = { BookCoverMedia(listing = listing) },
        price = {
            Text(
                text = if (listing.dealType == BookDealType.SALE) {
                    formatBookPrice(listing.priceVnd)
                } else {
                    stringResource(R.string.books_exchange)
                },
                style = MaterialTheme.typography.titleSmall.tabular(),
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        title = {
            Text(
                text = listing.title,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = BOOKS_TITLE_LINES,
                minLines = BOOKS_TITLE_LINES,
                overflow = TextOverflow.Ellipsis,
            )
        },
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BookCardSpecTag(
                text = listing.subject,
                modifier = Modifier.weight(1f, fill = false),
            )
            BookCardSpecTag(text = stringResource(listing.condition.labelRes()))
        }
        if (canManage) {
            BookOwnerActions(
                listing = listing,
                isMutating = isMutating,
                onEdit = onEdit,
                onDelete = onDelete,
                onSetStatus = onSetStatus,
            )
        }
    }
}

@Composable
private fun BookCoverMedia(
    listing: BookListing,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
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
        val coverUrl = listing.photoUrl?.takeIf { it.isNotBlank() }
        if (coverUrl != null) {
            AsyncImage(
                model = coverUrl,
                contentDescription = listing.title,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(UthDimens.Spacing.Xs),
            )
        } else {
            UthBrandMark(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(UthDimens.Size.BrandLogoMonogram),
            )
        }
        UthStatusBadge(
            text = stringResource(
                if (listing.status == BookListingStatus.AVAILABLE) {
                    R.string.books_available
                } else {
                    R.string.books_sold
                },
            ),
            tone = if (listing.status == BookListingStatus.AVAILABLE) BadgeTone.Success else BadgeTone.Neutral,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(UthDimens.Spacing.Xs),
        )
    }
}

@Composable
private fun BookCardSpecTag(text: String, modifier: Modifier = Modifier) {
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

@Composable
private fun BooksSaveFailureBanner(
    failure: BooksFailure,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = MaterialTheme.colorScheme.errorContainer,
        shape = MaterialTheme.shapes.small,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = UthDimens.Spacing.Md, vertical = UthDimens.Spacing.Sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(
                    when (failure) {
                        BooksFailure.DELETE_FAILED -> R.string.books_delete_error
                        BooksFailure.UPDATE_STATUS_FAILED -> R.string.books_status_error
                        else -> R.string.books_save_error
                    },
                ),
                color = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodyMedium,
            )
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.size(UthDimens.Size.MinTouchTarget),
            ) {
                Icon(
                    Icons.Filled.Close,
                    contentDescription = stringResource(R.string.books_close),
                    tint = MaterialTheme.colorScheme.onErrorContainer,
                )
            }
        }
    }
}

@Preview(showBackground = true, widthDp = 360)
@Composable
private fun BooksScreenPreview() = UthPreview { BooksScreen(BooksUiState(isLoading = false), {}, {}) }
