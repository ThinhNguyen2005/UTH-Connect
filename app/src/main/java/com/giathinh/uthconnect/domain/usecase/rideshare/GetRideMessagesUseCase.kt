package com.giathinh.uthconnect.domain.usecase.rideshare

import com.giathinh.uthconnect.domain.model.RideMessage
import com.giathinh.uthconnect.domain.repository.RideShareRepository
import javax.inject.Inject

class GetRideMessagesUseCase @Inject constructor(
    private val repository: RideShareRepository,
) {
    suspend operator fun invoke(matchId: String): Result<List<RideMessage>> = repository.messages(matchId)
}
