package com.giathinh.uthconnect.presentation.rideshare.mine

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.giathinh.uthconnect.domain.model.WeeklyRide
import com.giathinh.uthconnect.domain.usecase.AccessStudentSessionUseCase
import com.giathinh.uthconnect.domain.usecase.rideshare.ManageRideExtrasUseCase
import com.giathinh.uthconnect.presentation.rideshare.map.canPostRide
import com.giathinh.uthconnect.presentation.rideshare.match.toRideShareFailure
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toPersistentList
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import javax.inject.Inject

@HiltViewModel
class WeeklyRideViewModel @Inject constructor(
    private val extras: ManageRideExtrasUseCase,
    private val sessions: AccessStudentSessionUseCase,
) : ViewModel() {
    private val list = MutableStateFlow(persistentListOf<WeeklyRide>())
    val schedules = list.asStateFlow()
    private val events = Channel<MyRideActivityEvent>(Channel.BUFFERED)
    val results = events.receiveAsFlow()
    private val pending = MutableStateFlow(false)
    val busy = pending.asStateFlow()

    fun refresh() = update()

    fun setDays(postId: String, days: Set<DayOfWeek>) = update { extras.setDays(postId, days) }

    fun publish(schedule: WeeklyRide) = update {
        extras.confirm(schedule).onSuccess { events.send(MyRideActivityEvent.TripPublished) }
    }

    private fun update(change: (suspend () -> Result<Unit>)? = null) {
        if (!sessions.observe().value.profile.canPostRide()) {
            list.value = persistentListOf()
            return
        }
        if (pending.value) return
        pending.value = true
        viewModelScope.launch {
            try {
                val error = change?.invoke()?.exceptionOrNull()
                val loaded = extras.schedules()
                loaded.onSuccess { list.value = it.toPersistentList() }
                (error ?: loaded.exceptionOrNull())?.let {
                    events.send(MyRideActivityEvent.ShowFailure(it.toRideShareFailure()))
                }
            } finally {
                pending.value = false
            }
        }
    }
}
