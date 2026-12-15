package com.giathinh.uthconnect.presentation.lostfound

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.component.UthPillTab
import com.giathinh.uthconnect.core.designsystem.component.UthPrimaryButton
import com.giathinh.uthconnect.core.designsystem.theme.UthDimens
import com.giathinh.uthconnect.domain.model.ItemCategory
import com.giathinh.uthconnect.domain.model.ListingKind

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun LostFoundFilterBottomSheet(
    uiState: LostFoundUiState,
    onAction: (LostFoundAction) -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = { onAction(LostFoundAction.CloseFilters) },
        shape = MaterialTheme.shapes.large,
        containerColor = MaterialTheme.colorScheme.surface,
        dragHandle = { BottomSheetDefaults.DragHandle() },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = UthDimens.Spacing.Lg)
                .padding(bottom = UthDimens.Spacing.Xl),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.lostfound_filter_dialog_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                if (uiState.hasSheetFilters) {
                    TextButton(onClick = { onAction(LostFoundAction.ResetSheetFilters) }) {
                        Text(
                            text = stringResource(R.string.lostfound_reset_filters),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(UthDimens.Spacing.Md))

            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Lg),
            ) {
                LostFoundFilterGroup(label = stringResource(R.string.lostfound_filter_section_kind)) {
                    UthPillTab(
                        label = stringResource(R.string.lostfound_tab_lost, uiState.lostCount),
                        selected = uiState.selectedKind == ListingKind.LOST,
                        onClick = { onAction(LostFoundAction.SelectKind(ListingKind.LOST)) },
                    )
                    UthPillTab(
                        label = stringResource(R.string.lostfound_tab_found, uiState.foundCount),
                        selected = uiState.selectedKind == ListingKind.FOUND,
                        onClick = { onAction(LostFoundAction.SelectKind(ListingKind.FOUND)) },
                    )
                }

                LostFoundFilterGroup(label = stringResource(R.string.lostfound_filter_section_category)) {
                    ItemCategory.entries.forEach { category ->
                        UthPillTab(
                            label = stringResource(category.labelRes()),
                            selected = uiState.selectedCategory == category,
                            onClick = { onAction(LostFoundAction.SelectCategory(category)) },
                        )
                    }
                }

                LostFoundFilterGroup(label = stringResource(R.string.lostfound_filter_section_scope)) {
                    UthPillTab(
                        label = stringResource(R.string.lostfound_filter_hide_resolved),
                        selected = !uiState.showResolved,
                        onClick = { onAction(LostFoundAction.SetShowResolved(!uiState.showResolved)) },
                    )
                    if (uiState.currentUserId != null) {
                        UthPillTab(
                            label = stringResource(R.string.lostfound_filter_only_mine),
                            selected = uiState.onlyMine,
                            onClick = { onAction(LostFoundAction.SetOnlyMine(!uiState.onlyMine)) },
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(UthDimens.Spacing.Lg))

            val isLargeText = LocalDensity.current.fontScale >= UthDimens.Layout.LargeTextScale
            if (isLargeText) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
                ) {
                    UthPrimaryButton(
                        text = stringResource(R.string.lostfound_filter_apply),
                        onClick = { onAction(LostFoundAction.CloseFilters) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedButton(
                        onClick = { onAction(LostFoundAction.ResetSheetFilters) },
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = UthDimens.Size.ButtonHeight),
                    ) {
                        Text(stringResource(R.string.lostfound_reset_filters))
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Md),
                ) {
                    OutlinedButton(
                        onClick = { onAction(LostFoundAction.ResetSheetFilters) },
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = UthDimens.Size.ButtonHeight),
                    ) {
                        Text(stringResource(R.string.lostfound_reset_filters))
                    }
                    UthPrimaryButton(
                        text = stringResource(R.string.lostfound_filter_apply),
                        onClick = { onAction(LostFoundAction.CloseFilters) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LostFoundFilterGroup(
    label: String,
    content: @Composable () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm)) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
            verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
            content = { content() },
        )
    }
}
