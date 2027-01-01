package com.giathinh.uthconnect.domain.model

import java.time.LocalDate

data class StudentAssistantRequest(
    val question: String,
    val locale: StudentAssistantLocale,
    val requestId: String,
    val context: String? = null,
    val groqConsent: Boolean = false,
    val viettelConsent: Boolean = false,
)

data class StudentAssistantResponse(
    val requestId: String,
    val status: StudentAssistantStatus,
    val topic: StudentAssistantTopic?,
    val messageCode: StudentAssistantMessageCode,
    val items: List<StudentAssistantItem>,
    val parts: List<StudentAssistantPart>,
    val actions: List<StudentAssistantAction>,
    val incomplete: Boolean,
    val degraded: Boolean,
    val context: String?,
    val appliedFilters: List<StudentAssistantAppliedFilter> = emptyList(),
    val usedGroq: Boolean = false,
    val citations: List<StudentAssistantCitation> = emptyList(),
    val aiSummary: String? = null,
    val followUps: List<String> = emptyList(),
    val regulationHint: StudentAssistantRegulationHint? = null,
    val clarificationText: String? = null,
    val rideLines: List<String> = emptyList(),
)

enum class StudentAssistantRegulationHint {
    TUITION_PRICE,
    CREDIT_MEANING,
    OWED_REGISTRATION,
}

data class StudentAssistantCitation(
    val id: String,
    val title: String,
    val url: String,
    val section: String,
    val excerpt: String,
    val verifiedOn: LocalDate,
    val effectiveFrom: LocalDate?,
    val version: String? = null,
)

data class StudentAssistantPart(
    val topic: StudentAssistantTopic,
    val status: StudentAssistantStatus,
    val messageCode: StudentAssistantMessageCode,
    val items: List<StudentAssistantItem>,
    val incomplete: Boolean,
    val appliedFilters: List<StudentAssistantAppliedFilter> = emptyList(),
)

data class StudentAssistantAppliedFilter(
    val field: StudentAssistantAppliedFilterField,
    val value: String,
    val inclusive: Boolean? = null,
    val preference: StudentAssistantFilterPreference? = null,
)

data class StudentAssistantItem(
    val id: String,
    val topic: StudentAssistantTopic,
    val title: String,
    val matchType: StudentAssistantMatchType,
    val differences: List<StudentAssistantDifference>,
    val priceVnd: Long?,
    val campus: StudentAssistantCampus?,
    val location: String?,
    val subject: String?,
    val startAt: String?,
    val endAt: String?,
    val dealType: StudentAssistantDealType?,
    val condition: StudentAssistantCondition?,
    val category: String?,
    val registrationOpen: Boolean?,
)

enum class StudentAssistantStatus {
    EXACT_MATCH,
    ALTERNATIVES,
    NO_MATCH,
    NEEDS_CLARIFICATION,
    OUT_OF_SCOPE,
    BLOCKED,
    ACCESS_DENIED,
    SOURCE_UNAVAILABLE,
    INSUFFICIENT_EVIDENCE,
    PARTIAL,
    RATE_LIMITED,
    FALLBACK,
    SYSTEM_ERROR,
}

enum class StudentAssistantTopic {
    HOUSING_SEARCH,
    EVENT_SEARCH,
    BOOK_SEARCH,
    LOST_FOUND_SEARCH,
    UTH_REGULATION,
    ASSISTANT_HELP,
    OUT_OF_SCOPE,
    BLOCKED,
    NEEDS_CLARIFICATION,
    SYSTEM_ERROR,
}

enum class StudentAssistantMessageCode {
    REQUEST_INVALID,
    REQUEST_TOO_LARGE,
    METHOD_NOT_ALLOWED,
    ASSISTANT_DISABLED,
    ACCESS_DENIED,
    REQUEST_TIMEOUT,
    CONTEXT_EXPIRED,
    CONTEXT_SINGLE_TOPIC_ONLY,
    SEARCH_CLARIFY,
    CLARIFY_MISSING_TOPIC,
    CLARIFY_MISSING_PRICE_UNIT,
    CLARIFY_INVERTED_PRICE_RANGE,
    CLARIFY_CONFLICTING_CAMPUS,
    CLARIFY_MISSING_REFERENCE,
    SEARCH_PARTIAL,
    SEARCH_NO_MATCH,
    SEARCH_ALTERNATIVES,
    SEARCH_MATCHES,
    SEARCH_MIXED_RESULTS,
    REQUEST_BLOCKED,
    OUT_OF_SCOPE,
    REGULATION_SOURCE_MATCH,
    REGULATION_SOURCE_UNAVAILABLE,
    REGULATION_INSUFFICIENT_EVIDENCE,
    ASSISTANT_HELP,
    EVENT_DETAILS_REQUIRED,
    SEARCH_UNAVAILABLE,
}

enum class StudentAssistantAppliedFilterField {
    CAMPUS,
    MIN_PRICE_VND,
    MAX_PRICE_VND,
    START_AT,
    END_AT,
    CONDITION,
    DEAL_TYPE,
    MIN_SLOTS,
    AMENITY,
    OPEN_REGISTRATION_ONLY,
}

enum class StudentAssistantFilterPreference { REQUIRED, PREFERRED }

enum class StudentAssistantAmenity {
    MEZZANINE,
    AIR_CONDITIONER,
    MACHINE_WASH,
    FREE_HOURS,
    GOVERNMENT_UTILITY_RATES,
    SECURED_PARKING,
    COOKING,
    HIGH_SPEED_WIFI,
    HOT_WATER,
    BALCONY,
    KEY_CARD,
}

enum class StudentAssistantMatchType { EXACT_MATCH, ALTERNATIVE }
enum class StudentAssistantLocale(val wireValue: String) { Vietnamese("vi"), English("en") }
enum class StudentAssistantDifference { CAMPUS, LOCATION, PRICE, AMENITY, KEYWORDS, CONDITION, DATE, TYPE, SUBJECT }
enum class StudentAssistantCampus { CS1_QUANG_TRUNG, CS2_THU_DUC, CS3_TO_KY }
enum class StudentAssistantDealType { SALE, EXCHANGE }
enum class StudentAssistantCondition { NEW, GOOD, USED }
enum class StudentAssistantAction { CHANGE_FILTERS, TRY_AGAIN }

enum class StudentAssistantFailure {
    InvalidRequest,
    InvalidResponse,
    NotAuthenticated,
    AccessDenied,
    RateLimited,
    Unavailable,
    Network,
}
