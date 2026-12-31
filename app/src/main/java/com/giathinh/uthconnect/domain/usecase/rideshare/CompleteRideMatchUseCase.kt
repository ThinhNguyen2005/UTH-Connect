package com.giathinh.uthconnect.domain.usecase.rideshare

import com.giathinh.uthconnect.domain.repository.RideShareRepository
import javax.inject.Inject

class CompleteRideMatchUseCase @Inject constructor(
    private val repository: RideShareRepository,
) {
    suspend operator fun invoke(matchId: String): Result<Unit> = repository.completeMatch(matchId)
}
