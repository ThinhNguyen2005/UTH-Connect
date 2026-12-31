package com.giathinh.uthconnect.presentation.studentassistant

import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.domain.model.StudentAssistantMessageCode
import com.giathinh.uthconnect.domain.model.StudentAssistantRegulationHint
import com.giathinh.uthconnect.domain.model.StudentAssistantResponse
import com.giathinh.uthconnect.domain.model.StudentAssistantStatus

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

    StudentAssistantMessageCode.CONTEXT_EXPIRED -> R.string.student_assistant_status_context_expired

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
