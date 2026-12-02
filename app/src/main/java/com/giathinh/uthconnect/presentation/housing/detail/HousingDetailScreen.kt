package com.giathinh.uthconnect.presentation.housing.detail

import androidx.annotation.DrawableRes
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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.progressSemantics
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil3.compose.AsyncImage
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.component.BadgeTone
import com.giathinh.uthconnect.core.designsystem.component.UthBrandTopBar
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
import com.giathinh.uthconnect.domain.model.HousingListingStatus
import com.giathinh.uthconnect.domain.model.HousingListingType
import com.giathinh.uthconnect.domain.model.RoomAmenity
import com.giathinh.uthconnect.domain.model.UthCampus
import com.giathinh.uthconnect.presentation.housing.HousingReportBottomSheet
import com.giathinh.uthconnect.presentation.housing.formatHousingAddress
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import java.text.NumberFormat
import java.util.Locale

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
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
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
private fun HousingDetailContent(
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
private fun RejectionBanner(reason: String?, modifier: Modifier = Modifier) {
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

/**
 * Khối quản lý chỉ hiện với chủ tin: đánh dấu hết phòng để nhả suất đăng (backend
 * giới hạn 2 tin mở) và xóa tin vĩnh viễn. Trước đây action MarkFulfilled đã có
 * nhưng không nút nào gọi — chủ tin kẹt ở trần 2 tin không lối thoát.
 */
@Composable
private fun OwnerActionsCard(
    listing: HousingListing,
    isActionLoading: Boolean,
    onEditListing: () -> Unit,
    onMarkFulfilled: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var showDeleteDialog by remember { mutableStateOf(false) }
    val canEdit = listing.status != HousingListingStatus.FULFILLED &&
        listing.status != HousingListingStatus.HIDDEN_BY_REPORTS
    UthCard(modifier = modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.housing_detail_manage_title).uppercase(),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = UthTheme.extendedColors.textSecondary,
            modifier = Modifier.semantics { heading() },
        )
        Spacer(modifier = Modifier.height(UthDimens.Spacing.Md))
        if (canEdit) {
            OutlinedButton(
                onClick = onEditListing,
                enabled = !isActionLoading,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = UthDimens.Size.ButtonHeight),
                shape = MaterialTheme.shapes.small,
            ) {
                Icon(
                    imageVector = Icons.Filled.Edit,
                    contentDescription = null,
                    modifier = Modifier.size(UthDimens.Size.IconInline),
                )
                Spacer(modifier = Modifier.width(UthDimens.Spacing.Sm))
                Text(stringResource(R.string.housing_detail_edit))
            }
            Spacer(modifier = Modifier.height(UthDimens.Spacing.Sm))
        }
        if (listing.status == HousingListingStatus.OPEN) {
            FilledTonalButton(
                onClick = onMarkFulfilled,
                enabled = !isActionLoading,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = UthDimens.Size.ButtonHeight),
                shape = MaterialTheme.shapes.small,
            ) {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = null,
                    modifier = Modifier.size(UthDimens.Size.IconInline),
                )
                Spacer(modifier = Modifier.width(UthDimens.Spacing.Sm))
                Text(stringResource(R.string.housing_detail_mark_fulfilled))
            }
            Spacer(modifier = Modifier.height(UthDimens.Spacing.Sm))
        }
        OutlinedButton(
            onClick = { showDeleteDialog = true },
            enabled = !isActionLoading,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = UthDimens.Size.ButtonHeight),
            shape = MaterialTheme.shapes.small,
            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
        ) {
            Icon(
                imageVector = Icons.Filled.Delete,
                contentDescription = null,
                modifier = Modifier.size(UthDimens.Size.IconInline),
            )
            Spacer(modifier = Modifier.width(UthDimens.Spacing.Sm))
            Text(stringResource(R.string.housing_detail_delete))
        }
    }
    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text(stringResource(R.string.housing_detail_delete_dialog_title)) },
            text = { Text(stringResource(R.string.housing_detail_delete_dialog_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteDialog = false
                        onDelete()
                    },
                ) {
                    Text(
                        text = stringResource(R.string.housing_detail_delete_confirm),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) {
                    Text(stringResource(R.string.housing_report_cancel))
                }
            },
        )
    }
}

/**
 * Gallery vuốt ngang tỉ lệ 4:3 theo mockup:
 * Pill trạng thái phòng góc trên trái, đếm ảnh "n/total" góc dưới phải và chấm trang bên dưới.
 */
@Composable
private fun DetailGallery(listing: HousingListing, modifier: Modifier = Modifier) {
    val images = listing.images
    val pageCount = images.size.coerceAtLeast(1)
    val pagerState = rememberPagerState(pageCount = { pageCount })
    var showLightbox by rememberSaveable { mutableStateOf(false) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(UthDimens.Layout.HousingGalleryAspectRatio)
                .clip(MaterialTheme.shapes.medium)
                .then(
                    if (images.isNotEmpty()) {
                        Modifier.clickable { showLightbox = true }
                    } else {
                        Modifier
                    },
                ),
        ) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize(),
            ) { page ->
                GalleryPage(
                    imageUrl = images.getOrNull(page),
                    contentDescription = if (images.isNotEmpty()) {
                        stringResource(R.string.housing_detail_photo_desc, page + 1, images.size, listing.title)
                    } else {
                        null
                    },
                    showEmptyLabel = images.isEmpty(),
                    alternateTint = page % 2 == 1,
                )
            }

            // Live Status Pill góc trên trái
            Surface(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(UthDimens.Spacing.Md),
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                shadowElevation = UthDimens.Elevation.Card,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = UthDimens.Spacing.Md, vertical = UthDimens.Spacing.Xs),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xs),
                ) {
                    Box(
                        modifier = Modifier
                            .size(UthDimens.Spacing.Sm)
                            .clip(CircleShape)
                            .background(
                                when (listing.status) {
                                    HousingListingStatus.OPEN -> UthTheme.extendedColors.success
                                    HousingListingStatus.PENDING -> UthTheme.extendedColors.warning
                                    else -> MaterialTheme.colorScheme.error
                                },
                            ),
                    )
                    val statusText = when (listing.status) {
                        HousingListingStatus.OPEN -> {
                            val genderText = when (listing.genderPreference) {
                                GenderPreference.MALE -> stringResource(R.string.housing_gender_male)
                                GenderPreference.FEMALE -> stringResource(R.string.housing_gender_female)
                                GenderPreference.ANY -> stringResource(R.string.housing_gender_any)
                            }
                            stringResource(R.string.housing_detail_roommate_looking, listing.availableSlots, genderText)
                        }

                        HousingListingStatus.PENDING -> stringResource(R.string.housing_status_pending)

                        HousingListingStatus.REJECTED -> stringResource(R.string.housing_status_rejected)

                        else -> stringResource(R.string.housing_report_reason_full)
                    }
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }

            // Chỉ hiện đếm ảnh khi có từ 2 ảnh trở lên.
            if (images.size > 1) {
                Surface(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(UthDimens.Spacing.Md),
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.inverseSurface.copy(alpha = GALLERY_COUNTER_ALPHA),
                    contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                ) {
                    Row(
                        modifier = Modifier.padding(
                            horizontal = UthDimens.Spacing.Sm,
                            vertical = UthDimens.Spacing.Xxs,
                        ),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xs),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_housing_camera),
                            contentDescription = null,
                            modifier = Modifier.size(UthDimens.Size.IconBadge),
                        )
                        Text(
                            text = "${pagerState.currentPage + 1}/${images.size}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }

        if (images.size > 1) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                repeat(images.size) { index ->
                    val isSelected = pagerState.currentPage == index
                    val width = if (isSelected) UthDimens.Size.IndicatorBar else UthDimens.Size.IndicatorDot
                    val color = if (isSelected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.outlineVariant
                    }
                    Box(
                        modifier = Modifier
                            .padding(horizontal = UthDimens.Spacing.Xxs)
                            .size(width = width, height = UthDimens.Size.IndicatorDot)
                            .clip(MaterialTheme.shapes.extraSmall)
                            .background(color),
                    )
                }
            }
        }
    }

    if (showLightbox && images.isNotEmpty()) {
        GalleryLightboxDialog(
            images = images,
            title = listing.title,
            initialPage = pagerState.currentPage,
            onDismiss = { showLightbox = false },
        )
    }
}

@Composable
private fun GalleryLightboxDialog(
    images: List<String>,
    title: String,
    initialPage: Int,
    onDismiss: () -> Unit,
) {
    val lightboxPager = rememberPagerState(initialPage = initialPage, pageCount = { images.size })
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
        ) {
            HorizontalPager(
                state = lightboxPager,
                modifier = Modifier.fillMaxSize(),
            ) { page ->
                AsyncImage(
                    model = images[page],
                    contentDescription = stringResource(
                        R.string.housing_detail_photo_desc,
                        page + 1,
                        images.size,
                        title,
                    ),
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(UthDimens.Spacing.Lg)
                    .size(UthDimens.Size.MinTouchTarget),
            ) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = stringResource(R.string.housing_detail_close_photo),
                    tint = Color.White,
                )
            }
            if (images.size > 1) {
                Text(
                    text = "${lightboxPager.currentPage + 1}/${images.size}",
                    style = MaterialTheme.typography.labelLarge,
                    color = Color.White,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(UthDimens.Spacing.Xl),
                )
            }
        }
    }
}

@Composable
private fun GalleryPage(
    imageUrl: String?,
    contentDescription: String?,
    showEmptyLabel: Boolean,
    alternateTint: Boolean,
    modifier: Modifier = Modifier,
) {
    val gradientStart = if (alternateTint) {
        MaterialTheme.colorScheme.secondaryContainer
    } else {
        MaterialTheme.colorScheme.primaryContainer
    }
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.linearGradient(
                    listOf(gradientStart, UthTheme.extendedColors.surfaceSubtle),
                ),
            ),
        contentAlignment = Alignment.Center,
    ) {
        AsyncImage(
            model = imageUrl,
            contentDescription = contentDescription,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        if (imageUrl.isNullOrBlank()) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_utilities_housing),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(UthDimens.Size.AvatarLarge),
                )
                if (showEmptyLabel) {
                    Text(
                        text = stringResource(R.string.housing_detail_no_images),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/** Thẻ thông tin chính: tiêu đề, giá lớn + cọc, chip thông số nhanh, địa chỉ + sao chép và hộp chỉ đường. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PrimaryInfoCard(
    listing: HousingListing,
    isOwner: Boolean,
    onCopyAddress: () -> Unit,
    onOpenMap: () -> Unit,
    onOpenReport: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val largeText = LocalDensity.current.fontScale >= UthDimens.Layout.LargeTextScale
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = UthDimens.Spacing.Lg, vertical = UthDimens.Spacing.Lg),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
        ) {
            Text(
                text = listing.title,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .weight(1f)
                    .semantics { heading() },
            )
            if (!isOwner) {
                IconButton(
                    onClick = onOpenReport,
                    modifier = Modifier.size(UthDimens.Size.HeaderAction),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Warning,
                        contentDescription = stringResource(R.string.housing_report),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(UthDimens.Size.Icon),
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(UthDimens.Spacing.Sm))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
            verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xs),
        ) {
            val typeLabel = when (listing.type) {
                HousingListingType.ROOM_FOR_RENT -> stringResource(R.string.housing_type_room_for_rent)
                HousingListingType.LOOKING_FOR_ROOMMATE -> stringResource(R.string.housing_type_looking_for_roommate)
                HousingListingType.LOOKING_FOR_ROOM -> stringResource(R.string.housing_type_looking_for_room)
            }
            UthStatusBadge(text = typeLabel, tone = BadgeTone.Info, icon = null)
            val areaM2 = listing.areaM2
            if (areaM2 != null && areaM2 > 0) {
                UthStatusBadge(
                    text = stringResource(R.string.housing_area_sqm, areaM2),
                    tone = BadgeTone.Neutral,
                    icon = null,
                )
            }
            if (listing.utilitiesIncluded) {
                UthStatusBadge(
                    text = stringResource(R.string.housing_utilities_included),
                    tone = BadgeTone.Success,
                    icon = null,
                )
            }
        }
        Spacer(modifier = Modifier.height(UthDimens.Spacing.Md))
        if (largeText) {
            Column(verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm)) {
                RentMetricBlock(monthlyRentVnd = listing.monthlyRentVnd)
                DepositMetricBlock(depositVnd = listing.depositVnd, alignEnd = false)
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                RentMetricBlock(
                    monthlyRentVnd = listing.monthlyRentVnd,
                    modifier = Modifier.weight(1f),
                )
                DepositMetricBlock(depositVnd = listing.depositVnd, alignEnd = true)
            }
        }
        if (listing.electricityPrice.isNotBlank() ||
            listing.waterPrice.isNotBlank() ||
            listing.serviceFee.isNotBlank()
        ) {
            Spacer(modifier = Modifier.height(UthDimens.Spacing.Md))
            UtilityFeesSection(listing = listing)
        }
        Spacer(modifier = Modifier.height(UthDimens.Spacing.Sm))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = DIVIDER_ALPHA))
        Spacer(modifier = Modifier.height(UthDimens.Spacing.Xs))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
        ) {
            Icon(
                imageVector = Icons.Filled.LocationOn,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(UthDimens.Size.IconInline),
            )
            Text(
                text = formatHousingAddress(listing.addressLabel),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            TextButton(
                onClick = onCopyAddress,
                contentPadding = PaddingValues(horizontal = UthDimens.Spacing.Sm),
                modifier = Modifier.defaultMinSize(minHeight = UthDimens.Size.MinTouchTarget, minWidth = 0.dp),
            ) {
                Text(
                    text = stringResource(R.string.housing_detail_copy_address),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
        Spacer(modifier = Modifier.height(UthDimens.Spacing.Xs))
        ProximityBox(listing = listing, onOpenMap = onOpenMap)
    }
}

@Composable
private fun RentMetricBlock(monthlyRentVnd: Int, modifier: Modifier = Modifier) {
    Column(modifier = modifier.semantics(mergeDescendants = true) { }) {
        Text(
            text = stringResource(R.string.housing_detail_rent_label).uppercase(),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = UthTheme.extendedColors.textSecondary,
        )
        Spacer(modifier = Modifier.height(UthDimens.Spacing.Xxs))
        Row(
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xs),
        ) {
            Text(
                text = formatVnd(monthlyRentVnd),
                style = MaterialTheme.typography.headlineMedium.copy(fontFeatureSettings = "tnum"),
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                text = stringResource(R.string.housing_price_unit),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(bottom = UthDimens.Spacing.Xxs),
            )
        }
    }
}

@Composable
private fun DepositMetricBlock(
    depositVnd: Int,
    alignEnd: Boolean,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.semantics(mergeDescendants = true) { },
        horizontalAlignment = if (alignEnd) Alignment.End else Alignment.Start,
    ) {
        Text(
            text = stringResource(R.string.housing_detail_deposit_label).uppercase(),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = UthTheme.extendedColors.textSecondary,
        )
        Spacer(modifier = Modifier.height(UthDimens.Spacing.Xxs))
        Text(
            text = stringResource(
                R.string.housing_detail_deposit_amount,
                formatVnd(depositVnd),
            ),
            style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun UtilityFeesSection(listing: HousingListing, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = UthTheme.extendedColors.surfaceSubtle,
    ) {
        Column(
            modifier = Modifier.padding(UthDimens.Spacing.Md),
            verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xs),
        ) {
            Text(
                text = stringResource(R.string.housing_detail_utilities_heading).uppercase(),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = UthTheme.extendedColors.textSecondary,
            )
            if (listing.electricityPrice.isNotBlank()) {
                UtilityFeeRow(
                    label = stringResource(R.string.housing_detail_electricity),
                    value = formatUtilityFee(listing.electricityPrice, isPerKwh = true),
                )
            }
            if (listing.waterPrice.isNotBlank()) {
                UtilityFeeRow(
                    label = stringResource(R.string.housing_detail_water),
                    value = formatUtilityFee(listing.waterPrice, isPerKwh = false),
                )
            }
            if (listing.serviceFee.isNotBlank()) {
                UtilityFeeRow(
                    label = stringResource(R.string.housing_detail_service),
                    value = formatUtilityFee(listing.serviceFee, isPerKwh = false),
                )
            }
        }
    }
}

@Composable
private fun UtilityFeeRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = UthTheme.extendedColors.textSecondary,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun formatUtilityFee(raw: String, isPerKwh: Boolean): String {
    val trimmed = raw.trim()
    val numeric = trimmed.toIntOrNull()
    return if (numeric != null && numeric > 0) {
        if (isPerKwh) {
            stringResource(R.string.housing_price_per_kwh, formatVnd(numeric))
        } else {
            stringResource(R.string.housing_price_per_month, formatVnd(numeric))
        }
    } else {
        trimmed
    }
}

/** Ô nhấn khoảng cách tới cơ sở — bấm 1 chạm mở bản đồ chỉ đường. */
@Composable
private fun ProximityBox(
    listing: HousingListing,
    onOpenMap: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val directionsLabel = stringResource(R.string.housing_detail_open_directions)
    Surface(
        onClick = onOpenMap,
        modifier = modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {
                role = Role.Button
                contentDescription = directionsLabel
            },
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.primary.copy(alpha = PROXIMITY_CONTAINER_ALPHA),
    ) {
        Row(
            modifier = Modifier.padding(UthDimens.Spacing.Md),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Md),
        ) {
            Box(
                modifier = Modifier
                    .size(UthDimens.Size.Avatar)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = PROXIMITY_ICON_BG_ALPHA)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_utilities_campuses),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(UthDimens.Size.Icon),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                if (listing.distanceToCampusM > 0) {
                    Text(
                        text = stringResource(
                            R.string.housing_detail_proximity,
                            stringResource(listing.campus.labelRes()),
                            distanceText(listing.distanceToCampusM),
                        ),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                } else {
                    // Tin chưa gắn tọa độ: chỉ nêu cơ sở, không bịa khoảng cách 0 m.
                    Text(
                        text = stringResource(listing.campus.labelRes()),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = stringResource(R.string.housing_detail_proximity_unknown),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(UthDimens.Size.Icon),
            )
        }
    }
}

/** Thẻ sinh viên đăng tin: avatar chữ cái + tên + MSSV. */
@Composable
private fun HostCard(listing: HousingListing, modifier: Modifier = Modifier) {
    UthCard(modifier = modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.housing_detail_host_title).uppercase(),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = UthTheme.extendedColors.textSecondary,
            modifier = Modifier.semantics { heading() },
        )
        Spacer(modifier = Modifier.height(UthDimens.Spacing.Md))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .semantics(mergeDescendants = true) { },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Md),
        ) {
            Box(modifier = Modifier.size(UthDimens.Size.AvatarLarge)) {
                InitialsAvatar(
                    name = listing.hostName,
                    modifier = Modifier.fillMaxSize(),
                )
                Box(
                    modifier = Modifier
                        .size(UthDimens.Size.IconInline)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary)
                        .align(Alignment.BottomEnd),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_utilities_campuses),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(UthDimens.Size.IconBadge),
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = listing.hostName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (listing.hostStudentId.isNotBlank()) {
                    Spacer(modifier = Modifier.height(UthDimens.Spacing.Xxs))
                    Text(
                        text = stringResource(R.string.housing_detail_host_id, listing.hostStudentId),
                        style = MaterialTheme.typography.bodySmall,
                        color = UthTheme.extendedColors.textSecondary,
                    )
                }
            }
        }
    }
}

/** Avatar chữ cái đầu tên chủ tin. */
@Composable
private fun InitialsAvatar(name: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.size(UthDimens.Size.AvatarLarge),
        shape = CircleShape,
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = initialsOf(name),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

/**
 * Lưới tiện ích phòng trọ (2 cột theo mockup) sử dụng đồng bộ toàn bộ icon vector `ic_amenity_*`.
 */
@Composable
private fun AmenitiesCard(amenities: List<RoomAmenity>, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = UthDimens.Spacing.Lg, vertical = UthDimens.Spacing.Lg),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.housing_detail_amenities_heading),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .weight(1f)
                    .semantics { heading() },
            )
            Text(
                text = stringResource(R.string.housing_detail_amenities_sub, amenities.size),
                style = MaterialTheme.typography.labelSmall,
                color = UthTheme.extendedColors.textSecondary,
            )
        }
        Spacer(modifier = Modifier.height(UthDimens.Spacing.Md))
        Column(verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm)) {
            amenities.chunked(2).forEach { rowAmenities ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
                ) {
                    rowAmenities.forEach { amenity ->
                        AmenityTile(amenity = amenity, modifier = Modifier.weight(1f))
                    }
                    if (rowAmenities.size == 1) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun AmenityTile(amenity: RoomAmenity, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.semantics(mergeDescendants = true) { },
        shape = MaterialTheme.shapes.medium,
        color = UthTheme.extendedColors.surfaceSubtle,
    ) {
        Row(
            modifier = Modifier.padding(UthDimens.Spacing.Md),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
        ) {
            Icon(
                painter = painterResource(amenity.iconRes()),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(UthDimens.Size.Icon),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(amenity.labelRes()),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun HousingSectionCard(
    title: String,
    body: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = UthDimens.Spacing.Lg, vertical = UthDimens.Spacing.Lg),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.semantics { heading() },
        )
        Spacer(modifier = Modifier.height(UthDimens.Spacing.Sm))
        Text(
            text = body,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            lineHeight = MaterialTheme.typography.bodyMedium.lineHeight,
        )
    }
}

/** Khung vị trí tương quan: mini-map OpenStreetMap khi có tọa độ thật và nút chỉ đường. */
@Composable
private fun MapCard(listing: HousingListing, onOpenMap: () -> Unit, modifier: Modifier = Modifier) {
    val mapPreviewDescription = stringResource(R.string.housing_detail_map_preview)
    val hasRealLocation = listing.latitude != 0.0 || listing.longitude != 0.0
    val showLiveMap = hasRealLocation && !LocalInspectionMode.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = UthDimens.Spacing.Lg, vertical = UthDimens.Spacing.Lg),
    ) {
        Text(
            text = stringResource(R.string.housing_detail_map_heading),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.semantics { heading() },
        )
        Spacer(modifier = Modifier.height(UthDimens.Spacing.Md))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(UthDimens.Size.MapPreviewHeight)
                .clip(MaterialTheme.shapes.medium)
                .background(
                    Brush.linearGradient(
                        listOf(
                            UthTheme.extendedColors.surfaceSubtle,
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = MAP_CONTAINER_ALPHA),
                        ),
                    ),
                )
                .semantics { contentDescription = mapPreviewDescription },
        ) {
            if (showLiveMap) {
                EmbeddedListingMiniMap(
                    latitude = listing.latitude,
                    longitude = listing.longitude,
                    addressLabel = formatHousingAddress(listing.addressLabel),
                    onOpenMap = onOpenMap,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Column(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(UthDimens.Spacing.Lg),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xs),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Place,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(UthDimens.Size.Icon),
                    )
                    Text(
                        text = formatHousingAddress(listing.addressLabel),
                        style = MaterialTheme.typography.bodySmall,
                        color = UthTheme.extendedColors.textSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                    )
                }
            }
            UthPrimaryButton(
                // Đích chỉ đường là phòng trọ đang xem (tọa độ/địa chỉ của tin), không phải cơ sở.
                text = stringResource(R.string.housing_detail_directions),
                onClick = onOpenMap,
                leadingIcon = Icons.Filled.Place,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(UthDimens.Spacing.Sm),
            )
        }
    }
}

@Suppress("ClickableViewAccessibility")
@Composable
private fun EmbeddedListingMiniMap(
    latitude: Double,
    longitude: Double,
    addressLabel: String,
    onOpenMap: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    var mapView by remember { mutableStateOf<MapView?>(null) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> mapView?.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView?.onPause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Box(modifier = modifier) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                MapView(ctx).apply {
                    setTileSource(TileSourceFactory.MAPNIK)
                    setMultiTouchControls(false)
                    zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
                    setOnTouchListener { _, _ -> true }
                    controller.setZoom(DETAIL_MAP_ZOOM)
                    controller.setCenter(GeoPoint(latitude, longitude))
                    mapView = this
                }
            },
            update = { view ->
                view.controller.setCenter(GeoPoint(latitude, longitude))
            },
            onRelease = { view ->
                if (mapView === view) mapView = null
                view.onDetach()
            },
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clickable(onClick = onOpenMap),
        )
        if (addressLabel.isNotBlank()) {
            Surface(
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.surface.copy(alpha = GALLERY_COUNTER_ALPHA),
                shadowElevation = UthDimens.Elevation.Card,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(UthDimens.Spacing.Sm),
            ) {
                Text(
                    text = addressLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(
                        horizontal = UthDimens.Spacing.Sm,
                        vertical = UthDimens.Spacing.Xxs,
                    ),
                )
            }
        }
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            shadowElevation = UthDimens.Elevation.Card,
            modifier = Modifier
                .align(Alignment.Center)
                .size(UthDimens.Size.Avatar),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Filled.Place,
                    contentDescription = null,
                    modifier = Modifier.size(UthDimens.Size.Icon),
                )
            }
        }
    }
}

/** Thanh liên hệ cố định: Gọi điện (tonal pill) + Nhắn Zalo (primary pill) và cam kết an toàn. */
@Composable
private fun DetailBottomBar(
    listing: HousingListing,
    onCall: () -> Unit,
    onZalo: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val callEnabled = listing.contactPhone.isNotBlank()
    Surface(
        modifier = modifier.fillMaxWidth(),
        shadowElevation = UthDimens.Elevation.BottomBar,
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = UthDimens.Spacing.Lg, vertical = UthDimens.Spacing.Sm),
            verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Md),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilledTonalButton(
                    onClick = onCall,
                    enabled = callEnabled,
                    shape = CircleShape,
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = UthTheme.extendedColors.surfaceSubtle,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        disabledContainerColor = UthTheme.extendedColors.surfaceSubtle.copy(
                            alpha = DISABLED_CONTENT_ALPHA,
                        ),
                        disabledContentColor = MaterialTheme.colorScheme.onSurface.copy(
                            alpha = DISABLED_CONTENT_ALPHA,
                        ),
                    ),
                    contentPadding = PaddingValues(horizontal = UthDimens.Spacing.Md),
                    modifier = Modifier
                        .weight(1f)
                        .height(UthDimens.Size.ButtonHeight),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Phone,
                        contentDescription = null,
                        tint = if (callEnabled) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurface.copy(alpha = DISABLED_CONTENT_ALPHA)
                        },
                        modifier = Modifier.size(UthDimens.Size.IconInline),
                    )
                    Spacer(modifier = Modifier.width(UthDimens.Spacing.Sm))
                    Text(
                        text = stringResource(R.string.housing_detail_call_now),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                // Chủ tin tắt Zalo thì ẩn hẳn nút — không fallback SĐT trái ý chủ tin.
                if (listing.contactZaloEnabled) {
                    Button(
                        onClick = onZalo,
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                        contentPadding = PaddingValues(horizontal = UthDimens.Spacing.Md),
                        modifier = Modifier
                            .weight(1f)
                            .height(UthDimens.Size.ButtonHeight),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = null,
                            modifier = Modifier.size(UthDimens.Size.IconInline),
                        )
                        Spacer(modifier = Modifier.width(UthDimens.Spacing.Sm))
                        Text(
                            text = stringResource(R.string.housing_detail_message_zalo),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xs),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_verified_shield),
                    contentDescription = null,
                    tint = UthTheme.extendedColors.success,
                    modifier = Modifier.size(UthDimens.Size.IconBadge),
                )
                Text(
                    text = stringResource(R.string.housing_detail_privacy_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

/**
 * Skeleton trạng thái tải (mục 4.2 Design-system): gallery + khối thông tin chính + khối chủ tin
 * đúng cấu trúc nội dung thật để layout không nhảy khi dữ liệu về, cộng shimmer
 * `Motion.ShimmerMillis`; hệ thống tắt animation thì skeleton đứng yên.
 */
@Composable
private fun HousingDetailSkeleton(modifier: Modifier = Modifier) {
    val loadingLabel = stringResource(R.string.housing_loading)
    val shimmerProgress = rememberUthSkeletonProgress()
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(UthDimens.Spacing.Lg)
            .progressSemantics()
            .semantics { contentDescription = loadingLabel },
        verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Md),
    ) {
        UthSkeletonBlock(
            progress = shimmerProgress,
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(UthDimens.Layout.HousingGalleryAspectRatio),
        )
        DetailPrimaryInfoSkeleton(progress = shimmerProgress)
        DetailHostSkeleton(progress = shimmerProgress)
    }
}

/** Khối giữ chỗ cho [PrimaryInfoCard]: tiêu đề, hàng giá/cọc, địa chỉ và hộp khoảng cách. */
@Composable
private fun DetailPrimaryInfoSkeleton(progress: State<Float>?, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = UthDimens.Spacing.Md),
    ) {
        UthSkeletonBlock(
            progress = progress,
            modifier = Modifier
                .fillMaxWidth(UthDimens.Layout.HousingSkeletonTitleFraction)
                .height(UthDimens.Size.Icon),
        )
        Spacer(modifier = Modifier.height(UthDimens.Spacing.Sm))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Bottom,
        ) {
            UthSkeletonBlock(
                progress = progress,
                modifier = Modifier
                    .weight(1f)
                    .height(UthDimens.Size.Icon),
            )
            Spacer(modifier = Modifier.width(UthDimens.Spacing.Md))
            UthSkeletonBlock(
                progress = progress,
                modifier = Modifier
                    .fillMaxWidth(UthDimens.Layout.HousingSkeletonBadgeFraction)
                    .height(UthDimens.Size.IconInline),
            )
        }
        Spacer(modifier = Modifier.height(UthDimens.Spacing.Sm))
        UthSkeletonBlock(
            progress = progress,
            modifier = Modifier
                .fillMaxWidth()
                .height(UthDimens.Size.Stroke),
        )
        Spacer(modifier = Modifier.height(UthDimens.Spacing.Sm))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
        ) {
            UthSkeletonBlock(progress = progress, modifier = Modifier.size(UthDimens.Size.IconInline))
            UthSkeletonBlock(
                progress = progress,
                modifier = Modifier
                    .weight(1f)
                    .height(UthDimens.Size.IconInline),
            )
        }
        Spacer(modifier = Modifier.height(UthDimens.Spacing.Sm))
        UthSkeletonBlock(
            progress = progress,
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier
                .fillMaxWidth()
                .height(UthDimens.Layout.HousingSkeletonInsetBoxHeight),
        )
    }
}

/** Khối giữ chỗ cho [HostCard]: nhãn, avatar lớn và tên/MSSV chủ tin. */
@Composable
private fun DetailHostSkeleton(progress: State<Float>?, modifier: Modifier = Modifier) {
    UthCard(modifier = modifier.fillMaxWidth()) {
        UthSkeletonBlock(
            progress = progress,
            modifier = Modifier
                .fillMaxWidth(UthDimens.Layout.HousingSkeletonBadgeFraction)
                .height(UthDimens.Size.IconInline),
        )
        Spacer(modifier = Modifier.height(UthDimens.Spacing.Md))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Md),
        ) {
            UthSkeletonBlock(
                progress = progress,
                shape = CircleShape,
                modifier = Modifier.size(UthDimens.Size.AvatarLarge),
            )
            Column(modifier = Modifier.weight(1f)) {
                UthSkeletonBlock(
                    progress = progress,
                    modifier = Modifier
                        .fillMaxWidth(UthDimens.Layout.HousingSkeletonTitleFraction)
                        .height(UthDimens.Size.Icon),
                )
                Spacer(modifier = Modifier.height(UthDimens.Spacing.Xxs))
                UthSkeletonBlock(
                    progress = progress,
                    modifier = Modifier
                        .fillMaxWidth(UthDimens.Layout.HousingSkeletonBodyFraction)
                        .height(UthDimens.Size.IconInline),
                )
            }
        }
    }
}

/**
 * Khối giữ chỗ có shimmer (mục 4.2): nền `surfaceSubtle` cộng dải sáng `surface` chạy ngang,
 * cả hai vẽ trong [drawBehind] để nền không che dải sáng. [progress] null khi hệ thống
 * tắt chuyển động — chỉ vẽ nền tĩnh.
 */
@StringRes
private fun UthCampus.labelRes(): Int = when (this) {
    UthCampus.CS1_QUANG_TRUNG -> R.string.housing_campus_cs1
    UthCampus.CS2_THU_DUC -> R.string.housing_campus_cs2
    UthCampus.CS3_TO_KY -> R.string.housing_campus_cs3
}

@StringRes
private fun RoomAmenity.labelRes(): Int = when (this) {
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

@DrawableRes
private fun RoomAmenity.iconRes(): Int = when (this) {
    RoomAmenity.MEZZANINE -> R.drawable.ic_amenity_mezzanine
    RoomAmenity.AIR_CONDITIONER -> R.drawable.ic_amenity_ac
    RoomAmenity.MACHINE_WASH -> R.drawable.ic_amenity_washing
    RoomAmenity.FREE_HOURS -> R.drawable.ic_amenity_free_hours
    RoomAmenity.GOVERNMENT_UTILITY_RATES -> R.drawable.ic_amenity_bolt
    RoomAmenity.SECURED_PARKING -> R.drawable.ic_amenity_parking
    RoomAmenity.COOKING -> R.drawable.ic_amenity_cooking
    RoomAmenity.HIGH_SPEED_WIFI -> R.drawable.ic_amenity_wifi
    RoomAmenity.HOT_WATER -> R.drawable.ic_amenity_hot_water
    RoomAmenity.BALCONY -> R.drawable.ic_amenity_balcony
    RoomAmenity.KEY_CARD -> R.drawable.ic_amenity_key_card
}

private const val METERS_PER_KM = 1000
private const val DISABLED_CONTENT_ALPHA = 0.38f
private const val PROXIMITY_CONTAINER_ALPHA = 0.06f
private const val PROXIMITY_ICON_BG_ALPHA = 0.12f
private const val DIVIDER_ALPHA = 0.5f
private const val GALLERY_COUNTER_ALPHA = 0.85f
private const val MAP_CONTAINER_ALPHA = 0.5f
private const val DETAIL_MAP_ZOOM = 16.0

@Composable
private fun distanceText(meters: Int): String = if (meters < METERS_PER_KM) {
    stringResource(R.string.housing_distance_m, meters)
} else {
    stringResource(R.string.housing_distance_km, meters / METERS_PER_KM.toFloat())
}

/** Chữ cái đầu của từ đầu và từ cuối tên chủ tin (vd. "Trần Minh Thư" → "TT"). */
private fun initialsOf(name: String): String {
    val parts = name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    return when {
        parts.isEmpty() -> "?"
        parts.size == 1 -> parts.first().take(2).uppercase()
        else -> (parts.first().take(1) + parts.last().take(1)).uppercase()
    }
}

/** Tiền luôn nhóm chữ số kiểu Việt Nam (`1.500.000đ` theo docs/Design-system.md), không theo locale máy. */
private fun formatVnd(amount: Int): String {
    val formatter = NumberFormat.getIntegerInstance(Locale.forLanguageTag("vi-VN"))
    return formatter.format(amount)
}

private val PreviewListing = HousingListing(
    id = "HS-001",
    type = HousingListingType.ROOM_FOR_RENT,
    campus = UthCampus.CS1_QUANG_TRUNG,
    title = "Phòng 20m² mặt tiền Võ Oanh, ở được ngay",
    description = "Phòng riêng trong nhà nguyên căn, cửa sổ hướng đông, gần cổng sau cơ sở 1 đi bộ 5 phút. " +
        "Khu sinh viên an ninh, yên tĩnh, hàng quán ăn uống sát bên cạnh.",
    hostName = "Trần Minh Thư",
    hostStudentId = "2251010042",
    contactPhone = "0908123456",
    contactZaloUrl = "https://zalo.me/0908123456",
    images = listOf("mock1", "mock2", "mock3"),
    monthlyRentVnd = 2_800_000,
    depositVnd = 2_000_000,
    utilitiesIncluded = false,
    availableSlots = 2,
    genderPreference = GenderPreference.ANY,
    scheduleNote = "Nhà giờ giấc tự do, có khóa thẻ ra vào ban đêm.",
    amenities = listOf(
        RoomAmenity.MACHINE_WASH,
        RoomAmenity.AIR_CONDITIONER,
        RoomAmenity.MEZZANINE,
        RoomAmenity.FREE_HOURS,
    ),
    addressLabel = "138 Võ Oanh, Bình Thạnh",
    latitude = 10.8025,
    longitude = 106.7150,
    distanceToCampusM = 320,
)

@Composable
private fun DetailStatePreview(state: HousingDetailUiState, darkTheme: Boolean = false) = UthPreview(darkTheme = darkTheme) {
    HousingDetailScreen(uiState = state, onAction = {}, onNavigateBack = {})
}

@Preview(name = "detail content light", showBackground = true)
@Composable
private fun DetailContentLightPreview() = DetailStatePreview(
    HousingDetailUiState(isLoading = false, listing = PreviewListing),
)

@Preview(name = "detail content dark", showBackground = true)
@Composable
private fun DetailContentDarkPreview() = DetailStatePreview(
    HousingDetailUiState(isLoading = false, listing = PreviewListing),
    darkTheme = true,
)
