package com.giathinh.uthconnect.data.repository

import com.giathinh.uthconnect.domain.model.CampusReference
import com.giathinh.uthconnect.domain.model.GenderPreference
import com.giathinh.uthconnect.domain.model.HousingListing
import com.giathinh.uthconnect.domain.model.HousingListingType
import com.giathinh.uthconnect.domain.model.UthCampus
import com.giathinh.uthconnect.domain.repository.HousingImageCleanupStore
import com.giathinh.uthconnect.presentation.housing.HousingUiState
import com.giathinh.uthconnect.presentation.housing.detail.HousingDetailDistanceDisplay
import com.giathinh.uthconnect.presentation.housing.detail.HousingDetailDistanceKind
import com.giathinh.uthconnect.presentation.housing.detail.detailDistanceDisplay
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger

class SupabaseHousingDistanceRoutingTest {

    @Test
    fun `explicit refresh bypasses live feed cache and replaces it with server data`() = runTest {
        val fetches = AtomicInteger(0)
        val client = authenticatedClient { request ->
            if (request.method == "GET" && request.path.contains("status=eq.OPEN")) {
                val version = fetches.incrementAndGet()
                RawHttpResponse(
                    HTTP_OK,
                    """[${housingRowJson(LISTING_ID, LAT_800M_FROM_CS1, LNG_CS1, ROUTED_FAR_M)
                        .replace("Phòng gần CS1", "Phòng $version")}]""",
                )
            } else {
                RawHttpResponse(HTTP_NOT_FOUND, """{}""")
            }
        }
        val repository = createRepo(client) { _, _, _ -> ROUTED_FAR_M }

        assertEquals("Phòng 1", repository.getListingsPage(20, 0).getOrThrow().single().title)
        repository.getListingsPage(20, 20).getOrThrow()
        assertEquals("Phòng 3", repository.refreshListingsPage(20, 0).getOrThrow().single().title)
        assertEquals("Phòng 3", repository.getListingsPage(20, 0).getOrThrow().single().title)
        repository.getListingsPage(20, 20).getOrThrow()
        assertEquals(4, fetches.get())
    }

    @Test
    fun `createListing persists OSRM road_distance_m and feed plus detail reuse it with zero OSRM calls`() = runTest {
        val straightLineM = CampusReference.distanceMeters(UthCampus.CS1_QUANG_TRUNG, LAT_800M_FROM_CS1, LNG_CS1)
        assertEquals(EXPECTED_RADIUS_M, straightLineM)

        val routerCalls = AtomicInteger(0)
        var capturedStoredRoadM: Int? = null
        val client = authenticatedClient { request ->
            when {
                request.method == "POST" && request.path.startsWith("/rest/v1/housing_posts") -> {
                    capturedStoredRoadM = request.body?.get("road_distance_m")?.jsonPrimitive?.intOrNull
                    RawHttpResponse(
                        HTTP_OK,
                        """[${housingRowJson(LISTING_ID, LAT_800M_FROM_CS1, LNG_CS1, capturedStoredRoadM)}]""",
                    )
                }

                request.method == "GET" && request.path.contains("status=eq.OPEN") ->
                    RawHttpResponse(
                        HTTP_OK,
                        """[
                            ${housingRowJson(LISTING_ID, LAT_800M_FROM_CS1, LNG_CS1, ROUTED_FAR_M)},
                            ${housingRowJson(NEAR_LISTING_ID, LAT_800M_FROM_CS1, LNG_CS1, ROUTED_NEAR_M)}
                        ]""",
                    )

                request.method == "GET" && request.path.startsWith("/rest/v1/housing_posts") ->
                    RawHttpResponse(
                        HTTP_OK,
                        """[${housingRowJson(LISTING_ID, LAT_800M_FROM_CS1, LNG_CS1, ROUTED_FAR_M)}]""",
                    )

                else -> RawHttpResponse(HTTP_NOT_FOUND, """{}""")
            }
        }
        val repository = createRepo(client) { _, _, _ ->
            routerCalls.incrementAndGet()
            ROUTED_FAR_M
        }

        val created = repository.createListing(draftListing(LAT_800M_FROM_CS1, LNG_CS1)).getOrThrow()
        assertEquals(1, routerCalls.get())
        assertEquals(ROUTED_FAR_M, capturedStoredRoadM)
        assertEquals(ROUTED_FAR_M, created.routedDistanceToCampusM)
        assertEquals(ROUTED_FAR_M, created.effectiveDistanceToCampusM)

        val feed = repository.getListingsPage(limit = 20, offset = 0, searchQuery = null).getOrThrow()
        assertEquals(1, routerCalls.get())
        val filtered = HousingUiState(
            isLoading = false,
            listings = feed,
            maxDistanceM = FILTER_1KM_M,
        ).filteredListings
        assertEquals(listOf(NEAR_LISTING_ID), filtered.map { it.id })

        val detail = repository.getListingById(LISTING_ID).getOrThrow()
        assertEquals(1, routerCalls.get())
        assertEquals(ROUTED_FAR_M, detail.routedDistanceToCampusM)
        assertEquals(
            HousingDetailDistanceDisplay(HousingDetailDistanceKind.ROUTED, ROUTED_FAR_M),
            detail.detailDistanceDisplay(),
        )
    }

    @Test
    fun `legacy listing without road_distance_m uses straight-line on feed and routes once on detail`() = runTest {
        val routerCalls = AtomicInteger(0)
        val client = authenticatedClient { request ->
            when {
                request.method == "GET" && request.path.startsWith("/rest/v1/housing_posts") ->
                    RawHttpResponse(
                        HTTP_OK,
                        """[${housingRowJson(LISTING_ID, LAT_800M_FROM_CS1, LNG_CS1, roadDistanceM = null)}]""",
                    )

                else -> RawHttpResponse(HTTP_NOT_FOUND, """{}""")
            }
        }
        val repository = createRepo(client) { _, _, _ ->
            routerCalls.incrementAndGet()
            ROUTED_FAR_M
        }

        val feed = repository.getListingsPage(limit = 20, offset = 0, searchQuery = null).getOrThrow()
        assertEquals(0, routerCalls.get())
        assertEquals(EXPECTED_RADIUS_M, feed.single().distanceToCampusM)
        assertNull(feed.single().routedDistanceToCampusM)
        assertEquals(
            listOf(LISTING_ID),
            HousingUiState(isLoading = false, listings = feed, maxDistanceM = FILTER_1KM_M)
                .filteredListings.map { it.id },
        )

        val detail = repository.getListingById(LISTING_ID).getOrThrow()
        assertEquals(1, routerCalls.get())
        assertEquals(EXPECTED_RADIUS_M, detail.distanceToCampusM)
        assertEquals(ROUTED_FAR_M, detail.routedDistanceToCampusM)
        assertEquals(
            HousingDetailDistanceDisplay(HousingDetailDistanceKind.ROUTED, ROUTED_FAR_M),
            detail.detailDistanceDisplay(),
        )

        val cachedDetail = repository.getListingById(LISTING_ID).getOrThrow()
        assertEquals(1, routerCalls.get())
        assertEquals(ROUTED_FAR_M, cachedDetail.routedDistanceToCampusM)
    }

    @Test
    fun `detail falls back explicitly to straight-line distance when router returns no route or fails`() = runTest {
        val modes = listOf("no-route", "io-error")
        for (mode in modes) {
            val client = authenticatedClient { request ->
                when {
                    request.method == "GET" && request.path.startsWith("/rest/v1/housing_posts") ->
                        RawHttpResponse(
                            HTTP_OK,
                            """[${housingRowJson(LISTING_ID, LAT_800M_FROM_CS1, LNG_CS1, roadDistanceM = null)}]""",
                        )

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
    fun `listing without real coordinates skips router on create and detail and marks distance unknown`() = runTest {
        val (campusLat, campusLng) = CampusReference.of(UthCampus.CS1_QUANG_TRUNG)
        val noLocationCoords = listOf(0.0 to 0.0, campusLat to campusLng)
        for ((lat, lng) in noLocationCoords) {
            val routerCalls = AtomicInteger(0)
            var postRoadDistanceElement: Any? = null
            val client = authenticatedClient { request ->
                when {
                    request.method == "POST" && request.path.startsWith("/rest/v1/housing_posts") -> {
                        postRoadDistanceElement = request.body?.get("road_distance_m")
                        RawHttpResponse(
                            HTTP_OK,
                            """[${housingRowJson(LISTING_ID, lat, lng, roadDistanceM = null)}]""",
                        )
                    }

                    request.method == "GET" && request.path.startsWith("/rest/v1/housing_posts") ->
                        RawHttpResponse(
                            HTTP_OK,
                            """[${housingRowJson(LISTING_ID, lat, lng, roadDistanceM = null)}]""",
                        )

                    else -> RawHttpResponse(HTTP_NOT_FOUND, """{}""")
                }
            }
            val repository = createRepo(client) { _, _, _ ->
                routerCalls.incrementAndGet()
                ROUTED_FAR_M
            }

            repository.createListing(draftListing(lat, lng)).getOrThrow()
            assertEquals(JsonNull, postRoadDistanceElement)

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
            assertTrue("No-coordinate listing must not match distance filter", filtered.isEmpty())
        }
    }

    @Test
    fun `createListing and updateListing retry without road_distance_m on legacy schema`() = runTest {
        val postPayloads = mutableListOf<Boolean>()
        val patchPayloads = mutableListOf<Boolean>()
        val client = authenticatedClient { request ->
            when {
                request.method == "POST" && request.path.startsWith("/rest/v1/housing_posts") -> {
                    val hasRoadField = request.body?.containsKey("road_distance_m") == true
                    postPayloads += hasRoadField
                    if (hasRoadField) {
                        RawHttpResponse(
                            HTTP_BAD_REQUEST,
                            """{"code":"PGRST204","message":"Could not find the 'road_distance_m' """ +
                                """column of 'housing_posts' in the schema cache"}""",
                        )
                    } else {
                        RawHttpResponse(
                            HTTP_OK,
                            """[${legacyHousingRowJson(LISTING_ID, LAT_800M_FROM_CS1, LNG_CS1)}]""",
                        )
                    }
                }

                request.method == "GET" && request.path.startsWith("/rest/v1/housing_posts?select=images") ->
                    RawHttpResponse(HTTP_OK, """[{"images":[]}]""")

                request.method == "PATCH" && request.path.startsWith("/rest/v1/housing_posts") -> {
                    val hasRoadField = request.body?.containsKey("road_distance_m") == true
                    patchPayloads += hasRoadField
                    if (hasRoadField) {
                        RawHttpResponse(
                            HTTP_BAD_REQUEST,
                            """{"code":"42703","message":"column \"road_distance_m\" """ +
                                """of relation \"housing_posts\" does not exist"}""",
                        )
                    } else {
                        RawHttpResponse(
                            HTTP_OK,
                            """[${legacyHousingRowJson(LISTING_ID, LAT_800M_FROM_CS1, LNG_CS1)}]""",
                        )
                    }
                }

                else -> RawHttpResponse(HTTP_NOT_FOUND, """{}""")
            }
        }
        val repository = createRepo(client) { _, _, _ -> ROUTED_FAR_M }

        val created = repository.createListing(draftListing(LAT_800M_FROM_CS1, LNG_CS1)).getOrThrow()
        assertEquals(listOf(true, false), postPayloads)
        assertEquals(EXPECTED_RADIUS_M, created.distanceToCampusM)
        assertNull(created.routedDistanceToCampusM)

        val updated = repository.updateListing(
            draftListing(LAT_800M_FROM_CS1, LNG_CS1).copy(id = LISTING_ID),
        ).getOrThrow()
        assertEquals(listOf(true, false), patchPayloads)
        assertEquals(EXPECTED_RADIUS_M, updated.distanceToCampusM)
        assertNull(updated.routedDistanceToCampusM)
    }

    @Test
    fun `createListing does not retry on non-schema 400 error`() = runTest {
        val postAttempts = AtomicInteger(0)
        val client = authenticatedClient { request ->
            if (request.method == "POST" && request.path.startsWith("/rest/v1/housing_posts")) {
                postAttempts.incrementAndGet()
                RawHttpResponse(HTTP_BAD_REQUEST, """{"code":"P0001","message":"HOUSING_OPEN_LIMIT"}""")
            } else {
                RawHttpResponse(HTTP_NOT_FOUND, """{}""")
            }
        }
        val repository = createRepo(client) { _, _, _ -> ROUTED_FAR_M }

        val result = repository.createListing(draftListing(LAT_800M_FROM_CS1, LNG_CS1))

        assertTrue(result.isFailure)
        assertEquals(1, postAttempts.get())
        assertFalse(result.exceptionOrNull()?.message.isNullOrBlank())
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

    private fun draftListing(lat: Double, lng: Double): HousingListing = HousingListing(
        id = "",
        type = HousingListingType.ROOM_FOR_RENT,
        campus = UthCampus.CS1_QUANG_TRUNG,
        title = "Phòng gần CS1",
        description = "Thoáng mát",
        hostName = "Sinh viên UTH",
        hostStudentId = "2251010001",
        contactPhone = "0901234567",
        monthlyRentVnd = 2_500_000,
        depositVnd = 2_500_000,
        utilitiesIncluded = true,
        availableSlots = 1,
        genderPreference = GenderPreference.ANY,
        scheduleNote = "",
        addressLabel = "138 Võ Oanh, Bình Thạnh",
        latitude = lat,
        longitude = lng,
    )

    private fun housingRowJson(
        id: String,
        lat: Double,
        lng: Double,
        roadDistanceM: Int?,
    ): String = buildString {
        append("""{"id":"$id","type":"ROOM_FOR_RENT","campus":"CS1_QUANG_TRUNG",""")
        append(""""title":"Phòng gần CS1","description":"Thoáng mát","host_name":"Sinh viên UTH",""")
        append(""""host_student_id":"2251010001","contact_phone":"0901234567","contact_zalo_url":"",""")
        append(""""contact_zalo_enabled":true,"images":[],"monthly_rent_vnd":2500000,"deposit_vnd":2500000,""")
        append(""""utilities_included":true,"electricity_price":"","water_price":"","service_fee":"",""")
        append(""""available_slots":1,"gender_preference":"ANY","schedule_note":"","amenities":[],""")
        append(""""address_label":"138 Võ Oanh, Bình Thạnh","latitude":$lat,"longitude":$lng,""")
        append(""""road_distance_m":${roadDistanceM ?: "null"},""")
        append(""""status":"OPEN","verified":true,"verification_method":"EMAIL_UTH","area_m2":22,""")
        append(""""created_at":"2026-12-16T00:00:00Z"}""")
    }

    private fun legacyHousingRowJson(id: String, lat: Double, lng: Double): String = buildString {
        append("""{"id":"$id","type":"ROOM_FOR_RENT","campus":"CS1_QUANG_TRUNG",""")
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
        const val NEAR_LISTING_ID = "00000000-0000-0000-0000-000000000031"
        const val LAT_800M_FROM_CS1 = 10.812095
        const val LNG_CS1 = 106.7168
        const val EXPECTED_RADIUS_M = 800
        const val ROUTED_NEAR_M = 900
        const val ROUTED_FAR_M = 1_600
        const val FILTER_1KM_M = 1_000
        const val HTTP_OK = 200
        const val HTTP_BAD_REQUEST = 400
        const val HTTP_NOT_FOUND = 404
    }
}
