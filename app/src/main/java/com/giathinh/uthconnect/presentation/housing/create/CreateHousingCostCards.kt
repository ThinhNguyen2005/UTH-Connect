package com.giathinh.uthconnect.presentation.housing.create

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.component.uthInputFieldColors
import com.giathinh.uthconnect.core.designsystem.theme.UthDimens
import com.giathinh.uthconnect.core.designsystem.theme.UthTheme
import com.giathinh.uthconnect.domain.model.GenderPreference

/** Cụm 3: Chi phí & Yêu cầu bạn cùng phòng. */
@Composable
internal fun CostRequirementsCard(
    rentInput: String,
    depositInput: String,
    utilitiesIncluded: Boolean,
    electricityPrice: String,
    waterPrice: String,
    waterFeeUnit: UtilityFeeUnit,
    serviceFee: String,
    serviceFeeUnit: UtilityFeeUnit,
    slots: Int,
    gender: GenderPreference,
    scheduleNote: String,
    onRentChange: (String) -> Unit,
    onDepositChange: (String) -> Unit,
    onUtilitiesChange: (Boolean) -> Unit,
    onElectricityChange: (String) -> Unit,
    onWaterChange: (String) -> Unit,
    onWaterUnitChange: (UtilityFeeUnit) -> Unit,
    onServiceChange: (String) -> Unit,
    onServiceUnitChange: (UtilityFeeUnit) -> Unit,
    onSlotsChange: (Int) -> Unit,
    onGenderChange: (GenderPreference) -> Unit,
    onScheduleChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = UthDimens.Spacing.Lg, vertical = UthDimens.Spacing.Lg),
    ) {
        FormSectionHeader(
            iconRes = R.drawable.ic_housing_payments,
            title = stringResource(R.string.housing_create_section_cost),
        )
        Spacer(modifier = Modifier.height(UthDimens.Spacing.Md))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Md),
        ) {
            OutlinedTextField(
                value = rentInput,
                onValueChange = { onRentChange(it.filter(Char::isDigit)) },
                label = {
                    Text(
                        text = stringResource(R.string.housing_create_rent_label),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                trailingIcon = {
                    Text(
                        text = "đ",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(end = UthDimens.Spacing.Sm),
                    )
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                visualTransformation = MoneyVisualTransformation(),
                textStyle = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                modifier = Modifier
                    .weight(1f)
                    .bringIntoViewOnFocus(),
                shape = UthDimens.Radius.LgShape,
                colors = uthInputFieldColors(),
                singleLine = true,
            )
            OutlinedTextField(
                value = depositInput,
                onValueChange = { onDepositChange(it.filter(Char::isDigit)) },
                label = {
                    Text(
                        text = stringResource(R.string.housing_create_deposit_label),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                trailingIcon = {
                    Text(
                        text = "đ",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(end = UthDimens.Spacing.Sm),
                    )
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                visualTransformation = MoneyVisualTransformation(),
                textStyle = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                modifier = Modifier
                    .weight(1f)
                    .bringIntoViewOnFocus(),
                shape = UthDimens.Radius.LgShape,
                colors = uthInputFieldColors(),
                singleLine = true,
            )
        }
        Spacer(modifier = Modifier.height(UthDimens.Spacing.Sm))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.small)
                .toggleable(
                    value = utilitiesIncluded,
                    role = Role.Checkbox,
                    onValueChange = onUtilitiesChange,
                )
                .padding(vertical = UthDimens.Spacing.Xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(checked = utilitiesIncluded, onCheckedChange = null)
            Spacer(modifier = Modifier.width(UthDimens.Spacing.Sm))
            Text(
                text = stringResource(R.string.housing_create_utilities_included),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
        }
        AnimatedVisibility(visible = !utilitiesIncluded) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Spacer(modifier = Modifier.height(UthDimens.Spacing.Sm))
                OutlinedTextField(
                    value = electricityPrice,
                    onValueChange = { onElectricityChange(it.filter(Char::isDigit)) },
                    label = {
                        Text(
                            text = stringResource(R.string.housing_create_electricity_label),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    placeholder = {
                        Text(
                            text = stringResource(R.string.housing_create_electricity_hint),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    trailingIcon = {
                        Text(
                            text = "đ/kWh",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(end = UthDimens.Spacing.Sm),
                        )
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    visualTransformation = MoneyVisualTransformation(),
                    textStyle = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                    modifier = Modifier
                        .fillMaxWidth()
                        .bringIntoViewOnFocus(),
                    shape = UthDimens.Radius.LgShape,
                    colors = uthInputFieldColors(),
                    singleLine = true,
                )
                Spacer(modifier = Modifier.height(UthDimens.Spacing.Md))
                UtilityFeeWithUnitRow(
                    value = waterPrice,
                    onValueChange = { onWaterChange(it.filter(Char::isDigit)) },
                    label = stringResource(R.string.housing_create_water_label),
                    placeholder = stringResource(R.string.housing_create_water_hint),
                    selectedUnit = waterFeeUnit,
                    onSelectUnit = onWaterUnitChange,
                )
                Spacer(modifier = Modifier.height(UthDimens.Spacing.Md))
                UtilityFeeWithUnitRow(
                    value = serviceFee,
                    onValueChange = { onServiceChange(it.filter(Char::isDigit)) },
                    label = stringResource(R.string.housing_create_service_label),
                    placeholder = stringResource(R.string.housing_create_service_hint),
                    selectedUnit = serviceFeeUnit,
                    onSelectUnit = onServiceUnitChange,
                )
            }
        }
        Spacer(modifier = Modifier.height(UthDimens.Spacing.Md))
        SlotsStepper(slots = slots, onChange = onSlotsChange)
        Spacer(modifier = Modifier.height(UthDimens.Spacing.Lg))
        Text(
            text = stringResource(R.string.housing_create_gender_label),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(modifier = Modifier.height(UthDimens.Spacing.Sm))
        SegmentedControlWithIcons(
            items = listOf(
                SegmentedItem(
                    label = stringResource(R.string.housing_gender_male),
                    iconRes = R.drawable.ic_gender_male,
                ),
                SegmentedItem(
                    label = stringResource(R.string.housing_gender_female),
                    iconRes = R.drawable.ic_gender_female,
                ),
                SegmentedItem(label = stringResource(R.string.housing_filter_all), icon = Icons.Filled.Check),
            ),
            selectedIndex = when (gender) {
                GenderPreference.MALE -> 0
                GenderPreference.FEMALE -> 1
                GenderPreference.ANY -> 2
            },
            onSelect = { index ->
                onGenderChange(
                    when (index) {
                        0 -> GenderPreference.MALE
                        1 -> GenderPreference.FEMALE
                        else -> GenderPreference.ANY
                    },
                )
            },
        )
        Spacer(modifier = Modifier.height(UthDimens.Spacing.Lg))
        OutlinedTextField(
            value = scheduleNote,
            onValueChange = onScheduleChange,
            label = {
                Text(
                    text = stringResource(R.string.housing_create_schedule_label),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            placeholder = {
                Text(
                    text = stringResource(R.string.housing_create_schedule_hint),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            modifier = Modifier
                .fillMaxWidth()
                .bringIntoViewOnFocus(),
            shape = UthDimens.Radius.LgShape,
            colors = uthInputFieldColors(),
            singleLine = true,
        )
    }
}

@Composable
private fun UtilityFeeWithUnitRow(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    placeholder: String,
    selectedUnit: UtilityFeeUnit,
    onSelectUnit: (UtilityFeeUnit) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
    ) {
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            label = {
                Text(
                    text = label,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            placeholder = {
                Text(
                    text = placeholder,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            trailingIcon = {
                Text(
                    text = "đ",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(end = UthDimens.Spacing.Sm),
                )
            },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            visualTransformation = MoneyVisualTransformation(),
            textStyle = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
            modifier = Modifier
                .weight(1f)
                .bringIntoViewOnFocus(),
            shape = UthDimens.Radius.LgShape,
            colors = uthInputFieldColors(),
            singleLine = true,
        )
        UtilityUnitToggle(
            selected = selectedUnit,
            onSelect = onSelectUnit,
            modifier = Modifier.padding(top = UthDimens.Spacing.Xs),
        )
    }
}

@Composable
private fun UtilityUnitToggle(
    selected: UtilityFeeUnit,
    onSelect: (UtilityFeeUnit) -> Unit,
    modifier: Modifier = Modifier,
) {
    val units = listOf(
        UtilityFeeUnit.PER_PERSON to R.string.housing_unit_per_person,
        UtilityFeeUnit.PER_ROOM to R.string.housing_unit_per_room,
    )
    Row(
        modifier = modifier
            .height(IntrinsicSize.Min)
            .clip(UthDimens.Radius.LgShape)
            .border(
                BorderStroke(
                    UthDimens.Size.Stroke,
                    MaterialTheme.colorScheme.outlineVariant.copy(
                        alpha = UthDimens.Opacity.AuthInputUnfocusedBorder,
                    ),
                ),
                UthDimens.Radius.LgShape,
            ),
    ) {
        units.forEach { (unit, labelRes) ->
            val isSelected = unit == selected
            Surface(
                onClick = { onSelect(unit) },
                modifier = Modifier
                    .fillMaxHeight()
                    .heightIn(min = UthDimens.Size.ButtonHeight),
                color = if (isSelected) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    UthTheme.extendedColors.surfaceSubtle
                },
                contentColor = if (isSelected) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            ) {
                Box(
                    modifier = Modifier.padding(horizontal = UthDimens.Spacing.Sm),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(labelRes),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

internal data class SegmentedItem(
    val label: String,
    val icon: ImageVector? = null,
    val iconRes: Int? = null, // drawable resource id
)

@Composable
internal fun SegmentedControlWithIcons(
    items: List<SegmentedItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    labelMaxLines: Int = 1,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .clip(UthDimens.Radius.LgShape)
            .border(
                BorderStroke(
                    UthDimens.Size.Stroke,
                    MaterialTheme.colorScheme.outlineVariant.copy(
                        alpha = UthDimens.Opacity.AuthInputUnfocusedBorder,
                    ),
                ),
                UthDimens.Radius.LgShape,
            ),
    ) {
        items.forEachIndexed { index, item ->
            val isSelected = index == selectedIndex
            Surface(
                onClick = { onSelect(index) },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .heightIn(min = UthDimens.Size.SegmentedControlHeight),
                color = if (isSelected) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    UthTheme.extendedColors.surfaceSubtle
                },
                contentColor = if (isSelected) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = UthDimens.Spacing.Md, vertical = UthDimens.Spacing.Sm),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (item.icon != null) {
                        Icon(
                            imageVector = item.icon,
                            contentDescription = null,
                            modifier = Modifier.size(UthDimens.Size.IconInline),
                        )
                        Spacer(modifier = Modifier.width(UthDimens.Spacing.Xs))
                    } else if (item.iconRes != null) {
                        Icon(
                            painter = painterResource(item.iconRes),
                            contentDescription = null,
                            modifier = Modifier.size(UthDimens.Size.IconInline),
                        )
                        Spacer(modifier = Modifier.width(UthDimens.Spacing.Xs))
                    }
                    Text(
                        text = item.label,
                        style = MaterialTheme.typography.labelMedium,
                        textAlign = TextAlign.Center,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                        maxLines = labelMaxLines,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
internal fun SlotsStepper(slots: Int, onChange: (Int) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.housing_create_slots_label),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = stringResource(R.string.housing_create_slots_hint),
                style = MaterialTheme.typography.bodySmall,
                color = UthTheme.extendedColors.textSecondary,
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
        ) {
            val decreaseLabel = stringResource(R.string.housing_create_slots_decrease)
            IconButton(
                onClick = { onChange(slots - 1) },
                enabled = slots > 1,
                modifier = Modifier
                    .size(UthDimens.Size.MinTouchTarget)
                    .clip(MaterialTheme.shapes.small)
                    .background(UthTheme.extendedColors.surfaceSubtle)
                    .semantics { contentDescription = decreaseLabel },
            ) {
                Box(
                    modifier = Modifier
                        .width(UthDimens.Size.IconInline)
                        .height(UthDimens.Size.StrokeFocused)
                        .background(MaterialTheme.colorScheme.primary),
                )
            }
            Text(
                text = slots.toString(),
                style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(min = UthDimens.Size.Avatar),
            )
            IconButton(
                onClick = { onChange(slots + 1) },
                modifier = Modifier
                    .size(UthDimens.Size.MinTouchTarget)
                    .clip(MaterialTheme.shapes.small)
                    .background(MaterialTheme.colorScheme.primaryContainer),
            ) {
                Icon(
                    imageVector = Icons.Filled.Add,
                    contentDescription = stringResource(R.string.housing_create_slots_increase),
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
        }
    }
}
