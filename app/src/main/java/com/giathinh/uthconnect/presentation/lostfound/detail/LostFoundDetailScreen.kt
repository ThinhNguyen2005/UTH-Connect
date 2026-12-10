@file:Suppress("TooManyFunctions") // Detail screen composables + multi-state @Preview functions

package com.giathinh.uthconnect.presentation.lostfound.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.progressSemantics
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import coil3.compose.SubcomposeAsyncImage
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.component.BadgeTone
import com.giathinh.uthconnect.core.designsystem.component.UthBrandTopBar
import com.giathinh.uthconnect.core.designsystem.component.UthCard
import com.giathinh.uthconnect.core.designsystem.component.UthEmptyState
import com.giathinh.uthconnect.core.designsystem.component.UthSkeletonBlock
import com.giathinh.uthconnect.core.designsystem.component.UthStatusBadge
import com.giathinh.uthconnect.core.designsystem.component.rememberUthSkeletonProgress
import com.giathinh.uthconnect.core.designsystem.component.uthTonalButtonColors
import com.giathinh.uthconnect.core.designsystem.theme.UthDimens
import com.giathinh.uthconnect.core.designsystem.theme.UthPreview
import com.giathinh.uthconnect.core.designsystem.theme.UthTheme
import com.giathinh.uthconnect.core.designsystem.theme.tabular
import com.giathinh.uthconnect.domain.model.ItemCategory
import com.giathinh.uthconnect.domain.model.ListingKind
import com.giathinh.uthconnect.domain.model.LostFoundListing
import com.giathinh.uthconnect.presentation.lostfound.DeleteLostFoundDialog
import com.giathinh.uthconnect.presentation.lostfound.ReportItemBottomSheet
import com.giathinh.uthconnect.presentation.lostfound.isTrustedLostFoundImageUrl
import com.giathinh.uthconnect.presentation.lostfound.labelRes
import com.giathinh.uthconnect.presentation.lostfound.lostFoundInitialsOf
import com.giathinh.uthconnect.presentation.lostfound.resolveToggleActionLabelRes
import com.giathinh.uthconnect.presentation.lostfound.shouldShowContactAction
import com.giathinh.uthconnect.presentation.lostfound.statusBadgeSpec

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
    LaunchedEffect(uiState.userMessage) {
        if (uiState.userMessage != null && messageText != null) {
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
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = if (showContactBar) Modifier else Modifier.navigationBarsPadding(),
            )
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LostFoundDetailGallery(
    listing: LostFoundListing,
    modifier: Modifier = Modifier,
) {
    val hasTrustedImage = listing.imageUrl.isTrustedLostFoundImageUrl()
    var showLightbox by rememberSaveable { mutableStateOf(false) }
    val badgeSpec = listing.kind.statusBadgeSpec()

    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(UthDimens.Layout.HousingGalleryAspectRatio)
            .clip(MaterialTheme.shapes.medium)
            .background(
                Brush.linearGradient(
                    listOf(
                        MaterialTheme.colorScheme.primaryContainer,
                        UthTheme.extendedColors.surfaceSubtle,
                    ),
                ),
            )
            .then(
                if (hasTrustedImage) {
                    Modifier.clickable { showLightbox = true }
                } else {
                    Modifier
                },
            ),
    ) {
        if (hasTrustedImage) {
            SubcomposeAsyncImage(
                model = listing.imageUrl,
                contentDescription = listing.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
                loading = {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(UthDimens.Size.ProgressInline),
                            strokeWidth = UthDimens.Size.ProgressInlineStroke,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                },
                error = {
                    LostFoundGalleryEmptyState(
                        label = stringResource(R.string.lostfound_image_load_error),
                    )
                },
            )
        } else {
            LostFoundGalleryEmptyState(
                label = stringResource(R.string.lostfound_detail_no_image),
            )
        }

        FlowRow(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(UthDimens.Spacing.Md),
            horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xs),
            verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xs),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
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
        }
    }

    if (showLightbox && hasTrustedImage) {
        LostFoundImageLightboxDialog(
            imageUrl = listing.imageUrl.orEmpty(),
            title = listing.title,
            onDismiss = { showLightbox = false },
        )
    }
}

@Composable
private fun LostFoundGalleryEmptyState(
    label: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(UthDimens.Spacing.Lg),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_utilities_lost_found),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(UthDimens.Size.AvatarLarge),
        )
        Spacer(modifier = Modifier.height(UthDimens.Spacing.Sm))
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun LostFoundImageLightboxDialog(
    imageUrl: String,
    title: String,
    onDismiss: () -> Unit,
) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var containerSize by remember { mutableStateOf(IntSize.Zero) }
    var imageIntrinsicSize by remember { mutableStateOf(Size.Unspecified) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.scrim)
                .onSizeChanged { newSize ->
                    containerSize = newSize
                    offset = clampLightboxOffset(
                        offset = offset,
                        scale = scale,
                        containerSize = newSize,
                        intrinsicSize = imageIntrinsicSize,
                    )
                }
                .pointerInput(Unit) {
                    detectTapGestures(
                        onDoubleTap = {
                            if (scale > 1f) {
                                scale = 1f
                                offset = Offset.Zero
                            } else {
                                scale = 2.5f
                            }
                        },
                    )
                }
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        val newScale = (scale * zoom).coerceIn(1f, 4f)
                        scale = newScale
                        offset = clampLightboxOffset(
                            offset = offset + pan,
                            scale = newScale,
                            containerSize = containerSize,
                            intrinsicSize = imageIntrinsicSize,
                        )
                    }
                },
        ) {
            AsyncImage(
                model = imageUrl,
                contentDescription = title,
                contentScale = ContentScale.Fit,
                onSuccess = { state ->
                    val intrinsic = state.painter.intrinsicSize
                    imageIntrinsicSize = intrinsic
                    offset = clampLightboxOffset(
                        offset = offset,
                        scale = scale,
                        containerSize = containerSize,
                        intrinsicSize = intrinsic,
                    )
                },
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer(
                        scaleX = scale,
                        scaleY = scale,
                        translationX = offset.x,
                        translationY = offset.y,
                    ),
            )
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.inverseSurface.copy(alpha = UthDimens.Opacity.ScannerPanel),
                contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(UthDimens.Spacing.Lg)
                    .size(UthDimens.Size.MinTouchTarget),
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = stringResource(R.string.lostfound_detail_close_photo),
                    )
                }
            }
        }
    }
}

private fun clampLightboxOffset(
    offset: Offset,
    scale: Float,
    containerSize: IntSize,
    intrinsicSize: Size,
): Offset {
    if (scale <= 1f) return Offset.Zero
    val (fittedWidth, fittedHeight) = fittedLightboxImageSize(
        containerSize = containerSize,
        intrinsicSize = intrinsicSize,
    )
    val maxX = ((fittedWidth * scale - containerSize.width) / 2f).coerceAtLeast(0f)
    val maxY = ((fittedHeight * scale - containerSize.height) / 2f).coerceAtLeast(0f)
    return Offset(
        x = offset.x.coerceIn(-maxX, maxX),
        y = offset.y.coerceIn(-maxY, maxY),
    )
}

private fun fittedLightboxImageSize(
    containerSize: IntSize,
    intrinsicSize: Size,
): Pair<Float, Float> {
    val hasValidIntrinsic = intrinsicSize.isSpecified &&
        intrinsicSize.width > 0f &&
        intrinsicSize.height > 0f
    val hasValidContainer = containerSize.width > 0 && containerSize.height > 0
    if (!hasValidIntrinsic || !hasValidContainer) {
        return containerSize.width.toFloat() to containerSize.height.toFloat()
    }
    val fitScale = minOf(
        containerSize.width / intrinsicSize.width,
        containerSize.height / intrinsicSize.height,
    )
    return (intrinsicSize.width * fitScale) to (intrinsicSize.height * fitScale)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LostFoundPrimaryInfoSection(
    listing: LostFoundListing,
    onCopyLocation: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = UthDimens.Spacing.Lg, vertical = UthDimens.Spacing.Md),
    ) {
        Text(
            text = listing.title,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.semantics { heading() },
        )

        Spacer(modifier = Modifier.height(UthDimens.Spacing.Sm))

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
            verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xs),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            if (listing.category != ItemCategory.ALL) {
                UthStatusBadge(
                    text = stringResource(listing.category.labelRes()),
                    tone = BadgeTone.Neutral,
                    icon = null,
                )
            }
            if (listing.date.isNotBlank()) {
                Text(
                    text = stringResource(R.string.lostfound_detail_posted_date, listing.date),
                    style = MaterialTheme.typography.labelMedium.tabular(),
                    color = UthTheme.extendedColors.textSecondary,
                )
            }
        }

        if (listing.location.isNotBlank()) {
            Spacer(modifier = Modifier.height(UthDimens.Spacing.Sm))
            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = UthDimens.Opacity.SubtleDivider),
            )
            Spacer(modifier = Modifier.height(UthDimens.Spacing.Xs))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
            ) {
                Icon(
                    imageVector = Icons.Filled.LocationOn,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(UthDimens.Size.IconInline),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.lostfound_detail_location_heading),
                        style = MaterialTheme.typography.labelSmall,
                        color = UthTheme.extendedColors.textSecondary,
                    )
                    Text(
                        text = listing.location,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                TextButton(
                    onClick = onCopyLocation,
                    contentPadding = PaddingValues(horizontal = UthDimens.Spacing.Sm),
                    modifier = Modifier.defaultMinSize(minHeight = UthDimens.Size.MinTouchTarget),
                ) {
                    Text(
                        text = stringResource(R.string.lostfound_detail_copy_location),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}

@Composable
private fun LostFoundPosterCard(
    listing: LostFoundListing,
    showPhone: Boolean,
    onCopyPhone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val displayName = listing.contactName.ifBlank { stringResource(R.string.lostfound_contact_unnamed) }
    val hasVisiblePhone = showPhone && listing.contactPhone.isNotBlank()
    UthCard(modifier = modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.lostfound_detail_poster_title).uppercase(),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = UthTheme.extendedColors.textSecondary,
            modifier = Modifier.semantics { heading() },
        )
        Spacer(modifier = Modifier.height(UthDimens.Spacing.Md))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Md),
        ) {
            Box(modifier = Modifier.size(UthDimens.Size.AvatarLarge)) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = lostFoundInitialsOf(displayName),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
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
                    text = displayName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (hasVisiblePhone) {
                    Spacer(modifier = Modifier.height(UthDimens.Spacing.Xxs))
                    SelectionContainer {
                        Text(
                            text = listing.contactPhone,
                            style = MaterialTheme.typography.bodySmall.tabular(),
                            color = UthTheme.extendedColors.textSecondary,
                        )
                    }
                }
            }

            if (hasVisiblePhone) {
                IconButton(
                    onClick = onCopyPhone,
                    modifier = Modifier.size(UthDimens.Size.MinTouchTarget),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_ticket_copy),
                        contentDescription = stringResource(R.string.lostfound_copy_phone),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(UthDimens.Size.IconInline),
                    )
                }
            }
        }
    }
}

@Composable
private fun LostFoundDescriptionSection(
    description: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = UthDimens.Spacing.Lg, vertical = UthDimens.Spacing.Lg),
    ) {
        Text(
            text = stringResource(R.string.lostfound_detail_description_heading),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.semantics { heading() },
        )
        Spacer(modifier = Modifier.height(UthDimens.Spacing.Sm))
        SelectionContainer {
            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                lineHeight = MaterialTheme.typography.bodyMedium.lineHeight,
            )
        }
    }
}

@Composable
private fun LostFoundOwnerActionsCard(
    listing: LostFoundListing,
    isActionLoading: Boolean,
    onEditClick: () -> Unit,
    onToggleResolve: () -> Unit,
    onDeleteClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    UthCard(modifier = modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.lostfound_detail_manage_title).uppercase(),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = UthTheme.extendedColors.textSecondary,
            modifier = Modifier.semantics { heading() },
        )
        Spacer(modifier = Modifier.height(UthDimens.Spacing.Md))

        OutlinedButton(
            onClick = onEditClick,
            enabled = !isActionLoading,
            shape = MaterialTheme.shapes.small,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = UthDimens.Size.ButtonHeight),
        ) {
            Icon(
                imageVector = Icons.Filled.Edit,
                contentDescription = null,
                modifier = Modifier.size(UthDimens.Size.IconInline),
            )
            Spacer(modifier = Modifier.width(UthDimens.Spacing.Sm))
            Text(stringResource(R.string.lostfound_action_edit))
        }

        Spacer(modifier = Modifier.height(UthDimens.Spacing.Sm))

        FilledTonalButton(
            onClick = onToggleResolve,
            enabled = !isActionLoading,
            shape = MaterialTheme.shapes.small,
            colors = uthTonalButtonColors(),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = UthDimens.Size.ButtonHeight),
        ) {
            Icon(
                imageVector = if (listing.isResolved) Icons.Filled.Refresh else Icons.Filled.Check,
                contentDescription = null,
                modifier = Modifier.size(UthDimens.Size.IconInline),
            )
            Spacer(modifier = Modifier.width(UthDimens.Spacing.Sm))
            Text(
                text = stringResource(resolveToggleActionLabelRes(listing.kind, listing.isResolved)),
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Spacer(modifier = Modifier.height(UthDimens.Spacing.Sm))

        OutlinedButton(
            onClick = onDeleteClick,
            enabled = !isActionLoading,
            shape = MaterialTheme.shapes.small,
            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = UthDimens.Size.ButtonHeight),
        ) {
            Icon(
                imageVector = Icons.Filled.Delete,
                contentDescription = null,
                modifier = Modifier.size(UthDimens.Size.IconInline),
            )
            Spacer(modifier = Modifier.width(UthDimens.Spacing.Sm))
            Text(stringResource(R.string.lostfound_action_delete))
        }
    }
}

@Composable
private fun LostFoundDetailBottomBar(
    onCopyPhone: () -> Unit,
    onCall: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isLargeText = LocalDensity.current.fontScale >= UthDimens.Layout.LargeTextScale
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
            if (isLargeText) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
                ) {
                    LostFoundCopyPhoneButton(
                        onClick = onCopyPhone,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    LostFoundCallButton(
                        onClick = onCall,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Md),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    LostFoundCopyPhoneButton(
                        onClick = onCopyPhone,
                        modifier = Modifier.weight(1f),
                    )
                    LostFoundCallButton(
                        onClick = onCall,
                        modifier = Modifier.weight(1f),
                    )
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
                    text = stringResource(R.string.lostfound_detail_privacy_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun LostFoundCopyPhoneButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    FilledTonalButton(
        onClick = onClick,
        shape = MaterialTheme.shapes.small,
        colors = uthTonalButtonColors(),
        contentPadding = PaddingValues(
            horizontal = UthDimens.Spacing.Md,
            vertical = UthDimens.Spacing.Sm,
        ),
        modifier = modifier.heightIn(min = UthDimens.Size.ButtonHeight),
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_ticket_copy),
            contentDescription = null,
            modifier = Modifier.size(UthDimens.Size.IconInline),
        )
        Spacer(modifier = Modifier.width(UthDimens.Spacing.Sm))
        Text(
            text = stringResource(R.string.lostfound_copy_phone),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun LostFoundCallButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Button(
        onClick = onClick,
        shape = MaterialTheme.shapes.small,
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
        ),
        contentPadding = PaddingValues(
            horizontal = UthDimens.Spacing.Md,
            vertical = UthDimens.Spacing.Sm,
        ),
        modifier = modifier.heightIn(min = UthDimens.Size.ButtonHeight),
    ) {
        Icon(
            imageVector = Icons.Filled.Phone,
            contentDescription = null,
            modifier = Modifier.size(UthDimens.Size.IconInline),
        )
        Spacer(modifier = Modifier.width(UthDimens.Spacing.Sm))
        Text(
            text = stringResource(R.string.lostfound_call_contact),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun LostFoundDetailSkeleton(modifier: Modifier = Modifier) {
    val loadingLabel = stringResource(R.string.lostfound_loading)
    val shimmerProgress = rememberUthSkeletonProgress()
    Column(
        modifier = modifier
            .fillMaxSize()
            .navigationBarsPadding()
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
        DetailSkeletonInfoBlock(progress = shimmerProgress)
        DetailSkeletonPosterBlock(progress = shimmerProgress)
    }
}

@Composable
private fun DetailSkeletonInfoBlock(progress: State<Float>?) {
    Column(verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm)) {
        UthSkeletonBlock(
            progress = progress,
            modifier = Modifier
                .fillMaxWidth(UthDimens.Layout.HousingSkeletonTitleFraction)
                .height(UthDimens.Size.Icon),
        )
        UthSkeletonBlock(
            progress = progress,
            modifier = Modifier
                .fillMaxWidth(UthDimens.Layout.HousingSkeletonBadgeFraction)
                .height(UthDimens.Size.IconInline),
        )
        UthSkeletonBlock(
            progress = progress,
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier
                .fillMaxWidth()
                .height(UthDimens.Layout.HousingSkeletonInsetBoxHeight),
        )
    }
}

@Composable
private fun DetailSkeletonPosterBlock(progress: State<Float>?) {
    UthCard(modifier = Modifier.fillMaxWidth()) {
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
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xs),
            ) {
                UthSkeletonBlock(
                    progress = progress,
                    modifier = Modifier
                        .fillMaxWidth(UthDimens.Layout.HousingSkeletonTitleFraction)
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
}

private val PreviewDetailItem = LostFoundListing(
    id = "detail-1",
    title = "Thẻ sinh viên UTH kèm thẻ gửi xe",
    description = "Rơi gần khu vực thư viện CS1 vào buổi sáng, có bọc nhựa trong suốt và móc khóa màu xanh navy.",
    kind = ListingKind.LOST,
    category = ItemCategory.STUDENT_CARD,
    location = "Thư viện CS1 · Cơ sở Bình Thạnh",
    date = "10/12/2026",
    contactName = "Nguyễn Minh Thắng",
    contactPhone = "0912345678",
    userId = "owner-1",
)

@Suppress("UnusedPrivateMember")
@Preview(name = "Detail Guest - Light", showBackground = true)
@Composable
private fun LostFoundDetailGuestLightPreview() {
    UthPreview(darkTheme = false) {
        LostFoundDetailScreen(
            uiState = LostFoundDetailUiState(
                isLoading = false,
                listing = PreviewDetailItem,
                isOwner = false,
            ),
            onAction = {},
            onNavigateBack = {},
        )
    }
}

@Suppress("UnusedPrivateMember")
@Preview(name = "Detail Guest - Dark", showBackground = true)
@Composable
private fun LostFoundDetailGuestDarkPreview() {
    UthPreview(darkTheme = true) {
        LostFoundDetailScreen(
            uiState = LostFoundDetailUiState(
                isLoading = false,
                listing = PreviewDetailItem,
                isOwner = false,
            ),
            onAction = {},
            onNavigateBack = {},
        )
    }
}

@Suppress("UnusedPrivateMember")
@Preview(name = "Detail Owner - Light", showBackground = true)
@Composable
private fun LostFoundDetailOwnerLightPreview() {
    UthPreview(darkTheme = false) {
        LostFoundDetailScreen(
            uiState = LostFoundDetailUiState(
                isLoading = false,
                listing = PreviewDetailItem,
                isOwner = true,
            ),
            onAction = {},
            onNavigateBack = {},
        )
    }
}

@Suppress("UnusedPrivateMember")
@Preview(name = "Detail Loading", showBackground = true)
@Composable
private fun LostFoundDetailLoadingPreview() {
    UthPreview(darkTheme = false) {
        LostFoundDetailScreen(
            uiState = LostFoundDetailUiState(isLoading = true),
            onAction = {},
            onNavigateBack = {},
        )
    }
}

@Suppress("UnusedPrivateMember")
@Preview(name = "Detail NotFound - Light", showBackground = true)
@Composable
private fun LostFoundDetailNotFoundLightPreview() {
    UthPreview(darkTheme = false) {
        LostFoundDetailScreen(
            uiState = LostFoundDetailUiState(
                isLoading = false,
                failure = LostFoundDetailFailure.NotFound,
            ),
            onAction = {},
            onNavigateBack = {},
        )
    }
}

@Suppress("UnusedPrivateMember")
@Preview(name = "Detail Error - Dark", showBackground = true)
@Composable
private fun LostFoundDetailErrorDarkPreview() {
    UthPreview(darkTheme = true) {
        LostFoundDetailScreen(
            uiState = LostFoundDetailUiState(
                isLoading = false,
                failure = LostFoundDetailFailure.LoadFailed,
            ),
            onAction = {},
            onNavigateBack = {},
        )
    }
}

@Suppress("UnusedPrivateMember")
@Preview(name = "Detail FontScale 200%", showBackground = true, fontScale = 2.0f)
@Composable
private fun LostFoundDetailLargeFontPreview() {
    UthPreview(darkTheme = false) {
        LostFoundDetailScreen(
            uiState = LostFoundDetailUiState(
                isLoading = false,
                listing = PreviewDetailItem,
                isOwner = true,
            ),
            onAction = {},
            onNavigateBack = {},
        )
    }
}
