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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.component.BadgeTone
import com.giathinh.uthconnect.core.designsystem.component.UthCard
import com.giathinh.uthconnect.core.designsystem.component.UthEmptyState
import com.giathinh.uthconnect.core.designsystem.component.UthMinimalTopBar
import com.giathinh.uthconnect.core.designsystem.component.UthSectionHeader
import com.giathinh.uthconnect.core.designsystem.component.UthSegmentedListItem
import com.giathinh.uthconnect.core.designsystem.component.UthStatusBadge
import com.giathinh.uthconnect.core.designsystem.theme.LocalUthBottomBarPadding
import com.giathinh.uthconnect.core.designsystem.theme.UthDimens
import com.giathinh.uthconnect.core.designsystem.theme.UthPreview
import com.giathinh.uthconnect.core.designsystem.theme.UthTheme
import com.giathinh.uthconnect.core.designsystem.theme.tabular

private const val EXCELLENT_SCORE_THRESHOLD = 80
private const val GOOD_SCORE_THRESHOLD = 65
private const val FAIR_SCORE_THRESHOLD = 50
private const val PERCENT_SCALE = 100

@Composable
fun TrainingPointScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    uiState: TrainingPointUiState = TrainingPointUiState(),
) {
    val totalProgress = if (uiState.maxScore > 0) {
        (uiState.totalScore.toFloat() / uiState.maxScore.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    val scorePercent = if (uiState.maxScore > 0) {
        (uiState.totalScore * PERCENT_SCALE) / uiState.maxScore
    } else {
        0
    }
    val scoreTone = scoreBadgeTone(scorePercent)
    val scoreTextColor = scoreTextColor(scorePercent)
    val scoreIndicatorColor = scoreIndicatorColor(scorePercent)

    Scaffold(
        contentWindowInsets = WindowInsets(0),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            UthMinimalTopBar(
                title = stringResource(R.string.training_point_title),
                subtitle = uiState.semester,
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

            UthCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.training_point_total_label),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f),
                    )
                    UthStatusBadge(
                        text = stringResource(R.string.training_point_rank_label, uiState.rank),
                        tone = scoreTone,
                    )
                }

                Spacer(Modifier.height(UthDimens.Spacing.Md))
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = "${uiState.totalScore}",
                        style = MaterialTheme.typography.displayMedium.tabular(),
                        fontWeight = FontWeight.Bold,
                        color = scoreTextColor,
                    )
                    Text(
                        text = stringResource(R.string.training_point_max_score, uiState.maxScore),
                        style = MaterialTheme.typography.titleMedium.tabular(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(
                            bottom = UthDimens.Spacing.Sm,
                            start = UthDimens.Spacing.Xs,
                        ),
                    )
                }

                Spacer(Modifier.height(UthDimens.Spacing.Md))
                LinearProgressIndicator(
                    progress = { totalProgress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(UthDimens.Spacing.Sm),
                    color = scoreIndicatorColor,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                )
            }

            UthSectionHeader(title = stringResource(R.string.training_point_criteria_header))

            if (uiState.criteriaList.isEmpty()) {
                UthEmptyState(
                    title = stringResource(R.string.training_point_empty_title),
                    body = stringResource(R.string.training_point_empty_body),
                )
            } else {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xxs),
                ) {
                    uiState.criteriaList.forEachIndexed { index, criteria ->
                        val criteriaProgress = if (criteria.maxScore > 0) {
                            (criteria.score.toFloat() / criteria.maxScore.toFloat()).coerceIn(0f, 1f)
                        } else {
                            0f
                        }
                        UthSegmentedListItem(
                            index = index,
                            count = uiState.criteriaList.size,
                            headlineContent = {
                                Text(
                                    text = criteria.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            },
                            supportingContent = {
                                Column {
                                    Text(
                                        text = criteria.description,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Spacer(Modifier.height(UthDimens.Spacing.Sm))
                                    LinearProgressIndicator(
                                        progress = { criteriaProgress },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(UthDimens.Size.TrainingProgressTrack),
                                        color = MaterialTheme.colorScheme.primary,
                                        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                    )
                                }
                            },
                            trailingContent = {
                                Text(
                                    text = stringResource(
                                        R.string.training_point_criteria_score,
                                        criteria.score,
                                        criteria.maxScore,
                                    ),
                                    style = MaterialTheme.typography.titleSmall.tabular(),
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            },
                        )
                    }
                }
            }

            Spacer(Modifier.height(UthDimens.Spacing.Xl + LocalUthBottomBarPadding.current))
        }
    }
}

private fun scoreBadgeTone(scorePercent: Int): BadgeTone = when {
    scorePercent >= EXCELLENT_SCORE_THRESHOLD -> BadgeTone.Success
    scorePercent >= GOOD_SCORE_THRESHOLD -> BadgeTone.Info
    scorePercent >= FAIR_SCORE_THRESHOLD -> BadgeTone.Warning
    else -> BadgeTone.Danger
}

@Composable
private fun scoreTextColor(scorePercent: Int): Color = when {
    scorePercent >= EXCELLENT_SCORE_THRESHOLD -> UthTheme.extendedColors.onSuccessContainer
    scorePercent >= GOOD_SCORE_THRESHOLD -> MaterialTheme.colorScheme.primary
    scorePercent >= FAIR_SCORE_THRESHOLD -> UthTheme.extendedColors.onWarningContainer
    else -> UthTheme.extendedColors.onDangerContainer
}

@Composable
private fun scoreIndicatorColor(scorePercent: Int): Color = when {
    scorePercent >= EXCELLENT_SCORE_THRESHOLD -> UthTheme.extendedColors.success
    scorePercent >= GOOD_SCORE_THRESHOLD -> MaterialTheme.colorScheme.primary
    scorePercent >= FAIR_SCORE_THRESHOLD -> UthTheme.extendedColors.warning
    else -> UthTheme.extendedColors.danger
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
