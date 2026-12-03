package com.giathinh.uthconnect.presentation.housing.create

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import coil3.compose.AsyncImage
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.theme.UthDimens
import com.giathinh.uthconnect.core.designsystem.theme.UthTheme
import com.giathinh.uthconnect.domain.model.RoomAmenity

/** Cụm 4: Tiện ích phòng trọ (Multi-select). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AmenitiesCard(
    selectedAmenities: Set<RoomAmenity>,
    onToggle: (RoomAmenity) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = UthDimens.Spacing.Lg, vertical = UthDimens.Spacing.Lg),
    ) {
        FormSectionHeader(
            iconRes = R.drawable.ic_housing_amenities,
            title = stringResource(R.string.housing_create_amenities_label),
            trailing = {
                Text(
                    text = stringResource(
                        R.string.housing_create_amenities_count,
                        selectedAmenities.size,
                        RoomAmenity.entries.size,
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                )
            },
        )
        Spacer(modifier = Modifier.height(UthDimens.Spacing.Md))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
            verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
        ) {
            RoomAmenity.entries.forEach { amenity ->
                val isSelected = selectedAmenities.contains(amenity)
                FilterChip(
                    selected = isSelected,
                    onClick = { onToggle(amenity) },
                    shape = CircleShape,
                    border = BorderStroke(
                        UthDimens.Size.Stroke,
                        if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent,
                    ),
                    label = {
                        Text(
                            text = stringResource(amenity.labelRes()),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Medium,
                        )
                    },
                    leadingIcon = {
                        Icon(
                            painter = painterResource(amenity.iconRes()),
                            contentDescription = null,
                            modifier = Modifier.size(UthDimens.Size.IconInline),
                            tint = if (isSelected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = UthTheme.extendedColors.surfaceSubtle,
                        labelColor = MaterialTheme.colorScheme.onSurface,
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                        selectedLabelColor = MaterialTheme.colorScheme.primary,
                    ),
                )
            }
        }
    }
}

/** Cụm 5: Hình ảnh thực tế. */
@Composable
internal fun PhotosCard(
    photos: List<String>,
    onAddPhoto: () -> Unit,
    onRemovePhoto: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = UthDimens.Spacing.Lg, vertical = UthDimens.Spacing.Lg),
    ) {
        FormSectionHeader(
            iconRes = R.drawable.ic_housing_photo_library,
            title = stringResource(R.string.housing_create_section_photos),
            trailing = {
                Text(
                    text = stringResource(R.string.housing_detail_photo_count, photos.size, MAX_HOUSING_PHOTOS),
                    style = MaterialTheme.typography.labelSmall,
                    color = UthTheme.extendedColors.textSecondary,
                )
            },
        )
        Text(
            text = stringResource(R.string.housing_create_photos_hint),
            style = MaterialTheme.typography.bodySmall,
            color = UthTheme.extendedColors.textSecondary,
        )
        Spacer(modifier = Modifier.height(UthDimens.Spacing.Sm))
        val showAddTile = photos.size < MAX_HOUSING_PHOTOS
        val cellCount = photos.size + if (showAddTile) 1 else 0
        val columns = UthDimens.Layout.HousingPhotoGridColumns
        for (row in (0 until cellCount).toList().chunked(columns)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
            ) {
                row.forEach { cell ->
                    if (cell < photos.size) {
                        PhotoThumb(
                            index = cell,
                            uri = photos[cell],
                            onRemove = { onRemovePhoto(cell) },
                            modifier = Modifier.weight(1f),
                        )
                    } else {
                        AddPhotoTile(onClick = onAddPhoto, modifier = Modifier.weight(1f))
                    }
                }
                repeat(columns - row.size) { Spacer(modifier = Modifier.weight(1f)) }
            }
            Spacer(modifier = Modifier.height(UthDimens.Spacing.Sm))
        }
    }
}

@Composable
internal fun PhotoThumb(index: Int, uri: String, onRemove: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .aspectRatio(1f)
            .clip(MaterialTheme.shapes.small)
            .background(MaterialTheme.colorScheme.surfaceVariant),
    ) {
        AsyncImage(
            model = uri,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        if (index == 0) {
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(UthDimens.Spacing.Xs),
                shape = MaterialTheme.shapes.extraSmall,
                color = MaterialTheme.colorScheme.primaryContainer,
            ) {
                Text(
                    text = stringResource(R.string.housing_create_photo_cover),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(horizontal = UthDimens.Spacing.Xs, vertical = UthDimens.Spacing.Xxs),
                )
            }
        }
        IconButton(
            onClick = onRemove,
            modifier = Modifier.align(Alignment.TopEnd),
        ) {
            Icon(
                imageVector = Icons.Filled.Close,
                contentDescription = stringResource(R.string.housing_create_photo_remove, index + 1),
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(UthDimens.Size.Icon),
            )
        }
    }
}

@Composable
internal fun AddPhotoTile(onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = onClick,
        modifier = modifier.aspectRatio(1f),
        shape = MaterialTheme.shapes.small,
        color = UthTheme.extendedColors.surfaceSubtle,
        contentColor = MaterialTheme.colorScheme.primary,
        border = BorderStroke(UthDimens.Size.Stroke, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(UthDimens.Spacing.Sm),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_housing_camera),
                contentDescription = null,
                modifier = Modifier.size(UthDimens.Size.Icon),
            )
            Spacer(modifier = Modifier.height(UthDimens.Spacing.Xs))
            Text(
                text = stringResource(R.string.housing_create_photo_add),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            )
            Text(
                text = stringResource(R.string.housing_create_photo_max, MAX_HOUSING_PHOTOS),
                style = MaterialTheme.typography.labelSmall,
                color = UthTheme.extendedColors.textSecondary,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/** Cụm 6: Mô tả chi tiết & Liên hệ. */
@Composable
internal fun DescriptionContactCard(
    description: String,
    phone: String,
    zalo: String,
    allowZalo: Boolean,
    onDescriptionChange: (String) -> Unit,
    onPhoneChange: (String) -> Unit,
    onZaloChange: (String) -> Unit,
    onAllowZaloChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = UthDimens.Spacing.Lg, vertical = UthDimens.Spacing.Lg),
    ) {
        FormSectionHeader(
            iconRes = R.drawable.ic_housing_notes,
            title = stringResource(R.string.housing_create_section_contact),
        )
        Spacer(modifier = Modifier.height(UthDimens.Spacing.Md))
        OutlinedTextField(
            value = description,
            onValueChange = onDescriptionChange,
            label = {
                Text(
                    text = stringResource(R.string.housing_create_desc_label),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            placeholder = {
                Text(
                    text = stringResource(R.string.housing_create_desc_hint),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.small,
            minLines = 3,
            maxLines = 6,
        )
        Spacer(modifier = Modifier.height(UthDimens.Spacing.Md))
        OutlinedTextField(
            value = phone,
            onValueChange = onPhoneChange,
            label = {
                Text(
                    text = stringResource(R.string.housing_create_phone_label),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            placeholder = {
                Text(
                    text = stringResource(R.string.housing_create_phone_hint),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Filled.Phone,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
            },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.small,
            singleLine = true,
        )
        Spacer(modifier = Modifier.height(UthDimens.Spacing.Md))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.housing_create_zalo_toggle),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = stringResource(R.string.housing_create_zalo_toggle_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = UthTheme.extendedColors.textSecondary,
                )
            }
            Switch(checked = allowZalo, onCheckedChange = onAllowZaloChange)
        }
        if (allowZalo) {
            Spacer(modifier = Modifier.height(UthDimens.Spacing.Sm))
            OutlinedTextField(
                value = zalo,
                onValueChange = onZaloChange,
                label = {
                    Text(
                        text = stringResource(R.string.housing_create_zalo_label),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.small,
                singleLine = true,
            )
        }
    }
}
