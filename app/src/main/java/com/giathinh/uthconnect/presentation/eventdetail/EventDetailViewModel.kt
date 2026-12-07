package com.giathinh.uthconnect.presentation.eventdetail

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.giathinh.uthconnect.domain.model.ServerErrorCode
import com.giathinh.uthconnect.domain.repository.EventRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class EventDetailViewModel @Inject constructor(
    private val events: EventRepository,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {
    private val eventId: String = savedStateHandle.get<String>("eventId").orEmpty()
    private val _state = MutableStateFlow(EventDetailUiState(eventId = eventId))
    val state: StateFlow<EventDetailUiState> = _state.asStateFlow()
    private var registrationJob: Job? = null

    init {
        if (eventId.isBlank()) {
            _state.update { it.copy(loading = false, errorCode = ServerErrorCode.EventNotFound) }
        } else {
            observeRegistration()
            reload()
        }
    }

    fun reload() {
        if (eventId.isBlank()) return
        _state.update { it.copy(loading = true, error = null, errorCode = null) }
        viewModelScope.launch {
            events.getEventDetail(eventId).fold(
                onSuccess = { event ->
                    _state.update {
                        it.copy(
                            event = event,
                            loading = false,
                            errorCode = if (event == null) ServerErrorCode.EventNotFound else null,
                        )
                    }
                },
                onFailure = { error ->
                    if (error is CancellationException) throw error
                    _state.update {
                        it.copy(
                            loading = false,
                            error = error.message,
                            errorCode = ServerErrorCode.of(error),
                        )
                    }
                },
            )
        }
    }

    fun register() = mutate { events.registerCurrentUser(eventId) }

    fun cancelRegistration() = mutate { events.cancelCurrentRegistration(eventId) }

    private fun observeRegistration() {
        registrationJob = viewModelScope.launch {
            events.currentUserRegistrations().catch { error ->
                if (error is CancellationException) throw error
            }.collect { ids -> _state.update { it.copy(registered = eventId in ids) } }
        }
    }

    @Suppress("TooGenericExceptionCaught")
    private fun mutate(operation: suspend () -> Result<Unit>) {
        val current = _state.value
        if (current.submitting || current.event == null) return
        _state.update { it.copy(submitting = true, error = null, errorCode = null) }
        viewModelScope.launch {
            try {
                operation().getOrThrow()
                reload()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                _state.update {
                    it.copy(
                        error = error.message,
                        errorCode = ServerErrorCode.of(error),
                    )
                }
            } finally {
                _state.update { it.copy(submitting = false) }
            }
        }
    }
}
