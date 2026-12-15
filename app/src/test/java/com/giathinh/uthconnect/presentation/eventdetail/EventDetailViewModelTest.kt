package com.giathinh.uthconnect.presentation.eventdetail

import androidx.lifecycle.SavedStateHandle
import com.giathinh.uthconnect.domain.model.Event
import com.giathinh.uthconnect.domain.model.ServerErrorCode
import com.giathinh.uthconnect.domain.repository.EventRepository
import com.giathinh.uthconnect.testing.MainDispatcherRule
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class EventDetailViewModelTest {
    @get:Rule val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun `loads event and marks registered when the registration set contains it`() {
        val repository = FakeEventRepository().apply { registrations.value = setOf(EVENT_ID) }
        val viewModel = createViewModel(repository)

        val state = viewModel.state.value
        assertFalse(state.loading)
        assertEquals(EVENT_ID, state.event?.id)
        assertTrue(state.registered)
        assertNull(state.errorCode)
    }

    @Test
    fun `register succeeds and refreshes the event`() {
        val repository = FakeEventRepository()
        val viewModel = createViewModel(repository)

        viewModel.register()

        assertEquals(1, repository.registerCalls)
        val state = viewModel.state.value
        assertTrue(state.registered)
        assertFalse(state.submitting)
        assertNull(state.errorCode)
    }

    @Test
    fun `register failure exposes the server error code`() {
        val repository = FakeEventRepository(
            registerResult = Result.failure(IllegalStateException("EVENT_FULL")),
        )
        val viewModel = createViewModel(repository)

        viewModel.register()

        val state = viewModel.state.value
        assertEquals(ServerErrorCode.EventFull, state.errorCode)
        assertFalse(state.registered)
        assertFalse(state.submitting)
    }

    @Test
    fun `blank event id reports not found without a request`() {
        val repository = FakeEventRepository()
        val viewModel = EventDetailViewModel(repository, SavedStateHandle(emptyMap()))

        val state = viewModel.state.value
        assertFalse(state.loading)
        assertEquals(ServerErrorCode.EventNotFound, state.errorCode)
    }

    private fun createViewModel(repository: FakeEventRepository): EventDetailViewModel {
        val savedStateHandle = SavedStateHandle(mapOf("eventId" to EVENT_ID))
        return EventDetailViewModel(repository, savedStateHandle)
    }

    companion object {
        const val EVENT_ID = "event-1"
        internal val sampleEvent = Event(
            id = EVENT_ID,
            title = "Workshop UI/UX",
            description = "Mô tả",
            orgId = "org-1",
            location = "Hội trường A",
            campus = "Cơ sở 1",
            startAt = 1_900_000_000_000,
            endAt = 1_900_003_600_000,
            capacity = 50,
        )
    }
}

private class FakeEventRepository(
    private val detail: Event? = EventDetailViewModelTest.sampleEvent,
    private val registerResult: Result<Unit> = Result.success(Unit),
) : EventRepository {
    val registrations = MutableStateFlow<Set<String>>(emptySet())
    var registerCalls = 0

    override fun getEvents(campus: String?): Flow<List<Event>> = flowOf(emptyList())

    override suspend fun getEventDetail(eventId: String): Result<Event?> = Result.success(detail)

    override suspend fun registerEvent(
        eventId: String,
        uid: String,
        studentId: String,
        studentName: String,
    ): Result<Unit> = Result.success(Unit)

    override suspend fun cancelRegistration(eventId: String, uid: String): Result<Unit> = Result.success(Unit)

    override fun isRegistered(eventId: String, uid: String): Flow<Boolean> = flowOf(false)

    override suspend fun registerCurrentUser(eventId: String): Result<Unit> {
        registerCalls += 1
        if (registerResult.isSuccess) registrations.value = registrations.value + eventId
        return registerResult
    }

    override fun currentUserRegistrations(): Flow<Set<String>> = registrations
}
