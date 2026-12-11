package com.giathinh.uthconnect.presentation.lostfound

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import coil3.compose.AsyncImage
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.component.BadgeTone
import com.giathinh.uthconnect.core.designsystem.component.UthCard
import com.giathinh.uthconnect.core.designsystem.component.UthSkeletonBlock
import com.giathinh.uthconnect.core.designsystem.component.UthStatusBadge
import com.giathinh.uthconnect.core.designsystem.component.rememberUthSkeletonProgress
import com.giathinh.uthconnect.core.designsystem.theme.UthDimens
import com.giathinh.uthconnect.core.designsystem.theme.UthTheme
import com.giathinh.uthconnect.core.designsystem.theme.tabular
import com.giathinh.uthconnect.domain.model.ItemCategory
import com.giathinh.uthconnect.domain.model.LostFoundListing

private const val SKELETON_GRID_ITEMS = 6
private const val GRID_TITLE_LINES = 2
private const val SKELETON_PRIMARY_FRACTION = 0.65f
private const val RESOLVED_CONTENT_ALPHA = 0.6f

@Composable
internal fun LostFoundGridCard(
    listing: LostFoundListing,
    isOwner: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val contentAlpha = if (listing.isResolved) RESOLVED_CONTENT_ALPHA else 1f
    UthCard(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        contentPadding = false,
    ) {
        LostFoundCoverMedia(
            listing = listing,
            mediaAlpha = contentAlpha,
        )
        Column(
            modifier = Modifier
                .padding(UthDimens.Spacing.Sm)
                .alpha(contentAlpha),
            verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xs),
        ) {
            Text(
                text = listing.title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = GRID_TITLE_LINES,
                minLines = GRID_TITLE_LINES,
                overflow = TextOverflow.Ellipsis,
            )

            if (listing.category != ItemCategory.ALL || isOwner) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xs),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (listing.category != ItemCategory.ALL) {
                        LostFoundSpecTag(
                            text = stringResource(listing.category.labelRes()),
                            modifier = Modifier.weight(1f, fill = false),
                        )
                    }
                    if (isOwner) {
                        LostFoundSpecTag(
                            text = stringResource(R.string.lostfound_owner_badge),
                            highlighted = true,
                        )
                    }
                }
            }

            if (listing.location.isNotBlank()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics(mergeDescendants = true) {},
                ) {
                    Icon(
                        imageVector = Icons.Filled.LocationOn,
                        contentDescription = null,
                        modifier = Modifier.size(UthDimens.Size.IconBadge),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(modifier = Modifier.width(UthDimens.Spacing.Xxs))
                    Text(
                        text = listing.location,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Text(
                text = listing.date,
                style = MaterialTheme.typography.labelSmall.tabular(),
                color = UthTheme.extendedColors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun LostFoundCoverMedia(
    listing: LostFoundListing,
    mediaAlpha: Float,
    modifier: Modifier = Modifier,
) {
    val badgeSpec = listing.kind.statusBadgeSpec()
    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(UthDimens.Layout.HousingGalleryAspectRatio)
            .clip(MaterialTheme.shapes.small),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .alpha(mediaAlpha)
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
                painter = painterResource(R.drawable.ic_utilities_lost_found),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(UthDimens.Size.Avatar),
            )
            if (listing.imageUrl.isTrustedLostFoundImageUrl()) {
                AsyncImage(
                    model = listing.imageUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        UthStatusBadge(
            text = stringResource(badgeSpec.labelRes),
            tone = badgeSpec.tone,
            icon = badgeSpec.icon,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(UthDimens.Spacing.Xs),
        )
        if (listing.isResolved) {
            UthStatusBadge(
                text = stringResource(badgeSpec.resolvedLabelRes),
                tone = BadgeTone.Success,
                icon = Icons.Filled.CheckCircle,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(UthDimens.Spacing.Xs),
            )
        }
    }
}

@Composable
private fun LostFoundSpecTag(
    text: String,
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.extraSmall,
        color = if (highlighted) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            UthTheme.extendedColors.surfaceSubtle
        },
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = if (highlighted) {
                MaterialTheme.colorScheme.onPrimaryContainer
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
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
internal fun LostFoundSkeletonGrid(modifier: Modifier = Modifier) {
    val loadingLabel = stringResource(R.string.lostfound_loading)
    val shimmerProgress = rememberUthSkeletonProgress()
    val columns = if (LocalDensity.current.fontScale >= UthDimens.Layout.LargeTextScale) {
        1
    } else {
        LOST_FOUND_GRID_COLUMNS
    }
    LazyVerticalGrid(
        columns = GridCells.Fixed(columns),
        userScrollEnabled = false,
        modifier = modifier
            .fillMaxSize()
            .semantics { contentDescription = loadingLabel },
        contentPadding = PaddingValues(UthDimens.Spacing.Md),
        horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
        verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
    ) {
        items(SKELETON_GRID_ITEMS) {
            LostFoundSkeletonCard(progress = shimmerProgress)
        }
    }
}

@Composable
private fun LostFoundSkeletonCard(
    progress: State<Float>?,
    modifier: Modifier = Modifier,
) {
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
                    .fillMaxWidth()
                    .height(UthDimens.Size.IconInline),
            )
            UthSkeletonBlock(
                progress = progress,
                modifier = Modifier
                    .fillMaxWidth(SKELETON_PRIMARY_FRACTION)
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
