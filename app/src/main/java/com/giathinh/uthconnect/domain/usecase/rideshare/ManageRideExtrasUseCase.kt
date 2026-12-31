package com.giathinh.uthconnect.domain.usecase.rideshare

import com.giathinh.uthconnect.domain.model.WeeklyRide
import com.giathinh.uthconnect.domain.repository.RideExtrasRepository
import java.time.DayOfWeek
import javax.inject.Inject

class ManageRideExtrasUseCase @Inject constructor(private val repository: RideExtrasRepository) {
    suspend fun rating(matchId: String, stars: Int? = null) = repository.rating(matchId, stars)
    suspend fun schedules() = repository.schedules()
    suspend fun setDays(postId: String, days: Set<DayOfWeek>) = repository.setDays(postId, days)
    suspend fun confirm(schedule: WeeklyRide) = repository.confirm(schedule)
}
