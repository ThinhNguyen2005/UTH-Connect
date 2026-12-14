package com.giathinh.uthconnect.data.repository

import com.giathinh.uthconnect.domain.model.StudentAssistantAppliedFilterField
import com.giathinh.uthconnect.domain.model.StudentAssistantResponse
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StudentAssistantResponseParserTest {
    private val requestId = "123e4567-e89b-42d3-a456-426614174000"

    @Test
    fun `parses public housing event and book item fields`() {
        val response = parse(
            status = "PARTIAL",
            messageCode = "SEARCH_MIXED_RESULTS",
            topic = null,
            parts = listOf(housingPart(), eventPart(), bookPart()),
        )

        val items = response.parts.flatMap { it.items }
        assertEquals(3, items.size)
        assertEquals("Quận 12", items[0].location)
        assertEquals(true, items[1].registrationOpen)
        assertEquals("Học thuật", items[1].category)
        assertEquals("Toán", items[2].subject)
        assertEquals("SALE", items[2].dealType?.name)
    }

    @Test
    fun `reads optional Groq source flag and defaults it to server search`() {
        assertEquals(false, parse().usedGroq)
        assertEquals(true, parse(usedGroq = true).usedGroq)
    }

    @Test
    fun `accepts clarification without a topic and preserves no item invariant`() {
        val response = parse(
            status = "NEEDS_CLARIFICATION",
            messageCode = "CONTEXT_EXPIRED",
            topic = null,
            items = emptyList(),
        )

        assertNull(response.topic)
        assertEquals("NEEDS_CLARIFICATION", response.status.name)
        assertEquals(emptyList<Any>(), response.items)
    }

    @Test
    fun `parses event detail guidance and canonical applied filters`() {
        val guidance = parse(
            status = "EXACT_MATCH",
            messageCode = "EVENT_DETAILS_REQUIRED",
            topic = "ASSISTANT_HELP",
        )
        assertEquals("EVENT_DETAILS_REQUIRED", guidance.messageCode.name)
        assertEquals("ASSISTANT_HELP", guidance.topic?.name)

        val filtered = parse(
            topic = "HOUSING_SEARCH",
            appliedFilters = listOf(
                """{"field":"CAMPUS","value":"CS2_THU_DUC"}""",
                """{"field":"MAX_PRICE_VND","value":2000000,"inclusive":false,"preference":"PREFERRED"}""",
            ),
        )
        assertEquals(StudentAssistantAppliedFilterField.CAMPUS, filtered.appliedFilters[0].field)
        assertEquals("CS2_THU_DUC", filtered.appliedFilters[0].value)
        assertEquals(StudentAssistantAppliedFilterField.MAX_PRICE_VND, filtered.appliedFilters[1].field)
        assertEquals("2000000", filtered.appliedFilters[1].value)
        assertEquals(false, filtered.appliedFilters[1].inclusive)
        assertEquals("PREFERRED", filtered.appliedFilters[1].preference?.name)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `rejects mismatched request id`() {
        parse(requestId = "123e4567-e89b-42d3-a456-426614174099")
    }

    @Test(expected = IllegalArgumentException::class)
    fun `rejects unknown status enum`() {
        parse(status = "PREDICTED")
    }

    @Test(expected = IllegalArgumentException::class)
    fun `rejects contact details in public result text`() {
        parse(
            items = listOf(
                """{
                    "id":"123e4567-e89b-42d3-a456-426614174001",
                    "topic":"HOUSING_SEARCH",
                    "title":"Call 0912345678",
                    "matchType":"EXACT_MATCH",
                    "differences":[],
                    "priceVnd":3500000,
                    "campus":"CS1_QUANG_TRUNG"
                }
                """.trimIndent(),
            ),
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun `rejects item fields that do not belong to its topic`() {
        parse(
            items = listOf(
                """{
                    "id":"123e4567-e89b-42d3-a456-426614174001",
                    "topic":"HOUSING_SEARCH",
                    "title":"Phòng",
                    "matchType":"EXACT_MATCH",
                    "differences":[],
                    "priceVnd":3500000,
                    "campus":"CS1_QUANG_TRUNG",
                    "registrationOpen":true
                }
                """.trimIndent(),
            ),
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun `rejects applied filters that do not belong to their topic`() {
        parse(
            topic = "HOUSING_SEARCH",
            appliedFilters = listOf("""{"field":"START_AT","value":"2026-12-14T00:00:00Z"}"""),
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun `rejects items from another topic inside a response part`() {
        parse(
            status = "PARTIAL",
            messageCode = "SEARCH_MIXED_RESULTS",
            topic = null,
            parts = listOf(
                part(
                    "HOUSING_SEARCH",
                    """{
                        "id":"123e4567-e89b-42d3-a456-426614174004",
                        "topic":"BOOK_SEARCH",
                        "title":"Giáo trình",
                        "matchType":"EXACT_MATCH",
                        "differences":[],
                        "subject":"Toán",
                        "dealType":"SALE",
                        "condition":"GOOD",
                        "priceVnd":120000
                    }""",
                ),
                bookPart(),
            ),
        )
    }

    private fun parse(
        requestId: String = this.requestId,
        status: String = "EXACT_MATCH",
        messageCode: String = "SEARCH_MATCHES",
        topic: String? = "HOUSING_SEARCH",
        items: List<String> = emptyList(),
        parts: List<String> = emptyList(),
        appliedFilters: List<String> = emptyList(),
        usedGroq: Boolean? = null,
    ): StudentAssistantResponse {
        val payload = buildJsonObject {
            put("version", 1)
            put("requestId", requestId)
            put("status", status)
            put("messageCode", messageCode)
            put("topic", topic?.let(::JsonPrimitive) ?: JsonNull)
            put("items", items.toJsonArray())
            put("parts", parts.toJsonArray())
            put("appliedFilters", appliedFilters.toJsonArray())
            put("citations", JsonArray(emptyList()))
            put("actions", JsonArray(emptyList()))
            put("incomplete", false)
            put("degraded", false)
            usedGroq?.let { put("usedGroq", it) }
        }
        return parseStudentAssistantResponse(payload, this.requestId)
    }

    private fun List<String>.toJsonArray() = buildJsonArray {
        forEach { add(Json.parseToJsonElement(it)) }
    }

    private fun part(topic: String, item: String, status: String = "EXACT_MATCH") = """{
            "topic":"$topic",
            "status":"$status",
            "messageCode":"SEARCH_MATCHES",
            "items":[$item],
            "incomplete":false
        }
    """.trimIndent()

    private fun housingPart() = part(
        "HOUSING_SEARCH",
        """{
            "id":"123e4567-e89b-42d3-a456-426614174001",
            "topic":"HOUSING_SEARCH",
            "title":"Phòng gần trường",
            "matchType":"EXACT_MATCH",
            "differences":[],
            "priceVnd":3500000,
            "campus":"CS1_QUANG_TRUNG",
            "location":"Quận 12"
        }""",
    )

    private fun eventPart() = part(
        "EVENT_SEARCH",
        """{
            "id":"123e4567-e89b-42d3-a456-426614174002",
            "topic":"EVENT_SEARCH",
            "title":"Ngày hội",
            "matchType":"ALTERNATIVE",
            "differences":["DATE"],
            "startAt":"2026-12-14T08:00:00Z",
            "endAt":"2026-12-14T10:00:00Z",
            "registrationOpen":true,
            "category":"Học thuật"
        }""",
        "ALTERNATIVES",
    )

    private fun bookPart() = part(
        "BOOK_SEARCH",
        """{
            "id":"123e4567-e89b-42d3-a456-426614174003",
            "topic":"BOOK_SEARCH",
            "title":"Giáo trình",
            "matchType":"EXACT_MATCH",
            "differences":[],
            "subject":"Toán",
            "dealType":"SALE",
            "condition":"GOOD",
            "priceVnd":120000
        }""",
    )
}
