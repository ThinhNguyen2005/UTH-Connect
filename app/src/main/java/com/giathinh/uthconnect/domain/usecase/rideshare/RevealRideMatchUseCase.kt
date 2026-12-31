package com.giathinh.uthconnect.domain.usecase.rideshare

import com.giathinh.uthconnect.domain.model.RideMatchDetails
import com.giathinh.uthconnect.domain.repository.RideShareRepository
import javax.inject.Inject

class RevealRideMatchUseCase @Inject constructor(
    private val repository: RideShareRepository,
) {
    suspend operator fun invoke(matchId: String): Result<RideMatchDetails> = repository.revealMatchDetails(matchId)
}
