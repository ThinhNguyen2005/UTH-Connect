package com.giathinh.uthconnect.data.repository

import com.giathinh.uthconnect.domain.model.StudentAssistantLocale
import com.giathinh.uthconnect.domain.model.StudentAssistantRequest
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Test

class StudentAssistantRequestJsonTest {
    @Test
    fun `serializes Groq consent as explicit false by default and true on opt in`() {
        val request = StudentAssistantRequest(
            question = "find a book",
            locale = StudentAssistantLocale.English,
            requestId = "request-id",
        )

        assertEquals(JsonPrimitive(1), request.toJson()["providerConsentVersion"])
        assertEquals(JsonPrimitive(false), request.toJson()["viettelConsent"])
        assertEquals(JsonPrimitive(true), request.copy(viettelConsent = true).toJson()["viettelConsent"])
        assertEquals(JsonPrimitive(false), request.toJson()["groqConsent"])
        assertEquals(JsonPrimitive(true), request.copy(groqConsent = true).toJson()["groqConsent"])
    }
}
