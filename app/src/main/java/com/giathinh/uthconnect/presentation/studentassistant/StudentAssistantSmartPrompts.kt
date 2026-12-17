package com.giathinh.uthconnect.presentation.studentassistant

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.theme.UthDimens
import com.giathinh.uthconnect.domain.model.StudentAssistantAppliedFilterField
import com.giathinh.uthconnect.domain.model.StudentAssistantMessageCode
import com.giathinh.uthconnect.domain.model.StudentAssistantResponse
import com.giathinh.uthconnect.domain.model.StudentAssistantStatus
import com.giathinh.uthconnect.domain.model.StudentAssistantTopic
import java.text.NumberFormat
import java.util.Locale

private const val HOUSING_REFINEMENT_STEP_VND = 500_000L
private const val BOOK_REFINEMENT_STEP_VND = 50_000L
private const val MAX_REFINEMENT_PRICE_VND = 1_000_000_000L

internal sealed interface AssistantRefinementSpec {
    data class RelaxMaxPrice(
        val topic: StudentAssistantTopic,
        val newMaxVnd: Long,
    ) : AssistantRefinementSpec

    data class BroadenAllCampuses(
        val topic: StudentAssistantTopic,
    ) : AssistantRefinementSpec

    data object NextWeekEvents : AssistantRefinementSpec

    data class StarterTopic(
        val topic: StudentAssistantTopic,
    ) : AssistantRefinementSpec

    data class SuggestedFollowUp(
        val question: String,
    ) : AssistantRefinementSpec
}

internal fun StudentAssistantResponse.refinementSpecs(): List<AssistantRefinementSpec> = when {
    followUps.isNotEmpty() -> followUps.map(AssistantRefinementSpec::SuggestedFollowUp)

    isMissingTopicClarification() -> listOf(
        AssistantRefinementSpec.StarterTopic(StudentAssistantTopic.HOUSING_SEARCH),
        AssistantRefinementSpec.StarterTopic(StudentAssistantTopic.EVENT_SEARCH),
        AssistantRefinementSpec.StarterTopic(StudentAssistantTopic.BOOK_SEARCH),
    )

    status == StudentAssistantStatus.NO_MATCH && parts.isEmpty() && topic != null ->
        noMatchRefinementSpecs(requireNotNull(topic))

    else -> emptyList()
}

private fun StudentAssistantResponse.isMissingTopicClarification(): Boolean {
    val isTopicClarify = messageCode == StudentAssistantMessageCode.CLARIFY_MISSING_TOPIC ||
        messageCode == StudentAssistantMessageCode.SEARCH_CLARIFY
    return status == StudentAssistantStatus.NEEDS_CLARIFICATION && isTopicClarify
}

private fun StudentAssistantResponse.noMatchRefinementSpecs(
    currentTopic: StudentAssistantTopic,
): List<AssistantRefinementSpec> = buildList {
    relaxPriceSpec(currentTopic)?.let(::add)
    val canBroadenCampus = currentTopic == StudentAssistantTopic.HOUSING_SEARCH ||
        currentTopic == StudentAssistantTopic.EVENT_SEARCH
    if (canBroadenCampus && appliedFilters.any { it.field == StudentAssistantAppliedFilterField.CAMPUS }) {
        add(AssistantRefinementSpec.BroadenAllCampuses(currentTopic))
    }
    if (currentTopic == StudentAssistantTopic.EVENT_SEARCH) {
        add(AssistantRefinementSpec.NextWeekEvents)
    }
}

private fun StudentAssistantResponse.relaxPriceSpec(
    currentTopic: StudentAssistantTopic,
): AssistantRefinementSpec.RelaxMaxPrice? {
    val step = when (currentTopic) {
        StudentAssistantTopic.HOUSING_SEARCH -> HOUSING_REFINEMENT_STEP_VND
        StudentAssistantTopic.BOOK_SEARCH -> BOOK_REFINEMENT_STEP_VND
        else -> null
    }
    val currentMax = appliedFilters
        .firstOrNull { it.field == StudentAssistantAppliedFilterField.MAX_PRICE_VND }
        ?.value
        ?.toLongOrNull()
    return if (step != null && currentMax != null && currentMax in 1 until MAX_REFINEMENT_PRICE_VND) {
        AssistantRefinementSpec.RelaxMaxPrice(
            topic = currentTopic,
            newMaxVnd = (currentMax + step).coerceAtMost(MAX_REFINEMENT_PRICE_VND),
        )
    } else {
        null
    }
}

@Composable
internal fun smartResponseSummary(response: StudentAssistantResponse): String? {
    val currentTopic = response.topic
    val isPriceableSearchTopic = currentTopic == StudentAssistantTopic.HOUSING_SEARCH ||
        currentTopic == StudentAssistantTopic.BOOK_SEARCH
    val supportsItemSummary = response.parts.isEmpty() && response.items.isNotEmpty() && isPriceableSearchTopic
    return if (!supportsItemSummary) {
        null
    } else {
        val topicText = stringResource(topicLabel(currentTopic)).lowercase(Locale.ROOT)
        val count = response.items.size
        when (response.status) {
            StudentAssistantStatus.EXACT_MATCH ->
                pluralStringResource(R.plurals.student_assistant_summary_exact_count, count, count, topicText)

            StudentAssistantStatus.ALTERNATIVES ->
                pluralStringResource(R.plurals.student_assistant_summary_alternatives_count, count, count, topicText)

            else -> null
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AssistantRefinementChips(
    specs: List<AssistantRefinementSpec>,
    locale: Locale,
    isSubmitting: Boolean,
    onSelect: (question: String, clearContext: Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (specs.isEmpty()) return
    val numberFormat = NumberFormat.getNumberInstance(locale)
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
        verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xs),
    ) {
        specs.forEach { spec ->
            val (label, prompt, clearContext) = resolveChipAction(spec, numberFormat)
            OutlinedButton(
                onClick = { onSelect(prompt, clearContext) },
                enabled = !isSubmitting,
                contentPadding = PaddingValues(
                    horizontal = UthDimens.Spacing.Md,
                    vertical = UthDimens.Spacing.Sm,
                ),
                border = BorderStroke(UthDimens.Size.Stroke, MaterialTheme.colorScheme.outline),
                modifier = Modifier.heightIn(min = UthDimens.Size.MinTouchTarget),
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}

@Composable
private fun resolveChipAction(
    spec: AssistantRefinementSpec,
    numberFormat: NumberFormat,
): Triple<String, String, Boolean> = when (spec) {
    is AssistantRefinementSpec.RelaxMaxPrice -> {
        val formatted = numberFormat.format(spec.newMaxVnd)
        val topicNoun = stringResource(topicLabel(spec.topic))
        Triple(
            stringResource(R.string.student_assistant_refine_relax_price, formatted),
            stringResource(R.string.student_assistant_refine_relax_price_query, topicNoun, spec.newMaxVnd),
            false,
        )
    }

    is AssistantRefinementSpec.BroadenAllCampuses -> {
        val queryRes = if (spec.topic == StudentAssistantTopic.HOUSING_SEARCH) {
            R.string.student_assistant_refine_all_campuses_housing_query
        } else {
            R.string.student_assistant_refine_all_campuses_event_query
        }
        Triple(
            stringResource(R.string.student_assistant_refine_all_campuses),
            stringResource(queryRes),
            true,
        )
    }

    AssistantRefinementSpec.NextWeekEvents -> Triple(
        stringResource(R.string.student_assistant_refine_next_week_events),
        stringResource(R.string.student_assistant_refine_next_week_events_query),
        false,
    )

    is AssistantRefinementSpec.StarterTopic -> when (spec.topic) {
        StudentAssistantTopic.HOUSING_SEARCH -> Triple(
            stringResource(R.string.student_assistant_refine_topic_housing),
            stringResource(R.string.student_assistant_suggestion_housing),
            true,
        )

        StudentAssistantTopic.EVENT_SEARCH -> Triple(
            stringResource(R.string.student_assistant_refine_topic_event),
            stringResource(R.string.student_assistant_suggestion_event),
            true,
        )

        else -> Triple(
            stringResource(R.string.student_assistant_refine_topic_book),
            stringResource(R.string.student_assistant_suggestion_book),
            true,
        )
    }

    is AssistantRefinementSpec.SuggestedFollowUp -> Triple(
        spec.question,
        spec.question,
        false,
    )
}

@Composable
internal fun AssistantActiveContextBar(
    isSubmitting: Boolean,
    onDismissContext: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("student_assistant_active_context_bar"),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = UthDimens.Spacing.Lg, vertical = UthDimens.Spacing.Xxs),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
        ) {
            Text(
                text = stringResource(R.string.student_assistant_active_context_banner),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            TextButton(
                onClick = onDismissContext,
                enabled = !isSubmitting,
                contentPadding = PaddingValues(horizontal = UthDimens.Spacing.Sm),
                modifier = Modifier
                    .heightIn(min = UthDimens.Size.MinTouchTarget)
                    .testTag("student_assistant_clear_context_button"),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xxs),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = null,
                        modifier = Modifier.size(UthDimens.Size.IconInline),
                    )
                    Text(
                        text = stringResource(R.string.student_assistant_clear_context),
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            }
        }
    }
}
