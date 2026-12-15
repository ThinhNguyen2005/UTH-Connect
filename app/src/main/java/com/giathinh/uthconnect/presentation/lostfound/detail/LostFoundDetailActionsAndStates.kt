package com.giathinh.uthconnect.presentation.lostfound.detail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.progressSemantics
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.component.UthCard
import com.giathinh.uthconnect.core.designsystem.component.UthSkeletonBlock
import com.giathinh.uthconnect.core.designsystem.component.rememberUthSkeletonProgress
import com.giathinh.uthconnect.core.designsystem.component.uthTonalButtonColors
import com.giathinh.uthconnect.core.designsystem.theme.UthDimens
import com.giathinh.uthconnect.core.designsystem.theme.UthTheme
import com.giathinh.uthconnect.domain.model.LostFoundListing
import com.giathinh.uthconnect.presentation.lostfound.resolveToggleActionLabelRes

@Composable
internal fun LostFoundOwnerActionsCard(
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
            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onErrorContainer),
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
internal fun LostFoundDetailBottomBar(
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
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun LostFoundDetailSkeleton(modifier: Modifier = Modifier) {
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
