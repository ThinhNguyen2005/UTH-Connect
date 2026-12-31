package com.giathinh.uthconnect.domain.usecase.rideshare

import com.giathinh.uthconnect.domain.model.RideInputField
import com.giathinh.uthconnect.domain.model.RideShareException
import com.giathinh.uthconnect.domain.model.RideShareFailure
import com.giathinh.uthconnect.domain.model.RideShareRules
import com.giathinh.uthconnect.domain.repository.RideShareRepository
import javax.inject.Inject

class SendRideMessageUseCase @Inject constructor(
    private val repository: RideShareRepository,
) {
    suspend operator fun invoke(
        matchId: String,
        content: String,
        quickReplyCode: String? = null,
    ): Result<String> {
        val trimmed = content.trim()
        if (trimmed.isEmpty() || trimmed.length > RideShareRules.MAX_MESSAGE_LENGTH) {
            return Result.failure(RideShareException(RideShareFailure.InvalidInput(RideInputField.NOTE)))
        }
        return repository.sendMessage(
            matchId = matchId,
            content = trimmed,
            quickReplyCode = quickReplyCode?.trim()?.takeIf { it.isNotEmpty() },
        )
    }
}
