package com.giathinh.uthconnect.presentation.rideshare

import androidx.lifecycle.ViewModel
import com.giathinh.uthconnect.domain.model.RideMatchStatus
import com.giathinh.uthconnect.domain.model.RideMatchSummary
import com.giathinh.uthconnect.domain.usecase.AccessStudentSessionUseCase
import com.giathinh.uthconnect.domain.usecase.rideshare.ObserveRideMatchUseCase
import com.giathinh.uthconnect.presentation.rideshare.map.canPostRide
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import javax.inject.Inject

@HiltViewModel
class RideAlertViewModel @Inject constructor(
    private val sessions: AccessStudentSessionUseCase,
    private val observe: ObserveRideMatchUseCase,
) : ViewModel() {
    private val alert = MutableStateFlow<RideMatchSummary?>(null)
    val current = alert.asStateFlow()
    private val seen = mutableSetOf<Pair<String, RideMatchStatus>>()
    private var pending = emptyList<RideMatchSummary>()
    private var owner: String? = null

    suspend fun watch(userId: String, changed: () -> Unit) {
        sessions.observe().map { it.profile.canPostRide() }.distinctUntilChanged().collectLatest { allowed ->
            if (owner != userId || !allowed) {
                seen.clear()
                pending = emptyList()
                owner = userId
            }
            alert.value = null
            if (allowed) {
                observe.inbox(userId).collect { matches ->
                    val before = pending
                    pending = matches.filter {
                        (it.isTargetAuthor && it.status == RideMatchStatus.PENDING) ||
                            (!it.isTargetAuthor && it.status == RideMatchStatus.CONFIRMED)
                    }
                    if (before != pending) changed()
                    seen.retainAll(pending.map { it.id to it.status }.toSet())
                    showNext()
                }
            }
        }
    }

    fun dismiss() {
        current.value?.let { seen += it.id to it.status }
        showNext()
    }

    fun clear() {
        alert.value = null
        pending = emptyList()
        owner = null
        seen.clear()
    }

    private fun showNext() {
        alert.value = pending.firstOrNull { (it.id to it.status) !in seen }
    }
}
