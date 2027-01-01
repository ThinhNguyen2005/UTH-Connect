package com.giathinh.uthconnect.domain.usecase.rideshare

import com.giathinh.uthconnect.domain.repository.RideShareRepository
import javax.inject.Inject

class BlockRideUserUseCase @Inject constructor(
    private val repository: RideShareRepository,
) {
    suspend operator fun invoke(blockedUserId: String): Result<Unit> = repository.blockUser(blockedUserId)

    suspend fun unblock(blockedUserId: String): Result<Unit> = repository.unblockUser(blockedUserId)
}
