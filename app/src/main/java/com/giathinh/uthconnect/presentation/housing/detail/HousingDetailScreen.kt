package com.giathinh.uthconnect.presentation.housing.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.component.UthBrandTopBar
import com.giathinh.uthconnect.core.designsystem.component.UthCard
import com.giathinh.uthconnect.core.designsystem.component.UthEmptyState
import com.giathinh.uthconnect.core.designsystem.theme.UthDimens
import com.giathinh.uthconnect.core.designsystem.theme.UthTheme
import com.giathinh.uthconnect.domain.model.HousingListing
import com.giathinh.uthconnect.presentation.housing.HousingReportBottomSheet
import com.giathinh.uthconnect.presentation.housing.HousingToastHost

/**
 * Màn chi tiết tin trọ — tuân thủ Design System (core/designsystem).
 * TopBar đồng bộ với trang Ghép trọ (nền Navy UTH, ambient rings, logo UTH),
 * các danh mục tiện ích sử dụng đồng bộ icon vector drawable `ic_amenity_*`,
 * các thẻ thông tin bọc `UthCard` chuẩn token M3.
 */
@Composable
fun HousingDetailScreen(
    uiState: HousingDetailUiState,
    onAction: (HousingDetailAction) -> Unit,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
    onEditListing: () -> Unit = {},
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    val listing = uiState.listing
    Scaffold(
        modifier = modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(0),
        snackbarHost = { HousingToastHost(hostState = snackbarHostState) },
        topBar = {
            UthBrandTopBar(
                title = stringResource(R.string.housing_detail_title),
                onNavigateBack = onNavigateBack,
                trailingAction = {
                    if (listing != null) {
                        IconButton(
                            onClick = { onAction(HousingDetailAction.ShareListing) },
                            modifier = Modifier.size(UthDimens.Size.MinTouchTarget),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Share,
                                contentDescription = stringResource(R.string.housing_detail_share),
                                tint = MaterialTheme.colorScheme.onPrimary,
                            )
                        }
                    }
                },
            )
        },
        bottomBar = {
            if (listing != null) {
                DetailBottomBar(
                    listing = listing,
                    onCall = { onAction(HousingDetailAction.CallHost) },
                    onZalo = { onAction(HousingDetailAction.OpenZalo) },
                )
            }
        },
    ) { innerPadding ->
        when {
            uiState.isLoading && uiState.listing == null -> {
                HousingDetailSkeleton(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                )
            }

            uiState.failure == HousingDetailFailure.NotFound || uiState.isEmpty -> {
                UthEmptyState(
                    title = stringResource(R.string.housing_detail_not_found_title),
                    body = stringResource(R.string.housing_detail_not_found_body),
                    icon = Icons.Filled.Home,
                    actionLabel = stringResource(R.string.common_back),
                    onAction = onNavigateBack,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                )
            }

            uiState.failure != null -> {
                UthEmptyState(
                    title = stringResource(R.string.housing_load_error_title),
                    body = stringResource(R.string.housing_load_error_body),
                    icon = Icons.Filled.Warning,
                    actionLabel = stringResource(R.string.common_retry),
                    onAction = { onAction(HousingDetailAction.Retry) },
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                )
            }

            listing != null -> {
                HousingDetailContent(
                    listing = listing,
                    isOwner = uiState.isOwner,
                    showRejectionBanner = uiState.showRejectionBanner,
                    isActionLoading = uiState.isActionLoading,
                    onOpenMap = { onAction(HousingDetailAction.OpenMap) },
                    onCopyAddress = { onAction(HousingDetailAction.CopyAddress) },
                    onOpenReport = { onAction(HousingDetailAction.OpenReport) },
                    onEditListing = onEditListing,
                    onMarkFulfilled = { onAction(HousingDetailAction.MarkFulfilled) },
                    onDelete = { onAction(HousingDetailAction.Delete) },
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                )
            }
        }
    }

    if (uiState.isReportDialogOpen) {
        HousingReportBottomSheet(
            selectedReason = uiState.reportingReason,
            onSelectReason = { onAction(HousingDetailAction.SelectReportReason(it)) },
            onDismiss = { onAction(HousingDetailAction.CloseReport) },
            onConfirm = { onAction(HousingDetailAction.ConfirmReport) },
        )
    }
}

@Composable
internal fun HousingDetailContent(
    listing: HousingListing,
    isOwner: Boolean,
    showRejectionBanner: Boolean,
    isActionLoading: Boolean,
    onOpenMap: () -> Unit,
    onCopyAddress: () -> Unit,
    onOpenReport: () -> Unit,
    onEditListing: () -> Unit,
    onMarkFulfilled: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface),
        contentPadding = PaddingValues(bottom = UthDimens.Spacing.Xxl),
        verticalArrangement = Arrangement.Top,
    ) {
        item {
            DetailGallery(
                listing = listing,
                modifier = Modifier.padding(
                    horizontal = UthDimens.Spacing.Lg,
                    vertical = UthDimens.Spacing.Sm,
                ),
            )
        }

        item {
            PrimaryInfoCard(
                listing = listing,
                isOwner = isOwner,
                onCopyAddress = onCopyAddress,
                onOpenMap = onOpenMap,
                onOpenReport = onOpenReport,
            )
        }

        item {
            HostCard(
                listing = listing,
                modifier = Modifier.padding(
                    horizontal = UthDimens.Spacing.Lg,
                    vertical = UthDimens.Spacing.Md,
                ),
            )
        }

        if (listing.amenities.isNotEmpty()) {
            item {
                HorizontalDivider(
                    thickness = UthDimens.Spacing.Sm,
                    color = UthTheme.extendedColors.surfaceSubtle,
                )
            }
            item {
                AmenitiesCard(amenities = listing.amenities)
            }
        }

        if (listing.description.isNotBlank()) {
            item {
                HorizontalDivider(
                    thickness = UthDimens.Spacing.Sm,
                    color = UthTheme.extendedColors.surfaceSubtle,
                )
            }
            item {
                HousingSectionCard(
                    title = stringResource(R.string.housing_detail_description_heading),
                    body = listing.description,
                )
            }
        }

        if (listing.scheduleNote.isNotBlank()) {
            item {
                HorizontalDivider(
                    thickness = UthDimens.Spacing.Sm,
                    color = UthTheme.extendedColors.surfaceSubtle,
                )
            }
            item {
                HousingSectionCard(
                    title = stringResource(R.string.housing_detail_schedule_title),
                    body = listing.scheduleNote,
                )
            }
        }

        item {
            HorizontalDivider(
                thickness = UthDimens.Spacing.Sm,
                color = UthTheme.extendedColors.surfaceSubtle,
            )
        }
        item {
            MapCard(listing = listing, onOpenMap = onOpenMap)
        }

        if (isOwner) {
            if (showRejectionBanner) {
                item {
                    RejectionBanner(
                        reason = listing.rejectionReason,
                        modifier = Modifier.padding(
                            horizontal = UthDimens.Spacing.Lg,
                            vertical = UthDimens.Spacing.Sm,
                        ),
                    )
                }
            }
            item {
                OwnerActionsCard(
                    listing = listing,
                    isActionLoading = isActionLoading,
                    onEditListing = onEditListing,
                    onMarkFulfilled = onMarkFulfilled,
                    onDelete = onDelete,
                    modifier = Modifier.padding(
                        horizontal = UthDimens.Spacing.Lg,
                        vertical = UthDimens.Spacing.Md,
                    ),
                )
            }
        }
    }
}

/** Banner lý do admin từ chối tin — chỉ chủ tin thấy, kèm hướng dẫn xóa và đăng lại sau khi sửa. */
@Composable
internal fun RejectionBanner(reason: String?, modifier: Modifier = Modifier) {
    val colors = UthTheme.extendedColors
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = colors.dangerContainer,
        contentColor = colors.onDangerContainer,
    ) {
        Column(modifier = Modifier.padding(UthDimens.Spacing.Lg)) {
            Text(
                text = stringResource(R.string.housing_detail_rejected_title),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
            )
            Spacer(modifier = Modifier.height(UthDimens.Spacing.Xs))
            Text(
                text = stringResource(R.string.housing_detail_rejected_body, reason.orEmpty()),
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}
