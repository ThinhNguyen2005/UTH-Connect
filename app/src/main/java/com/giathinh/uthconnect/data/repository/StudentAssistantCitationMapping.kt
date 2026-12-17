package com.giathinh.uthconnect.data.repository

import com.giathinh.uthconnect.domain.model.StudentAssistantCitation
import com.giathinh.uthconnect.domain.model.StudentAssistantItem
import com.giathinh.uthconnect.domain.model.StudentAssistantMessageCode
import com.giathinh.uthconnect.domain.model.StudentAssistantPart
import com.giathinh.uthconnect.domain.model.StudentAssistantStatus
import com.giathinh.uthconnect.domain.model.StudentAssistantTopic
import java.net.URI
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId

private const val MAX_RESPONSE_CITATIONS = 3
private const val MAX_CITATION_TITLE_LENGTH = 160
private const val MAX_CITATION_SECTION_LENGTH = 80
private const val MAX_CITATION_VERSION_LENGTH = 40
private const val MAX_CITATION_EXCERPT_LENGTH = 300
private const val DOCUMENT_SOURCE_HOST = "daotao.ut.edu.vn"
private val UTH_ZONE_ID: ZoneId = ZoneId.of("Asia/Ho_Chi_Minh")
private val ISO_LOCAL_DATE_PATTERN = Regex("^\\d{4}-\\d{2}-\\d{2}$")
private val CITATION_ID_PATTERN = Regex("^[a-z0-9-]{1,80}$")

// Mirrors Edge UNSAFE_PASSAGE so official UTH document/version codes with 8-12 digits remain valid.
private val UNSAFE_CITATION_TEXT = Regex(
    "[<>\\p{Cc}\\p{Cf}]|https?://|www\\.|[A-Z0-9._%+-]+@[A-Z0-9.-]+\\.[A-Z]{2,}|" +
        "(?<!\\d)(?:\\+?84|0)(?:[ .()\\-]*\\d){8,10}(?!\\d)",
    RegexOption.IGNORE_CASE,
)

internal fun WireResponse.mapValidatedCitations(
    mappedTopic: StudentAssistantTopic?,
    mappedStatus: StudentAssistantStatus,
    mappedMessage: StudentAssistantMessageCode,
    mappedItems: List<StudentAssistantItem>,
    mappedParts: List<StudentAssistantPart>,
): List<StudentAssistantCitation> {
    if (mappedMessage != StudentAssistantMessageCode.REGULATION_SOURCE_MATCH) {
        require(citations.isEmpty())
        return emptyList()
    }
    val isRegulationMatch = mappedTopic == StudentAssistantTopic.UTH_REGULATION &&
        mappedStatus == StudentAssistantStatus.EXACT_MATCH &&
        citations.size in 1..MAX_RESPONSE_CITATIONS
    val hasNoSearchPayload = mappedParts.isEmpty() && mappedItems.isEmpty() &&
        appliedFilters.isEmpty() && actions.isEmpty() && context == null && !incomplete
    require(isRegulationMatch && hasNoSearchPayload)
    val mapped = citations.map(WireCitation::toDomain)
    require(mapped.distinctBy(StudentAssistantCitation::id).size == mapped.size)
    return mapped
}

private fun WireCitation.toDomain(): StudentAssistantCitation {
    val uri = URI.create(url)
    require(
        uri.scheme == "https" && uri.rawAuthority == DOCUMENT_SOURCE_HOST &&
            !uri.rawPath.isNullOrBlank() && uri.rawPath != "/" && uri == uri.normalize() &&
            uri.rawQuery == null && uri.rawFragment == null,
    )
    require(CITATION_ID_PATTERN.matches(id))
    val cleanVersion = version?.requireSafeCitationText(maxLength = MAX_CITATION_VERSION_LENGTH)
    return StudentAssistantCitation(
        id = id,
        title = title.requireSafeCitationText(),
        url = url,
        section = section.requireSafeCitationText(maxLength = MAX_CITATION_SECTION_LENGTH),
        excerpt = excerpt.requireSafeCitationText(maxLength = MAX_CITATION_EXCERPT_LENGTH),
        verifiedOn = verifiedAt.toUthLocalDate(),
        effectiveFrom = effectiveFrom?.toUthLocalDate(),
        version = cleanVersion,
    )
}

private fun String.toUthLocalDate(): LocalDate = if (ISO_LOCAL_DATE_PATTERN.matches(this)) {
    LocalDate.parse(this)
} else {
    OffsetDateTime.parse(this).atZoneSameInstant(UTH_ZONE_ID).toLocalDate()
}

private fun String.requireSafeCitationText(maxLength: Int = MAX_CITATION_TITLE_LENGTH): String {
    require(isNotBlank() && length <= maxLength && !UNSAFE_CITATION_TEXT.containsMatchIn(this))
    return this
}
