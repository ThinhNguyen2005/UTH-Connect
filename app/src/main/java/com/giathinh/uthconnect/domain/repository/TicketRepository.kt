package com.giathinh.uthconnect.domain.repository

import com.giathinh.uthconnect.domain.model.Ticket

/** Đọc các vé hiện có của sinh viên. */
interface TicketRepository {
    suspend fun getTickets(studentId: String): Result<List<Ticket>>
    suspend fun issueCheckInToken(eventId: String): Result<String> = Result.failure(UnsupportedOperationException("QR server unavailable"))
    suspend fun checkIn(token: String): Result<Unit> = Result.failure(UnsupportedOperationException("QR check-in unavailable"))

    @Suppress("MaxLineLength")
    suspend fun checkInTicketQr(token: String): Result<TicketQrCheckIn> = Result.failure(UnsupportedOperationException("QR check-in unavailable"))
    suspend fun checkIn(identifier: String, organizerId: String): Result<TicketCheckInOutcome> = Result.failure(UnsupportedOperationException("QR check-in unavailable"))

    @Suppress("MaxLineLength")
    suspend fun issueEventCheckInQr(eventId: String): Result<EventCheckInQr> = Result.failure(UnsupportedOperationException("Event QR unavailable"))

    @Suppress("MaxLineLength")
    suspend fun selfCheckInEventQr(token: String): Result<TicketQrCheckIn> = Result.failure(UnsupportedOperationException("Event self check-in unavailable"))
}

enum class TicketCheckInOutcome { SUCCESS, ALREADY_CHECKED_IN, NOT_REGISTERED }

data class EventCheckInQr(
    val token: String,
    val eventId: String,
    val eventTitle: String,
    val expiresAt: String,
    val ttlSeconds: Int,
)

data class TicketQrCheckIn(
    val status: TicketQrCheckInStatus,
    val checkedInAt: String,
    val eventTitle: String? = null,
)

enum class TicketQrCheckInStatus { CHECKED_IN, ALREADY_CHECKED_IN }
