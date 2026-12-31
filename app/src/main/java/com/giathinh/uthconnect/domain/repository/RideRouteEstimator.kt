package com.giathinh.uthconnect.domain.repository

import com.giathinh.uthconnect.domain.model.DetourEstimate
import com.giathinh.uthconnect.domain.model.GeoPoint

interface RideRouteEstimator {
    suspend fun detour(origin: GeoPoint, destination: GeoPoint, via: GeoPoint): DetourEstimate
    suspend fun routeGeometry(points: List<GeoPoint>): List<GeoPoint>
}
