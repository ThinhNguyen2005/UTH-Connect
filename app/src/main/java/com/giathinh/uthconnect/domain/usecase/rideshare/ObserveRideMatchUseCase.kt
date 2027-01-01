package com.giathinh.uthconnect.domain.usecase.rideshare

import com.giathinh.uthconnect.domain.model.RideMatchEvent
import com.giathinh.uthconnect.domain.model.RideMatchSummary
import com.giathinh.uthconnect.domain.repository.RideShareRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.onStart
import javax.inject.Inject

class ObserveRideMatchUseCase @Inject constructor(
    private val repository: RideShareRepository,
) {
    fun inbox(userId: String): Flow<List<RideMatchSummary>> = repository.inboxChanges(userId)
        .onStart { emit(Unit) }
        .conflate()
        .mapNotNull { repository.myMatches().getOrNull() }
        .distinctUntilChanged()

    operator fun invoke(matchId: String): Flow<RideMatchEvent> = repository.observeMatchEvents(matchId)
}
