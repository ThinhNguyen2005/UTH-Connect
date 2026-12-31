package com.giathinh.uthconnect.data.repository

import com.giathinh.uthconnect.core.util.AppErrorReporter
import com.giathinh.uthconnect.domain.model.DetourEstimate
import com.giathinh.uthconnect.domain.model.GeoPoint
import com.giathinh.uthconnect.domain.model.RideShareRules
import com.giathinh.uthconnect.domain.repository.RideRouteEstimator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import java.io.IOException
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.max
import kotlin.math.roundToInt

@Singleton
class OsrmRideRouteEstimator @Inject constructor(
    private val osrmHttp: OsrmHttp,
) : RideRouteEstimator {
    private val json = Json { ignoreUnknownKeys = true }
    private val baseRouteCache = BoundedBaseRouteCache(BASE_ROUTE_CACHE_MAX_ENTRIES)

    override suspend fun detour(origin: GeoPoint, destination: GeoPoint, via: GeoPoint): DetourEstimate {
        val routed = withTimeoutOrNull(OSRM_TIMEOUT_MS.toLong()) {
            computeRoutedDetour(origin, destination, via)
        }
        return routed ?: fallbackDetour(origin, destination, via)
    }

    override suspend fun routeGeometry(points: List<GeoPoint>): List<GeoPoint> {
        if (points.size < MIN_ROUTE_POINTS) return points
        val coords = points.joinToString(";") { "${it.longitude},${it.latitude}" }
        val url = "$OSRM_BASE_URL/route/v1/driving/$coords?overview=full&geometries=geojson"
        val body = withTimeoutOrNull(OSRM_TIMEOUT_MS.toLong()) { fetchJsonSafely(url) }
        return body?.let(::parseGeometry) ?: points
    }

    private suspend fun computeRoutedDetour(
        origin: GeoPoint,
        destination: GeoPoint,
        via: GeoPoint,
    ): DetourEstimate? {
        val base = fetchBaseRoute(origin, destination) ?: return null
        val viaUrl = "$OSRM_BASE_URL/route/v1/driving/" +
            "${origin.longitude},${origin.latitude};" +
            "${via.longitude},${via.latitude};" +
            "${destination.longitude},${destination.latitude}?overview=false"
        val withVia = fetchJsonSafely(viaUrl)?.let(::parseDistanceAndDuration)
        return withVia?.let { routed ->
            val extraMeters = max(0.0, routed.distanceMeters - base.distanceMeters).roundToInt()
            val extraMinutes = (max(0.0, routed.durationSeconds - base.durationSeconds) / SECONDS_PER_MINUTE)
                .roundToInt()
            DetourEstimate(
                extraMeters = extraMeters,
                extraMinutes = extraMinutes,
                isEstimateFallback = false,
            )
        }
    }

    private suspend fun fetchBaseRoute(origin: GeoPoint, destination: GeoPoint): RouteMetrics? {
        val key = String.format(
            Locale.US,
            "%.4f,%.4f;%.4f,%.4f",
            origin.latitude,
            origin.longitude,
            destination.latitude,
            destination.longitude,
        )
        val cached = synchronized(baseRouteCache) { baseRouteCache[key] }
        if (cached != null) return cached
        val url = "$OSRM_BASE_URL/route/v1/driving/" +
            "${origin.longitude},${origin.latitude};" +
            "${destination.longitude},${destination.latitude}?overview=false"
        return fetchJsonSafely(url)?.let(::parseDistanceAndDuration)?.also { parsed ->
            synchronized(baseRouteCache) { baseRouteCache[key] = parsed }
        }
    }

    private suspend fun fetchJsonSafely(url: String): String? = try {
        osrmHttp.getJson(url, OSRM_TIMEOUT_MS)
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (error: IOException) {
        AppErrorReporter.warn(LOG_TAG, "OSRM request failed, using fallback", error)
        null
    }

    private fun parseDistanceAndDuration(body: String): RouteMetrics? = try {
        val route = json.parseToJsonElement(body).jsonObject["routes"]?.jsonArray?.firstOrNull()?.jsonObject
            ?: return null
        val distance = (route["distance"] as? JsonPrimitive)?.doubleOrNull ?: return null
        val duration = (route["duration"] as? JsonPrimitive)?.doubleOrNull ?: return null
        if (!distance.isFinite() || !duration.isFinite()) return null
        RouteMetrics(distanceMeters = distance, durationSeconds = duration)
    } catch (error: SerializationException) {
        AppErrorReporter.warn(LOG_TAG, "Invalid OSRM detour JSON", error)
        null
    } catch (error: IllegalArgumentException) {
        AppErrorReporter.warn(LOG_TAG, "Malformed OSRM detour JSON structure", error)
        null
    }

    private fun parseGeometry(body: String): List<GeoPoint>? = try {
        val coordinates = json.parseToJsonElement(body)
            .jsonObject["routes"]?.jsonArray?.firstOrNull()
            ?.jsonObject?.get("geometry")?.jsonObject
            ?.get("coordinates")?.jsonArray
            ?: return null
        val parsed = coordinates.mapNotNull { entry ->
            val pair = entry.jsonArray
            if (pair.size < MIN_COORDINATE_ELEMENTS) return@mapNotNull null
            val lng = (pair[0] as? JsonPrimitive)?.doubleOrNull ?: return@mapNotNull null
            val lat = (pair[1] as? JsonPrimitive)?.doubleOrNull ?: return@mapNotNull null
            if (!lat.isFinite() || !lng.isFinite()) return@mapNotNull null
            GeoPoint(latitude = lat, longitude = lng)
        }
        parsed.takeIf { it.size >= MIN_ROUTE_POINTS }
    } catch (error: SerializationException) {
        AppErrorReporter.warn(LOG_TAG, "Invalid OSRM geometry JSON", error)
        null
    } catch (error: IllegalArgumentException) {
        AppErrorReporter.warn(LOG_TAG, "Malformed OSRM geometry JSON structure", error)
        null
    }

    private fun fallbackDetour(origin: GeoPoint, destination: GeoPoint, via: GeoPoint): DetourEstimate {
        val extraMeters = max(
            0.0,
            RideShareRules.haversineMeters(origin, via) +
                RideShareRules.haversineMeters(via, destination) -
                RideShareRules.haversineMeters(origin, destination),
        )
        val extraMinutes = (extraMeters / FALLBACK_METERS_PER_MINUTE).roundToInt()
        return DetourEstimate(
            extraMeters = extraMeters.roundToInt(),
            extraMinutes = extraMinutes,
            isEstimateFallback = true,
        )
    }

    private data class RouteMetrics(
        val distanceMeters: Double,
        val durationSeconds: Double,
    )

    private class BoundedBaseRouteCache(
        private val maxEntries: Int,
    ) : LinkedHashMap<String, RouteMetrics>(maxEntries, CACHE_LOAD_FACTOR, true) {
        override fun removeEldestEntry(
            eldest: MutableMap.MutableEntry<String, RouteMetrics>?,
        ): Boolean = size > maxEntries
    }

    private companion object {
        const val LOG_TAG = "RideOsrm"
        const val BASE_ROUTE_CACHE_MAX_ENTRIES = 128
        const val CACHE_LOAD_FACTOR = 0.75f
        const val SECONDS_PER_MINUTE = 60.0
        const val FALLBACK_METERS_PER_MINUTE = 333.0
        const val MIN_ROUTE_POINTS = 2
        const val MIN_COORDINATE_ELEMENTS = 2
    }
}
