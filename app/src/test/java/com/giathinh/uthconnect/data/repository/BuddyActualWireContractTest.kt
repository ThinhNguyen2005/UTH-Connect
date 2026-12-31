package com.giathinh.uthconnect.data.repository

import com.giathinh.uthconnect.domain.model.StudentAssistantMessageCode
import com.giathinh.uthconnect.domain.model.StudentAssistantStatus
import com.giathinh.uthconnect.domain.model.StudentAssistantTopic
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

/** Captured isolated PGlite/Edge-handler public fields; request ID/context sanitized. Parser only, not E2E. */
class BuddyActualWireContractTest {
    @Test
    fun `parses sanitized isolated enrollment wire from backend revision 68`() {
        val input = requireNotNull(javaClass.getResourceAsStream("/buddy/remote68-wire.json"))
            .bufferedReader().use { it.readText() }
        val fixture = Json.parseToJsonElement(input).jsonObject
        val requestId = fixture.getValue("requestId").jsonPrimitive.content
        val response = parseStudentAssistantResponse(fixture.getValue("body"), requestId)
        assertEquals(StudentAssistantStatus.EXACT_MATCH, response.status)
        assertEquals(StudentAssistantTopic.UTH_REGULATION, response.topic)
        assertEquals(StudentAssistantMessageCode.REGULATION_SOURCE_MATCH, response.messageCode)
        assertEquals(listOf("uth-aca-011", "uth-reg26-tuition-lock"), response.citations.map { it.id })
        assertEquals("fixture-not-a-valid-server-token", response.context)
        assertNotNull(response.aiSummary)
    }
}
