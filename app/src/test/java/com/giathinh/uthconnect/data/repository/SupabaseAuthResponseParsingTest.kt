package com.giathinh.uthconnect.data.repository

import com.giathinh.uthconnect.domain.model.ServerErrorCode
import com.giathinh.uthconnect.domain.repository.EmailAlreadyRegisteredException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class SupabaseAuthResponseParsingTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `raw root signup response with empty identities throws EmailAlreadyRegisteredException`() {
        val payload = json.parseToJsonElement(
            """
            {
              "id": "0b1ca13e-9ba2-4625-89d5-12f240427343",
              "email": "student@ut.edu.vn",
              "confirmed_at": null,
              "email_confirmed_at": null,
              "identities": []
            }
            """.trimIndent(),
        ).jsonObject

        val error = assertThrows(EmailAlreadyRegisteredException::class.java) {
            parseSignUpResponse(payload, "student@ut.edu.vn")
        }
        assertEquals("student@ut.edu.vn", error.email)
    }

    @Test
    fun `wrapped user signup response with empty identities throws EmailAlreadyRegisteredException`() {
        val payload = json.parseToJsonElement(
            """
            {
              "user": {
                "id": "0b1ca13e-9ba2-4625-89d5-12f240427343",
                "email": "student@ut.edu.vn",
                "identities": []
              }
            }
            """.trimIndent(),
        ).jsonObject

        assertThrows(EmailAlreadyRegisteredException::class.java) {
            parseSignUpResponse(payload, "student@ut.edu.vn")
        }
    }

    @Test
    fun `raw root signup response with null confirmed_at still needs email confirmation`() {
        val payload = json.parseToJsonElement(
            """
            {
              "id": "0b1ca13e-9ba2-4625-89d5-12f240427343",
              "email": "newstudent@ut.edu.vn",
              "confirmed_at": null,
              "email_confirmed_at": null,
              "identities": [{"id": "identity-1"}]
            }
            """.trimIndent(),
        ).jsonObject

        val parsed = parseSignUpResponse(payload, "newstudent@ut.edu.vn")
        assertFalse(parsed.hasSession)
        assertTrue(parsed.needsEmailConfirmation)
    }

    @Test
    fun `raw root signup response with email_confirmed_at does not require confirmation`() {
        val payload = json.parseToJsonElement(
            """
            {
              "id": "0b1ca13e-9ba2-4625-89d5-12f240427343",
              "email": "confirmed@ut.edu.vn",
              "email_confirmed_at": "2026-12-04T18:00:00Z",
              "identities": [{"id": "identity-1"}]
            }
            """.trimIndent(),
        ).jsonObject

        val parsed = parseSignUpResponse(payload, "confirmed@ut.edu.vn")
        assertFalse(parsed.hasSession)
        assertFalse(parsed.needsEmailConfirmation)
    }

    @Test
    fun `signup response with access_token and wrapped user has active session`() {
        val payload = json.parseToJsonElement(
            """
            {
              "access_token": "jwt-token",
              "user": {
                "id": "0b1ca13e-9ba2-4625-89d5-12f240427343",
                "confirmed_at": null,
                "identities": [{"id": "identity-1"}]
              }
            }
            """.trimIndent(),
        ).jsonObject

        val parsed = parseSignUpResponse(payload, "student@ut.edu.vn")
        assertTrue(parsed.hasSession)
        assertFalse(parsed.needsEmailConfirmation)
    }

    @Test
    fun `parses GoTrue v2 user_already_exists error_code and msg`() {
        val body = """{"code":422,"error_code":"user_already_exists","msg":"User already registered"}"""

        val parsed = parseSupabaseError(body, 422, json)
        assertEquals("user_already_exists", parsed.errorCode)
        assertTrue(parsed.message.contains("User already registered"))
        assertTrue(parsed.message.contains("user_already_exists"))
    }

    @Test
    fun `parses GoTrue v2 403 otp_expired and 429 over_email_send_rate_limit`() {
        val otpBody = """{"code":403,"error_code":"otp_expired","msg":"Email link is invalid or has expired"}"""
        val otpParsed = parseSupabaseError(otpBody, 403, json)
        assertEquals("otp_expired", otpParsed.errorCode)
        assertTrue(otpParsed.message.contains("otp_expired"))

        val rateBody = """{"code":429,"error_code":"over_email_send_rate_limit",""" +
            """"msg":"For security purposes, you can only request this after 45 seconds."}"""
        val rateParsed = parseSupabaseError(rateBody, 429, json)
        assertEquals("over_email_send_rate_limit", rateParsed.errorCode)
        assertTrue(rateParsed.message.contains("over_email_send_rate_limit"))
    }

    @Test
    fun `ignores JsonNull fields when parsing GoTrue error payload`() {
        val body = """{"error_description":null,"message":null,""" +
            """"error_code":"email_not_confirmed","msg":"Email not confirmed"}"""

        val parsed = parseSupabaseError(body, 400, json)
        assertEquals("email_not_confirmed", parsed.errorCode)
        assertFalse(parsed.message.startsWith("null"))
        assertTrue(parsed.message.contains("Email not confirmed"))
    }

    @Test
    fun `preserves PostgREST message compatibility with ServerErrorCode fromMessage`() {
        val body = """{"code":"P0001","details":null,"hint":null,"message":"CHECKIN_NOT_OPEN"}"""

        val parsed = parseSupabaseError(body, 400, json)
        assertNull(parsed.errorCode)
        assertEquals("CHECKIN_NOT_OPEN", parsed.message)
        assertEquals(ServerErrorCode.CheckInNotOpen, ServerErrorCode.fromMessage(parsed.message))
    }

    @Test
    fun `falls back to Supabase HTTP status when body is non-JSON`() {
        val parsed = parseSupabaseError("Bad Gateway", 502, json)
        assertNull(parsed.errorCode)
        assertEquals("Supabase HTTP 502", parsed.message)
    }
}
