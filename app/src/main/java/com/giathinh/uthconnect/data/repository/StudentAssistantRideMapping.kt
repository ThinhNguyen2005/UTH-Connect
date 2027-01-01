package com.giathinh.uthconnect.data.repository

import com.giathinh.uthconnect.domain.model.StudentAssistantStatus

internal fun WireResponse.validateRideResponse(mappedStatus: StudentAssistantStatus, limit: Int) {
    require(rideLines.size <= limit && topic == null && items.isEmpty())
    require(parts.isNullOrEmpty() && actions.isEmpty() && citations.isEmpty() && !usedGroq)
    require(context == null && aiSummary == null && clarificationText == null && followUps.isEmpty())
    require(
        when (mappedStatus) {
            StudentAssistantStatus.EXACT_MATCH -> messageCode == "SEARCH_MATCHES"
            StudentAssistantStatus.NO_MATCH -> messageCode == "SEARCH_NO_MATCH"
            StudentAssistantStatus.NEEDS_CLARIFICATION -> messageCode == "SEARCH_CLARIFY"
            else -> false
        },
    )
}
