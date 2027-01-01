package com.giathinh.uthconnect.domain.usecase.rideshare

import com.giathinh.uthconnect.domain.model.CampusReference
import com.giathinh.uthconnect.domain.model.DetourEstimate
import com.giathinh.uthconnect.domain.model.GeoPoint
import com.giathinh.uthconnect.domain.model.RideCandidate
import com.giathinh.uthconnect.domain.model.RideDirection
import com.giathinh.uthconnect.domain.model.RidePostSummary
import com.giathinh.uthconnect.domain.model.RideShareRules
import com.giathinh.uthconnect.domain.model.UthCampus
import com.giathinh.uthconnect.domain.repository.RideRouteEstimator
import com.giathinh.uthconnect.domain.repository.RideShareRepository
import com.giathinh.uthconnect.domain.ridematch.RideCandidateRanker
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import java.io.IOException
import javax.inject.Inject

class FindRideCandidatesUseCase @Inject constructor(
    private val repository: RideShareRepository,
    private val estimator: RideRouteEstimator,
) {
    // Scoped to the use case. Polling an unchanged route must not keep hitting OSRM.
    private var lastRequest: Pair<RidePostSummary, List<RideCandidate>>? = null
    private var lastResult = emptyList<RideCandidate>()

    suspend operator fun invoke(me: RidePostSummary): Result<List<RideCandidate>> {
        val candidates = repository.candidatesFor(me.id).getOrElse { return Result.failure(it) }
        return Result.success(rank(me, candidates))
    }

    private suspend fun rank(me: RidePostSummary, candidates: List<RideCandidate>): List<RideCandidate> {
        val request = me to candidates
        if (request == lastRequest) return lastResult
        val (origin, destination) = routeEndpoints(me)
        val enriched = enrichTopCandidates(candidates, origin, destination)
        val ranked = RideCandidateRanker.rank(enriched, me)
        lastRequest = request
        lastResult = ranked
        return ranked
    }

    private suspend fun enrichTopCandidates(
        candidates: List<RideCandidate>,
        origin: GeoPoint,
        destination: GeoPoint,
    ): List<RideCandidate> = coroutineScope {
        val top = candidates.take(RideShareRules.MAX_OSRM_CANDIDATES)
        val rest = candidates.drop(RideShareRules.MAX_OSRM_CANDIDATES).map { it.copy(estimate = null) }
        val estimatedTop = top.map { candidate ->
            async {
                val estimate = estimateSafely(origin, destination, candidate.post.publicLocation)
                candidate.copy(estimate = estimate)
            }
        }.awaitAll()
        estimatedTop + rest
    }

    private suspend fun estimateSafely(
        origin: GeoPoint,
        destination: GeoPoint,
        via: GeoPoint,
    ): DetourEstimate? = try {
        estimator.detour(origin, destination, via)
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: IOException) {
        null
    } catch (_: IllegalStateException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    }

    private fun routeEndpoints(me: RidePostSummary): Pair<GeoPoint, GeoPoint> = when (me.direction) {
        RideDirection.TO_CAMPUS -> me.publicLocation to campusPoint(me.destinationCampus, fallback = me.publicLocation)

        RideDirection.FROM_CAMPUS -> campusPoint(me.originCampus, fallback = me.publicLocation) to me.publicLocation

        RideDirection.CAMPUS_TO_CAMPUS ->
            campusPoint(me.originCampus, fallback = me.publicLocation) to
                campusPoint(me.destinationCampus, fallback = me.publicLocation)
    }

    private fun campusPoint(campus: UthCampus?, fallback: GeoPoint): GeoPoint = campus?.let {
        val (lat, lng) = CampusReference.of(it)
        GeoPoint(latitude = lat, longitude = lng)
    } ?: fallback
}
