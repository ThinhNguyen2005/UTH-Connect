package com.giathinh.uthconnect.presentation.events

import com.giathinh.uthconnect.domain.model.Event
import com.giathinh.uthconnect.domain.model.EventDraft
import com.giathinh.uthconnect.domain.model.EventStatus
import com.giathinh.uthconnect.domain.model.ServerErrorCode
import com.giathinh.uthconnect.domain.model.StudentProfile
import com.giathinh.uthconnect.domain.model.Ticket
import com.giathinh.uthconnect.domain.model.UserRole
import com.giathinh.uthconnect.domain.repository.EventCheckInQr
import com.giathinh.uthconnect.domain.repository.EventRepository
import com.giathinh.uthconnect.domain.repository.SessionRepository
import com.giathinh.uthconnect.domain.repository.StudentSession
import com.giathinh.uthconnect.domain.repository.TicketQrCheckIn
import com.giathinh.uthconnect.domain.repository.TicketQrCheckInStatus
import com.giathinh.uthconnect.domain.repository.TicketRepository
import com.giathinh.uthconnect.domain.usecase.CheckInTicketQrUseCase
import com.giathinh.uthconnect.domain.usecase.GetProfileUseCase
import com.giathinh.uthconnect.domain.usecase.IssueEventCheckInQrUseCase
import com.giathinh.uthconnect.testing.MainDispatcherRule
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class EventsViewModelTest {
    @get:Rule val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun `check-in time accepts UTC timestamps with Z and explicit offset`() {
        assertEquals("07:00 19/11", formatCheckInTime("2026-11-19T00:00:00Z"))
        assertEquals("07:00 19/11", formatCheckInTime("2026-11-19T00:00:00+00:00"))
    }

    @Test
    fun `ban tổ chức tạo mã QR điểm danh sự kiện thành công`() {
        val viewModel = createViewModel()
        viewModel.onEventQrAction(EventQrAction.Open(sampleEvent))

        val state = viewModel.state.value
        assertEquals(sampleEvent, state.activeEventQrEvent)
        assertFalse(state.loadingEventQr)
        assertEquals(VALID_EVENT_QR, state.eventQr?.token)
        assertNull(state.eventQrErrorCode)
    }

    @Test
    fun `tạo mã QR sự kiện thất bại - giữ nguyên mã lỗi cụ thể theo trạng thái sự kiện`() {
        val errorCases = listOf(
            "EVENT_NOT_PUBLISHED" to ServerErrorCode.EventNotPublished,
            "CHECKIN_NOT_STARTED" to ServerErrorCode.CheckInNotStarted,
            "CHECKIN_CLOSED" to ServerErrorCode.CheckInClosed,
            "FORBIDDEN" to ServerErrorCode.Forbidden,
        )
        val tickets = FakeTicketRepository()
        val viewModel = createViewModel(tickets = tickets)

        errorCases.forEach { (token, expected) ->
            tickets.issueEventQrResult = Result.failure(IllegalStateException(token))
            viewModel.onEventQrAction(EventQrAction.Open(sampleEvent))
            assertEquals(token, expected, viewModel.state.value.eventQrErrorCode)
            viewModel.onEventQrAction(EventQrAction.Close)
        }
    }

    @Test
    fun `máy quét vé của BTC từ chối mã QR sự kiện và mã rác trước khi gọi RPC`() {
        val tickets = FakeTicketRepository()
        val viewModel = createViewModel(tickets = tickets)

        viewModel.checkIn(VALID_EVENT_QR)
        assertEquals(ServerErrorCode.WrongQrTypeForOrganizer, viewModel.state.value.checkInErrorCode)
        assertEquals(0, tickets.ticketCheckInCalls)

        viewModel.clearCheckInResult()
        viewModel.checkIn("not-a-qr")
        assertEquals(ServerErrorCode.InvalidQr, viewModel.state.value.checkInErrorCode)
        assertEquals(0, tickets.ticketCheckInCalls)

        viewModel.clearCheckInResult()
        viewModel.checkIn(VALID_STUDENT_TICKET_QR)
        assertTrue(viewModel.state.value.checkInSucceeded)
        assertEquals(1, tickets.ticketCheckInCalls)
    }

    @Test
    fun `checkIn ALREADY_CHECKED_IN khong ket checkingIn khi timestamp thieu mui gio`() {
        val tickets = FakeTicketRepository().apply {
            checkInResult = Result.success(
                TicketQrCheckIn(
                    status = TicketQrCheckInStatus.ALREADY_CHECKED_IN,
                    checkedInAt = "2026-11-28 12:00:00",
                ),
            )
        }
        val viewModel = createViewModel(tickets = tickets)

        viewModel.checkIn(VALID_STUDENT_TICKET_QR)

        val state = viewModel.state.value
        assertFalse(state.checkingIn)
        assertEquals("2026-11-28 12:00:00", state.checkInAlreadyAt)
    }

    @Test
    fun `kéo xuống để tải lại giữ nguyên danh sách và gọi refresh một lần`() {
        val repository = FakeEventRepository()
        val viewModel = createViewModel(events = repository)
        val refreshBefore = repository.refreshCount

        viewModel.pullToRefresh()

        val state = viewModel.state.value
        assertEquals(listOf(sampleEvent), state.events)
        assertFalse(state.loading)
        assertFalse(state.refreshing)
        assertEquals(refreshBefore + 1, repository.refreshCount)
        assertTrue(state.refreshSucceeded)
        viewModel.consumeRefreshSuccess()
        assertFalse(viewModel.state.value.refreshSucceeded)
    }

    @Test
    fun `save uploads the banner first and stores the returned public URL in the draft`() {
        val repository = FakeEventRepository()
        val viewModel = createViewModel(events = repository)

        viewModel.saveEvent(
            eventId = null,
            draft = EventDraft(
                title = "Workshop",
                description = "Mô tả",
                location = "Hội trường",
                campus = "Cơ sở 1",
                startAt = 1_900_000_000_000,
                endAt = 1_900_003_600_000,
                capacity = 40,
            ),
            bannerBytes = byteArrayOf(1, 2, 3),
        )

        assertArrayEquals(byteArrayOf(1, 2, 3), repository.uploadedBytes)
        assertEquals(UPLOADED_BANNER_URL, repository.savedDraft?.bannerUrl)
    }

    @Test
    fun `sinh viên và giảng viên không được gọi checkIn vé từ EventsViewModel`() {
        for (role in listOf(UserRole.STUDENT, UserRole.LECTURER)) {
            val tickets = FakeTicketRepository()
            val viewModel = createViewModel(tickets = tickets, role = role)

            viewModel.checkIn(VALID_STUDENT_TICKET_QR)

            assertEquals(ServerErrorCode.Forbidden, viewModel.state.value.checkInErrorCode)
            assertEquals(0, tickets.ticketCheckInCalls)
        }
    }

    private fun createViewModel(
        tickets: FakeTicketRepository = FakeTicketRepository(),
        events: FakeEventRepository = FakeEventRepository(),
        role: UserRole = UserRole.ORGANIZER,
    ): EventsViewModel = EventsViewModel(
        events = events,
        checkInTicketQr = CheckInTicketQrUseCase(tickets),
        issueEventCheckInQr = IssueEventCheckInQrUseCase(tickets),
        getProfile = GetProfileUseCase(FakeSession(role)),
    )

    private class FakeEventRepository : EventRepository {
        var uploadedBytes: ByteArray? = null
        var savedDraft: EventDraft? = null
        var refreshCount: Int = 0

        override fun getEvents(campus: String?): Flow<List<Event>> = flowOf(listOf(sampleEvent))
        override fun refresh() {
            refreshCount++
        }
        override suspend fun getEventDetail(eventId: String): Result<Event?> = Result.success(sampleEvent)
        override suspend fun registerEvent(
            eventId: String,
            uid: String,
            studentId: String,
            studentName: String,
        ) = Result.success(Unit)
        override suspend fun cancelRegistration(eventId: String, uid: String) = Result.success(Unit)
        override fun isRegistered(eventId: String, uid: String): Flow<Boolean> = flowOf(false)

        override suspend fun uploadEventBanner(bytes: ByteArray): Result<String> {
            uploadedBytes = bytes
            return Result.success(UPLOADED_BANNER_URL)
        }

        override suspend fun saveEvent(eventId: String?, draft: EventDraft): Result<Unit> {
            savedDraft = draft
            return Result.success(Unit)
        }
    }

    private class FakeTicketRepository : TicketRepository {
        var ticketCheckInCalls = 0
        var checkInResult: Result<TicketQrCheckIn> = Result.success(
            TicketQrCheckIn(
                status = TicketQrCheckInStatus.CHECKED_IN,
                checkedInAt = "2026-11-28T12:00:00Z",
            ),
        )
        var issueEventQrResult: Result<EventCheckInQr> = Result.success(
            EventCheckInQr(
                token = VALID_EVENT_QR,
                eventId = EVENT_UUID,
                eventTitle = sampleEvent.title,
                expiresAt = "2026-11-28T12:10:00Z",
                ttlSeconds = 120,
            ),
        )

        override suspend fun getTickets(studentId: String): Result<List<Ticket>> = Result.success(emptyList())

        override suspend fun issueEventCheckInQr(eventId: String): Result<EventCheckInQr> = issueEventQrResult

        override suspend fun checkInTicketQr(token: String): Result<TicketQrCheckIn> {
            ticketCheckInCalls++
            return checkInResult
        }
    }

    private class FakeSession(role: UserRole = UserRole.ORGANIZER) : SessionRepository {
        override val session = MutableStateFlow(
            StudentSession(isRestoring = false, profile = organizerProfile.copy(role = role)),
        )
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
        const val UPLOADED_BANNER_URL = "https://cdn.example.test/banner.webp"

        val sampleEvent = Event(
            id = EVENT_UUID,
            title = "Hội thảo AI",
            description = "Hội thảo công nghệ AI cho sinh viên UTH",
            orgId = "org-1",
            orgName = "CLB AI UTH",
            location = "Hội trường A",
            campus = "CS1",
            startAt = 1_795_840_000_000L,
            endAt = 1_795_847_200_000L,
            capacity = 100,
            registeredCount = 20,
            status = EventStatus.HAPPENING,
        )
        val organizerProfile = StudentProfile(
            studentId = "org-1",
            email = "org@ut.edu.vn",
            displayName = "BTC",
            className = "CN22A",
            major = "CNTT",
            faculty = "CNTT",
            role = UserRole.ORGANIZER,
        )
    }
}
