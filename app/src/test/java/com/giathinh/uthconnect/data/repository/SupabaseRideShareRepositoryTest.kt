package com.giathinh.uthconnect.data.repository

import com.giathinh.uthconnect.domain.model.GeoPoint
import com.giathinh.uthconnect.domain.model.RideDirection
import com.giathinh.uthconnect.domain.model.RideGender
import com.giathinh.uthconnect.domain.model.RidePostDraft
import com.giathinh.uthconnect.domain.model.RideReportReason
import com.giathinh.uthconnect.domain.model.RideRole
import com.giathinh.uthconnect.domain.model.RideShareException
import com.giathinh.uthconnect.domain.model.RideShareFailure
import com.giathinh.uthconnect.domain.model.RideTiming
import com.giathinh.uthconnect.domain.model.RideVehicle
import com.giathinh.uthconnect.domain.model.UthCampus
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek

class SupabaseRideShareRepositoryTest {
    @Test
    fun ratingsAndWeeklySchedulesUseOnlyMatchOrPostReferences() = runTest {
        val client = authenticatedClient { request ->
            val body = requireNotNull(request.body)
            when (request.path.substringAfterLast('/')) {
                "ride_match_rating" -> {
                    assertEquals(MATCH_ID, body["p_match_id"]?.jsonPrimitive?.content)
                    assertEquals(5, body["p_stars"]?.jsonPrimitive?.int)
                    RawHttpResponse(200, """{"average":4.5,"count":2,"mine":5}""")
                }

                "my_ride_schedules" -> RawHttpResponse(
                    200,
                    """[{"post_id":"$POST_ID","weekdays":[1,3],"role":"DRIVER","direction":"TO_CAMPUS",""" +
                        """"destination_campus":"CS3_TO_KY","next_departure":"2027-01-04T07:00:00+07:00"}]""",
                )

                "set_ride_weekdays" -> {
                    assertEquals("[1,3]", body["p_days"].toString())
                    RawHttpResponse(200, "null")
                }

                "confirm_weekly_ride" -> {
                    assertEquals(setOf("p_post_id", "p_departure"), body.keys)
                    assertEquals(POST_ID, body["p_post_id"]?.jsonPrimitive?.content)
                    assertEquals("2027-01-04T00:00:00Z", body["p_departure"]?.jsonPrimitive?.content)
                    RawHttpResponse(200, """"$POST_ID"""")
                }

                else -> error(request.path)
            }
        }
        val extras = SupabaseRideExtrasRepository(client)
        val rating = extras.rating(MATCH_ID, 5).getOrThrow()
        assertEquals(4.5, rating.average, 0.001)
        assertEquals(5, rating.mine)
        val days = setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY)
        extras.setDays(POST_ID, days).getOrThrow()
        val schedule = extras.schedules().getOrThrow().single()
        assertEquals(days, schedule.days)
        assertEquals(UthCampus.CS3_TO_KY, schedule.destination)
        extras.confirm(schedule).getOrThrow()
    }

    @Test
    fun `calls post and matching RPC endpoints and table queries`() = runTest {
        val capturedPaths = mutableListOf<String>()
        val client = authenticatedClient { request ->
            capturedPaths += "${request.method} ${request.path}"
            postAndMatchResponse(request)
        }
        val repo = SupabaseRideShareRepository(client) { emptyFlow() }

        val draft = RidePostDraft(
            role = RideRole.DRIVER,
            direction = RideDirection.TO_CAMPUS,
            destinationCampus = UthCampus.CS3_TO_KY,
            exactLocation = GeoPoint(10.83, 106.66),
            timing = RideTiming.NOW,
            authorGender = RideGender.MALE,
            vehicle = RideVehicle.MOTORBIKE,
        )
        assertEquals(POST_ID, repo.createPost(draft).getOrThrow())
        assertEquals(Unit, repo.cancelPost(POST_ID).getOrThrow())
        assertEquals(1, repo.myPosts().getOrThrow().size)
        assertTrue(repo.browsePosts(RideDirection.TO_CAMPUS, UthCampus.CS3_TO_KY).getOrThrow().isEmpty())
        assertEquals(MATCH_ID, repo.requestMatch(POST_ID, seats = 1, message = "Cho mình đi cùng").getOrThrow())
        assertEquals(Unit, repo.respondMatch(MATCH_ID, accept = true).getOrThrow())
        assertTrue(capturedPaths.any { it.contains("ride_posts?select=*&author_id=eq.$USER_ID") })
    }

    @Test
    fun `calls chat and safety RPC endpoints and message queries`() = runTest {
        val capturedPaths = mutableListOf<String>()
        val client = authenticatedClient { request ->
            capturedPaths += "${request.method} ${request.path}"
            chatAndSafetyResponse(request)
        }
        val repo = SupabaseRideShareRepository(client) { emptyFlow() }

        assertEquals(MESSAGE_ID, repo.sendMessage(MATCH_ID, "Xin chào").getOrThrow())
        assertEquals(1, repo.messages(MATCH_ID).getOrThrow().size)
        val reportId = repo.reportUser(OTHER_USER_ID, RideReportReason.NO_SHOW, matchId = MATCH_ID).getOrThrow()
        assertEquals(REPORT_ID, reportId)
        assertEquals(Unit, repo.blockUser(OTHER_USER_ID).getOrThrow())
        assertEquals(Unit, repo.unblockUser(OTHER_USER_ID).getOrThrow())
        assertTrue(capturedPaths.any { it.contains("ride_messages?select=*&match_id=eq.$MATCH_ID") })
    }

    private fun postAndMatchResponse(request: SupabaseRestClient.RestRequest): RawHttpResponse = when {
        request.path.endsWith("/rpc/create_ride_post") -> {
            assertTrue(request.body?.containsKey("p_payload") == true)
            RawHttpResponse(200, """"$POST_ID"""")
        }

        request.path.endsWith("/rpc/cancel_ride_post") -> RawHttpResponse(200, "null")

        request.path.startsWith("/rest/v1/ride_posts?") -> RawHttpResponse(
            200,
            """[{"id":"$POST_ID","author_id":"$USER_ID","role":"DRIVER","direction":"TO_CAMPUS",""" +
                """"destination_campus":"CS3_TO_KY","public_lat":10.83,"public_lng":106.66,""" +
                """"area_label":"Gò Vấp","timing":"NOW","departure_at":"2026-12-31T08:00:00Z",""" +
                """"seats_total":2,"seats_filled":0,"cost":"FREE","author_gender":"MALE",""" +
                """"gender_preference":"ANY","vehicle":"MOTORBIKE","has_spare_helmet":true,""" +
                """"note":"","status":"OPEN"}]""",
        )

        request.path.endsWith("/rpc/browse_ride_posts") -> {
            assertEquals("TO_CAMPUS", request.body?.get("p_direction")?.jsonPrimitive?.content)
            assertEquals("CS3_TO_KY", request.body?.get("p_campus")?.jsonPrimitive?.content)
            RawHttpResponse(200, "[]")
        }

        request.path.endsWith("/rpc/request_ride_match") -> {
            assertEquals(1, request.body?.get("p_seats")?.jsonPrimitive?.int)
            RawHttpResponse(200, """"$MATCH_ID"""")
        }

        request.path.endsWith("/rpc/respond_ride_match") -> {
            assertTrue(request.body?.get("p_accept")?.jsonPrimitive?.boolean == true)
            RawHttpResponse(200, "null")
        }

        else -> RawHttpResponse(404, "{}")
    }

    private fun chatAndSafetyResponse(request: SupabaseRestClient.RestRequest): RawHttpResponse = when {
        request.path.endsWith("/rpc/send_ride_message") -> RawHttpResponse(200, """"$MESSAGE_ID"""")

        request.path.startsWith("/rest/v1/ride_messages?") -> RawHttpResponse(
            200,
            """[{"id":"$MESSAGE_ID","match_id":"$MATCH_ID","sender_id":"$USER_ID",""" +
                """"content":"Xin chào","created_at":"2026-12-31T08:05:00Z"}]""",
        )

        request.path.endsWith("/rpc/report_ride_user") -> {
            assertEquals("NO_SHOW", request.body?.get("p_reason")?.jsonPrimitive?.content)
            RawHttpResponse(200, """"$REPORT_ID"""")
        }

        request.path.endsWith("/rpc/block_ride_user") -> RawHttpResponse(200, "null")

        request.path.endsWith("/rpc/unblock_ride_user") -> RawHttpResponse(200, "null")

        else -> RawHttpResponse(404, "{}")
    }

    @Test
    fun `maps RPC error response into typed RideShareException`() = runTest {
        val client = authenticatedClient {
            RawHttpResponse(400, """{"code":"P0001","message":"RIDE_POST_FULL"}""")
        }
        val repo = SupabaseRideShareRepository(client) { emptyFlow() }

        val result = repo.respondMatch(MATCH_ID, accept = true)

        assertTrue(result.isFailure)
        val failure = (result.exceptionOrNull() as RideShareException).failure
        assertEquals(RideShareFailure.PostFull, failure)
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

    private companion object {
        const val USER_ID = "00000000-0000-0000-0000-000000000001"
        const val OTHER_USER_ID = "00000000-0000-0000-0000-000000000002"
        const val POST_ID = "00000000-0000-0000-0000-000000000010"
        const val MATCH_ID = "00000000-0000-0000-0000-000000000020"
        const val MESSAGE_ID = "00000000-0000-0000-0000-000000000030"
        const val REPORT_ID = "00000000-0000-0000-0000-000000000040"
    }
}
