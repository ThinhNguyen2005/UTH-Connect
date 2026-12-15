package com.giathinh.uthconnect.presentation.schedule

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.giathinh.uthconnect.BuildConfig
import com.giathinh.uthconnect.domain.model.Event
import com.giathinh.uthconnect.domain.model.ServerErrorCode
import com.giathinh.uthconnect.domain.model.registrationEndsAt
import com.giathinh.uthconnect.domain.repository.EventRepository
import com.giathinh.uthconnect.domain.repository.SessionRepository
import com.giathinh.uthconnect.domain.repository.TicketRepository
import com.giathinh.uthconnect.domain.usecase.TimetableUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Named

@HiltViewModel
class ScheduleViewModel @Inject constructor(
    private val useCase: TimetableUseCase,
    private val eventRepository: EventRepository,
    private val ticketRepository: TicketRepository,
    private val sessionRepository: SessionRepository,
    @param:Named("timetable") private val clock: Clock,
) : ViewModel() {
    private var loadedEvents: List<Event> = emptyList()
    private var registeredEventIds: Set<String> = emptySet()
    private var ticketQrJob: Job? = null
    private var eventLoadJob: Job? = null
    private var registrationLoadJob: Job? = null
    private val pendingRegistrationIds = mutableSetOf<String>()

    private val initialNow = LocalDateTime.now(clock)
    private val initialDate = initialNow.toLocalDate()

    private val state = MutableStateFlow(
        ScheduleUiState(
            now = initialNow,
            selectedDate = initialDate,
        ),
    )
    val uiState = state.asStateFlow()

    /** Refreshes displayed events and closes a selected ticket if it is no longer eligible. */
    private fun syncDisplayedEvents() {
        val updatedEvents = loadedEvents.mapNotNull(::toScheduleEvent)
        var shouldCloseTicket = false
        state.update { current ->
            val selectedEvent = current.selectedEvent?.let { selected ->
                updatedEvents.firstOrNull { it.id == selected.id }
                    ?.takeIf { it.canOpenTicketAt(LocalDateTime.now(clock)) }
            }
            shouldCloseTicket = current.selectedEvent != null && selectedEvent == null
            current.copy(
                events = updatedEvents,
                selectedEvent = selectedEvent,
                ticketQrToken = if (selectedEvent == null) null else current.ticketQrToken,
                ticketQrFailed = if (selectedEvent == null) false else current.ticketQrFailed,
            )
        }
        if (shouldCloseTicket) {
            ticketQrJob?.cancel()
            ticketQrJob = null
        }
    }

    init {
        viewModelScope.launch {
            sessionRepository.session.collect { session ->
                state.update {
                    it.copy(
                        studentId = session.profile?.studentId,
                        studentName = session.profile?.displayName,
                    )
                }
            }
        }
        viewModelScope.launch {
            useCase.timetable.collect { value ->
                state.update { it.copy(timetable = value, isLoading = false) }
            }
        }
        loadSchedule()
        viewModelScope.launch {
            while (true) {
                delay(60_000)
                val currentNow = LocalDateTime.now(clock)
                state.update { it.copy(now = currentNow) }
                syncDisplayedEvents()
                eventRepository.refresh()
            }
        }
    }

    private fun loadSchedule() {
        eventLoadJob?.cancel()
        registrationLoadJob?.cancel()
        state.update {
            it.copy(
                isEventsLoading = true,
                isRegistrationsLoading = true,
                eventsLoadFailed = false,
                registrationsLoadFailed = false,
            )
        }
        eventLoadJob = viewModelScope.launch {
            eventRepository.getEvents().retryWhen { cause, _ ->
                if (cause is CancellationException) throw cause
                state.update { it.copy(isEventsLoading = false, eventsLoadFailed = true) }
                delay(60_000)
                true
            }.collect { events ->
                loadedEvents = events
                state.update {
                    it.copy(
                        isEventsLoading = false,
                        eventsLoadFailed = false,
                    )
                }
                syncDisplayedEvents()
            }
        }
        registrationLoadJob = viewModelScope.launch {
            eventRepository.currentUserRegistrations().retryWhen { cause, _ ->
                if (cause is CancellationException) throw cause
                state.update {
                    it.copy(
                        isRegistrationsLoading = false,
                        registrationsLoadFailed = true,
                    )
                }
                delay(60_000)
                true
            }
                .collect { ids ->
                    registeredEventIds = ids
                    state.update { current ->
                        current.copy(
                            registrationsLoadFailed = false,
                            isRegistrationsLoading = false,
                        )
                    }
                    syncDisplayedEvents()
                }
        }
    }

    /** Applies a user action to the schedule and coordinates related repository operations. */
    fun onAction(action: ScheduleAction) {
        when (action) {
            is ScheduleAction.SelectDate -> state.update {
                it.copy(selectedDate = action.value)
            }

            ScheduleAction.JumpToToday -> {
                val today = LocalDate.now(clock)
                state.update {
                    it.copy(selectedDate = today)
                }
            }

            is ScheduleAction.FilterCategory -> state.update { it.copy(selectedCategory = action.value) }

            ScheduleAction.RetrySchedule -> loadSchedule()

            is ScheduleAction.SelectPeriod -> state.update { it.copy(period = action.value) }

            is ScheduleAction.SelectTab -> state.update { it.copy(tab = action.value) }

            is ScheduleAction.RegisterEvent -> {
                val event = state.value.events.firstOrNull { it.id == action.id } ?: return
                val now = LocalDateTime.now(clock)
                if (
                    !state.value.registrationStatusAvailable ||
                    !event.canRegisterAt(now) || !pendingRegistrationIds.add(action.id)
                ) {
                    return
                }
                state.update { it.copy(registrationError = null, registrationErrorCode = null) }
                viewModelScope.launch {
                    try {
                        val result = if (BuildConfig.USE_SUPABASE) {
                            eventRepository.registerCurrentUser(action.id)
                        } else {
                            val profile = sessionRepository.session.value.profile
                            val uid = eventRepository.currentUserId()
                            if (profile == null || uid.isNullOrBlank()) {
                                Result.failure(IllegalStateException(ServerErrorCode.AuthRequired.token))
                            } else {
                                eventRepository.registerEvent(action.id, uid, profile.studentId, profile.displayName)
                            }
                        }
                        result.getOrThrow()
                        registeredEventIds = registeredEventIds + action.id
                        state.update { current -> current.copy(events = loadedEvents.mapNotNull(::toScheduleEvent)) }
                        eventRepository.refresh()
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (error: Exception) {
                        state.update {
                            it.copy(
                                registrationError = error.message,
                                registrationErrorCode = ServerErrorCode.of(error),
                            )
                        }
                    } finally {
                        pendingRegistrationIds.remove(action.id)
                    }
                }
            }

            is ScheduleAction.OpenTicket -> {
                val event = state.value.events.firstOrNull { it.id == action.id } ?: return
                if (event.id !in registeredEventIds || !event.canOpenTicketAt(LocalDateTime.now(clock))) return
                ticketQrJob?.cancel()
                state.update {
                    it.copy(selectedEvent = event, ticketQrToken = null, ticketQrFailed = false)
                }
                if (BuildConfig.USE_SUPABASE) {
                    ticketQrJob = viewModelScope.launch {
                        val result = ticketRepository.issueCheckInToken(action.id)
                        coroutineContext.ensureActive()
                        result.fold(
                            onSuccess = { token ->
                                state.update { current ->
                                    if (current.selectedEvent?.id == action.id) {
                                        current.copy(ticketQrToken = token, ticketQrFailed = false)
                                    } else {
                                        current
                                    }
                                }
                            },
                            onFailure = {
                                state.update { current ->
                                    if (current.selectedEvent?.id == action.id) {
                                        current.copy(ticketQrToken = null, ticketQrFailed = true)
                                    } else {
                                        current
                                    }
                                }
                            },
                        )
                    }
                }
            }

            ScheduleAction.CloseTicket -> {
                ticketQrJob?.cancel()
                state.update {
                    it.copy(selectedEvent = null, ticketQrToken = null, ticketQrFailed = false)
                }
            }

            ScheduleAction.OpenForm -> state.update {
                it.copy(showForm = true, date = it.now.toLocalDate().plusDays(1).toString(), titleError = false, dateError = false, timeError = false)
            }

            ScheduleAction.CloseForm -> state.update {
                it.copy(showForm = false, titleError = false, dateError = false, timeError = false)
            }

            is ScheduleAction.Title -> state.update { it.copy(title = action.value, titleError = false) }

            is ScheduleAction.Date -> state.update { it.copy(date = action.value, dateError = false) }

            is ScheduleAction.Time -> state.update { it.copy(time = action.value, timeError = false) }

            is ScheduleAction.SelectCourse -> state.update { it.copy(course = action.value) }

            is ScheduleAction.Complete -> useCase.complete(action.id)

            ScheduleAction.Save -> {
                val value = state.value
                val titleError = value.title.isBlank()
                val dateError = runCatching { LocalDate.parse(value.date.trim()) }.isFailure
                val timeError = runCatching { LocalTime.parse(value.time.trim()) }.isFailure
                if (titleError || dateError || timeError) {
                    state.update { it.copy(titleError = titleError, dateError = dateError, timeError = timeError) }
                    return
                }
                val valid = useCase.add(value.course, value.title, value.date, value.time)
                state.update { it.copy(showForm = !valid, dateError = !valid, timeError = !valid, title = if (valid) "" else it.title) }
            }
        }
    }

    /** Converts a repository event to its schedule UI model, omitting events with invalid timestamps. */
    private fun toScheduleEvent(event: Event): ScheduleEvent? = runCatching {
        val startAt = Instant.ofEpochMilli(event.startAt).atZone(clock.zone ?: ZoneId.systemDefault()).toLocalDateTime()
        val endAt = Instant.ofEpochMilli(event.endAt).atZone(clock.zone ?: ZoneId.systemDefault()).toLocalDateTime()
        ScheduleEvent(
            id = event.id,
            title = event.title,
            organizer = event.orgName.ifBlank { event.orgId },
            location = event.location,
            startAt = startAt,
            endAt = endAt,
            registration = if (event.id in registeredEventIds) EventRegistration.REGISTERED else EventRegistration.NOT_REGISTERED,
            accent = if (event.id in registeredEventIds) EventAccent.PRIMARY else EventAccent.WARNING,
            status = event.status,
            session = SchedulePeriod.fromHour(startAt.hour),
            campus = event.campus,
            category = event.category,
            registrationEndsAt = Instant.ofEpochMilli(event.registrationEndsAt()).atZone(clock.zone).toLocalDateTime(),
            remainingSeats = event.capacity.takeIf { it > 0 }?.let { (it - event.registeredCount).coerceAtLeast(0) },
        )
    }.getOrNull()
}
