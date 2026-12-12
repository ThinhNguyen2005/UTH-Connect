package com.giathinh.uthconnect.data.repository

import com.giathinh.uthconnect.domain.analytics.AnalyticsEvent
import com.giathinh.uthconnect.domain.analytics.AnalyticsScreen
import com.giathinh.uthconnect.domain.analytics.AnalyticsTracker
import com.giathinh.uthconnect.domain.analytics.CheckInFailureReason
import com.giathinh.uthconnect.domain.model.UserRole
import com.giathinh.uthconnect.domain.repository.TicketQrCheckInStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SupabaseTicketRepositoryAnalyticsTest {
    private class RecordingAnalytics : AnalyticsTracker {
        val events = mutableListOf<AnalyticsEvent>()
        val failures = mutableListOf<CheckInFailureReason>()

        override fun track(event: AnalyticsEvent) {
            events += event
        }
        override fun trackScreen(screen: AnalyticsScreen) = Unit
        override fun trackCheckInFailure(reason: CheckInFailureReason) {
            failures += reason
        }
        override fun setRole(role: UserRole?) = Unit
    }

    private fun repository(analytics: RecordingAnalytics) = SupabaseTicketRepository(SupabaseRestClient(), analytics)

    @Test
    fun `ticket qr issue tracks only a nonblank token`() {
        val analytics = RecordingAnalytics()
        val repository = repository(analytics)

        assertEquals("opaque-token", repository.recordTicketQrIssued(JsonPrimitive("opaque-token")))
        assertEquals(listOf(AnalyticsEvent.TICKET_QR_ISSUED), analytics.events)
        listOf(JsonNull, JsonPrimitive(7), JsonPrimitive(" ")).forEach { invalidResponse ->
            try {
                repository.recordTicketQrIssued(invalidResponse)
                throw AssertionError("Expected invalid token response to be rejected")
            } catch (_: IllegalStateException) {
                // Invalid responses do not count as issued tickets.
            }
        }
        assertEquals(listOf(AnalyticsEvent.TICKET_QR_ISSUED), analytics.events)
    }

    @Test
    fun `check in logs success only after the response is complete`() = runTest {
        val analytics = RecordingAnalytics()
        val repository = repository(analytics)
        val complete = Json.parseToJsonElement(
            """{"status":"CHECKED_IN","checked_in_at":"2026-12-11T12:00:00Z"}""",
        ).jsonObject
        val malformed = Json.parseToJsonElement("""{"status":"CHECKED_IN"}""").jsonObject
        val blankTimestamp = Json.parseToJsonElement(
            """{"status":"CHECKED_IN","checked_in_at":" "}""",
        ).jsonObject

        assertEquals(
            TicketQrCheckInStatus.CHECKED_IN,
            repository.trackCheckInAttempt { repository.parseCheckInResponse(complete) }.getOrThrow().status,
        )
        val failure = repository.trackCheckInAttempt { repository.parseCheckInResponse(malformed) }
        val blankTimestampFailure = repository.trackCheckInAttempt { repository.parseCheckInResponse(blankTimestamp) }

        assertTrue(failure.isFailure)
        assertTrue(blankTimestampFailure.isFailure)
        assertEquals(listOf(AnalyticsEvent.EVENT_CHECKIN_SUCCESS), analytics.events)
        assertEquals(listOf(CheckInFailureReason.OTHER, CheckInFailureReason.OTHER), analytics.failures)
    }

    @Test
    fun `valid duplicate response keeps the existing duplicate event`() = runTest {
        val analytics = RecordingAnalytics()
        val repository = repository(analytics)
        val response = Json.parseToJsonElement(
            """{"status":"ALREADY_CHECKED_IN","checked_in_at":"2026-12-11T12:00:00Z"}""",
        ).jsonObject

        assertEquals(
            TicketQrCheckInStatus.ALREADY_CHECKED_IN,
            repository.trackCheckInAttempt { repository.parseCheckInResponse(response) }.getOrThrow().status,
        )
        assertEquals(listOf(AnalyticsEvent.EVENT_CHECKIN_DUPLICATE), analytics.events)
        assertTrue(analytics.failures.isEmpty())
    }

    @Test
    fun `check in failures use allowlisted reasons and duplicate failure stays duplicate`() = runTest {
        val analytics = RecordingAnalytics()
        val repository = repository(analytics)

        repository.trackCheckInAttempt { error("QR_EXPIRED") }
        repository.trackCheckInAttempt { error("NOT_REGISTERED") }
        repository.trackCheckInAttempt { throw java.io.IOException("private detail") }
        val duplicate = repository.trackCheckInAttempt { error("ALREADY_CHECKED_IN") }

        assertTrue(duplicate.isFailure)
        assertEquals(
            listOf(CheckInFailureReason.EXPIRED, CheckInFailureReason.NOT_REGISTERED, CheckInFailureReason.NETWORK),
            analytics.failures,
        )
        assertEquals(listOf(AnalyticsEvent.EVENT_CHECKIN_DUPLICATE), analytics.events)
        assertFalse(analytics.events.any { it.eventName.contains("private") })
    }

    @Test
    fun `cancelled check in does not emit analytics`() = runTest {
        val analytics = RecordingAnalytics()
        val repository = repository(analytics)

        var cancelled = false
        try {
            repository.trackCheckInAttempt { throw CancellationException("cancelled") }
        } catch (_: CancellationException) {
            cancelled = true
        }
        assertTrue(cancelled)
        assertTrue(analytics.events.isEmpty())
        assertTrue(analytics.failures.isEmpty())
    }
}
