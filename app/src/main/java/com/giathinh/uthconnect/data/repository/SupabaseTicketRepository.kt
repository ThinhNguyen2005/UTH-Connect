package com.giathinh.uthconnect.data.repository

import com.giathinh.uthconnect.domain.analytics.AnalyticsEvent
import com.giathinh.uthconnect.domain.analytics.AnalyticsTracker
import com.giathinh.uthconnect.domain.model.Ticket
import com.giathinh.uthconnect.domain.repository.EventCheckInQr
import com.giathinh.uthconnect.domain.repository.TicketQrCheckIn
import com.giathinh.uthconnect.domain.repository.TicketQrCheckInStatus
import com.giathinh.uthconnect.domain.repository.TicketRepository
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SupabaseTicketRepository @Inject constructor(
    private val client: SupabaseRestClient,
    private val analytics: AnalyticsTracker,
) : TicketRepository {
    override suspend fun getTickets(studentId: String): Result<List<Ticket>> = suspendResult {
        val uid = uuid(client.userId)
        val student = client.table("profiles?select=student_id&id=eq.${urlEncode(uid)}").jsonArray
            .singleOrNull()?.jsonObject?.string("student_id")
        check(student == studentId) { "Invalid student session" }
        val registrations = client.table(
            "registrations?select=event_id,status,events(*)&user_id=eq.${urlEncode(uid)}&order=registered_at.desc",
        ).jsonArray.map { it.jsonObject }
        val attended = client.table("attendance?select=event_id&user_id=eq.${urlEncode(uid)}")
            .jsonArray.mapNotNull { it.jsonObject.string("event_id") }.toSet()
        registrations.mapNotNull { row ->
            row.toDomainTicket(
                studentId = studentId,
                userId = uid,
                attendedEventIds = attended,
            )
        }
    }

    override suspend fun issueCheckInToken(eventId: String): Result<String> = suspendResult {
        client.rpc("issue_ticket_qr", buildJsonObject { put("p_event_id", uuid(eventId)) })
            .jsonPrimitive.content
    }

    override suspend fun checkIn(token: String): Result<Unit> = suspendResult {
        client.rpc("check_in_ticket_qr", buildJsonObject { put("p_token", token) })
        Unit
    }

    override suspend fun checkInTicketQr(token: String): Result<TicketQrCheckIn> = suspendResult {
        val response = client.rpc(
            "check_in_ticket_qr_with_result",
            buildJsonObject { put("p_token", token) },
        ).jsonObject
        parseCheckInResponse(response)
    }

    override suspend fun issueEventCheckInQr(eventId: String): Result<EventCheckInQr> = suspendResult {
        val response = client.rpc(
            "issue_event_checkin_qr",
            buildJsonObject { put("p_event_id", uuid(eventId)) },
        ).jsonObject
        EventCheckInQr(
            token = requireNotNull(response.string("token")),
            eventId = requireNotNull(response.string("event_id")),
            eventTitle = response.string("event_title").orEmpty(),
            expiresAt = requireNotNull(response.string("expires_at")),
            ttlSeconds = response["ttl_seconds"]?.jsonPrimitive?.content?.toIntOrNull() ?: DEFAULT_EVENT_QR_TTL_SECONDS,
        )
    }

    override suspend fun selfCheckInEventQr(token: String): Result<TicketQrCheckIn> = suspendResult {
        val response = client.rpc(
            "self_check_in_event_qr",
            buildJsonObject { put("p_token", token) },
        ).jsonObject
        parseCheckInResponse(response)
    }

    private fun parseCheckInResponse(response: JsonObject): TicketQrCheckIn {
        val status = when (response.string("status")) {
            "CHECKED_IN" -> TicketQrCheckInStatus.CHECKED_IN
            "ALREADY_CHECKED_IN" -> TicketQrCheckInStatus.ALREADY_CHECKED_IN
            else -> error("Unexpected check-in response")
        }
        analytics.track(
            when (status) {
                TicketQrCheckInStatus.CHECKED_IN -> AnalyticsEvent.EVENT_CHECKIN_SUCCESS
                TicketQrCheckInStatus.ALREADY_CHECKED_IN -> AnalyticsEvent.EVENT_CHECKIN_DUPLICATE
            },
        )
        return TicketQrCheckIn(
            status = status,
            checkedInAt = requireNotNull(response.string("checked_in_at")),
            eventTitle = response.string("event_title"),
        )
    }

    private companion object {
        const val DEFAULT_EVENT_QR_TTL_SECONDS = 120
    }
}
