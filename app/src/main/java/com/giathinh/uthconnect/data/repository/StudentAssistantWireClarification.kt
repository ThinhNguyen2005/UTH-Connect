package com.giathinh.uthconnect.data.repository

import com.giathinh.uthconnect.domain.model.StudentAssistantStatus
import com.giathinh.uthconnect.domain.model.StudentAssistantTopic

internal fun WireResponse.validateRegulationHintEnvelope(
    mappedTopic: StudentAssistantTopic?,
    mappedStatus: StudentAssistantStatus,
    hasCitations: Boolean,
) {
    require(
        regulationHint == null || (
            mappedTopic == StudentAssistantTopic.UTH_REGULATION && !hasCitations &&
                (
                    mappedStatus == StudentAssistantStatus.INSUFFICIENT_EVIDENCE ||
                        mappedStatus == StudentAssistantStatus.SOURCE_UNAVAILABLE
                    )
            ),
    )
}

internal fun WireResponse.validatedClarification(hasEvidence: Boolean, cleanSummary: String?): String? {
    val text = clarificationText?.requireSafePublicText(MAX_AI_SUMMARY_LENGTH, UNSAFE_AI_TEXT) ?: return null
    require(!hasEvidence && parts.isNullOrEmpty() && cleanSummary == null)
    val tuitionStatus = when (status) {
        "INSUFFICIENT_EVIDENCE" -> messageCode == "REGULATION_INSUFFICIENT_EVIDENCE"
        "SOURCE_UNAVAILABLE" -> messageCode == "REGULATION_SOURCE_UNAVAILABLE"
        else -> false
    }
    val tuitionClarification = topic == "UTH_REGULATION" && regulationHint == "TUITION_PRICE" && tuitionStatus
    val academicClarification = topic == "UTH_REGULATION" && regulationHint == null &&
        (tuitionStatus || status == "NEEDS_CLARIFICATION" && messageCode == "SEARCH_CLARIFY")
    val supportedContextTopic = topic == null || topic in listOf(
        "UTH_REGULATION",
        "HOUSING_SEARCH",
        "BOOK_SEARCH",
        "EVENT_SEARCH",
        "LOST_FOUND_SEARCH",
    )
    val contextClarification = status == "NEEDS_CLARIFICATION" &&
        messageCode == "SEARCH_CLARIFY" && !context.isNullOrBlank() && supportedContextTopic
    require(tuitionClarification || contextClarification || academicClarification)
    return text
}
