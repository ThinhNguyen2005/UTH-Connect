package com.giathinh.uthconnect.domain.usecase.rideshare

import com.giathinh.uthconnect.domain.model.RideDirection
import com.giathinh.uthconnect.domain.model.RidePostSummary
import com.giathinh.uthconnect.domain.model.RideRole
import com.giathinh.uthconnect.domain.model.UthCampus
import com.giathinh.uthconnect.domain.repository.RideShareRepository
import javax.inject.Inject

class BrowseRidePostsUseCase @Inject constructor(
    private val repository: RideShareRepository,
) {
    suspend operator fun invoke(
        direction: RideDirection,
        campus: UthCampus,
        role: RideRole? = null,
    ): Result<List<RidePostSummary>> = repository.browsePosts(
        direction = direction,
        campus = campus,
        role = role,
    )
}
