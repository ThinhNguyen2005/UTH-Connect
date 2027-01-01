package com.giathinh.uthconnect.domain.usecase.rideshare

import com.giathinh.uthconnect.domain.model.RidePostDraft
import com.giathinh.uthconnect.domain.model.RideShareException
import com.giathinh.uthconnect.domain.model.RideShareFailure
import com.giathinh.uthconnect.domain.model.RideShareRules
import com.giathinh.uthconnect.domain.repository.RideShareRepository
import java.time.Instant
import javax.inject.Inject

class CreateRidePostUseCase @Inject constructor(
    private val repository: RideShareRepository,
) {
    suspend operator fun invoke(
        draft: RidePostDraft,
        now: Instant = Instant.now(),
    ): Result<String> {
        val invalidField = RideShareRules.validateDraft(draft, now)
        if (invalidField != null) {
            return Result.failure(RideShareException(RideShareFailure.InvalidInput(invalidField)))
        }
        return repository.createPost(draft)
    }
}
