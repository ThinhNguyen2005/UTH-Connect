package com.giathinh.uthconnect.presentation.studentassistant

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.component.BadgeTone
import com.giathinh.uthconnect.core.designsystem.component.UthCard
import com.giathinh.uthconnect.core.designsystem.component.UthStatusBadge
import com.giathinh.uthconnect.core.designsystem.theme.UthDimens
import com.giathinh.uthconnect.domain.model.StudentAssistantAmenity
import com.giathinh.uthconnect.domain.model.StudentAssistantAppliedFilter
import com.giathinh.uthconnect.domain.model.StudentAssistantAppliedFilterField
import com.giathinh.uthconnect.domain.model.StudentAssistantCampus
import com.giathinh.uthconnect.domain.model.StudentAssistantCitation
import com.giathinh.uthconnect.domain.model.StudentAssistantCondition
import com.giathinh.uthconnect.domain.model.StudentAssistantDealType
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
internal fun AssistantCitationContent(
    citation: StudentAssistantCitation,
    locale: Locale,
    onOpenSource: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val openSourceLabel = stringResource(R.string.student_assistant_document_open_source)
    val dateFormatter = remember(locale) {
        DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale)
    }
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(
            modifier = Modifier.padding(UthDimens.Spacing.Md),
            verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xs),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
            ) {
                Box(
                    modifier = Modifier
                        .width(UthDimens.Size.TimelineStripe)
                        .fillMaxHeight()
                        .background(MaterialTheme.colorScheme.primary, UthDimens.Radius.SmShape),
                )
                Text(
                    text = citation.excerpt,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
            }
            Text(
                text = citation.section,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
                verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xs),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                citation.version?.let { version ->
                    UthStatusBadge(
                        text = stringResource(R.string.student_assistant_document_version, version),
                        tone = BadgeTone.Neutral,
                        icon = null,
                    )
                }
                Text(
                    text = stringResource(
                        R.string.student_assistant_document_verified_on,
                        dateFormatter.format(citation.verifiedOn),
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                citation.effectiveFrom?.let { effectiveFrom ->
                    Text(
                        text = stringResource(
                            R.string.student_assistant_document_effective_from,
                            dateFormatter.format(effectiveFrom),
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            TextButton(
                onClick = { onOpenSource(citation.url) },
                contentPadding = PaddingValues(vertical = UthDimens.Spacing.Sm),
                modifier = Modifier
                    .heightIn(min = UthDimens.Size.MinTouchTarget)
                    .semantics { onClick(label = openSourceLabel, action = null) },
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xs),
                ) {
                    Text(
                        text = citation.title,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        modifier = Modifier.size(UthDimens.Size.IconInline),
                    )
                }
            }
        }
    }
}

@Composable
internal fun AssistantResultCard(
    item: StudentAssistantItem,
    locale: Locale,
    onOpenItem: (StudentAssistantTopic, String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val canOpen = item.id.isValidUuid() && item.topic in setOf(
        StudentAssistantTopic.HOUSING_SEARCH,
        StudentAssistantTopic.EVENT_SEARCH,
        StudentAssistantTopic.BOOK_SEARCH,
        StudentAssistantTopic.LOST_FOUND_SEARCH,
    )
    UthCard(
        onClick = if (canOpen) ({ onOpenItem(item.topic, item.id) }) else null,
        enabled = canOpen,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(UthDimens.Size.NotificationIconContainer)
                    .background(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = UthDimens.Radius.UtilityIconShape,
                    ),
            ) {
                Icon(
                    painter = painterResource(topicIconRes(item.topic)),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(UthDimens.Size.IconInline),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(topicLabel(item.topic)),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (canOpen) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (item.matchType == StudentAssistantMatchType.ALTERNATIVE) {
            Spacer(Modifier.height(UthDimens.Spacing.Sm))
            UthStatusBadge(
                text = stringResource(R.string.student_assistant_alternative),
                tone = BadgeTone.Info,
                icon = null,
            )
        }
        Spacer(Modifier.height(UthDimens.Spacing.Xs))
        ItemDetails(item, locale)
        if (item.differences.isNotEmpty()) {
            Spacer(Modifier.height(UthDimens.Spacing.Xs))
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

@DrawableRes
private fun topicIconRes(topic: StudentAssistantTopic): Int = when (topic) {
    StudentAssistantTopic.HOUSING_SEARCH -> R.drawable.ic_utilities_housing
    StudentAssistantTopic.EVENT_SEARCH -> R.drawable.ic_utilities_events
    StudentAssistantTopic.BOOK_SEARCH -> R.drawable.ic_utilities_books
    StudentAssistantTopic.LOST_FOUND_SEARCH -> R.drawable.ic_utilities_lost_found
    else -> R.drawable.ic_student_assistant
}

@Composable
internal fun AppliedFilters(
    filters: List<StudentAssistantAppliedFilter>,
    topic: StudentAssistantTopic,
    modifier: Modifier = Modifier,
) {
    if (filters.isEmpty()) return
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xs),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.student_assistant_applied_filters),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = stringResource(R.string.common_meta_separator) + " " + stringResource(topicLabel(topic)),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
            verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xs),
        ) {
            filters.forEach { filter ->
                UthStatusBadge(
                    text = appliedFilterText(filter),
                    tone = BadgeTone.Info,
                    icon = null,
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
        val campusText = item.campus?.let { stringResource(campusLabel(it)) }
        campusText?.let(::add)
        item.location?.takeUnless { locationDuplicatesCampus(it, item.campus, campusText) }?.let(::add)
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

private fun locationDuplicatesCampus(
    location: String,
    campus: StudentAssistantCampus?,
    localizedCampus: String?,
): Boolean {
    if (localizedCampus != null && location.equals(localizedCampus, ignoreCase = true)) return true
    val canonicalLabel = when (campus) {
        StudentAssistantCampus.CS1_QUANG_TRUNG -> "CS1 · Võ Oanh"
        StudentAssistantCampus.CS2_THU_DUC -> "CS2 · Thủ Đức"
        StudentAssistantCampus.CS3_TO_KY -> "CS3 · Tô Ký"
        null -> null
    }
    return canonicalLabel != null && location.equals(canonicalLabel, ignoreCase = true)
}

private fun String.isValidUuid(): Boolean = runCatching {
    UUID.fromString(this).toString() == lowercase(Locale.ROOT)
}.getOrDefault(false)
