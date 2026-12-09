package com.giathinh.uthconnect.presentation.utilities.trainingpoint

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.component.BadgeTone
import com.giathinh.uthconnect.core.designsystem.component.UthBrandTopBar
import com.giathinh.uthconnect.core.designsystem.component.UthCard
import com.giathinh.uthconnect.core.designsystem.component.UthSectionHeader
import com.giathinh.uthconnect.core.designsystem.component.UthStatusBadge
import com.giathinh.uthconnect.core.designsystem.theme.LocalUthBottomBarPadding
import com.giathinh.uthconnect.core.designsystem.theme.UthDimens
import com.giathinh.uthconnect.core.designsystem.theme.UthPreview
import com.giathinh.uthconnect.core.designsystem.theme.UthTheme

@Composable
fun TrainingPointScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    uiState: TrainingPointUiState = TrainingPointUiState(),
) {
    Scaffold(
        contentWindowInsets = WindowInsets(0),
        topBar = {
            UthBrandTopBar(
                title = stringResource(R.string.training_point_title),
                onNavigateBack = onBack,
            )
        },
        modifier = modifier.fillMaxSize(),
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = UthDimens.Spacing.Xl),
        ) {
            Spacer(Modifier.height(UthDimens.Spacing.Md))

            // Card Điểm tổng kết nổi bật
            UthCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = uiState.semester,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    UthStatusBadge(
                        text = stringResource(R.string.training_point_rank_label, uiState.rank),
                        tone = BadgeTone.Success,
                    )
                }

                Spacer(Modifier.height(UthDimens.Spacing.Lg))

                Text(
                    text = stringResource(R.string.training_point_total_label),
                    style = MaterialTheme.typography.bodyMedium,
                    color = UthTheme.extendedColors.textSecondary,
                )
                Spacer(Modifier.height(UthDimens.Spacing.Xs))
                Row(
                    verticalAlignment = Alignment.Bottom,
                ) {
                    Text(
                        text = "${uiState.totalScore}",
                        style = MaterialTheme.typography.displayMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = stringResource(R.string.training_point_max_score, uiState.maxScore),
                        style = MaterialTheme.typography.titleMedium,
                        color = UthTheme.extendedColors.textSecondary,
                        modifier = Modifier.padding(
                            bottom = UthDimens.Spacing.Sm,
                            start = UthDimens.Spacing.Xs,
                        ),
                    )
                }

                Spacer(Modifier.height(UthDimens.Spacing.Md))
                LinearProgressIndicator(
                    progress = { uiState.totalScore.toFloat() / uiState.maxScore.toFloat() },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(UthDimens.Spacing.Sm),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                )
            }

            // Danh sách từng tiêu chí chi tiết
            UthSectionHeader(title = stringResource(R.string.training_point_criteria_header))

            uiState.criteriaList.forEach { criteria ->
                UthCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = UthDimens.Spacing.Md),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = criteria.title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = stringResource(R.string.training_point_criteria_score, criteria.score, criteria.maxScore),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }

                    Spacer(Modifier.height(UthDimens.Spacing.Xs))
                    Text(
                        text = criteria.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = UthTheme.extendedColors.textSecondary,
                    )

                    Spacer(Modifier.height(UthDimens.Spacing.Sm))
                    LinearProgressIndicator(
                        progress = { criteria.score.toFloat() / criteria.maxScore.toFloat() },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(UthDimens.Size.TrainingProgressTrack),
                        color = MaterialTheme.colorScheme.secondary,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                    )
                }
            }

            Spacer(Modifier.height(UthDimens.Spacing.Xl + LocalUthBottomBarPadding.current))
        }
    }
}

@Preview(name = "TrainingPointScreen Light", showBackground = true)
@Composable
private fun TrainingPointScreenPreview() {
    UthPreview {
        TrainingPointScreen(onBack = {})
    }
}

@Preview(name = "TrainingPointScreen Dark", showBackground = true)
@Composable
private fun TrainingPointScreenDarkPreview() {
    UthPreview(darkTheme = true) {
        TrainingPointScreen(onBack = {})
    }
}
