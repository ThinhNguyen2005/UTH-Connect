package com.giathinh.uthconnect.domain.usecase.rideshare

import com.giathinh.uthconnect.domain.model.RideInputField
import com.giathinh.uthconnect.domain.model.RideShareException
import com.giathinh.uthconnect.domain.model.RideShareFailure
import com.giathinh.uthconnect.domain.model.RideShareRules
import com.giathinh.uthconnect.domain.repository.RideShareRepository
import javax.inject.Inject

class RequestRideMatchUseCase @Inject constructor(
    private val repository: RideShareRepository,
) {
    suspend operator fun invoke(
        targetPostId: String,
        seats: Int = 1,
        message: String? = null,
    ): Result<String> {
        if (seats !in RideShareRules.SEATS_RANGE) {
            return Result.failure(RideShareException(RideShareFailure.InvalidInput(RideInputField.SEATS)))
        }
        return repository.requestMatch(
            targetPostId = targetPostId,
            seats = seats,
            message = message?.trim()?.takeIf { it.isNotEmpty() },
        )
    }
}
