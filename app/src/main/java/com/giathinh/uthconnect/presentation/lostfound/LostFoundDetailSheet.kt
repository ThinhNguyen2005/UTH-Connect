@file:Suppress("TooManyFunctions") // Detail sheet composables + multi-state @Preview functions

package com.giathinh.uthconnect.presentation.lostfound

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import coil3.compose.SubcomposeAsyncImage
import com.giathinh.uthconnect.BuildConfig
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.component.BadgeTone
import com.giathinh.uthconnect.core.designsystem.component.UthPrimaryButton
import com.giathinh.uthconnect.core.designsystem.component.UthStatusBadge
import com.giathinh.uthconnect.core.designsystem.component.uthTonalButtonColors
import com.giathinh.uthconnect.core.designsystem.theme.UthDimens
import com.giathinh.uthconnect.core.designsystem.theme.UthPreview
import com.giathinh.uthconnect.core.designsystem.theme.UthTheme
import com.giathinh.uthconnect.domain.model.ItemCategory
import com.giathinh.uthconnect.domain.model.ListingKind
import com.giathinh.uthconnect.domain.model.LostFoundListing
import kotlinx.coroutines.launch
import java.net.URL

@StringRes
internal fun ItemCategory.labelRes(): Int = when (this) {
    ItemCategory.ALL -> R.string.lostfound_filter_all
    ItemCategory.STUDENT_CARD -> R.string.lostfound_filter_student_card
    ItemCategory.ELECTRONICS -> R.string.lostfound_filter_electronics
    ItemCategory.WALLET_PAPERS -> R.string.lostfound_filter_wallet_papers
    ItemCategory.PERSONAL_ITEMS -> R.string.lostfound_filter_personal_items
    ItemCategory.OTHER -> R.string.lostfound_filter_other
}

@Immutable
internal data class ListingBadgeSpec(
    @StringRes val labelRes: Int,
    @StringRes val resolvedLabelRes: Int,
    val tone: BadgeTone,
    val icon: ImageVector,
)

internal fun ListingKind.statusBadgeSpec(): ListingBadgeSpec = when (this) {
    ListingKind.LOST -> ListingBadgeSpec(
        labelRes = R.string.lostfound_badge_lost,
        resolvedLabelRes = R.string.lostfound_status_resolved_lost,
        tone = BadgeTone.Danger,
        icon = Icons.Filled.Warning,
    )

    ListingKind.FOUND -> ListingBadgeSpec(
        labelRes = R.string.lostfound_badge_found,
        resolvedLabelRes = R.string.lostfound_status_resolved_found,
        tone = BadgeTone.Info,
        icon = Icons.Filled.Info,
    )
}

internal fun String?.isTrustedLostFoundImageUrl(): Boolean {
    if (this.isNullOrBlank()) return false
    val supabasePrefix = "${BuildConfig.SUPABASE_URL}/storage/v1/object/public/lost-found/"
    return startsWith(supabasePrefix) || runCatching { URL(this) }.getOrNull()?.let {
        it.protocol == "https" && it.host == "images.unsplash.com"
    } == true
}

@Composable
internal fun LostFoundListingImage(
    imageUrl: String,
    contentDescription: String,
    modifier: Modifier = Modifier,
) {
    val extendedColors = UthTheme.extendedColors
    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(UthDimens.Layout.CoverAspectRatio)
            .clip(MaterialTheme.shapes.medium)
            .background(extendedColors.surfaceSubtle),
    ) {
        SubcomposeAsyncImage(
            model = imageUrl,
            contentDescription = contentDescription,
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
                val errorContentColor = if (extendedColors.isLight) {
                    extendedColors.textSecondary
                } else {
                    MaterialTheme.colorScheme.onSurface
                }
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(UthDimens.Spacing.Md),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.Warning,
                        contentDescription = null,
                        tint = errorContentColor,
                        modifier = Modifier.size(UthDimens.Size.Icon),
                    )
                    Spacer(modifier = Modifier.height(UthDimens.Spacing.Xs))
                    Text(
                        text = stringResource(R.string.lostfound_image_load_error),
                        style = MaterialTheme.typography.labelSmall,
                        color = errorContentColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LostFoundDetailBottomSheet(
    listing: LostFoundListing,
    isOwner: Boolean,
    isDeleting: Boolean,
    onDismiss: () -> Unit,
    onCallClick: (String) -> Unit,
    onCopyPhone: (String) -> Unit,
    onToggleResolve: () -> Unit,
    onEditClick: () -> Unit,
    onDeleteClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val sheetSnackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    val phoneCopiedText = stringResource(R.string.lostfound_phone_copied)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = MaterialTheme.shapes.large,
        modifier = modifier,
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            LostFoundDetailSheetContent(
                listing = listing,
                isOwner = isOwner,
                isDeleting = isDeleting,
                onDismiss = onDismiss,
                onCallClick = onCallClick,
                onCopyPhone = { phone ->
                    onCopyPhone(phone)
                    coroutineScope.launch {
                        sheetSnackbarHostState.showSnackbar(phoneCopiedText)
                    }
                },
                onToggleResolve = onToggleResolve,
                onEditClick = onEditClick,
                onDeleteClick = onDeleteClick,
            )
            SnackbarHost(
                hostState = sheetSnackbarHostState,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding(),
            )
        }
    }
}

@Composable
internal fun LostFoundDetailSheetContent(
    listing: LostFoundListing,
    isOwner: Boolean,
    isDeleting: Boolean,
    onDismiss: () -> Unit,
    onCallClick: (String) -> Unit,
    onCopyPhone: (String) -> Unit,
    onToggleResolve: () -> Unit,
    onEditClick: () -> Unit,
    onDeleteClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val showContact = shouldShowContactAction(isOwner, listing.isResolved, listing.contactPhone)
    val hasDetailActions = isOwner || showContact

    Column(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = UthDimens.Spacing.Xl)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Md),
    ) {
        DetailSheetHeader(listing = listing, onDismiss = onDismiss)

        if (listing.imageUrl.isTrustedLostFoundImageUrl()) {
            LostFoundListingImage(
                imageUrl = listing.imageUrl.orEmpty(),
                contentDescription = listing.title,
            )
        }

        if (listing.description.isNotBlank()) {
            SelectionContainer {
                Text(
                    text = listing.description,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }

        HorizontalDivider(
            color = MaterialTheme.colorScheme.outlineVariant,
            thickness = UthDimens.Size.Stroke,
        )

        DetailMetadataSection(
            listing = listing,
            onCopyPhone = onCopyPhone,
        )

        if (hasDetailActions) {
            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant,
                thickness = UthDimens.Size.Stroke,
            )

            DetailActionSection(
                listing = listing,
                isOwner = isOwner,
                isDeleting = isDeleting,
                showContact = showContact,
                onCallClick = onCallClick,
                onToggleResolve = onToggleResolve,
                onEditClick = onEditClick,
                onDeleteClick = onDeleteClick,
            )
        }

        Spacer(modifier = Modifier.height(UthDimens.Spacing.Lg))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DetailSheetHeader(
    listing: LostFoundListing,
    onDismiss: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.lostfound_detail_title),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .weight(1f)
                    .semantics { heading() },
            )
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.size(UthDimens.Size.MinTouchTarget),
            ) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = stringResource(R.string.lostfound_btn_close),
                )
            }
        }

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
            verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xs),
            itemVerticalAlignment = Alignment.CenterVertically,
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
            Text(
                text = listing.date,
                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                softWrap = false,
            )
        }

        Text(
            text = listing.title,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DetailMetadataSection(
    listing: LostFoundListing,
    onCopyPhone: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm)) {
        if (listing.category != ItemCategory.ALL) {
            UthStatusBadge(
                text = stringResource(listing.category.labelRes()),
                tone = BadgeTone.Neutral,
                icon = null,
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.semantics(mergeDescendants = true) {},
        ) {
            Icon(
                imageVector = Icons.Filled.LocationOn,
                contentDescription = null,
                modifier = Modifier.size(UthDimens.Size.IconInline),
                tint = MaterialTheme.colorScheme.primary,
            )
            Spacer(modifier = Modifier.width(UthDimens.Spacing.Xs))
            Text(
                text = listing.location,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.semantics(mergeDescendants = true) {},
        ) {
            Icon(
                imageVector = Icons.Filled.Person,
                contentDescription = null,
                modifier = Modifier.size(UthDimens.Size.IconInline),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.width(UthDimens.Spacing.Xs))
            Text(
                text = stringResource(
                    R.string.lostfound_poster_prefix,
                    listing.contactName.ifBlank { stringResource(R.string.lostfound_contact_unnamed) },
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        if (listing.contactPhone.isNotBlank()) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xs),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                SelectionContainer {
                    Text(
                        text = listing.contactPhone,
                        style = MaterialTheme.typography.bodyLarge.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                TextButton(
                    onClick = { onCopyPhone(listing.contactPhone) },
                    modifier = Modifier.heightIn(min = UthDimens.Size.MinTouchTarget),
                ) {
                    Text(
                        text = stringResource(R.string.lostfound_copy_phone),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun DetailActionSection(
    listing: LostFoundListing,
    isOwner: Boolean,
    isDeleting: Boolean,
    showContact: Boolean,
    onCallClick: (String) -> Unit,
    onToggleResolve: () -> Unit,
    onEditClick: () -> Unit,
    onDeleteClick: () -> Unit,
) {
    val isLargeText = LocalDensity.current.fontScale >= UthDimens.Layout.LargeTextScale
    val actionPadding = PaddingValues(
        horizontal = UthDimens.Spacing.Md,
        vertical = UthDimens.Spacing.Sm,
    )

    Column(verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm)) {
        if (showContact) {
            UthPrimaryButton(
                text = stringResource(R.string.lostfound_call_contact),
                onClick = { onCallClick(listing.contactPhone) },
                leadingIcon = Icons.Filled.Call,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        if (isOwner) {
            FilledTonalButton(
                onClick = onToggleResolve,
                enabled = !isDeleting,
                shape = MaterialTheme.shapes.small,
                colors = uthTonalButtonColors(),
                contentPadding = actionPadding,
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

            if (isLargeText) {
                OwnerSecondaryActionsColumn(
                    isDeleting = isDeleting,
                    actionPadding = actionPadding,
                    onEditClick = onEditClick,
                    onDeleteClick = onDeleteClick,
                )
            } else {
                OwnerSecondaryActionsRow(
                    isDeleting = isDeleting,
                    actionPadding = actionPadding,
                    onEditClick = onEditClick,
                    onDeleteClick = onDeleteClick,
                )
            }
        }
    }
}

@Composable
private fun OwnerSecondaryActionsRow(
    isDeleting: Boolean,
    actionPadding: PaddingValues,
    onEditClick: () -> Unit,
    onDeleteClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
    ) {
        OwnerEditButton(
            isDeleting = isDeleting,
            actionPadding = actionPadding,
            onClick = onEditClick,
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
        )
        OwnerDeleteButton(
            isDeleting = isDeleting,
            actionPadding = actionPadding,
            onClick = onDeleteClick,
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
        )
    }
}

@Composable
private fun OwnerSecondaryActionsColumn(
    isDeleting: Boolean,
    actionPadding: PaddingValues,
    onEditClick: () -> Unit,
    onDeleteClick: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
    ) {
        OwnerEditButton(
            isDeleting = isDeleting,
            actionPadding = actionPadding,
            onClick = onEditClick,
            modifier = Modifier.fillMaxWidth(),
        )
        OwnerDeleteButton(
            isDeleting = isDeleting,
            actionPadding = actionPadding,
            onClick = onDeleteClick,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun OwnerEditButton(
    isDeleting: Boolean,
    actionPadding: PaddingValues,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    OutlinedButton(
        onClick = onClick,
        enabled = !isDeleting,
        shape = MaterialTheme.shapes.small,
        contentPadding = actionPadding,
        modifier = modifier.heightIn(min = UthDimens.Size.ButtonHeight),
    ) {
        Icon(
            imageVector = Icons.Filled.Edit,
            contentDescription = null,
            modifier = Modifier.size(UthDimens.Size.IconInline),
        )
        Spacer(modifier = Modifier.width(UthDimens.Spacing.Xs))
        Text(
            text = stringResource(R.string.lostfound_action_edit),
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun OwnerDeleteButton(
    isDeleting: Boolean,
    actionPadding: PaddingValues,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    TextButton(
        onClick = onClick,
        enabled = !isDeleting,
        shape = MaterialTheme.shapes.small,
        contentPadding = actionPadding,
        colors = ButtonDefaults.textButtonColors(
            contentColor = MaterialTheme.colorScheme.error,
        ),
        modifier = modifier.heightIn(min = UthDimens.Size.ButtonHeight),
    ) {
        Icon(
            imageVector = Icons.Filled.Delete,
            contentDescription = null,
            modifier = Modifier.size(UthDimens.Size.IconInline),
        )
        Spacer(modifier = Modifier.width(UthDimens.Spacing.Xs))
        Text(
            text = stringResource(R.string.lostfound_action_delete),
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun DeleteLostFoundDialog(
    listing: LostFoundListing,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = modifier,
        title = {
            Text(
                text = stringResource(R.string.lostfound_delete_dialog_title),
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xs)) {
                Text(
                    text = listing.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = stringResource(R.string.lostfound_delete_dialog_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                colors = ButtonDefaults.textButtonColors(
                    contentColor = MaterialTheme.colorScheme.error,
                ),
            ) {
                Text(stringResource(R.string.lostfound_action_delete))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.lostfound_btn_cancel))
            }
        },
    )
}

private val PreviewDetailListing = LostFoundListing(
    id = "detail-1",
    title = "Thẻ sinh viên UTH kèm thẻ gửi xe",
    description = "Rơi gần khu vực thư viện CS1 vào buổi sáng, có bọc nhựa trong suốt.",
    kind = ListingKind.LOST,
    category = ItemCategory.STUDENT_CARD,
    location = "Thư viện CS1",
    date = "28/11/2026",
    contactName = "Nguyễn Văn A",
    contactPhone = "0912345678",
    userId = "owner-1",
)

@Suppress("UnusedPrivateMember")
@Preview(name = "Detail Owner - Light", showBackground = true)
@Composable
private fun LostFoundDetailOwnerLightPreview() {
    UthPreview(darkTheme = false) {
        Surface {
            LostFoundDetailSheetContent(
                listing = PreviewDetailListing,
                isOwner = true,
                isDeleting = false,
                onDismiss = {},
                onCallClick = {},
                onCopyPhone = {},
                onToggleResolve = {},
                onEditClick = {},
                onDeleteClick = {},
            )
        }
    }
}

@Suppress("UnusedPrivateMember")
@Preview(name = "Detail Owner Resolved - Dark", showBackground = true)
@Composable
private fun LostFoundDetailOwnerResolvedDarkPreview() {
    UthPreview(darkTheme = true) {
        Surface {
            LostFoundDetailSheetContent(
                listing = PreviewDetailListing.copy(isResolved = true),
                isOwner = true,
                isDeleting = false,
                onDismiss = {},
                onCallClick = {},
                onCopyPhone = {},
                onToggleResolve = {},
                onEditClick = {},
                onDeleteClick = {},
            )
        }
    }
}

@Suppress("UnusedPrivateMember")
@Preview(name = "Detail Guest - Light", showBackground = true)
@Composable
private fun LostFoundDetailGuestLightPreview() {
    UthPreview(darkTheme = false) {
        Surface {
            LostFoundDetailSheetContent(
                listing = PreviewDetailListing,
                isOwner = false,
                isDeleting = false,
                onDismiss = {},
                onCallClick = {},
                onCopyPhone = {},
                onToggleResolve = {},
                onEditClick = {},
                onDeleteClick = {},
            )
        }
    }
}

@Suppress("UnusedPrivateMember")
@Preview(name = "Detail Owner - FontScale 200%", showBackground = true, fontScale = 2.0f)
@Composable
private fun LostFoundDetailLargeFontPreview() {
    UthPreview(darkTheme = false) {
        Surface {
            LostFoundDetailSheetContent(
                listing = PreviewDetailListing,
                isOwner = true,
                isDeleting = false,
                onDismiss = {},
                onCallClick = {},
                onCopyPhone = {},
                onToggleResolve = {},
                onEditClick = {},
                onDeleteClick = {},
            )
        }
    }
}
