package com.giathinh.uthconnect.domain.usecase.rideshare

import com.giathinh.uthconnect.domain.repository.RideShareRepository
import javax.inject.Inject

class CancelRideMatchUseCase @Inject constructor(
    private val repository: RideShareRepository,
) {
    suspend operator fun invoke(matchId: String, reason: String? = null): Result<Unit> = repository.cancelMatch(
        matchId = matchId,
        reason = reason?.trim()?.takeIf { it.isNotEmpty() },
    )
}
