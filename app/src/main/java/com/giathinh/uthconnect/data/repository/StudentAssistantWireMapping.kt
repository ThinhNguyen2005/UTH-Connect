package com.giathinh.uthconnect.data.repository

import com.giathinh.uthconnect.domain.model.StudentAssistantAction
import com.giathinh.uthconnect.domain.model.StudentAssistantCampus
import com.giathinh.uthconnect.domain.model.StudentAssistantCitation
import com.giathinh.uthconnect.domain.model.StudentAssistantDifference
import com.giathinh.uthconnect.domain.model.StudentAssistantItem
import com.giathinh.uthconnect.domain.model.StudentAssistantMatchType
import com.giathinh.uthconnect.domain.model.StudentAssistantMessageCode
import com.giathinh.uthconnect.domain.model.StudentAssistantPart
import com.giathinh.uthconnect.domain.model.StudentAssistantRegulationHint
import com.giathinh.uthconnect.domain.model.StudentAssistantResponse
import com.giathinh.uthconnect.domain.model.StudentAssistantStatus
import com.giathinh.uthconnect.domain.model.StudentAssistantTopic
import kotlinx.serialization.SerializationException
import java.time.Instant
import java.util.UUID

private const val MAX_RESPONSE_ITEMS = 5
private const val MAX_RESPONSE_PARTS = 3
private const val MAX_CONTEXT_LENGTH = 3_072
internal const val MAX_PRICE_VND = 1_000_000_000L
private const val MAX_PUBLIC_TEXT_LENGTH = 160
internal const val MAX_AI_SUMMARY_LENGTH = 360
private const val MAX_ACADEMIC_SUMMARY_LENGTH = 1_000
private const val MAX_FOLLOW_UP_LENGTH = 90
private const val MAX_FOLLOW_UPS = 3
private val UUID_PATTERN = Regex(
    "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[1-8][0-9a-fA-F]{3}-[89abAB][0-9a-fA-F]{3}-[0-9a-fA-F]{12}$",
)
private val UNSAFE_PUBLIC_TEXT = Regex(
    "<[^>]*>|[\\u0000-\\u001f\\u007f]|[A-Z0-9._%+-]+@[A-Z0-9.-]+\\.[A-Z]{2,}|" +
        "(?:\\+?84|0)(?:[ .()\\-]*\\d){8,10}|\\b\\d{8,12}\\b",
    RegexOption.IGNORE_CASE,
)
internal val UNSAFE_AI_TEXT = Regex(
    "<[^>]*>|[\\u0000-\\u001f\\u007f]|https?://|www\\.|[A-Z0-9._%+-]+@[A-Z0-9.-]+\\.[A-Z]{2,}|" +
        "(?:\\+?84|0)(?:[ .()\\-]*\\d){8,10}|\\b\\d{8,12}\\b",
    RegexOption.IGNORE_CASE,
)

internal fun WireResponse.toDomain(expectedRequestId: String): StudentAssistantResponse {
    require(version == 1 && UUID_PATTERN.matches(requestId))
    require(requestId.equals(expectedRequestId, ignoreCase = true))
    UUID.fromString(requestId)
    val mappedParts = parts.orEmpty().map(WirePart::toDomain)
    val mappedItems = items.map(WireItem::toDomain)
    require(mappedItems.size + mappedParts.sumOf { it.items.size } <= MAX_RESPONSE_ITEMS)
    require(context == null || context.length <= MAX_CONTEXT_LENGTH)
    require(actions.distinct().size == actions.size)
    val mappedTopic = topic?.toEnum<StudentAssistantTopic>()
    val mappedStatus = status.toEnum<StudentAssistantStatus>()
    val mappedMessage = messageCode.toEnum<StudentAssistantMessageCode>()
    val mappedCitations = mapValidatedCitations(
        mappedTopic = mappedTopic,
        mappedStatus = mappedStatus,
        mappedMessage = mappedMessage,
        mappedItems = mappedItems,
        mappedParts = mappedParts,
    )
    val (mappedSummary, mappedFollowUps, mappedClarification) = mapValidatedAiAnswer(
        mappedStatus = mappedStatus,
        mappedCitations = mappedCitations,
        mappedItems = mappedItems,
    )
    val mappedFilters = if (mappedTopic == null) {
        require(appliedFilters.isEmpty())
        emptyList()
    } else {
        appliedFilters.toDomain(mappedTopic)
    }
    validateEnvelopeShape(mappedTopic, mappedStatus, mappedItems, mappedParts)
    validateRegulationHintEnvelope(mappedTopic, mappedStatus, mappedCitations.isNotEmpty())
    return StudentAssistantResponse(
        requestId,
        mappedStatus,
        mappedTopic,
        mappedMessage,
        mappedItems,
        mappedParts,
        actions.map { it.toEnum<StudentAssistantAction>() },
        incomplete,
        degraded,
        context,
        mappedFilters,
        usedGroq,
        mappedCitations,
        mappedSummary,
        mappedFollowUps,
        regulationHint?.toEnum<StudentAssistantRegulationHint>(),
        mappedClarification,
    )
}

private fun WireResponse.validateEnvelopeShape(
    mappedTopic: StudentAssistantTopic?,
    mappedStatus: StudentAssistantStatus,
    mappedItems: List<StudentAssistantItem>,
    mappedParts: List<StudentAssistantPart>,
) {
    if (mappedParts.isNotEmpty()) {
        require(
            topic == null && mappedItems.isEmpty() && appliedFilters.isEmpty() &&
                mappedParts.size in 2..MAX_RESPONSE_PARTS,
        )
        require(mappedParts.all { part -> part.items.all { item -> item.topic == part.topic } })
    } else if (topic == null) {
        require(mappedStatus == StudentAssistantStatus.NEEDS_CLARIFICATION && mappedItems.isEmpty())
    } else {
        require(mappedItems.all { it.topic == mappedTopic })
    }
}

private fun WireResponse.mapValidatedAiAnswer(
    mappedStatus: StudentAssistantStatus,
    mappedCitations: List<StudentAssistantCitation>,
    mappedItems: List<StudentAssistantItem>,
): Triple<String?, List<String>, String?> {
    val isGroundedMatch = mappedStatus == StudentAssistantStatus.EXACT_MATCH ||
        mappedStatus == StudentAssistantStatus.ALTERNATIVES
    val hasEvidence = mappedCitations.isNotEmpty() || mappedItems.isNotEmpty()
    val academicEvidence = topic == "UTH_REGULATION" && mappedStatus == StudentAssistantStatus.EXACT_MATCH &&
        mappedCitations.isNotEmpty() && mappedItems.isEmpty() && parts.isNullOrEmpty()
    val summaryLimit = if (academicEvidence) MAX_ACADEMIC_SUMMARY_LENGTH else MAX_AI_SUMMARY_LENGTH
    val cleanSummary = aiSummary?.requireSafePublicText(summaryLimit, UNSAFE_AI_TEXT)
    require(cleanSummary == null || (isGroundedMatch && hasEvidence))
    val cleanFollowUps = followUps.map { it.requireSafePublicText(MAX_FOLLOW_UP_LENGTH, UNSAFE_AI_TEXT) }
    require(cleanFollowUps.size <= MAX_FOLLOW_UPS && cleanFollowUps.distinct().size == cleanFollowUps.size)
    val cleanClarification = validatedClarification(hasEvidence, cleanSummary)
    return Triple(cleanSummary, cleanFollowUps, cleanClarification)
}

private fun WirePart.toDomain(): StudentAssistantPart {
    val mappedTopic = topic.toEnum<StudentAssistantTopic>()
    return StudentAssistantPart(
        topic = mappedTopic,
        status = status.toEnum(),
        messageCode = messageCode.toEnum(),
        items = items.map(WireItem::toDomain).also { mapped ->
            require(mapped.all { it.topic == mappedTopic })
        },
        incomplete = incomplete,
        appliedFilters = appliedFilters.toDomain(mappedTopic),
    )
}

private fun WireItem.toDomain(): StudentAssistantItem {
    require(UUID_PATTERN.matches(id))
    UUID.fromString(id)
    val cleanTitle = title.requireSafePublicText()
    val cleanLocation = location?.requireSafePublicText()
    val cleanSubject = subject?.requireSafePublicText()
    val cleanCategory = category?.requireSafePublicText()
    require(differences.distinct().size == differences.size)
    require(
        (matchType.toEnum<StudentAssistantMatchType>() == StudentAssistantMatchType.EXACT_MATCH) ==
            differences.isEmpty(),
    )
    require(priceVnd == null || priceVnd in 1..MAX_PRICE_VND)
    return when (topic.toEnum<StudentAssistantTopic>()) {
        StudentAssistantTopic.HOUSING_SEARCH -> toHousingItem(cleanTitle, cleanLocation)

        StudentAssistantTopic.EVENT_SEARCH -> toEventItem(cleanTitle, cleanLocation, cleanCategory)

        StudentAssistantTopic.BOOK_SEARCH -> toBookItem(cleanTitle, cleanSubject)

        StudentAssistantTopic.LOST_FOUND_SEARCH -> {
            require(kind == "LOST" || kind == "FOUND")
            require(priceVnd == null && campus == null && subject == null && startAt == null && endAt == null)
            StudentAssistantItem(
                id = id,
                topic = StudentAssistantTopic.LOST_FOUND_SEARCH,
                title = cleanTitle,
                matchType = matchType.toEnum(),
                differences = differences.map { it.toEnum<StudentAssistantDifference>() },
                priceVnd = null,
                campus = null,
                location = cleanLocation,
                subject = null,
                startAt = null,
                endAt = null,
                dealType = null,
                condition = null,
                category = cleanCategory,
                registrationOpen = null,
            )
        }

        else -> throw SerializationException("Unsupported item topic")
    }
}

private fun WireItem.toHousingItem(title: String, location: String?) = StudentAssistantItem(
    id = id,
    topic = StudentAssistantTopic.HOUSING_SEARCH,
    title = title,
    matchType = matchType.toEnum(),
    differences = differences.map { it.toEnum<StudentAssistantDifference>() },
    priceVnd = priceVnd.also { require(it != null && it in 1..MAX_PRICE_VND) },
    campus = campus?.toEnum<StudentAssistantCampus>().also { require(it != null) },
    location = location,
    subject = null,
    startAt = null,
    endAt = null,
    dealType = null,
    condition = null,
    category = null,
    registrationOpen = null,
).also {
    require(
        startAt == null && endAt == null && dealType == null && subject == null && condition == null &&
            category == null && registrationOpen == null,
    )
}

private fun WireItem.toEventItem(title: String, location: String?, category: String?) = StudentAssistantItem(
    id = id,
    topic = StudentAssistantTopic.EVENT_SEARCH,
    title = title,
    matchType = matchType.toEnum(),
    differences = differences.map { it.toEnum<StudentAssistantDifference>() },
    priceVnd = null,
    campus = campus?.toEnum(),
    location = location,
    subject = null,
    startAt = startAt?.let { Instant.parse(it).toString() }.also { require(it != null) },
    endAt = endAt?.let { Instant.parse(it).toString() }.also { require(it != null) },
    dealType = null,
    condition = null,
    category = category,
    registrationOpen = registrationOpen.also { require(it != null) },
).also { require(dealType == null && subject == null && condition == null && priceVnd == null) }

private fun WireItem.toBookItem(title: String, subject: String?) = StudentAssistantItem(
    id = id,
    topic = StudentAssistantTopic.BOOK_SEARCH,
    title = title,
    matchType = matchType.toEnum(),
    differences = differences.map { it.toEnum<StudentAssistantDifference>() },
    priceVnd = priceVnd,
    campus = null,
    location = null,
    subject = subject.also { require(it != null) },
    startAt = null,
    endAt = null,
    dealType = dealType.also { require(it != null) }?.toEnum(),
    condition = condition.also { require(it != null) }?.toEnum(),
    category = null,
    registrationOpen = null,
).also {
    require(
        campus == null && location == null && category == null && registrationOpen == null &&
            startAt == null && endAt == null,
    )
}

internal fun String.requireSafePublicText(
    maxLength: Int = MAX_PUBLIC_TEXT_LENGTH,
    disallowed: Regex = UNSAFE_PUBLIC_TEXT,
): String {
    require(isNotBlank() && length <= maxLength && !disallowed.containsMatchIn(this))
    return this
}

internal inline fun <reified T : Enum<T>> String.toEnum(): T = enumValueOf(this)
