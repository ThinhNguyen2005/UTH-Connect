package com.giathinh.uthconnect.domain.usecase.rideshare

import com.giathinh.uthconnect.domain.model.RideReportReason
import com.giathinh.uthconnect.domain.repository.RideShareRepository
import javax.inject.Inject

class ReportRideUserUseCase @Inject constructor(
    private val repository: RideShareRepository,
) {
    suspend operator fun invoke(
        reportedUserId: String,
        reason: RideReportReason,
        postId: String? = null,
        matchId: String? = null,
        details: String = "",
    ): Result<String> = repository.reportUser(
        reportedUserId = reportedUserId,
        reason = reason,
        postId = postId,
        matchId = matchId,
        details = details.trim(),
    )
}
