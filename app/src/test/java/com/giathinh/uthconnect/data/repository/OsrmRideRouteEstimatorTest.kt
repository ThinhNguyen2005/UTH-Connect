package com.giathinh.uthconnect.data.repository

import com.giathinh.uthconnect.domain.model.GeoPoint
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger

class OsrmRideRouteEstimatorTest {
    private val origin = GeoPoint(10.83001, 106.66001)
    private val destination = GeoPoint(10.8657, 106.6187)
    private val via = GeoPoint(10.8480, 106.6400)

    @Test
    fun `detour caches base route rounded to 4 decimals and computes delta`() = runTest {
        val baseCalls = AtomicInteger(0)
        val viaCalls = AtomicInteger(0)
        val osrmHttp = OsrmHttp { url ->
            val semicolonCount = url.count { it == ';' }
            if (semicolonCount == 1) {
                baseCalls.incrementAndGet()
                """{"routes":[{"distance":6000.0,"duration":900.0}]}"""
            } else {
                viaCalls.incrementAndGet()
                """{"routes":[{"distance":6800.0,"duration":1080.0}]}"""
            }
        }
        val estimator = OsrmRideRouteEstimator(osrmHttp)

        val first = estimator.detour(origin, destination, via)
        // Slightly nudged coordinate still rounds to same 4-decimal key
        val second = estimator.detour(GeoPoint(10.83002, 106.66002), destination, via)

        assertEquals(1, baseCalls.get())
        assertEquals(2, viaCalls.get())
        assertEquals(800, first.extraMeters)
        assertEquals(3, first.extraMinutes)
        assertFalse(first.isEstimateFallback)
        assertEquals(first, second)
    }

    @Test
    fun `detour falls back to haversine when http returns null or throws IOException`() = runTest {
        val failingClients = listOf(
            OsrmHttp { null },
            OsrmHttp { throw IOException("403 forbidden") },
        )
        for (client in failingClients) {
            val estimator = OsrmRideRouteEstimator(client)
            val detour = estimator.detour(origin, destination, via)
            assertTrue(detour.isEstimateFallback)
            assertTrue(detour.extraMeters >= 0)
            assertTrue(detour.extraMinutes >= 0)
        }
    }

    @Test
    fun `detour falls back to haversine on malformed JSON`() = runTest {
        val estimator = OsrmRideRouteEstimator(OsrmHttp { """{"routes":"bad"}""" })
        val detour = estimator.detour(origin, destination, via)
        assertTrue(detour.isEstimateFallback)
    }

    @Test
    fun `routeGeometry flips geojson lng-lat to GeoPoint lat-lng and falls back on error`() = runTest {
        val okEstimator = OsrmRideRouteEstimator(
            OsrmHttp {
                """{"routes":[{"geometry":{"coordinates":[[106.66,10.83],[106.64,10.85],[106.62,10.87]]}}]}"""
            },
        )
        val geometry = okEstimator.routeGeometry(listOf(origin, destination))
        assertEquals(
            listOf(
                GeoPoint(10.83, 106.66),
                GeoPoint(10.85, 106.64),
                GeoPoint(10.87, 106.62),
            ),
            geometry,
        )

        val fallbackEstimator = OsrmRideRouteEstimator(OsrmHttp { null })
        val fallback = fallbackEstimator.routeGeometry(listOf(origin, destination))
        assertEquals(listOf(origin, destination), fallback)
    }
}
