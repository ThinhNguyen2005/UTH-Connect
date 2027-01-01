package com.giathinh.uthconnect.fake

import com.giathinh.uthconnect.domain.model.DetourEstimate
import com.giathinh.uthconnect.domain.model.GeoPoint
import com.giathinh.uthconnect.domain.repository.RideRouteEstimator
import java.util.Collections

class FakeRideRouteEstimator(
    private val detourHandler: suspend (origin: GeoPoint, destination: GeoPoint, via: GeoPoint) -> DetourEstimate =
        { _, _, _ -> DetourEstimate(extraMeters = 500, extraMinutes = 2, isEstimateFallback = false) },
    private val geometryHandler: suspend (points: List<GeoPoint>) -> List<GeoPoint> = { it },
) : RideRouteEstimator {
    val detourCalls: MutableList<Triple<GeoPoint, GeoPoint, GeoPoint>> =
        Collections.synchronizedList(mutableListOf())
    val geometryCalls: MutableList<List<GeoPoint>> =
        Collections.synchronizedList(mutableListOf())

    override suspend fun detour(origin: GeoPoint, destination: GeoPoint, via: GeoPoint): DetourEstimate {
        detourCalls += Triple(origin, destination, via)
        return detourHandler(origin, destination, via)
    }

    override suspend fun routeGeometry(points: List<GeoPoint>): List<GeoPoint> {
        geometryCalls += points
        return geometryHandler(points)
    }
}
