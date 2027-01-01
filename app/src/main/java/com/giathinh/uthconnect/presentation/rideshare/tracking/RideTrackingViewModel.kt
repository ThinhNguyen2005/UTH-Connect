package com.giathinh.uthconnect.presentation.rideshare.tracking

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.giathinh.uthconnect.domain.model.CurrentRide
import com.giathinh.uthconnect.domain.model.RideOperation
import com.giathinh.uthconnect.domain.model.RideResult
import com.giathinh.uthconnect.domain.model.RideTracking
import com.giathinh.uthconnect.domain.model.RideUpdate
import com.giathinh.uthconnect.domain.usecase.rideshare.ObserveRideMatchUseCase
import com.giathinh.uthconnect.domain.usecase.rideshare.TrackRideUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject

data class TrackingState(
    val ride: RideTracking? = null,
    val items: List<CurrentRide> = emptyList(),
    val busy: Boolean = false,
    val failed: Boolean = false,
    val revoking: String? = null,
    val remaining: Int? = null,
    val preview: String? = null,
    val previewOptions: String? = null,
)

internal sealed interface TrackingEffect {
    data class Locate(val action: RideOperation) : TrackingEffect
    data class Share(val token: String) : TrackingEffect
    data class Navigate(val child: String?) : TrackingEffect
}

@HiltViewModel
class RideTrackingViewModel @Inject constructor(
    saved: SavedStateHandle,
    private val tracker: TrackRideUseCase,
    private val observe: ObserveRideMatchUseCase,
) : ViewModel() {
    val id = saved.get<String>("matchId")
    val user = tracker.account
    private val lock = Mutex()
    private val state = MutableStateFlow(TrackingState())
    val uiState = state.asStateFlow()
    private val events = Channel<TrackingEffect>(Channel.BUFFERED)
    internal val effects = events.receiveAsFlow()

    suspend fun refresh() = lock.withLock {
        if (user == null || user != tracker.account) {
            state.value = TrackingState(failed = true)
        } else if (id == null) {
            state.value = TrackingState(items = tracker.current(user).getOrNull().orEmpty())
        } else {
            fetch(user, id)
        }
    }

    suspend fun watch() {
        if (id != null) observe(id).collect { refresh() }
    }

    suspend fun poll() {
        while (true) {
            refresh()
            delay(if (id == null) HOME_POLL else TRIP_POLL)
        }
    }

    private suspend fun fetch(owner: String, match: String) {
        tracker.read(owner, match).fold(
            onSuccess = { ride ->
                state.update { it.copy(ride = ride, failed = false, remaining = it.remaining.takeIf { ride.locked }) }
            },
            onFailure = { state.update { it.copy(failed = true, ride = it.ride?.copy(pin = null, location = null)) } },
        )
    }

    fun act(update: RideUpdate) {
        val stopping = update.operation == RideOperation.STOP_HELP || update.operation == RideOperation.STOP_GPS
        if ((state.value.busy && !stopping) || user == null) return
        if (id == null || user != tracker.account) return
        state.update { it.copy(busy = true, preview = null, previewOptions = null, remaining = null) }
        viewModelScope.launch {
            lock.withLock {
                tracker.act(user, id, update).fold(
                    onSuccess = { result ->
                        publishEffect(update.operation, result)
                        if (update.operation != RideOperation.ACCEPT && update.operation != RideOperation.DECLINE) {
                            fetch(user, id)
                        }
                        state.update {
                            it.copy(
                                busy = false,
                                revoking = if (result.queued) update.value else it.revoking,
                                remaining = result.remaining,
                                preview = result.preview,
                                previewOptions = update.value.takeIf { result.preview != null },
                            )
                        }
                    },
                    onFailure = { state.update { it.copy(busy = false, failed = true) } },
                )
            }
        }
    }

    private suspend fun publishEffect(operation: RideOperation, result: RideResult) {
        when (operation) {
            RideOperation.ACCEPT, RideOperation.DECLINE ->
                events.send(TrackingEffect.Navigate(result.child))

            RideOperation.SHARE -> result.token?.let { events.send(TrackingEffect.Share(it)) }

            RideOperation.GPS, RideOperation.HELP, RideOperation.ONCE ->
                events.send(TrackingEffect.Locate(operation))

            else -> Unit
        }
    }

    private companion object {
        const val TRIP_POLL = 12_000L
        const val HOME_POLL = 45_000L
    }
}
