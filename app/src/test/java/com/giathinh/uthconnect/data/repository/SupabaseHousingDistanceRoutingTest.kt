package com.giathinh.uthconnect.data.repository

import com.giathinh.uthconnect.domain.model.CampusReference
import com.giathinh.uthconnect.domain.model.UthCampus
import com.giathinh.uthconnect.domain.repository.HousingImageCleanupStore
import com.giathinh.uthconnect.presentation.housing.HousingUiState
import com.giathinh.uthconnect.presentation.housing.detail.HousingDetailDistanceDisplay
import com.giathinh.uthconnect.presentation.housing.detail.HousingDetailDistanceKind
import com.giathinh.uthconnect.presentation.housing.detail.detailDistanceDisplay
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger

class SupabaseHousingDistanceRoutingTest {

    @Test
    fun `800m radius with 1_6km routed distance stays in 1km filter and skips OSRM on feed`() = runTest {
        val straightLineM = CampusReference.distanceMeters(UthCampus.CS1_QUANG_TRUNG, LAT_800M_FROM_CS1, LNG_CS1)
        assertEquals(EXPECTED_RADIUS_M, straightLineM)

        val routerCalls = AtomicInteger(0)
        val client = authenticatedClient { request ->
            when {
                request.method == "GET" && request.path.startsWith("/rest/v1/housing_posts") ->
                    RawHttpResponse(HTTP_OK, """[${housingRowJson(LAT_800M_FROM_CS1, LNG_CS1)}]""")

                else -> RawHttpResponse(HTTP_NOT_FOUND, """{}""")
            }
        }
        val repository = createRepo(client) { _, _, _ ->
            routerCalls.incrementAndGet()
            ROUTED_DISTANCE_M
        }

        val feed = repository.getListingsPage(limit = 20, offset = 0, searchQuery = null).getOrThrow()
        assertEquals(0, routerCalls.get())
        assertEquals(1, feed.size)
        assertEquals(EXPECTED_RADIUS_M, feed.single().distanceToCampusM)
        assertNull(feed.single().routedDistanceToCampusM)

        val feedFiltered = HousingUiState(
            isLoading = false,
            listings = feed,
            maxDistanceM = FILTER_1KM_M,
        ).filteredListings
        assertEquals(listOf(LISTING_ID), feedFiltered.map { it.id })

        val detail = repository.getListingById(LISTING_ID).getOrThrow()
        assertEquals(1, routerCalls.get())
        assertEquals(EXPECTED_RADIUS_M, detail.distanceToCampusM)
        assertEquals(ROUTED_DISTANCE_M, detail.routedDistanceToCampusM)
        assertEquals(
            HousingDetailDistanceDisplay(HousingDetailDistanceKind.ROUTED, ROUTED_DISTANCE_M),
            detail.detailDistanceDisplay(),
        )

        val detailFiltered = HousingUiState(
            isLoading = false,
            listings = listOf(detail),
            maxDistanceM = FILTER_1KM_M,
        ).filteredListings
        assertEquals(listOf(LISTING_ID), detailFiltered.map { it.id })

        val cachedDetail = repository.getListingById(LISTING_ID).getOrThrow()
        assertEquals(1, routerCalls.get())
        assertEquals(ROUTED_DISTANCE_M, cachedDetail.routedDistanceToCampusM)
    }

    @Test
    fun `detail falls back explicitly to straight-line distance when router returns no route or fails`() = runTest {
        val modes = listOf("no-route", "io-error")
        for (mode in modes) {
            val client = authenticatedClient { request ->
                when {
                    request.method == "GET" && request.path.startsWith("/rest/v1/housing_posts") ->
                        RawHttpResponse(HTTP_OK, """[${housingRowJson(LAT_800M_FROM_CS1, LNG_CS1)}]""")

                    else -> RawHttpResponse(HTTP_NOT_FOUND, """{}""")
                }
            }
            val repository = createRepo(client) { _, _, _ ->
                if (mode == "io-error") throw IOException("OSRM unreachable")
                null
            }

            val detail = repository.getListingById(LISTING_ID).getOrThrow()

            assertEquals(EXPECTED_RADIUS_M, detail.distanceToCampusM)
            assertNull("Routed distance must stay null for $mode", detail.routedDistanceToCampusM)
            assertEquals(
                HousingDetailDistanceDisplay(HousingDetailDistanceKind.STRAIGHT_LINE, EXPECTED_RADIUS_M),
                detail.detailDistanceDisplay(),
            )
        }
    }

    @Test
    fun `listing without real coordinates skips router and marks distance unknown`() = runTest {
        val (campusLat, campusLng) = CampusReference.of(UthCampus.CS1_QUANG_TRUNG)
        val noLocationCoords = listOf(0.0 to 0.0, campusLat to campusLng)
        for ((lat, lng) in noLocationCoords) {
            val routerCalls = AtomicInteger(0)
            val client = authenticatedClient { request ->
                when {
                    request.method == "GET" && request.path.startsWith("/rest/v1/housing_posts") ->
                        RawHttpResponse(HTTP_OK, """[${housingRowJson(lat, lng)}]""")

                    else -> RawHttpResponse(HTTP_NOT_FOUND, """{}""")
                }
            }
            val repository = createRepo(client) { _, _, _ ->
                routerCalls.incrementAndGet()
                ROUTED_DISTANCE_M
            }

            val detail = repository.getListingById(LISTING_ID).getOrThrow()

            assertEquals(0, routerCalls.get())
            assertEquals(0, detail.distanceToCampusM)
            assertNull(detail.routedDistanceToCampusM)
            assertEquals(
                HousingDetailDistanceDisplay(HousingDetailDistanceKind.UNKNOWN, 0),
                detail.detailDistanceDisplay(),
            )

            val filtered = HousingUiState(
                isLoading = false,
                listings = listOf(detail),
                maxDistanceM = FILTER_1KM_M,
            ).filteredListings
            assertTrue("No-coordinate listing must not match radius filter", filtered.isEmpty())
        }
    }

    private suspend fun authenticatedClient(
        executor: suspend (SupabaseRestClient.RestRequest) -> RawHttpResponse,
    ): SupabaseRestClient = SupabaseRestClient(clockMillis = { 1_000L }, executor = executor).apply {
        attachSession(
            userId = USER_ID,
            accessToken = "access-token",
            refreshToken = "refresh-token",
            expiresInSeconds = 3600L,
        )
    }

    private fun createRepo(
        client: SupabaseRestClient,
        router: suspend (Double, Double, UthCampus) -> Int?,
    ) = SupabaseHousingRepository(
        client = client,
        cleanupStore = NoopCleanupStore,
        context = null,
        roadDistanceFetcher = router,
    )

    private fun housingRowJson(lat: Double, lng: Double): String = buildString {
        append("""{"id":"$LISTING_ID","type":"ROOM_FOR_RENT","campus":"CS1_QUANG_TRUNG",""")
        append(""""title":"Phòng gần CS1","description":"Thoáng mát","host_name":"Sinh viên UTH",""")
        append(""""host_student_id":"2251010001","contact_phone":"0901234567","contact_zalo_url":"",""")
        append(""""contact_zalo_enabled":true,"images":[],"monthly_rent_vnd":2500000,"deposit_vnd":2500000,""")
        append(""""utilities_included":true,"electricity_price":"","water_price":"","service_fee":"",""")
        append(""""available_slots":1,"gender_preference":"ANY","schedule_note":"","amenities":[],""")
        append(""""address_label":"138 Võ Oanh, Bình Thạnh","latitude":$lat,"longitude":$lng,""")
        append(""""status":"OPEN","verified":true,"verification_method":"EMAIL_UTH","area_m2":22,""")
        append(""""created_at":"2026-12-16T00:00:00Z"}""")
    }

    private object NoopCleanupStore : HousingImageCleanupStore {
        override suspend fun pending(): List<String> = emptyList()
        override suspend fun enqueue(paths: List<String>) = Unit
        override suspend fun dequeue(paths: List<String>) = Unit
    }

    private companion object {
        const val USER_ID = "00000000-0000-0000-0000-000000000001"
        const val LISTING_ID = "00000000-0000-0000-0000-000000000030"
        const val LAT_800M_FROM_CS1 = 10.812095
        const val LNG_CS1 = 106.7168
        const val EXPECTED_RADIUS_M = 800
        const val ROUTED_DISTANCE_M = 1_600
        const val FILTER_1KM_M = 1_000
        const val HTTP_OK = 200
        const val HTTP_NOT_FOUND = 404
    }
}
