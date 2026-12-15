package com.giathinh.uthconnect.presentation.housing.create

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Place
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.component.uthInputFieldColors
import com.giathinh.uthconnect.core.designsystem.theme.UthDimens
import com.giathinh.uthconnect.core.designsystem.theme.UthTheme
import com.giathinh.uthconnect.domain.model.HousingListingType
import com.giathinh.uthconnect.domain.model.UthCampus

/** Cụm 1: Phân loại bài đăng & Cơ sở UTH. */
@Composable
internal fun TypeAndCampusCard(
    type: HousingListingType,
    campus: UthCampus,
    onTypeChange: (HousingListingType) -> Unit,
    onCampusChange: (UthCampus) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = UthDimens.Spacing.Lg, vertical = UthDimens.Spacing.Lg),
    ) {
        FormSectionHeader(
            iconVector = Icons.Filled.Home,
            title = stringResource(R.string.housing_create_type_label),
        )
        Spacer(modifier = Modifier.height(UthDimens.Spacing.Md))
        SegmentedControlWithIcons(
            items = listOf(
                SegmentedItem(
                    label = stringResource(R.string.housing_create_type_share),
                    icon = Icons.Filled.Person,
                ),
                SegmentedItem(
                    label = stringResource(R.string.housing_create_type_entire),
                    icon = Icons.Filled.Home,
                ),
                SegmentedItem(
                    label = stringResource(R.string.housing_type_looking_for_room),
                    icon = Icons.Filled.Place,
                ),
            ),
            selectedIndex = when (type) {
                HousingListingType.LOOKING_FOR_ROOMMATE -> 0
                HousingListingType.ROOM_FOR_RENT -> 1
                HousingListingType.LOOKING_FOR_ROOM -> 2
            },
            onSelect = { index ->
                onTypeChange(
                    when (index) {
                        0 -> HousingListingType.LOOKING_FOR_ROOMMATE
                        1 -> HousingListingType.ROOM_FOR_RENT
                        else -> HousingListingType.LOOKING_FOR_ROOM
                    },
                )
            },
            labelMaxLines = 2,
        )
        Spacer(modifier = Modifier.height(UthDimens.Spacing.Lg))
        Text(
            text = stringResource(R.string.housing_create_campus_label),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            text = stringResource(R.string.housing_create_campus_hint),
            style = MaterialTheme.typography.bodySmall,
            color = UthTheme.extendedColors.textSecondary,
        )
        Spacer(modifier = Modifier.height(UthDimens.Spacing.Sm))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
            verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xs),
        ) {
            UthCampus.entries.forEach { entry ->
                FilterChip(
                    selected = campus == entry,
                    onClick = { onCampusChange(entry) },
                    label = { Text(stringResource(entry.labelRes()), style = MaterialTheme.typography.labelMedium) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.LocationOn,
                            contentDescription = null,
                            modifier = Modifier.size(UthDimens.Size.IconBadge),
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        selectedLeadingIconColor = MaterialTheme.colorScheme.primary,
                    ),
                )
            }
        }
    }
}

/**
 * Cụm 2: Thông tin vị trí, Tiêu đề & Diện tích.
 * Không có ô "khoảng cách tới trường": khoảng cách thật chỉ tính được từ tọa độ,
 * nhập tay sẽ bị ghi đè và hiển thị sai ở màn chi tiết.
 */
@Composable
internal fun LocationTitleCard(
    title: String,
    address: String,
    area: String,
    hasLocation: Boolean,
    onTitleChange: (String) -> Unit,
    onAddressChange: (String) -> Unit,
    onAreaChange: (String) -> Unit,
    onPickLocation: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = UthDimens.Spacing.Lg, vertical = UthDimens.Spacing.Lg),
    ) {
        FormSectionHeader(
            iconVector = Icons.Filled.LocationOn,
            title = stringResource(R.string.housing_create_section_location),
        )
        Spacer(modifier = Modifier.height(UthDimens.Spacing.Md))
        OutlinedTextField(
            value = title,
            onValueChange = onTitleChange,
            label = {
                Text(
                    text = stringResource(R.string.housing_create_title_label),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            placeholder = {
                Text(
                    text = stringResource(R.string.housing_create_title_hint),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            trailingIcon = if (title.isNotEmpty()) {
                {
                    IconButton(onClick = { onTitleChange("") }) {
                        Icon(
                            imageVector = Icons.Filled.Clear,
                            contentDescription = null,
                            modifier = Modifier.size(UthDimens.Size.IconInline),
                        )
                    }
                }
            } else {
                null
            },
            modifier = Modifier
                .fillMaxWidth()
                .bringIntoViewOnFocus(),
            shape = UthDimens.Radius.LgShape,
            colors = uthInputFieldColors(),
            singleLine = true,
        )
        Spacer(modifier = Modifier.height(UthDimens.Spacing.Md))
        OutlinedTextField(
            value = address,
            onValueChange = onAddressChange,
            label = {
                Text(
                    text = stringResource(R.string.housing_create_address_label),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            placeholder = {
                Text(
                    text = stringResource(R.string.housing_create_address_hint),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Filled.LocationOn,
                    contentDescription = null,
                    modifier = Modifier.size(UthDimens.Size.IconInline),
                )
            },
            modifier = Modifier
                .fillMaxWidth()
                .bringIntoViewOnFocus(),
            shape = UthDimens.Radius.LgShape,
            colors = uthInputFieldColors(),
            singleLine = true,
        )
        Spacer(modifier = Modifier.height(UthDimens.Spacing.Sm))
        OutlinedButton(
            onClick = onPickLocation,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = UthDimens.Size.ButtonHeight),
            shape = UthDimens.Radius.LgShape,
            colors = ButtonDefaults.outlinedButtonColors(
                containerColor = UthTheme.extendedColors.surfaceSubtle,
            ),
            border = BorderStroke(
                UthDimens.Size.Stroke,
                MaterialTheme.colorScheme.outlineVariant.copy(
                    alpha = UthDimens.Opacity.AuthOutlineButtonBorder,
                ),
            ),
        ) {
            Icon(
                imageVector = Icons.Filled.Place,
                contentDescription = null,
                modifier = Modifier.size(UthDimens.Size.IconInline),
            )
            Spacer(modifier = Modifier.width(UthDimens.Spacing.Sm))
            Text(stringResource(R.string.housing_location_pick_button))
        }
        if (hasLocation) {
            Spacer(modifier = Modifier.height(UthDimens.Spacing.Xs))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(UthDimens.Size.IconBadge),
                )
                Spacer(modifier = Modifier.width(UthDimens.Spacing.Xs))
                Text(
                    text = stringResource(R.string.housing_location_picked),
                    style = MaterialTheme.typography.bodySmall,
                    color = UthTheme.extendedColors.textSecondary,
                )
            }
        }
        Spacer(modifier = Modifier.height(UthDimens.Spacing.Md))
        OutlinedTextField(
            value = area,
            onValueChange = onAreaChange,
            label = {
                Text(
                    text = stringResource(R.string.housing_create_area_label),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            placeholder = { Text("25", maxLines = 1, overflow = TextOverflow.Ellipsis) },
            trailingIcon = {
                Text(
                    text = "m²",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(end = UthDimens.Spacing.Sm),
                )
            },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier
                .fillMaxWidth()
                .bringIntoViewOnFocus(),
            shape = UthDimens.Radius.LgShape,
            colors = uthInputFieldColors(),
            singleLine = true,
        )
    }
}
