package com.giathinh.uthconnect.domain.usecase.rideshare

import com.giathinh.uthconnect.domain.model.RideMatchEvent
import com.giathinh.uthconnect.domain.repository.RideShareRepository
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

class ObserveRideMatchUseCase @Inject constructor(
    private val repository: RideShareRepository,
) {
    operator fun invoke(matchId: String): Flow<RideMatchEvent> = repository.observeMatchEvents(matchId)
}
