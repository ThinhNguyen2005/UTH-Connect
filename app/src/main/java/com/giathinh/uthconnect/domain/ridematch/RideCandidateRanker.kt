package com.giathinh.uthconnect.domain.ridematch

import com.giathinh.uthconnect.domain.model.RideCandidate
import com.giathinh.uthconnect.domain.model.RidePostSummary
import com.giathinh.uthconnect.domain.model.RideRole
import com.giathinh.uthconnect.domain.model.RideShareRules

object RideCandidateRanker {
    private const val DETOUR_WEIGHT = 0.6
    private const val TIME_GAP_WEIGHT = 0.3
    private const val PICKUP_DISTANCE_WEIGHT = 0.1
    private const val METERS_PER_KM = 1_000.0
    private const val FALLBACK_MINUTES_PER_KM = 3.0

    fun score(candidate: RideCandidate, pickupKm: Double): Double {
        val detourMin = candidate.estimate?.extraMinutes?.toDouble()
            ?: (((candidate.crossTrackM ?: 0) / METERS_PER_KM) * FALLBACK_MINUTES_PER_KM)
        val timeGapMin = (candidate.timeGapMin ?: 0).toDouble()
        return DETOUR_WEIGHT * detourMin + TIME_GAP_WEIGHT * timeGapMin + PICKUP_DISTANCE_WEIGHT * pickupKm
    }

    fun rank(candidates: List<RideCandidate>, me: RidePostSummary): List<RideCandidate> = candidates.sortedWith(
        compareBy<RideCandidate> { candidate ->
            if (me.role == RideRole.DRIVER) {
                RideShareRules.haversineMeters(me.publicLocation, candidate.post.publicLocation)
            } else {
                0.0
            }
        }.thenBy { candidate ->
            val pickupKm = RideShareRules.haversineMeters(me.publicLocation, candidate.post.publicLocation) /
                METERS_PER_KM
            score(candidate, pickupKm)
        },
    )
}
