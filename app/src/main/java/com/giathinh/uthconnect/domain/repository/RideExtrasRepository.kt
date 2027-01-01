package com.giathinh.uthconnect.domain.repository

import com.giathinh.uthconnect.domain.model.RideRating
import com.giathinh.uthconnect.domain.model.WeeklyRide
import java.time.DayOfWeek

interface RideExtrasRepository {
    suspend fun rating(matchId: String, stars: Int? = null): Result<RideRating>
    suspend fun schedules(): Result<List<WeeklyRide>>
    suspend fun setDays(postId: String, days: Set<DayOfWeek>): Result<Unit>
    suspend fun confirm(schedule: WeeklyRide): Result<Unit>
}
