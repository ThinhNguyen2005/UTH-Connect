package com.giathinh.uthconnect.presentation.lostfound.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.component.BadgeTone
import com.giathinh.uthconnect.core.designsystem.component.UthCard
import com.giathinh.uthconnect.core.designsystem.component.UthStatusBadge
import com.giathinh.uthconnect.core.designsystem.theme.UthDimens
import com.giathinh.uthconnect.core.designsystem.theme.UthTheme
import com.giathinh.uthconnect.core.designsystem.theme.tabular
import com.giathinh.uthconnect.domain.model.ItemCategory
import com.giathinh.uthconnect.domain.model.LostFoundListing
import com.giathinh.uthconnect.presentation.lostfound.labelRes
import com.giathinh.uthconnect.presentation.lostfound.lostFoundInitialsOf

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun LostFoundPrimaryInfoSection(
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
                    )
                }
            }
        }
    }
}

@Composable
internal fun LostFoundPosterCard(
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
internal fun LostFoundDescriptionSection(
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
