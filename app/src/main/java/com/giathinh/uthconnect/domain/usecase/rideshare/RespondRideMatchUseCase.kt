package com.giathinh.uthconnect.domain.usecase.rideshare

import com.giathinh.uthconnect.domain.repository.RideShareRepository
import javax.inject.Inject

class RespondRideMatchUseCase @Inject constructor(
    private val repository: RideShareRepository,
) {
    suspend operator fun invoke(
        matchId: String,
        accept: Boolean,
    ): Result<Unit> = repository.respondMatch(matchId = matchId, accept = accept)
}
