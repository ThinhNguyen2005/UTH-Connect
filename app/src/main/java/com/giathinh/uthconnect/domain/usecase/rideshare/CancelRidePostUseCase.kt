package com.giathinh.uthconnect.domain.usecase.rideshare

import com.giathinh.uthconnect.domain.repository.RideShareRepository
import javax.inject.Inject

class CancelRidePostUseCase @Inject constructor(
    private val repository: RideShareRepository,
) {
    suspend operator fun invoke(postId: String): Result<Unit> = repository.cancelPost(postId)
}
