package com.giathinh.uthconnect.presentation.housing

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.component.UthPillTab
import com.giathinh.uthconnect.core.designsystem.component.UthPrimaryButton
import com.giathinh.uthconnect.core.designsystem.theme.UthDimens
import com.giathinh.uthconnect.core.designsystem.theme.UthTheme
import com.giathinh.uthconnect.domain.model.GenderPreference
import com.giathinh.uthconnect.domain.model.HousingListingType
import com.giathinh.uthconnect.domain.model.HousingPriceRange
import com.giathinh.uthconnect.domain.model.UthCampus

private val RentPresets = listOf(1_500_000, 2_000_000, 2_500_000, 3_000_000)
private val DistancePresetsM = listOf(500, 1_000, 2_000, 3_000)
private const val SHEET_METERS_PER_KM = 1_000

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun HousingFilterBottomSheet(uiState: HousingUiState, onAction: (HousingAction) -> Unit) {
    ModalBottomSheet(
        onDismissRequest = { onAction(HousingAction.CloseFilters) },
        shape = MaterialTheme.shapes.large,
        containerColor = MaterialTheme.colorScheme.surface,
        dragHandle = { BottomSheetDefaults.DragHandle() },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = UthDimens.Spacing.Lg)
                .padding(bottom = UthDimens.Spacing.Xl),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.housing_filter_dialog_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (uiState.hasActiveFilters) {
                    TextButton(
                        onClick = { onAction(HousingAction.ClearFilters) },
                    ) {
                        Text(
                            text = stringResource(R.string.housing_clear_filters),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }

            Spacer(Modifier.height(UthDimens.Spacing.Md))

            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Lg),
            ) {
                FilterGroup(label = stringResource(R.string.housing_filter_campus_label)) {
                    UthPillTab(
                        label = stringResource(R.string.housing_filter_all),
                        selected = uiState.selectedCampus == null,
                        onClick = { onAction(HousingAction.SelectCampus(null)) },
                    )
                    UthCampus.entries.forEach { campus ->
                        UthPillTab(
                            label = stringResource(campus.labelRes()),
                            selected = uiState.selectedCampus == campus,
                            onClick = { onAction(HousingAction.SelectCampus(campus)) },
                        )
                    }
                }
                FilterGroup(label = stringResource(R.string.housing_filter_type_label)) {
                    UthPillTab(
                        label = stringResource(R.string.housing_filter_all),
                        selected = uiState.selectedType == null,
                        onClick = { onAction(HousingAction.SelectType(null)) },
                    )
                    HousingListingType.entries.forEach { type ->
                        UthPillTab(
                            label = stringResource(type.labelRes()),
                            selected = uiState.selectedType == type,
                            onClick = { onAction(HousingAction.SelectType(type)) },
                        )
                    }
                }
                FilterGroup(label = stringResource(R.string.housing_filter_price_range_label)) {
                    HousingPriceRange.entries.forEach { range ->
                        UthPillTab(
                            label = stringResource(range.labelRes()),
                            selected = uiState.priceRange == range,
                            onClick = { onAction(HousingAction.SelectPriceRange(range)) },
                        )
                    }
                }
                FilterGroup(label = stringResource(R.string.housing_filter_rent_label)) {
                    UthPillTab(
                        label = stringResource(R.string.housing_filter_all),
                        selected = uiState.maxRentVnd == null,
                        onClick = { onAction(HousingAction.SelectMaxRent(null)) },
                    )
                    RentPresets.forEach { rent ->
                        UthPillTab(
                            label = stringResource(R.string.housing_filter_rent_option, formatVnd(rent)),
                            selected = uiState.maxRentVnd == rent,
                            onClick = { onAction(HousingAction.SelectMaxRent(rent)) },
                        )
                    }
                }
                FilterGroup(label = stringResource(R.string.housing_filter_distance_label)) {
                    UthPillTab(
                        label = stringResource(R.string.housing_filter_all),
                        selected = uiState.maxDistanceM == null,
                        onClick = { onAction(HousingAction.SelectMaxDistance(null)) },
                    )
                    DistancePresetsM.forEach { distanceM ->
                        val label = if (distanceM >= SHEET_METERS_PER_KM) {
                            stringResource(R.string.housing_filter_distance_option_km, distanceM / SHEET_METERS_PER_KM)
                        } else {
                            stringResource(R.string.housing_filter_distance_option_m, distanceM)
                        }
                        UthPillTab(
                            label = label,
                            selected = uiState.maxDistanceM == distanceM,
                            onClick = { onAction(HousingAction.SelectMaxDistance(distanceM)) },
                        )
                    }
                }
                FilterGroup(label = stringResource(R.string.housing_filter_gender_label)) {
                    UthPillTab(
                        label = stringResource(R.string.housing_filter_all),
                        selected = uiState.genderPreference == null,
                        onClick = { onAction(HousingAction.SelectGender(null)) },
                    )
                    listOf(GenderPreference.MALE, GenderPreference.FEMALE).forEach { gender ->
                        UthPillTab(
                            label = gender.label(),
                            selected = uiState.genderPreference == gender,
                            onClick = { onAction(HousingAction.SelectGender(gender)) },
                        )
                    }
                }
                FilterGroup(label = stringResource(R.string.housing_filter_sort_label)) {
                    HousingSort.entries.forEach { sort ->
                        UthPillTab(
                            label = stringResource(sort.labelRes()),
                            selected = uiState.sort == sort,
                            onClick = { onAction(HousingAction.SelectSort(sort)) },
                        )
                    }
                }
            }

            Spacer(Modifier.height(UthDimens.Spacing.Lg))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Md),
            ) {
                OutlinedButton(
                    onClick = {
                        onAction(HousingAction.ClearFilters)
                        onAction(HousingAction.CloseFilters)
                    },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = UthDimens.Size.ButtonHeight),
                    shape = MaterialTheme.shapes.small,
                ) {
                    Text(stringResource(R.string.housing_clear_filters))
                }
                UthPrimaryButton(
                    text = stringResource(R.string.housing_filter_done),
                    onClick = { onAction(HousingAction.CloseFilters) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FilterGroup(label: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xs)) {
        Text(text = label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
            verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xs),
        ) {
            content()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HousingReportBottomSheet(
    selectedReason: HousingReportReason?,
    onSelectReason: (HousingReportReason) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        shape = MaterialTheme.shapes.large,
        containerColor = MaterialTheme.colorScheme.surface,
        dragHandle = { BottomSheetDefaults.DragHandle() },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = UthDimens.Spacing.Lg)
                .padding(bottom = UthDimens.Spacing.Xl),
        ) {
            // Danh sách lý do dài hoặc chữ phóng to có thể tràn màn hình: nội dung
            // cuộn được, hàng nút luôn ghim đáy như sheet bộ lọc.
            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
            ) {
                Text(
                    text = stringResource(R.string.housing_report_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = stringResource(R.string.housing_report_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = UthTheme.extendedColors.textSecondary,
                    modifier = Modifier.padding(top = UthDimens.Spacing.Xs),
                )

                Spacer(Modifier.height(UthDimens.Spacing.Lg))

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .selectableGroup(),
                    verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xs),
                ) {
                    HousingReportReason.entries.forEach { reason ->
                        val isSelected = selectedReason == reason
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MaterialTheme.shapes.small)
                                .selectable(
                                    selected = isSelected,
                                    onClick = { onSelectReason(reason) },
                                    role = Role.RadioButton,
                                )
                                .padding(vertical = UthDimens.Spacing.Sm, horizontal = UthDimens.Spacing.Xs),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
                        ) {
                            RadioButton(selected = isSelected, onClick = null)
                            Text(
                                text = stringResource(reason.labelRes()),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }

                Spacer(Modifier.height(UthDimens.Spacing.Xl))
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Md),
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = UthDimens.Size.ButtonHeight),
                    shape = MaterialTheme.shapes.small,
                ) {
                    Text(stringResource(R.string.housing_report_cancel))
                }
                UthPrimaryButton(
                    text = stringResource(R.string.housing_report_submit),
                    onClick = onConfirm,
                    enabled = selectedReason != null,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
internal fun GenderPreference.label(): String = when (this) {
    GenderPreference.ANY -> stringResource(R.string.housing_gender_any)
    GenderPreference.MALE -> stringResource(R.string.housing_gender_male)
    GenderPreference.FEMALE -> stringResource(R.string.housing_gender_female)
}
