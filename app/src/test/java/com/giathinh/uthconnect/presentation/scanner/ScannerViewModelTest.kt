package com.giathinh.uthconnect.presentation.scanner

import com.giathinh.uthconnect.domain.model.ServerErrorCode
import com.giathinh.uthconnect.domain.model.StudentProfile
import com.giathinh.uthconnect.domain.model.Ticket
import com.giathinh.uthconnect.domain.model.UserRole
import com.giathinh.uthconnect.domain.repository.SessionRepository
import com.giathinh.uthconnect.domain.repository.StudentSession
import com.giathinh.uthconnect.domain.repository.TicketQrCheckIn
import com.giathinh.uthconnect.domain.repository.TicketQrCheckInStatus
import com.giathinh.uthconnect.domain.repository.TicketRepository
import com.giathinh.uthconnect.domain.usecase.CheckInTicketQrUseCase
import com.giathinh.uthconnect.domain.usecase.GetProfileUseCase
import com.giathinh.uthconnect.domain.usecase.SelfCheckInEventQrUseCase
import com.giathinh.uthconnect.testing.MainDispatcherRule
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ScannerViewModelTest {
    @get:Rule val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun `sinh viên quét mã sự kiện hợp lệ - điểm danh thành công và đếm số lượt`() {
        val session = FakeSession(studentProfile)
        val tickets = FakeTicketRepository()
        val viewModel = createViewModel(tickets, session)

        viewModel.onToken(VALID_EVENT_QR)

        val state = viewModel.uiState.value
        assertTrue(state.checkInSucceeded)
        assertEquals("Hội thảo AI", state.successEventTitle)
        assertEquals("19:00 28/11", state.successCheckedInAt)
        assertEquals(1, state.checkedInCount)
        assertNull(state.errorCode)
    }

    @Test
    fun `sinh viên quét lại mã sự kiện đã điểm danh - báo trùng và không tăng số lượt`() {
        val session = FakeSession(studentProfile)
        val tickets = FakeTicketRepository().apply {
            selfCheckInResult = Result.success(
                TicketQrCheckIn(
                    status = TicketQrCheckInStatus.ALREADY_CHECKED_IN,
                    checkedInAt = "2026-11-28T12:00:00Z",
                    eventTitle = "Hội thảo AI",
                ),
            )
        }
        val viewModel = createViewModel(tickets, session)

        viewModel.onToken(VALID_EVENT_QR)

        val state = viewModel.uiState.value
        assertFalse(state.checkInSucceeded)
        assertEquals("Hội thảo AI", state.alreadyCheckedInEventTitle)
        assertEquals("19:00 28/11", state.alreadyCheckedInAt)
        assertEquals(0, state.checkedInCount)
    }

    @Test
    fun `sinh viên quét mã sự kiện bị lỗi - ánh xạ đúng từng mã lỗi cụ thể`() {
        val serverTokens = listOf(
            "INVALID_QR" to ServerErrorCode.InvalidQr,
            "EVENT_QR_EXPIRED" to ServerErrorCode.EventQrExpired,
            "CHECKIN_NOT_STARTED" to ServerErrorCode.CheckInNotStarted,
            "CHECKIN_CLOSED" to ServerErrorCode.CheckInClosed,
            "NOT_REGISTERED" to ServerErrorCode.NotRegistered,
            "REGISTRATION_CANCELLED" to ServerErrorCode.RegistrationCancelled,
            "STUDENT_NOT_VERIFIED" to ServerErrorCode.StudentNotVerified,
            "EVENT_CANCELLED" to ServerErrorCode.EventCancelled,
            "EVENT_COMPLETED" to ServerErrorCode.EventCompleted,
        )
        val session = FakeSession(studentProfile)
        val tickets = FakeTicketRepository()
        val viewModel = createViewModel(tickets, session)

        serverTokens.forEach { (token, expected) ->
            tickets.selfCheckInResult = Result.failure(IllegalStateException(token))
            viewModel.onToken(VALID_EVENT_QR)
            assertEquals(token, expected, viewModel.uiState.value.errorCode)
            viewModel.clearResult()
        }
    }

    @Test
    fun `sinh viên quét nhầm mã vé sinh viên - báo WRONG_QR_TYPE_FOR_STUDENT và không gọi RPC`() {
        val session = FakeSession(studentProfile)
        val tickets = FakeTicketRepository()
        val viewModel = createViewModel(tickets, session)

        viewModel.onToken(VALID_STUDENT_TICKET_QR)

        assertEquals(ServerErrorCode.WrongQrTypeForStudent, viewModel.uiState.value.errorCode)
        assertEquals(0, tickets.ticketCheckInCalls)
        assertEquals(0, tickets.selfCheckInCalls)
    }

    @Test
    fun `giảng viên quét nhầm mã vé sinh viên - bị chặn như người tham dự và không gọi RPC`() {
        val session = FakeSession(lecturerProfile)
        val tickets = FakeTicketRepository()
        val viewModel = createViewModel(tickets, session)

        viewModel.onToken(VALID_STUDENT_TICKET_QR)

        assertEquals(ServerErrorCode.WrongQrTypeForStudent, viewModel.uiState.value.errorCode)
        assertEquals(0, tickets.ticketCheckInCalls)
        assertEquals(0, tickets.selfCheckInCalls)
    }

    @Test
    fun `quét mã rác không thuộc hệ thống - báo INVALID_QR`() {
        val session = FakeSession(studentProfile)
        val tickets = FakeTicketRepository()
        val viewModel = createViewModel(tickets, session)

        viewModel.onToken("https://example.com/random")

        assertEquals(ServerErrorCode.InvalidQr, viewModel.uiState.value.errorCode)
        assertEquals(0, tickets.ticketCheckInCalls)
        assertEquals(0, tickets.selfCheckInCalls)
    }

    @Test
    fun `ban tổ chức quét được cả vé sinh viên và mã sự kiện (2 chiều)`() {
        val session = FakeSession(organizerProfile)
        val tickets = FakeTicketRepository()
        val viewModel = createViewModel(tickets, session)

        viewModel.onToken(VALID_STUDENT_TICKET_QR)
        assertTrue(viewModel.uiState.value.checkInSucceeded)
        assertEquals(1, tickets.ticketCheckInCalls)
        assertEquals(1, viewModel.uiState.value.checkedInCount)

        viewModel.clearResult()
        viewModel.onToken(VALID_EVENT_QR)
        assertTrue(viewModel.uiState.value.checkInSucceeded)
        assertEquals(1, tickets.selfCheckInCalls)
        assertEquals(2, viewModel.uiState.value.checkedInCount)
    }

    @Test
    fun `ban tổ chức quét vé sự kiện khác quyền - báo FORBIDDEN`() {
        val session = FakeSession(organizerProfile)
        val tickets = FakeTicketRepository().apply {
            ticketCheckInResult = Result.failure(IllegalStateException("FORBIDDEN"))
        }
        val viewModel = createViewModel(tickets, session)

        viewModel.onToken(VALID_STUDENT_TICKET_QR)

        assertEquals(ServerErrorCode.Forbidden, viewModel.uiState.value.errorCode)
    }

    private fun createViewModel(tickets: FakeTicketRepository, session: FakeSession) = ScannerViewModel(
        CheckInTicketQrUseCase(tickets),
        SelfCheckInEventQrUseCase(tickets),
        GetProfileUseCase(session),
    )

    private class FakeTicketRepository : TicketRepository {
        var ticketCheckInCalls = 0
        var selfCheckInCalls = 0
        var ticketCheckInResult: Result<TicketQrCheckIn> = Result.success(
            TicketQrCheckIn(
                status = TicketQrCheckInStatus.CHECKED_IN,
                checkedInAt = "2026-11-28T12:00:00Z",
            ),
        )
        var selfCheckInResult: Result<TicketQrCheckIn> = Result.success(
            TicketQrCheckIn(
                status = TicketQrCheckInStatus.CHECKED_IN,
                checkedInAt = "2026-11-28T12:00:00Z",
                eventTitle = "Hội thảo AI",
            ),
        )

        override suspend fun getTickets(studentId: String): Result<List<Ticket>> = Result.success(emptyList())

        override suspend fun checkInTicketQr(token: String): Result<TicketQrCheckIn> {
            ticketCheckInCalls++
            return ticketCheckInResult
        }

        override suspend fun selfCheckInEventQr(token: String): Result<TicketQrCheckIn> {
            selfCheckInCalls++
            return selfCheckInResult
        }
    }

    private class FakeSession(initialProfile: StudentProfile) : SessionRepository {
        override val session = MutableStateFlow(StudentSession(isRestoring = false, profile = initialProfile))
        override suspend fun restore() = Unit
        override suspend fun start(profile: StudentProfile, remember: Boolean) = Unit
        override suspend fun updateProfile(profile: StudentProfile) = Unit
        override suspend fun signOut() = Unit
    }

    private companion object {
        const val EVENT_UUID = "11111111-1111-1111-1111-111111111111"
        const val USER_UUID = "22222222-2222-2222-2222-222222222222"
        const val EPOCH = "1795840000"
        const val NONCE = "0123456789abcdef0123456789abcdef"
        const val HMAC = "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef"
        const val VALID_EVENT_QR = "EVQR.$EVENT_UUID.$EPOCH.$NONCE.$HMAC"
        const val VALID_STUDENT_TICKET_QR = "$EVENT_UUID.$USER_UUID.$HMAC"

        val studentProfile = StudentProfile(
            studentId = "2251120001",
            email = "sv@ut.edu.vn",
            displayName = "Sinh viên A",
            className = "CN22A",
            major = "CNTT",
            faculty = "CNTT",
            role = UserRole.STUDENT,
        )
        val organizerProfile = studentProfile.copy(studentId = "organizer-1", role = UserRole.ORGANIZER)
        val lecturerProfile = studentProfile.copy(studentId = "lecturer-1", role = UserRole.LECTURER)
    }
}
