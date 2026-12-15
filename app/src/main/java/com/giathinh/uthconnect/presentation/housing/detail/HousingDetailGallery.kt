package com.giathinh.uthconnect.presentation.housing.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.component.UthCard
import com.giathinh.uthconnect.core.designsystem.component.uthTonalButtonColors
import com.giathinh.uthconnect.core.designsystem.theme.UthDimens
import com.giathinh.uthconnect.core.designsystem.theme.UthTheme
import com.giathinh.uthconnect.domain.model.GenderPreference
import com.giathinh.uthconnect.domain.model.HousingListing
import com.giathinh.uthconnect.domain.model.HousingListingStatus

/**
 * Khối quản lý chỉ hiện với chủ tin: đánh dấu hết phòng để nhả suất đăng (backend
 * giới hạn 2 tin mở) và xóa tin vĩnh viễn. Trước đây action MarkFulfilled đã có
 * nhưng không nút nào gọi — chủ tin kẹt ở trần 2 tin không lối thoát.
 */
@Composable
internal fun OwnerActionsCard(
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
                colors = uthTonalButtonColors(),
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
internal fun DetailGallery(listing: HousingListing, modifier: Modifier = Modifier) {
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
internal fun GalleryLightboxDialog(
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
internal fun GalleryPage(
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
