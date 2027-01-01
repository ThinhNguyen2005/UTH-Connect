package com.giathinh.uthconnect.domain.model

import java.time.DayOfWeek
import java.time.Instant

data class RideRating(val average: Double, val count: Int, val mine: Int?)

data class WeeklyRide(
    val postId: String,
    val days: Set<DayOfWeek>,
    val area: String,
    val direction: RideDirection,
    val origin: UthCampus?,
    val destination: UthCampus?,
    val role: RideRole,
    val next: Instant,
) {
    fun canConfirm(now: Instant): Boolean {
        if (next <= now) return false
        return RideShareRules.isDepartureAllowed(RideTiming.SCHEDULED, next, now)
    }
}
