package com.giathinh.uthconnect.data.repository

import com.giathinh.uthconnect.domain.model.StudentAssistantAmenity
import com.giathinh.uthconnect.domain.model.StudentAssistantAppliedFilter
import com.giathinh.uthconnect.domain.model.StudentAssistantAppliedFilterField
import com.giathinh.uthconnect.domain.model.StudentAssistantCampus
import com.giathinh.uthconnect.domain.model.StudentAssistantCondition
import com.giathinh.uthconnect.domain.model.StudentAssistantDealType
import com.giathinh.uthconnect.domain.model.StudentAssistantFilterPreference
import com.giathinh.uthconnect.domain.model.StudentAssistantTopic
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull
import java.time.Instant

private const val MAX_FILTER_SLOT_COUNT = 1_000L
private val PRICE_FILTERS = setOf(
    StudentAssistantAppliedFilterField.MIN_PRICE_VND,
    StudentAssistantAppliedFilterField.MAX_PRICE_VND,
)

internal fun List<WireAppliedFilter>.toDomain(topic: StudentAssistantTopic): List<StudentAssistantAppliedFilter> {
    require(map { it.field }.distinct().size == size)
    return map { wireFilter ->
        val field = wireFilter.field.toEnum<StudentAssistantAppliedFilterField>()
        val value = wireFilter.toDomainValue(field)
        require(field in allowedAppliedFilters(topic))
        require(field in PRICE_FILTERS || wireFilter.inclusive == null)
        StudentAssistantAppliedFilter(
            field,
            value,
            wireFilter.inclusive,
            wireFilter.preference?.toEnum<StudentAssistantFilterPreference>(),
        )
    }
}

private fun WireAppliedFilter.toDomainValue(field: StudentAssistantAppliedFilterField): String = when (field) {
    StudentAssistantAppliedFilterField.CAMPUS ->
        requireNotNull(value.contentOrNull) { "Invalid campus filter" }.toEnum<StudentAssistantCampus>().name

    StudentAssistantAppliedFilterField.MIN_PRICE_VND,
    StudentAssistantAppliedFilterField.MAX_PRICE_VND,
    -> requireNotNull(value.longOrNull) { "Invalid price filter" }
        .also { require(it in 0..MAX_PRICE_VND) }
        .toString()

    StudentAssistantAppliedFilterField.START_AT,
    StudentAssistantAppliedFilterField.END_AT,
    -> Instant.parse(requireNotNull(value.contentOrNull) { "Invalid date filter" }).toString()

    StudentAssistantAppliedFilterField.CONDITION ->
        requireNotNull(value.contentOrNull) { "Invalid condition filter" }.toEnum<StudentAssistantCondition>().name

    StudentAssistantAppliedFilterField.DEAL_TYPE ->
        requireNotNull(value.contentOrNull) { "Invalid deal type filter" }.toEnum<StudentAssistantDealType>().name

    StudentAssistantAppliedFilterField.MIN_SLOTS -> requireNotNull(value.longOrNull) {
        "Invalid minimum slots filter"
    }.also { require(it in 1..MAX_FILTER_SLOT_COUNT) }.toString()

    StudentAssistantAppliedFilterField.AMENITY ->
        requireNotNull(value.contentOrNull) { "Invalid amenity filter" }.toEnum<StudentAssistantAmenity>().name

    StudentAssistantAppliedFilterField.OPEN_REGISTRATION_ONLY ->
        requireNotNull(value.booleanOrNull) { "Invalid registration filter" }.toString()
}

private fun allowedAppliedFilters(
    topic: StudentAssistantTopic,
): Set<StudentAssistantAppliedFilterField> = when (topic) {
    StudentAssistantTopic.HOUSING_SEARCH -> setOf(
        StudentAssistantAppliedFilterField.CAMPUS,
        StudentAssistantAppliedFilterField.MIN_PRICE_VND,
        StudentAssistantAppliedFilterField.MAX_PRICE_VND,
        StudentAssistantAppliedFilterField.MIN_SLOTS,
        StudentAssistantAppliedFilterField.AMENITY,
    )

    StudentAssistantTopic.EVENT_SEARCH -> setOf(
        StudentAssistantAppliedFilterField.CAMPUS,
        StudentAssistantAppliedFilterField.START_AT,
        StudentAssistantAppliedFilterField.END_AT,
        StudentAssistantAppliedFilterField.OPEN_REGISTRATION_ONLY,
    )

    StudentAssistantTopic.BOOK_SEARCH -> setOf(
        StudentAssistantAppliedFilterField.MIN_PRICE_VND,
        StudentAssistantAppliedFilterField.MAX_PRICE_VND,
        StudentAssistantAppliedFilterField.CONDITION,
        StudentAssistantAppliedFilterField.DEAL_TYPE,
    )

    else -> emptySet()
}
