package com.giathinh.uthconnect.domain.usecase.rideshare

import com.giathinh.uthconnect.domain.model.DetourEstimate
import com.giathinh.uthconnect.domain.model.GeoPoint
import com.giathinh.uthconnect.domain.model.RideAuthorSummary
import com.giathinh.uthconnect.domain.model.RideCandidate
import com.giathinh.uthconnect.domain.model.RideCost
import com.giathinh.uthconnect.domain.model.RideDirection
import com.giathinh.uthconnect.domain.model.RidePostSummary
import com.giathinh.uthconnect.domain.model.RideRole
import com.giathinh.uthconnect.domain.model.UthCampus
import com.giathinh.uthconnect.fake.FakeRideRouteEstimator
import com.giathinh.uthconnect.fake.FakeRideShareRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.time.Instant

class FindRideCandidatesUseCaseTest {
    private val now = Instant.parse("2026-12-31T08:00:00Z")

    @Test
    fun `estimates at most first 8 candidates, leaves remaining with null estimate, and ranks`() = runTest {
        val repo = FakeRideShareRepository()
        val candidates = (1..12).map { index ->
            RideCandidate(
                post = post("c$index", GeoPoint(10.8300 + index * 0.001, 106.6600)),
                crossTrackM = if (index <= 8) 500 else 100,
                timeGapMin = 0,
            )
        }
        repo.candidatesResult = Result.success(candidates)
        val estimator = FakeRideRouteEstimator(
            detourHandler = { _, _, via ->
                val index = ((via.latitude - 10.8300) / 0.001).toInt()
                DetourEstimate(extraMeters = index * 100, extraMinutes = 10 - index, isEstimateFallback = false)
            },
        )
        val useCase = FindRideCandidatesUseCase(repo, estimator)
        val me = post("me", GeoPoint(10.8300, 106.6600), role = RideRole.DRIVER)

        val ranked = useCase(me).getOrThrow()

        assertEquals(8, estimator.detourCalls.size)
        assertEquals(12, ranked.size)
        val byId = ranked.associateBy { it.post.id }
        (1..8).forEach { assertNotNull("c$it should have estimate", byId["c$it"]?.estimate) }
        (9..12).forEach { assertNull("c$it should keep null estimate", byId["c$it"]?.estimate) }
    }

    @Test
    fun `swallows individual estimator errors without failing the whole search`() = runTest {
        val repo = FakeRideShareRepository()
        repo.candidatesResult = Result.success(
            listOf(
                RideCandidate(post("fail", GeoPoint(10.8310, 106.6600)), crossTrackM = 400, timeGapMin = 0),
                RideCandidate(post("ok", GeoPoint(10.8320, 106.6600)), crossTrackM = 100, timeGapMin = 0),
            ),
        )
        val estimator = FakeRideRouteEstimator(
            detourHandler = { _, _, via ->
                if (via.latitude < 10.8315) throw IOException("timeout")
                DetourEstimate(extraMeters = 100, extraMinutes = 1, isEstimateFallback = false)
            },
        )
        val result = FindRideCandidatesUseCase(repo, estimator)(
            post("me", GeoPoint(10.8300, 106.6600), role = RideRole.DRIVER),
        ).getOrThrow()

        assertEquals(2, result.size)
        assertNull(result.first { it.post.id == "fail" }.estimate)
        assertNotNull(result.first { it.post.id == "ok" }.estimate)
    }

    @Test
    fun `rethrows CancellationException from estimator`() = runTest {
        val repo = FakeRideShareRepository()
        repo.candidatesResult = Result.success(
            listOf(RideCandidate(post("c1", GeoPoint(10.8310, 106.6600)), crossTrackM = 100, timeGapMin = 0)),
        )
        val estimator = FakeRideRouteEstimator(
            detourHandler = { _, _, _ -> throw CancellationException("cancelled") },
        )
        val caught = try {
            FindRideCandidatesUseCase(repo, estimator)(
                post("me", GeoPoint(10.8300, 106.6600), role = RideRole.DRIVER),
            )
            false
        } catch (_: CancellationException) {
            true
        }
        assertTrue(caught)
    }

    private fun post(
        id: String,
        location: GeoPoint,
        role: RideRole = RideRole.PASSENGER,
    ): RidePostSummary = RidePostSummary(
        id = id,
        author = RideAuthorSummary(id = "u-$id", displayName = id, studentVerified = true),
        role = role,
        direction = RideDirection.TO_CAMPUS,
        destinationCampus = UthCampus.CS3_TO_KY,
        publicLocation = location,
        areaLabel = id,
        departureAt = now,
        seatsLeft = 1,
        cost = RideCost.FREE,
    )
}
