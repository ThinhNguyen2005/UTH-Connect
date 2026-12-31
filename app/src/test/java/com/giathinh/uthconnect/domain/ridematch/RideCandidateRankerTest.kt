package com.giathinh.uthconnect.domain.ridematch

import com.giathinh.uthconnect.domain.model.DetourEstimate
import com.giathinh.uthconnect.domain.model.GeoPoint
import com.giathinh.uthconnect.domain.model.RideAuthorSummary
import com.giathinh.uthconnect.domain.model.RideCandidate
import com.giathinh.uthconnect.domain.model.RideCost
import com.giathinh.uthconnect.domain.model.RideDirection
import com.giathinh.uthconnect.domain.model.RidePostSummary
import com.giathinh.uthconnect.domain.model.RideRole
import com.giathinh.uthconnect.domain.model.UthCampus
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant

class RideCandidateRankerTest {
    private val now = Instant.parse("2026-12-31T08:00:00Z")

    @Test
    fun `score weights detour, time gap, and pickup distance with fallback when estimate missing`() {
        val withEstimate = candidate(
            id = "a",
            location = GeoPoint(10.8049, 106.7168),
            crossTrackM = 1200,
            timeGapMin = 10,
            estimate = DetourEstimate(extraMeters = 800, extraMinutes = 5, isEstimateFallback = false),
        )
        // 0.6*5 + 0.3*10 + 0.1*2.0 = 3.0 + 3.0 + 0.2 = 6.2
        assertEquals(6.2, RideCandidateRanker.score(withEstimate, pickupKm = 2.0), 1e-9)

        val fallbackEstimate = candidate(
            id = "b",
            location = GeoPoint(10.8049, 106.7168),
            crossTrackM = 1000,
            timeGapMin = null,
            estimate = null,
        )
        // detourMin = (1000/1000)*3.0 = 3.0; 0.6*3.0 + 0.3*0 + 0.1*1.0 = 1.9
        assertEquals(1.9, RideCandidateRanker.score(fallbackEstimate, pickupKm = 1.0), 1e-9)
    }

    @Test
    fun `rank sorts ascending and preserves original order on ties`() {
        val me = post(id = "me", location = GeoPoint(10.8300, 106.6600), role = RideRole.DRIVER)
        val slow = candidate(
            id = "slow",
            location = GeoPoint(10.8300, 106.6600),
            crossTrackM = 500,
            timeGapMin = 10,
            estimate = DetourEstimate(extraMeters = 2000, extraMinutes = 8, isEstimateFallback = false),
        )
        val tieFirst = candidate(
            id = "tie-1",
            location = GeoPoint(10.8300, 106.6600),
            crossTrackM = 200,
            timeGapMin = 5,
            estimate = DetourEstimate(extraMeters = 400, extraMinutes = 2, isEstimateFallback = false),
        )
        val tieSecond = candidate(
            id = "tie-2",
            location = GeoPoint(10.8300, 106.6600),
            crossTrackM = 200,
            timeGapMin = 5,
            estimate = DetourEstimate(extraMeters = 400, extraMinutes = 2, isEstimateFallback = false),
        )
        val ranked = RideCandidateRanker.rank(listOf(slow, tieFirst, tieSecond), me)
        assertEquals(listOf("tie-1", "tie-2", "slow"), ranked.map { it.post.id })
    }

    private fun candidate(
        id: String,
        location: GeoPoint,
        crossTrackM: Int?,
        timeGapMin: Int?,
        estimate: DetourEstimate?,
    ): RideCandidate = RideCandidate(
        post = post(id = id, location = location, role = RideRole.PASSENGER),
        crossTrackM = crossTrackM,
        timeGapMin = timeGapMin,
        estimate = estimate,
    )

    private fun post(id: String, location: GeoPoint, role: RideRole): RidePostSummary = RidePostSummary(
        id = id,
        author = RideAuthorSummary(id = "author-$id", displayName = "User $id", studentVerified = true),
        role = role,
        direction = RideDirection.TO_CAMPUS,
        destinationCampus = UthCampus.CS3_TO_KY,
        publicLocation = location,
        areaLabel = "Area $id",
        departureAt = now,
        seatsLeft = 1,
        cost = RideCost.FREE,
    )
}
