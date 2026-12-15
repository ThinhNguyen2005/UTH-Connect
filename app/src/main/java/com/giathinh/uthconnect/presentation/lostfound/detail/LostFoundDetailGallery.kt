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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import coil3.compose.SubcomposeAsyncImage
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.component.BadgeTone
import com.giathinh.uthconnect.core.designsystem.component.UthStatusBadge
import com.giathinh.uthconnect.core.designsystem.theme.UthDimens
import com.giathinh.uthconnect.core.designsystem.theme.UthTheme
import com.giathinh.uthconnect.domain.model.LostFoundListing
import com.giathinh.uthconnect.presentation.lostfound.isTrustedLostFoundImageUrl
import com.giathinh.uthconnect.presentation.lostfound.statusBadgeSpec

private const val LIGHTBOX_DOUBLE_TAP_SCALE = 2.5f
private const val LIGHTBOX_MAX_SCALE = 4f

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun LostFoundDetailGallery(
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
                                scale = LIGHTBOX_DOUBLE_TAP_SCALE
                            }
                        },
                    )
                }
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        val newScale = (scale * zoom).coerceIn(1f, LIGHTBOX_MAX_SCALE)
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

internal fun clampLightboxOffset(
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

internal fun fittedLightboxImageSize(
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
