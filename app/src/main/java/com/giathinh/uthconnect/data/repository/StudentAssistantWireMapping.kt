package com.giathinh.uthconnect.data.repository

import com.giathinh.uthconnect.domain.model.StudentAssistantAction
import com.giathinh.uthconnect.domain.model.StudentAssistantCampus
import com.giathinh.uthconnect.domain.model.StudentAssistantCitation
import com.giathinh.uthconnect.domain.model.StudentAssistantDifference
import com.giathinh.uthconnect.domain.model.StudentAssistantItem
import com.giathinh.uthconnect.domain.model.StudentAssistantMatchType
import com.giathinh.uthconnect.domain.model.StudentAssistantMessageCode
import com.giathinh.uthconnect.domain.model.StudentAssistantPart
import com.giathinh.uthconnect.domain.model.StudentAssistantResponse
import com.giathinh.uthconnect.domain.model.StudentAssistantStatus
import com.giathinh.uthconnect.domain.model.StudentAssistantTopic
import kotlinx.serialization.SerializationException
import java.net.URI
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.UUID

private const val MAX_RESPONSE_ITEMS = 5
private const val MAX_RESPONSE_PARTS = 3
private const val MAX_CONTEXT_LENGTH = 3_072
internal const val MAX_PRICE_VND = 1_000_000_000L
private const val MAX_PUBLIC_TEXT_LENGTH = 160
private const val MAX_CITATION_EXCERPT_LENGTH = 300
private const val DOCUMENT_SOURCE_HOST = "daotao.ut.edu.vn"
private val CITATION_ID_PATTERN = Regex("^[a-z0-9-]{1,80}$")
private val UUID_PATTERN = Regex(
    "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[1-8][0-9a-fA-F]{3}-[89abAB][0-9a-fA-F]{3}-[0-9a-fA-F]{12}$",
)
private val UNSAFE_PUBLIC_TEXT = Regex(
    "<[^>]*>|[\\u0000-\\u001f\\u007f]|[A-Z0-9._%+-]+@[A-Z0-9.-]+\\.[A-Z]{2,}|" +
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
    if (mappedMessage == StudentAssistantMessageCode.REGULATION_SOURCE_MATCH) {
        require(
            mappedTopic == StudentAssistantTopic.UTH_REGULATION && mappedStatus == StudentAssistantStatus.EXACT_MATCH &&
                citations.size == 1 && mappedParts.isEmpty() && mappedItems.isEmpty() &&
                appliedFilters.isEmpty() && actions.isEmpty() && context == null && !incomplete,
        )
    } else {
        require(citations.isEmpty())
    }
    val mappedFilters = if (mappedTopic == null) {
        require(appliedFilters.isEmpty())
        emptyList()
    } else {
        appliedFilters.toDomain(mappedTopic)
    }
    if (mappedParts.isNotEmpty()) {
        require(
            topic == null && mappedItems.isEmpty() && appliedFilters.isEmpty() &&
                mappedParts.size in 2..MAX_RESPONSE_PARTS,
        )
        require(mappedParts.all { part -> part.items.all { item -> item.topic == part.topic } })
    } else if (topic == null) {
        require(
            mappedStatus == StudentAssistantStatus.NEEDS_CLARIFICATION &&
                mappedItems.isEmpty(),
        )
    } else {
        require(mappedItems.all { it.topic == mappedTopic })
    }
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
        citations.map(WireCitation::toDomain),
    )
}

private fun WireCitation.toDomain(): StudentAssistantCitation {
    val uri = URI.create(url)
    require(
        uri.scheme == "https" && uri.rawAuthority == DOCUMENT_SOURCE_HOST &&
            !uri.rawPath.isNullOrBlank() && uri.rawPath != "/" && uri == uri.normalize() &&
            uri.rawQuery == null && uri.rawFragment == null,
    )
    require(CITATION_ID_PATTERN.matches(id))
    version?.requireSafePublicText(maxLength = 40)
    return StudentAssistantCitation(
        id = id,
        title = title.requireSafePublicText(),
        url = url,
        section = section.requireSafePublicText(maxLength = 80),
        excerpt = excerpt.requireSafePublicText(maxLength = MAX_CITATION_EXCERPT_LENGTH),
        verifiedOn = Instant.parse(verifiedAt).atOffset(ZoneOffset.UTC).toLocalDate(),
        effectiveFrom = effectiveFrom?.let {
            if (it.length == 10) LocalDate.parse(it) else Instant.parse(it).atOffset(ZoneOffset.UTC).toLocalDate()
        },
    )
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
    if (dealType == "SALE") require(priceVnd != null)
    if (dealType == "EXCHANGE") require(priceVnd == null)
}

private fun String.requireSafePublicText(maxLength: Int = MAX_PUBLIC_TEXT_LENGTH): String {
    require(isNotBlank() && length <= maxLength && !UNSAFE_PUBLIC_TEXT.containsMatchIn(this))
    return this
}

internal inline fun <reified T : Enum<T>> String.toEnum(): T = enumValueOf(this)
