package com.giathinh.uthconnect.data.repository

import com.giathinh.uthconnect.domain.model.StudentAssistantAppliedFilterField
import com.giathinh.uthconnect.domain.model.StudentAssistantMessageCode
import com.giathinh.uthconnect.domain.model.StudentAssistantRegulationHint
import com.giathinh.uthconnect.domain.model.StudentAssistantResponse
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import java.time.LocalDate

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

    @Test
    fun `parses the approved extract and its official citation`() {
        val result = documentResponse(listOf(citation()))
        val source = result.citations.single()

        assertEquals("fixture-only", source.id)
        assertEquals("Đăng ký tại cổng sinh viên minh họa.", source.excerpt)
        assertEquals("https://daotao.ut.edu.vn/fixture/", source.url)
        assertEquals("fixture-1", source.version)
        assertEquals(LocalDate.of(2026, 12, 16), source.verifiedOn)
        assertEquals(LocalDate.of(2026, 12, 17), source.effectiveFrom)
    }

    @Test
    fun `resolves citation dates in Vietnam timezone and allows official numeric document codes`() {
        val citationJson = """
            {
                "id": "decision-20261216",
                "title": "Quyết định 20261216 về giấy xác nhận",
                "url": "https://daotao.ut.edu.vn/quyet-dinh-20261216/",
                "section": "Điều 12456789",
                "excerpt": "Theo mã văn bản 2026121699, sinh viên đăng ký trực tuyến trên cổng học vụ.",
                "verifiedAt": "2026-12-16T01:00:00+07:00",
                "effectiveFrom": "2026-12-15T18:30:00Z",
                "version": "20261216"
            }
        """.trimIndent()

        val source = documentResponse(listOf(citationJson)).citations.single()

        assertEquals("20261216", source.version)
        assertEquals(LocalDate.of(2026, 12, 16), source.verifiedOn)
        assertEquals(LocalDate.of(2026, 12, 16), source.effectiveFrom)

        listOf(
            "Liên hệ 0912345678 để nhận giấy.",
            "Gửi hồ sơ qua student@ut.edu.vn.",
            "Mở https://daotao.ut.edu.vn/khac để tải.",
        ).forEach { unsafeExcerpt ->
            assertThrows(IllegalArgumentException::class.java) {
                documentResponse(listOf(citation(excerpt = unsafeExcerpt)))
            }
        }
    }

    @Test
    fun `rejects citation links outside the exact approved origin`() {
        listOf(
            "http://daotao.ut.edu.vn/fixture/",
            "https://daotao.ut.edu.vn.example.org/fixture/",
            "https://daotao.ut.edu.vn:8443/fixture/",
            "https://daotao.ut.edu.vn/fixture/?redirect=external",
        ).forEach { url ->
            assertThrows(IllegalArgumentException::class.java) {
                documentResponse(listOf(citation(url)))
            }
        }
    }

    @Test
    fun `accepts one to three citations on a successful document answer and rejects out-of-range counts`() {
        assertThrows(IllegalArgumentException::class.java) { documentResponse(emptyList()) }
        assertEquals(2, documentResponse(listOf(citation(), citation(id = "fixture-two"))).citations.size)
        assertEquals(
            3,
            documentResponse(
                listOf(citation(), citation(id = "fixture-two"), citation(id = "fixture-three")),
            ).citations.size,
        )
        assertThrows(IllegalArgumentException::class.java) {
            documentResponse(
                listOf(
                    citation(),
                    citation(id = "fixture-two"),
                    citation(id = "fixture-three"),
                    citation(id = "fixture-four"),
                ),
            )
        }
        assertThrows(IllegalArgumentException::class.java) { parse(citations = listOf(citation())) }
    }

    @Test
    fun `accepts a document answer with insufficient evidence and no citations`() {
        val result = parse(
            topic = "UTH_REGULATION",
            status = "INSUFFICIENT_EVIDENCE",
            messageCode = "REGULATION_INSUFFICIENT_EVIDENCE",
        )
        assertEquals(emptyList<Any>(), result.citations)
    }

    @Test
    fun `parses production corpus citations with percent-encoded UTH URLs null effectiveFrom and bare portal domain`() {
        val qd750Url = "https://daotao.ut.edu.vn/userfiles/files/Quy%20che/Quy%20dinh%20cua%20Truong/" +
            "2021-Quyet%20dinh%20ban%20hanh%20Quy%20che%20dao%20tao%20tin%20chi%20theo%20thong%20thu%2008.pdf"
        val qd750Citation = """
            {
                "id": "uth-aca-008-b",
                "title": "Quyết định 750/QĐ-ĐHGTVT • Quy định đào tạo trình độ đại học chính quy",
                "url": "$qd750Url",
                "section": "Điều 13, khoản 2, điểm a; tr. 11 • Áp dụng khóa K2021–K2025",
                "excerpt": "a) Loại đạt (được tính vào điểm trung bình chung tích lũy): A (8,5 – 10) : Giỏi;",
                "verifiedAt": "2026-12-17T00:00:00+07:00",
                "version": "750/QĐ-ĐHGTVT (2021) • K2021–K2025"
            }
        """.trimIndent()
        val certCitation = """
            {
                "id": "uth-doc-001",
                "title": "Hướng dẫn đăng ký nhận các giấy tờ sinh viên",
                "url": "https://daotao.ut.edu.vn/huong-dan-dang-ky-nhan-cac-giay-to-sinh-vien/",
                "section": "Mục 1 - Cổng đăng ký trực tuyến",
                "excerpt": "Sinh viên đăng ký các loại giấy tờ tại trang portal.ut.edu.vn, menu Hỗ trợ trực tuyến…",
                "verifiedAt": "2026-12-16T17:00:00.000Z",
                "effectiveFrom": "2023-04-14T00:00:00+07:00",
                "version": "UTH • bài 5464"
            }
        """.trimIndent()

        val parsed = documentResponse(listOf(qd750Citation, certCitation)).citations

        assertEquals(2, parsed.size)
        assertNull(parsed[0].effectiveFrom)
        assertEquals(LocalDate.of(2026, 12, 17), parsed[0].verifiedOn)
        assertEquals(LocalDate.of(2023, 4, 14), parsed[1].effectiveFrom)
        assertThrows(IllegalArgumentException::class.java) {
            documentResponse(listOf(citation(excerpt = "Dòng 1\\nDòng 2")))
        }
    }

    @Test
    fun `parses slot-specific clarification codes and multi-part regulation citations`() {
        listOf(
            "CLARIFY_MISSING_TOPIC" to StudentAssistantMessageCode.CLARIFY_MISSING_TOPIC,
            "CLARIFY_MISSING_PRICE_UNIT" to StudentAssistantMessageCode.CLARIFY_MISSING_PRICE_UNIT,
            "CLARIFY_INVERTED_PRICE_RANGE" to StudentAssistantMessageCode.CLARIFY_INVERTED_PRICE_RANGE,
            "CLARIFY_CONFLICTING_CAMPUS" to StudentAssistantMessageCode.CLARIFY_CONFLICTING_CAMPUS,
            "CLARIFY_MISSING_REFERENCE" to StudentAssistantMessageCode.CLARIFY_MISSING_REFERENCE,
        ).forEach { (wireCode, expected) ->
            val result = parse(
                topic = "NEEDS_CLARIFICATION",
                status = "NEEDS_CLARIFICATION",
                messageCode = wireCode,
            )
            assertEquals(expected, result.messageCode)
        }

        val regPart = """{
            "topic":"UTH_REGULATION",
            "status":"EXACT_MATCH",
            "messageCode":"REGULATION_SOURCE_MATCH",
            "items":[],
            "incomplete":false
        }"""
        val incompleteRegPart = regPart.replace("\"incomplete\":false", "\"incomplete\":true")
        val mixedWithCitation = parse(
            topic = null,
            status = "EXACT_MATCH",
            messageCode = "SEARCH_MIXED_RESULTS",
            parts = listOf(bookPart(), regPart),
            citations = listOf(citation()),
        )
        assertEquals(1, mixedWithCitation.citations.size)
        assertEquals("fixture-only", mixedWithCitation.citations.single().id)
        listOf(
            "BLOCKED" to listOf(housingPart(), regPart),
            "PARTIAL" to listOf(regPart),
            "PARTIAL" to listOf(housingPart(), incompleteRegPart),
        ).forEach { (invalidStatus, invalidParts) ->
            assertThrows(IllegalArgumentException::class.java) {
                parse(
                    topic = null,
                    status = invalidStatus,
                    messageCode = "SEARCH_MIXED_RESULTS",
                    parts = invalidParts,
                    citations = listOf(citation()),
                )
            }
        }
    }

    @Test
    fun `parses aiSummary followUps and v2 regulation context while rejecting unsafe or ungrounded payloads`() {
        val parsed = parse(
            topic = "UTH_REGULATION",
            status = "EXACT_MATCH",
            messageCode = "REGULATION_SOURCE_MATCH",
            citations = listOf(citation()),
            usedGroq = true,
            context = "v2.1797530000000.payload.sig",
            aiSummary = "1 tín chỉ bằng 15 tiết lý thuyết hoặc 30 tiết thực hành (áp dụng K2021–K2025).",
            followUps = listOf(
                "Điểm F+ có bắt buộc học lại không?",
                "Tối đa một học kỳ đăng ký bao nhiêu tín chỉ?",
            ),
        )
        assertEquals(
            "1 tín chỉ bằng 15 tiết lý thuyết hoặc 30 tiết thực hành (áp dụng K2021–K2025).",
            parsed.aiSummary,
        )
        assertEquals(2, parsed.followUps.size)
        assertEquals("v2.1797530000000.payload.sig", parsed.context)

        // Academic answers may use the expanded limit; still reject unsafe, ungrounded, or oversized responses.
        assertThrows(IllegalArgumentException::class.java) {
            parse(
                topic = "UTH_REGULATION",
                status = "EXACT_MATCH",
                messageCode = "REGULATION_SOURCE_MATCH",
                citations = listOf(citation()),
                aiSummary = "a".repeat(1001),
            )
        }
        assertThrows(IllegalArgumentException::class.java) {
            parse(
                topic = "UTH_REGULATION",
                status = "EXACT_MATCH",
                messageCode = "REGULATION_SOURCE_MATCH",
                citations = listOf(citation()),
                aiSummary = "Xem tại https://evil.example hoặc gọi 0912345678.",
            )
        }
        assertThrows(IllegalArgumentException::class.java) {
            parse(
                topic = "UTH_REGULATION",
                status = "EXACT_MATCH",
                messageCode = "REGULATION_SOURCE_MATCH",
                citations = listOf(citation()),
                followUps = listOf("Câu hỏi mẫu số 1?", "Câu hỏi mẫu số 1?"),
            )
        }
        assertThrows(IllegalArgumentException::class.java) {
            parse(
                topic = "UTH_REGULATION",
                status = "INSUFFICIENT_EVIDENCE",
                messageCode = "REGULATION_INSUFFICIENT_EVIDENCE",
                citations = emptyList(),
                aiSummary = "Tóm tắt không có dẫn chứng hợp lệ.",
            )
        }
    }

    @Test
    fun `expanded academic summary requires grounded single part regulation answer`() {
        val text = "Quy định đã xác minh. ".repeat(30).trim()
        val expanded = parse(
            topic = "UTH_REGULATION",
            status = "EXACT_MATCH",
            messageCode = "REGULATION_SOURCE_MATCH",
            citations = listOf(citation()),
            aiSummary = text,
        )
        assertEquals(text, expanded.aiSummary)
        val housing = Json.parseToJsonElement(housingPart()).jsonObject.getValue("items").jsonArray
        assertThrows(IllegalArgumentException::class.java) {
            parse(
                topic = "HOUSING_SEARCH",
                status = "EXACT_MATCH",
                messageCode = "SEARCH_MATCHES",
                items = listOf(housing.first().toString()),
                aiSummary = text,
            )
        }
        assertThrows(IllegalArgumentException::class.java) {
            parse(
                topic = "UTH_REGULATION",
                status = "EXACT_MATCH",
                messageCode = "SEARCH_MATCHES",
                citations = listOf(citation()),
                aiSummary = text,
            )
        }
        assertThrows(IllegalArgumentException::class.java) {
            parse(
                topic = "UTH_REGULATION",
                status = "INSUFFICIENT_EVIDENCE",
                messageCode = "REGULATION_INSUFFICIENT_EVIDENCE",
                aiSummary = text,
            )
        }
    }

    @Test
    fun `accepts typed tuition guidance only on regulation without evidence`() {
        val response = parse(
            status = "INSUFFICIENT_EVIDENCE",
            messageCode = "REGULATION_INSUFFICIENT_EVIDENCE",
            topic = "UTH_REGULATION",
            regulationHint = "TUITION_PRICE",
        )
        assertEquals(StudentAssistantRegulationHint.TUITION_PRICE, response.regulationHint)
        assertNull(response.aiSummary)
        assertThrows(IllegalArgumentException::class.java) {
            parse(regulationHint = "TUITION_PRICE")
        }
    }

    @Test
    fun `clarification text is accepted only in no evidence tuition or context clarification envelopes`() {
        val text = "Bạn học khóa nào và chương trình nào?"
        val tuition = parse(
            status = "INSUFFICIENT_EVIDENCE",
            messageCode = "REGULATION_INSUFFICIENT_EVIDENCE",
            topic = "UTH_REGULATION",
            regulationHint = "TUITION_PRICE",
            clarificationText = text,
        )
        assertEquals(text, tuition.clarificationText)
        assertNull(tuition.aiSummary)
        val followUp = parse(
            status = "NEEDS_CLARIFICATION",
            messageCode = "SEARCH_CLARIFY",
            topic = null,
            context = "v2.fixture",
            clarificationText = text,
        )
        assertEquals(text, followUp.clarificationText)
        for (invalid in listOf("a".repeat(361), "https://example.invalid", "0912345678", "")) {
            assertThrows(IllegalArgumentException::class.java) {
                parse(
                    status = "SOURCE_UNAVAILABLE",
                    messageCode = "REGULATION_SOURCE_UNAVAILABLE",
                    topic = "UTH_REGULATION",
                    regulationHint = "TUITION_PRICE",
                    clarificationText = invalid,
                )
            }
        }
        assertThrows(IllegalArgumentException::class.java) {
            parse(clarificationText = text)
        }
        assertThrows(IllegalArgumentException::class.java) {
            parse(
                status = "NEEDS_CLARIFICATION",
                messageCode = "SEARCH_CLARIFY",
                topic = null,
                clarificationText = text,
            )
        }
        assertThrows(IllegalArgumentException::class.java) {
            parse(
                topic = "UTH_REGULATION",
                messageCode = "REGULATION_SOURCE_MATCH",
                citations = listOf(citation()),
                clarificationText = text,
            )
        }
    }

    @Test
    fun `academic clarification without evidence accepts only regulation negative statuses`() {
        val text = "Bạn muốn hỏi điều kiện hay thủ tục nghỉ học tạm thời?"
        val cases = listOf(
            "NEEDS_CLARIFICATION" to "SEARCH_CLARIFY",
            "INSUFFICIENT_EVIDENCE" to "REGULATION_INSUFFICIENT_EVIDENCE",
            "SOURCE_UNAVAILABLE" to "REGULATION_SOURCE_UNAVAILABLE",
        )
        for ((status, messageCode) in cases) {
            val response = parse(
                status = status,
                messageCode = messageCode,
                topic = "UTH_REGULATION",
                clarificationText = text,
            )
            assertEquals(text, response.clarificationText)
            assertNull(response.aiSummary)
        }
        assertThrows(IllegalArgumentException::class.java) {
            parse(
                status = "NEEDS_CLARIFICATION",
                messageCode = "SEARCH_CLARIFY",
                topic = "BOOK_SEARCH",
                clarificationText = text,
            )
        }
    }

    private fun documentResponse(citations: List<String>) = parse(
        topic = "UTH_REGULATION",
        messageCode = "REGULATION_SOURCE_MATCH",
        citations = citations,
    )

    private fun citation(
        url: String = "https://daotao.ut.edu.vn/fixture/",
        id: String = "fixture-only",
        excerpt: String = "Đăng ký tại cổng sinh viên minh họa.",
    ) = """
        {
            "id": "$id",
            "title": "Tài liệu giả lập",
            "url": "$url",
            "section": "Thủ tục",
            "excerpt": "$excerpt",
            "verifiedAt": "2026-12-16T01:00:00Z",
            "effectiveFrom": "2026-12-17",
            "version": "fixture-1"
        }
    """.trimIndent()

    private fun parse(
        requestId: String = this.requestId,
        status: String = "EXACT_MATCH",
        messageCode: String = "SEARCH_MATCHES",
        topic: String? = "HOUSING_SEARCH",
        items: List<String> = emptyList(),
        parts: List<String> = emptyList(),
        appliedFilters: List<String> = emptyList(),
        usedGroq: Boolean? = null,
        citations: List<String> = emptyList(),
        context: String? = null,
        aiSummary: String? = null,
        followUps: List<String>? = null,
        regulationHint: String? = null,
        clarificationText: String? = null,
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
            put("citations", citations.toJsonArray())
            put("actions", JsonArray(emptyList()))
            put("incomplete", false)
            put("degraded", false)
            usedGroq?.let { put("usedGroq", it) }
            context?.let { put("context", it) }
            aiSummary?.let { put("aiSummary", it) }
            regulationHint?.let { put("regulationHint", it) }
            clarificationText?.let { put("clarificationText", it) }
            followUps?.let { list ->
                put("followUps", buildJsonArray { list.forEach { add(JsonPrimitive(it)) } })
            }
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
