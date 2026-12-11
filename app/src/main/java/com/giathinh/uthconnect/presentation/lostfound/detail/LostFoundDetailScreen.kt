package com.giathinh.uthconnect.presentation.lostfound.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.component.UthBrandTopBar
import com.giathinh.uthconnect.core.designsystem.component.UthEmptyState
import com.giathinh.uthconnect.core.designsystem.component.UthSnackbarHost
import com.giathinh.uthconnect.core.designsystem.theme.UthDimens
import com.giathinh.uthconnect.core.designsystem.theme.UthTheme
import com.giathinh.uthconnect.domain.model.LostFoundListing
import com.giathinh.uthconnect.presentation.lostfound.DeleteLostFoundDialog
import com.giathinh.uthconnect.presentation.lostfound.ReportItemBottomSheet
import com.giathinh.uthconnect.presentation.lostfound.shouldShowContactAction

internal const val LOST_FOUND_DETAIL_LIST_TAG = "lostfound_detail_list"

/**
 * Màn hình chi tiết toàn trang Đồ thất lạc — đồng bộ bố cục với `HousingDetailScreen`
 * (UthBrandTopBar, ảnh 4:3 có lightbox, khối thông tin chính, thẻ người đăng, phân tách 8dp,
 * mô tả chi tiết, quản lý cho chủ tin và thanh liên hệ cố định dưới đáy).
 */
@Composable
fun LostFoundDetailScreen(
    uiState: LostFoundDetailUiState,
    onAction: (LostFoundDetailAction) -> Unit,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    val listing = uiState.listing
    val messageText = uiState.userMessage?.let { stringResource(it.messageRes) }
    LaunchedEffect(uiState.userMessage, uiState.isEditDialogOpen) {
        if (!uiState.isEditDialogOpen && uiState.userMessage != null && messageText != null) {
            snackbarHostState.showSnackbar(messageText)
            onAction(LostFoundDetailAction.DismissMessage)
        }
    }

    val showContactBar = listing != null && shouldShowContactAction(
        isOwner = uiState.isOwner,
        isResolved = listing.isResolved,
        contactPhone = listing.contactPhone,
    )

    Scaffold(
        modifier = modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(0),
        snackbarHost = {
            if (showContactBar) {
                androidx.compose.material3.SnackbarHost(hostState = snackbarHostState)
            } else {
                UthSnackbarHost(hostState = snackbarHostState)
            }
        },
        topBar = {
            UthBrandTopBar(
                title = stringResource(R.string.lostfound_detail_title),
                onNavigateBack = onNavigateBack,
                trailingAction = {
                    if (listing != null) {
                        IconButton(
                            onClick = { onAction(LostFoundDetailAction.ShareListing) },
                            modifier = Modifier.size(UthDimens.Size.MinTouchTarget),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Share,
                                contentDescription = stringResource(R.string.lostfound_detail_share),
                                tint = MaterialTheme.colorScheme.onPrimary,
                            )
                        }
                    }
                },
            )
        },
        bottomBar = {
            if (showContactBar) {
                LostFoundDetailBottomBar(
                    onCopyPhone = { onAction(LostFoundDetailAction.CopyPhone) },
                    onCall = { onAction(LostFoundDetailAction.CallContact) },
                )
            }
        },
    ) { innerPadding ->
        when {
            uiState.isLoading && listing == null -> {
                LostFoundDetailSkeleton(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                )
            }

            uiState.failure == LostFoundDetailFailure.NotFound || uiState.isEmpty -> {
                UthEmptyState(
                    title = stringResource(R.string.lostfound_detail_not_found_title),
                    body = stringResource(R.string.lostfound_detail_not_found_body),
                    icon = Icons.Filled.Search,
                    actionLabel = stringResource(R.string.nav_back),
                    onAction = onNavigateBack,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .navigationBarsPadding()
                        .verticalScroll(rememberScrollState()),
                )
            }

            uiState.failure != null -> {
                UthEmptyState(
                    title = stringResource(R.string.lostfound_load_error_title),
                    body = stringResource(R.string.lostfound_load_error_desc),
                    icon = Icons.Filled.Warning,
                    actionLabel = stringResource(R.string.common_retry),
                    onAction = { onAction(LostFoundDetailAction.Retry) },
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .navigationBarsPadding()
                        .verticalScroll(rememberScrollState()),
                )
            }

            listing != null -> {
                LostFoundDetailContent(
                    listing = listing,
                    isOwner = uiState.isOwner,
                    isActionLoading = uiState.isActionLoading,
                    hasBottomBar = showContactBar,
                    onCopyLocation = { onAction(LostFoundDetailAction.CopyLocation) },
                    onCopyPhone = { onAction(LostFoundDetailAction.CopyPhone) },
                    onEditClick = { onAction(LostFoundDetailAction.OpenEditDialog) },
                    onToggleResolve = { onAction(LostFoundDetailAction.ToggleResolve) },
                    onDeleteClick = { onAction(LostFoundDetailAction.RequestDelete) },
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                )
            }
        }
    }

    if (uiState.showDeleteDialog && listing != null) {
        DeleteLostFoundDialog(
            listing = listing,
            onDismiss = { onAction(LostFoundDetailAction.CancelDelete) },
            onConfirm = { onAction(LostFoundDetailAction.ConfirmDelete) },
        )
    }

    if (uiState.isEditDialogOpen && listing != null) {
        ReportItemBottomSheet(
            form = uiState.reportForm,
            onAction = { formAction -> onAction(LostFoundDetailAction.EditFormAction(formAction)) },
            onDismiss = { onAction(LostFoundDetailAction.CloseEditDialog) },
        )
    }
}

@Composable
private fun LostFoundDetailContent(
    listing: LostFoundListing,
    isOwner: Boolean,
    isActionLoading: Boolean,
    hasBottomBar: Boolean,
    onCopyLocation: () -> Unit,
    onCopyPhone: () -> Unit,
    onEditClick: () -> Unit,
    onToggleResolve: () -> Unit,
    onDeleteClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag(LOST_FOUND_DETAIL_LIST_TAG)
            .background(MaterialTheme.colorScheme.surface)
            .then(if (hasBottomBar) Modifier else Modifier.navigationBarsPadding()),
        contentPadding = PaddingValues(bottom = UthDimens.Spacing.Xxl),
        verticalArrangement = Arrangement.Top,
    ) {
        item {
            LostFoundDetailGallery(
                listing = listing,
                modifier = Modifier.padding(
                    horizontal = UthDimens.Spacing.Lg,
                    vertical = UthDimens.Spacing.Sm,
                ),
            )
        }

        item {
            LostFoundPrimaryInfoSection(
                listing = listing,
                onCopyLocation = onCopyLocation,
            )
        }

        item {
            LostFoundPosterCard(
                listing = listing,
                showPhone = isOwner || !listing.isResolved,
                onCopyPhone = onCopyPhone,
                modifier = Modifier.padding(
                    horizontal = UthDimens.Spacing.Lg,
                    vertical = UthDimens.Spacing.Md,
                ),
            )
        }

        if (listing.description.isNotBlank()) {
            item {
                HorizontalDivider(
                    thickness = UthDimens.Spacing.Sm,
                    color = UthTheme.extendedColors.surfaceSubtle,
                )
            }
            item {
                LostFoundDescriptionSection(description = listing.description)
            }
        }

        if (isOwner) {
            item {
                HorizontalDivider(
                    thickness = UthDimens.Spacing.Sm,
                    color = UthTheme.extendedColors.surfaceSubtle,
                )
            }
            item {
                LostFoundOwnerActionsCard(
                    listing = listing,
                    isActionLoading = isActionLoading,
                    onEditClick = onEditClick,
                    onToggleResolve = onToggleResolve,
                    onDeleteClick = onDeleteClick,
                    modifier = Modifier.padding(
                        horizontal = UthDimens.Spacing.Lg,
                        vertical = UthDimens.Spacing.Md,
                    ),
                )
            }
        }
    }
}
