package com.giathinh.uthconnect.presentation.studentassistant

import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.domain.model.StudentAssistantAmenity
import com.giathinh.uthconnect.domain.model.StudentAssistantCampus
import com.giathinh.uthconnect.domain.model.StudentAssistantCondition
import com.giathinh.uthconnect.domain.model.StudentAssistantDealType
import com.giathinh.uthconnect.domain.model.StudentAssistantDifference
import com.giathinh.uthconnect.domain.model.StudentAssistantFailure
import com.giathinh.uthconnect.domain.model.StudentAssistantMessageCode
import com.giathinh.uthconnect.domain.model.StudentAssistantRegulationHint
import com.giathinh.uthconnect.domain.model.StudentAssistantResponse
import com.giathinh.uthconnect.domain.model.StudentAssistantStatus
import com.giathinh.uthconnect.domain.model.StudentAssistantTopic

internal fun amenityLabel(value: StudentAssistantAmenity): Int = when (value) {
    StudentAssistantAmenity.MEZZANINE -> R.string.student_assistant_amenity_mezzanine
    StudentAssistantAmenity.AIR_CONDITIONER -> R.string.student_assistant_amenity_air_conditioner
    StudentAssistantAmenity.MACHINE_WASH -> R.string.student_assistant_amenity_machine_wash
    StudentAssistantAmenity.FREE_HOURS -> R.string.student_assistant_amenity_free_hours
    StudentAssistantAmenity.GOVERNMENT_UTILITY_RATES -> R.string.student_assistant_amenity_government_utility_rates
    StudentAssistantAmenity.SECURED_PARKING -> R.string.student_assistant_amenity_secured_parking
    StudentAssistantAmenity.COOKING -> R.string.student_assistant_amenity_cooking
    StudentAssistantAmenity.HIGH_SPEED_WIFI -> R.string.student_assistant_amenity_high_speed_wifi
    StudentAssistantAmenity.HOT_WATER -> R.string.student_assistant_amenity_hot_water
    StudentAssistantAmenity.BALCONY -> R.string.student_assistant_amenity_balcony
    StudentAssistantAmenity.KEY_CARD -> R.string.student_assistant_amenity_key_card
}

internal fun dealTypeLabel(value: String): Int = when (StudentAssistantDealType.valueOf(value)) {
    StudentAssistantDealType.SALE -> R.string.student_assistant_sale
    StudentAssistantDealType.EXCHANGE -> R.string.student_assistant_exchange
}

internal val StudentAssistantFailure.isRetryable: Boolean
    get() = this == StudentAssistantFailure.Network || this == StudentAssistantFailure.Unavailable

internal fun StudentAssistantResponse.displayedEventCount(): Int = if (parts.isEmpty()) {
    items.count { it.topic == StudentAssistantTopic.EVENT_SEARCH }
} else {
    parts.sumOf { part -> part.items.count { it.topic == StudentAssistantTopic.EVENT_SEARCH } }
}

internal fun failureLabel(value: StudentAssistantFailure): Int = when (value) {
    StudentAssistantFailure.InvalidRequest -> R.string.student_assistant_failure_invalid
    StudentAssistantFailure.InvalidResponse -> R.string.student_assistant_failure_response
    StudentAssistantFailure.NotAuthenticated -> R.string.student_assistant_failure_auth
    StudentAssistantFailure.AccessDenied -> R.string.student_assistant_failure_denied
    StudentAssistantFailure.RateLimited -> R.string.student_assistant_failure_rate
    StudentAssistantFailure.Unavailable -> R.string.student_assistant_failure_unavailable
    StudentAssistantFailure.Network -> R.string.student_assistant_failure_network
}

internal fun StudentAssistantResponse.responseLabel(): Int = when (regulationHint) {
    StudentAssistantRegulationHint.TUITION_PRICE ->
        R.string.student_assistant_credit_price_missing
    StudentAssistantRegulationHint.CREDIT_MEANING ->
        R.string.student_assistant_credit_meaning
    StudentAssistantRegulationHint.OWED_REGISTRATION ->
        R.string.student_assistant_credit_owed_registration
    null -> statusLabel(status, messageCode)
}

internal fun statusLabel(
    status: StudentAssistantStatus,
    message: StudentAssistantMessageCode,
): Int = when (message) {
    StudentAssistantMessageCode.EVENT_DETAILS_REQUIRED ->
        R.string.student_assistant_status_event_details

    StudentAssistantMessageCode.ASSISTANT_HELP -> R.string.student_assistant_status_scope

    StudentAssistantMessageCode.REGULATION_SOURCE_MATCH -> R.string.student_assistant_document_answer

    StudentAssistantMessageCode.CLARIFY_MISSING_TOPIC -> R.string.student_assistant_status_clarify_topic

    StudentAssistantMessageCode.CLARIFY_MISSING_PRICE_UNIT -> R.string.student_assistant_status_clarify_price_unit

    StudentAssistantMessageCode.CLARIFY_INVERTED_PRICE_RANGE -> R.string.student_assistant_status_clarify_price_range

    StudentAssistantMessageCode.CLARIFY_CONFLICTING_CAMPUS -> R.string.student_assistant_status_clarify_campus

    StudentAssistantMessageCode.CLARIFY_MISSING_REFERENCE -> R.string.student_assistant_status_clarify_reference

    else -> statusLabel(status)
}

private fun statusLabel(status: StudentAssistantStatus): Int = when (status) {
    StudentAssistantStatus.NEEDS_CLARIFICATION -> R.string.student_assistant_status_clarify
    StudentAssistantStatus.OUT_OF_SCOPE -> R.string.student_assistant_status_scope
    StudentAssistantStatus.BLOCKED -> R.string.student_assistant_status_blocked
    StudentAssistantStatus.ACCESS_DENIED -> R.string.student_assistant_status_denied
    StudentAssistantStatus.RATE_LIMITED -> R.string.student_assistant_status_rate
    StudentAssistantStatus.SOURCE_UNAVAILABLE -> R.string.student_assistant_status_source
    StudentAssistantStatus.INSUFFICIENT_EVIDENCE -> R.string.student_assistant_status_evidence
    StudentAssistantStatus.PARTIAL -> R.string.student_assistant_status_partial
    StudentAssistantStatus.SYSTEM_ERROR -> R.string.student_assistant_status_error
    StudentAssistantStatus.NO_MATCH -> R.string.student_assistant_status_empty
    StudentAssistantStatus.ALTERNATIVES -> R.string.student_assistant_status_alternatives
    else -> R.string.student_assistant_status_matches
}

internal fun differenceLabel(value: StudentAssistantDifference): Int = when (value) {
    StudentAssistantDifference.CAMPUS -> R.string.student_assistant_diff_campus
    StudentAssistantDifference.LOCATION -> R.string.student_assistant_diff_location
    StudentAssistantDifference.PRICE -> R.string.student_assistant_diff_price
    StudentAssistantDifference.AMENITY -> R.string.student_assistant_diff_amenity
    StudentAssistantDifference.KEYWORDS -> R.string.student_assistant_diff_keywords
    StudentAssistantDifference.CONDITION -> R.string.student_assistant_diff_condition
    StudentAssistantDifference.DATE -> R.string.student_assistant_diff_date
    StudentAssistantDifference.TYPE -> R.string.student_assistant_diff_type
    StudentAssistantDifference.SUBJECT -> R.string.student_assistant_diff_subject
}

internal fun campusLabel(value: StudentAssistantCampus): Int = when (value) {
    StudentAssistantCampus.CS1_QUANG_TRUNG -> R.string.student_assistant_campus_1
    StudentAssistantCampus.CS2_THU_DUC -> R.string.student_assistant_campus_2
    StudentAssistantCampus.CS3_TO_KY -> R.string.student_assistant_campus_3
}

internal fun conditionLabel(value: StudentAssistantCondition): Int = when (value) {
    StudentAssistantCondition.NEW -> R.string.student_assistant_condition_new
    StudentAssistantCondition.GOOD -> R.string.student_assistant_condition_good
    StudentAssistantCondition.USED -> R.string.student_assistant_condition_used
}

internal fun topicLabel(value: StudentAssistantTopic): Int = when (value) {
    StudentAssistantTopic.HOUSING_SEARCH -> R.string.student_assistant_topic_housing
    StudentAssistantTopic.EVENT_SEARCH -> R.string.student_assistant_topic_event
    StudentAssistantTopic.BOOK_SEARCH -> R.string.student_assistant_topic_book
    StudentAssistantTopic.LOST_FOUND_SEARCH -> R.string.student_assistant_topic_lost_found
    else -> error("Only searchable result topics can be displayed")
}
