package com.giathinh.uthconnect.domain.usecase

import com.giathinh.uthconnect.domain.model.Ticket
import com.giathinh.uthconnect.domain.repository.EventCheckInQr
import com.giathinh.uthconnect.domain.repository.TicketQrCheckIn
import com.giathinh.uthconnect.domain.repository.TicketQrCheckInStatus
import com.giathinh.uthconnect.domain.repository.TicketRepository
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class TicketQrUseCasesTest {
    @Test
    fun `ticket QR check-in forwards the token and preserves the repository result`() = runBlocking {
        val failure = IllegalStateException("FORBIDDEN")
        val tickets = FakeTicketRepository().apply { checkInResult = Result.failure(failure) }

        val result = CheckInTicketQrUseCase(tickets)("ticket-token")

        assertEquals("ticket-token", tickets.checkedInToken)
        assertSame(failure, result.exceptionOrNull())
    }

    @Test
    fun `event QR issuance forwards the event ID and result`() = runBlocking {
        val qr = EventCheckInQr("token", "event-1", "Event", "expires", 120)
        val tickets = FakeTicketRepository().apply { issuedQr = qr }

        val result = IssueEventCheckInQrUseCase(tickets)("event-1")

        assertEquals("event-1", tickets.issuedEventId)
        assertEquals(qr, result.getOrThrow())
    }

    @Test
    fun `event self check-in forwards the token and result`() = runBlocking {
        val checkIn = TicketQrCheckIn(
            status = TicketQrCheckInStatus.CHECKED_IN,
            checkedInAt = "2026-11-28T12:00:00Z",
            eventTitle = "Event",
        )
        val tickets = FakeTicketRepository().apply { selfCheckIn = checkIn }

        val result = SelfCheckInEventQrUseCase(tickets)("event-token")

        assertEquals("event-token", tickets.selfCheckedInToken)
        assertEquals(checkIn, result.getOrThrow())
    }

    private class FakeTicketRepository : TicketRepository {
        var checkedInToken: String? = null
        var issuedEventId: String? = null
        var selfCheckedInToken: String? = null
        var checkInResult: Result<TicketQrCheckIn> = Result.success(
            TicketQrCheckIn(
                status = TicketQrCheckInStatus.CHECKED_IN,
                checkedInAt = "2026-11-28T12:00:00Z",
            ),
        )
        var issuedQr = EventCheckInQr("token", "event-1", "Event", "expires", 120)
        var selfCheckIn = TicketQrCheckIn(
            status = TicketQrCheckInStatus.CHECKED_IN,
            checkedInAt = "2026-11-28T12:00:00Z",
        )

        override suspend fun getTickets(studentId: String): Result<List<Ticket>> = Result.success(emptyList())

        override suspend fun checkInTicketQr(token: String): Result<TicketQrCheckIn> {
            checkedInToken = token
            return checkInResult
        }

        override suspend fun issueEventCheckInQr(eventId: String): Result<EventCheckInQr> {
            issuedEventId = eventId
            return Result.success(issuedQr)
        }

        override suspend fun selfCheckInEventQr(token: String): Result<TicketQrCheckIn> {
            selfCheckedInToken = token
            return Result.success(selfCheckIn)
        }
    }
}
