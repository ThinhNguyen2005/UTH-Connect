package com.giathinh.uthconnect.presentation.studentassistant

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.component.UthCard
import com.giathinh.uthconnect.core.designsystem.component.UthMinimalTopBar
import com.giathinh.uthconnect.core.designsystem.component.UthPrimaryButton
import com.giathinh.uthconnect.core.designsystem.component.UthStatusBadge
import com.giathinh.uthconnect.core.designsystem.theme.LocalUthBottomBarPadding
import com.giathinh.uthconnect.core.designsystem.theme.UthDimens
import com.giathinh.uthconnect.domain.model.StudentAssistantAmenity
import com.giathinh.uthconnect.domain.model.StudentAssistantAppliedFilter
import com.giathinh.uthconnect.domain.model.StudentAssistantAppliedFilterField
import com.giathinh.uthconnect.domain.model.StudentAssistantCampus
import com.giathinh.uthconnect.domain.model.StudentAssistantCondition
import com.giathinh.uthconnect.domain.model.StudentAssistantDealType
import com.giathinh.uthconnect.domain.model.StudentAssistantFailure
import com.giathinh.uthconnect.domain.model.StudentAssistantFilterPreference
import com.giathinh.uthconnect.domain.model.StudentAssistantItem
import com.giathinh.uthconnect.domain.model.StudentAssistantMatchType
import com.giathinh.uthconnect.domain.model.StudentAssistantTopic
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import java.util.UUID

@Composable
fun StudentAssistantScreen(
    state: StudentAssistantUiState,
    onAction: (StudentAssistantAction) -> Unit,
    onBack: () -> Unit,
    onOpenItem: (StudentAssistantTopic, String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    Column(
        modifier = modifier.fillMaxSize().imePadding().navigationBarsPadding(),
    ) {
        UthMinimalTopBar(title = stringResource(R.string.student_assistant_title), onNavigateBack = onBack)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = UthDimens.Spacing.Lg)
                .padding(bottom = LocalUthBottomBarPadding.current),
            verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Md),
        ) {
            Text(
                text = stringResource(R.string.student_assistant_scope),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = stringResource(R.string.student_assistant_privacy),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = stringResource(R.string.student_assistant_suggestions_title),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
                verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
            ) {
                listOf(
                    R.string.student_assistant_suggestion_housing,
                    R.string.student_assistant_suggestion_event,
                    R.string.student_assistant_suggestion_book,
                ).forEach { suggestion ->
                    AssistChip(
                        onClick = {
                            onAction(StudentAssistantAction.QuestionChanged(context.getString(suggestion)))
                        },
                        label = { Text(stringResource(suggestion)) },
                        modifier = Modifier.heightIn(min = UthDimens.Size.MinTouchTarget),
                    )
                }
            }
            OutlinedTextField(
                value = state.question,
                onValueChange = { onAction(StudentAssistantAction.QuestionChanged(it)) },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.student_assistant_question_label)) },
                minLines = 2,
                maxLines = 4,
                enabled = !state.isSubmitting,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences,
                    keyboardType = KeyboardType.Text,
                    imeAction = ImeAction.Search,
                ),
                keyboardActions = KeyboardActions(onSearch = {
                    focusManager.clearFocus()
                    onAction(StudentAssistantAction.Submit)
                }),
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = UthDimens.Size.MinTouchTarget)
                    .toggleable(
                        value = state.groqConsent,
                        role = Role.Checkbox,
                        enabled = !state.isSubmitting,
                        onValueChange = { onAction(StudentAssistantAction.GroqConsentChanged(it)) },
                    )
                    .testTag("student_assistant_groq_consent"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
            ) {
                Checkbox(checked = state.groqConsent, onCheckedChange = null)
                Text(
                    text = stringResource(R.string.student_assistant_groq_consent),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.weight(1f),
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm)) {
                UthPrimaryButton(
                    text = stringResource(R.string.student_assistant_search),
                    onClick = {
                        focusManager.clearFocus()
                        onAction(StudentAssistantAction.Submit)
                    },
                    enabled = !state.isSubmitting && state.question.isNotBlank(),
                    loading = state.isSubmitting,
                    modifier = Modifier
                        .heightIn(min = UthDimens.Size.MinTouchTarget)
                        .testTag("student_assistant_search_button"),
                )
                if (state.question.isNotEmpty() || state.response != null || state.failure != null) {
                    TextButton(
                        onClick = { onAction(StudentAssistantAction.Clear) },
                        enabled = !state.isSubmitting,
                        modifier = Modifier.heightIn(min = UthDimens.Size.MinTouchTarget),
                    ) { Text(stringResource(R.string.student_assistant_new_search)) }
                }
            }
            if (state.isSubmitting) {
                Row(horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm)) {
                    CircularProgressIndicator()
                    Text(
                        text = stringResource(R.string.student_assistant_loading),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
            state.failure?.let { failure ->
                UthCard {
                    Text(stringResource(failureLabel(failure)), color = MaterialTheme.colorScheme.error)
                    if (failure == StudentAssistantFailure.Network ||
                        failure == StudentAssistantFailure.Unavailable
                    ) {
                        TextButton(
                            onClick = { onAction(StudentAssistantAction.Retry) },
                            modifier = Modifier.heightIn(min = UthDimens.Size.MinTouchTarget),
                        ) {
                            Text(stringResource(R.string.common_retry))
                        }
                    }
                }
            }
            state.response?.let { response ->
                if (state.question.isNotBlank()) {
                    UthCard(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = stringResource(R.string.student_assistant_user_label),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(state.question, style = MaterialTheme.typography.bodyLarge)
                    }
                }
                UthCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics { liveRegion = LiveRegionMode.Polite },
                ) {
                    Text(
                        text = stringResource(R.string.student_assistant_assistant_label),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.semantics { heading() },
                    )
                    UthStatusBadge(
                        text = stringResource(
                            if (response.usedGroq) {
                                R.string.student_assistant_source_groq
                            } else {
                                R.string.student_assistant_source_server
                            },
                        ),
                        tone = com.giathinh.uthconnect.core.designsystem.component.BadgeTone.Neutral,
                    )
                    Text(
                        text = stringResource(statusLabel(response.status, response.messageCode)),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    if (response.degraded) {
                        Text(
                            text = stringResource(R.string.student_assistant_degraded),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
                if (response.parts.isNotEmpty()) {
                    response.parts.forEach { part ->
                        Text(
                            text = stringResource(statusLabel(part.status, part.messageCode)),
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.semantics { heading() },
                        )
                        AppliedFilters(part.appliedFilters, part.topic)
                        part.items.forEach { item ->
                            AssistantResultCard(
                                item,
                                context.resources.configuration.locales[0],
                                onOpenItem,
                            )
                        }
                    }
                } else {
                    response.topic?.let { AppliedFilters(response.appliedFilters, it) }
                    response.items.forEach { item ->
                        AssistantResultCard(
                            item,
                            context.resources.configuration.locales[0],
                            onOpenItem,
                        )
                    }
                }
                if (response.actions.isNotEmpty() && response.items.isEmpty() &&
                    response.parts.all { it.items.isEmpty() }
                ) {
                    TextButton(
                        onClick = { onAction(StudentAssistantAction.Clear) },
                        modifier = Modifier.heightIn(min = UthDimens.Size.MinTouchTarget),
                    ) {
                        Text(stringResource(R.string.student_assistant_change_filters))
                    }
                }
            }
            Spacer(Modifier.height(UthDimens.Spacing.Lg))
        }
    }
}

@Composable
private fun AssistantResultCard(
    item: StudentAssistantItem,
    locale: Locale,
    onOpenItem: (StudentAssistantTopic, String) -> Unit,
) {
    val context = LocalContext.current
    val canOpen = item.id.isValidUuid() && item.topic in setOf(
        StudentAssistantTopic.HOUSING_SEARCH,
        StudentAssistantTopic.EVENT_SEARCH,
        StudentAssistantTopic.BOOK_SEARCH,
    )
    UthCard(
        onClick = if (canOpen) ({ onOpenItem(item.topic, item.id) }) else null,
        enabled = canOpen,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text = stringResource(topicLabel(item.topic)),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = item.title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.height(UthDimens.Spacing.Xs))
        if (item.matchType == StudentAssistantMatchType.ALTERNATIVE) {
            UthStatusBadge(
                text = stringResource(R.string.student_assistant_alternative),
                tone = com.giathinh.uthconnect.core.designsystem.component.BadgeTone.Info,
            )
        }
        ItemDetails(item, locale)
        if (item.differences.isNotEmpty()) {
            Text(
                text = stringResource(
                    R.string.student_assistant_differences,
                    item.differences.distinct().joinToString {
                        context.getString(differenceLabel(it))
                    },
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun AppliedFilters(filters: List<StudentAssistantAppliedFilter>, topic: StudentAssistantTopic) {
    if (filters.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xs)) {
        Text(
            text = stringResource(R.string.student_assistant_applied_filters) + " · " +
                stringResource(topicLabel(topic)),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
            verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xs),
        ) {
            filters.forEach { filter ->
                UthStatusBadge(
                    text = appliedFilterText(filter),
                    tone = com.giathinh.uthconnect.core.designsystem.component.BadgeTone.Info,
                )
            }
        }
    }
}

@Composable
private fun appliedFilterText(filter: StudentAssistantAppliedFilter): String {
    val locale = LocalContext.current.resources.configuration.locales[0]
    val number = java.text.NumberFormat.getNumberInstance(locale)
    val formatted = when (filter.field) {
        StudentAssistantAppliedFilterField.CAMPUS ->
            stringResource(campusLabel(StudentAssistantCampus.valueOf(filter.value)))

        StudentAssistantAppliedFilterField.MIN_PRICE_VND,
        StudentAssistantAppliedFilterField.MAX_PRICE_VND,
        StudentAssistantAppliedFilterField.MIN_SLOTS,
        -> number.format(filter.value.toLong())

        StudentAssistantAppliedFilterField.START_AT,
        StudentAssistantAppliedFilterField.END_AT,
        -> formatFilterDate(filter.value, locale)

        StudentAssistantAppliedFilterField.CONDITION ->
            stringResource(conditionLabel(StudentAssistantCondition.valueOf(filter.value)))

        StudentAssistantAppliedFilterField.DEAL_TYPE -> stringResource(dealTypeLabel(filter.value))

        StudentAssistantAppliedFilterField.AMENITY ->
            stringResource(amenityLabel(StudentAssistantAmenity.valueOf(filter.value)))

        StudentAssistantAppliedFilterField.OPEN_REGISTRATION_ONLY -> ""
    }
    val label = when (filter.field) {
        StudentAssistantAppliedFilterField.CAMPUS -> stringResource(R.string.student_assistant_filter_campus, formatted)

        StudentAssistantAppliedFilterField.MIN_PRICE_VND -> stringResource(
            when (filter.inclusive) {
                true -> R.string.student_assistant_filter_min_price_inclusive
                false -> R.string.student_assistant_filter_min_price_exclusive
                null -> R.string.student_assistant_filter_min_price_neutral
            },
            formatted,
        )

        StudentAssistantAppliedFilterField.MAX_PRICE_VND -> stringResource(
            when (filter.inclusive) {
                true -> R.string.student_assistant_filter_max_price_inclusive
                false -> R.string.student_assistant_filter_max_price_exclusive
                null -> R.string.student_assistant_filter_max_price_neutral
            },
            formatted,
        )

        StudentAssistantAppliedFilterField.START_AT -> stringResource(
            R.string.student_assistant_filter_start_at,
            formatted,
        )

        StudentAssistantAppliedFilterField.END_AT -> stringResource(
            R.string.student_assistant_filter_end_at,
            formatted,
        )

        StudentAssistantAppliedFilterField.CONDITION -> stringResource(
            R.string.student_assistant_filter_condition,
            formatted,
        )

        StudentAssistantAppliedFilterField.DEAL_TYPE -> stringResource(
            R.string.student_assistant_filter_deal_type,
            formatted,
        )

        StudentAssistantAppliedFilterField.MIN_SLOTS -> stringResource(
            R.string.student_assistant_filter_min_slots,
            formatted,
        )

        StudentAssistantAppliedFilterField.AMENITY -> stringResource(
            R.string.student_assistant_filter_amenity,
            formatted,
        )

        StudentAssistantAppliedFilterField.OPEN_REGISTRATION_ONLY ->
            stringResource(R.string.student_assistant_filter_registration)
    }
    return when (filter.preference) {
        StudentAssistantFilterPreference.REQUIRED -> stringResource(R.string.student_assistant_filter_required, label)
        StudentAssistantFilterPreference.PREFERRED -> stringResource(R.string.student_assistant_filter_preferred, label)
        null -> label
    }
}

private fun formatFilterDate(value: String, locale: Locale): String = runCatching {
    DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
        .withLocale(locale)
        .withZone(ZoneId.of("Asia/Ho_Chi_Minh"))
        .format(Instant.parse(value))
}.getOrElse { value }

@Composable
private fun ItemDetails(item: StudentAssistantItem, locale: Locale) {
    val context = LocalContext.current
    val details = buildList {
        item.priceVnd?.let {
            add(java.text.NumberFormat.getNumberInstance(locale).format(it) + " ₫")
        }
        item.campus?.let { add(stringResource(campusLabel(it))) }
        item.location?.let { add(it) }
        item.subject?.let { add(it) }
        item.category?.let { add(it) }
        item.dealType?.let { dealType ->
            val label = when (dealType) {
                StudentAssistantDealType.SALE -> R.string.student_assistant_sale
                StudentAssistantDealType.EXCHANGE -> R.string.student_assistant_exchange
            }
            add(stringResource(label))
        }
        item.condition?.let { add(stringResource(conditionLabel(it))) }
        item.startAt?.let { date -> add(formatDate(date, locale)) }
        item.registrationOpen?.let {
            add(
                context.getString(
                    if (it) {
                        R.string.student_assistant_registration_open
                    } else {
                        R.string.student_assistant_registration_closed
                    },
                ),
            )
        }
    }
    if (details.isNotEmpty()) {
        Text(
            text = details.joinToString(" • "),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private fun formatDate(value: String, locale: Locale): String = runCatching {
    DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM)
        .withLocale(locale)
        .withZone(ZoneId.of("Asia/Ho_Chi_Minh"))
        .format(Instant.parse(value))
}.getOrElse { value }

private fun String.isValidUuid(): Boolean = runCatching {
    UUID.fromString(this).toString() == lowercase(Locale.ROOT)
}.getOrDefault(false)
