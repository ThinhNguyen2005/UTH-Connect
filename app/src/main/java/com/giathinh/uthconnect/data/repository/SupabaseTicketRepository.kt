package com.giathinh.uthconnect.data.repository

import com.giathinh.uthconnect.domain.analytics.AnalyticsEvent
import com.giathinh.uthconnect.domain.analytics.AnalyticsTracker
import com.giathinh.uthconnect.domain.analytics.CheckInFailureReason
import com.giathinh.uthconnect.domain.model.ServerErrorCode
import com.giathinh.uthconnect.domain.model.Ticket
import com.giathinh.uthconnect.domain.repository.EventCheckInQr
import com.giathinh.uthconnect.domain.repository.TicketQrCheckIn
import com.giathinh.uthconnect.domain.repository.TicketQrCheckInStatus
import com.giathinh.uthconnect.domain.repository.TicketRepository
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.io.IOException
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
        recordTicketQrIssued(client.rpc("issue_ticket_qr", buildJsonObject { put("p_event_id", uuid(eventId)) }))
    }

    override suspend fun checkIn(token: String): Result<Unit> = suspendResult {
        client.rpc("check_in_ticket_qr", buildJsonObject { put("p_token", token) })
        Unit
    }

    override suspend fun checkInTicketQr(token: String): Result<TicketQrCheckIn> = trackCheckInAttempt {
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

    override suspend fun selfCheckInEventQr(token: String): Result<TicketQrCheckIn> = trackCheckInAttempt {
        val response = client.rpc(
            "self_check_in_event_qr",
            buildJsonObject { put("p_token", token) },
        ).jsonObject
        parseCheckInResponse(response)
    }

    internal fun parseCheckInResponse(response: JsonObject): TicketQrCheckIn {
        val status = when (response.string("status")) {
            "CHECKED_IN" -> TicketQrCheckInStatus.CHECKED_IN
            "ALREADY_CHECKED_IN" -> TicketQrCheckInStatus.ALREADY_CHECKED_IN
            else -> error("Unexpected check-in response")
        }
        val checkedInAt = requireNotNull(response.string("checked_in_at"))
        require(checkedInAt.isNotBlank()) { "Missing check-in timestamp" }
        return TicketQrCheckIn(
            status = status,
            checkedInAt = checkedInAt,
            eventTitle = response.string("event_title"),
        )
    }

    internal fun recordTicketQrIssued(response: JsonElement): String {
        val token = (response as? JsonPrimitive)
            ?.takeIf { it.isString }
            ?.content
            ?.takeIf(String::isNotBlank)
            ?: error("Missing ticket QR token")
        analytics.track(AnalyticsEvent.TICKET_QR_ISSUED)
        return token
    }

    internal suspend fun trackCheckInAttempt(block: suspend () -> TicketQrCheckIn): Result<TicketQrCheckIn> {
        val result = suspendResult(block)
        return result
            .onSuccess { checkIn ->
                analytics.track(
                    when (checkIn.status) {
                        TicketQrCheckInStatus.CHECKED_IN -> AnalyticsEvent.EVENT_CHECKIN_SUCCESS
                        TicketQrCheckInStatus.ALREADY_CHECKED_IN -> AnalyticsEvent.EVENT_CHECKIN_DUPLICATE
                    },
                )
            }
            .onFailure { error ->
                if (ServerErrorCode.of(error) == ServerErrorCode.AlreadyCheckedIn) {
                    analytics.track(AnalyticsEvent.EVENT_CHECKIN_DUPLICATE)
                } else {
                    analytics.trackCheckInFailure(error.toCheckInFailureReason())
                }
            }
    }

    private fun Throwable.toCheckInFailureReason(): CheckInFailureReason {
        val errorCode = ServerErrorCode.of(this)
        return when {
            errorCode == ServerErrorCode.QrExpired || errorCode == ServerErrorCode.EventQrExpired ->
                CheckInFailureReason.EXPIRED

            errorCode == ServerErrorCode.NotRegistered -> CheckInFailureReason.NOT_REGISTERED

            this is IOException -> CheckInFailureReason.NETWORK

            else -> CheckInFailureReason.OTHER
        }
    }

    private companion object {
        const val DEFAULT_EVENT_QR_TTL_SECONDS = 120
    }
}
