package com.giathinh.uthconnect.data.repository

import com.giathinh.uthconnect.domain.model.GenderPreference
import com.giathinh.uthconnect.domain.model.GeoPoint
import com.giathinh.uthconnect.domain.model.RideCost
import com.giathinh.uthconnect.domain.model.RideDirection
import com.giathinh.uthconnect.domain.model.RideGender
import com.giathinh.uthconnect.domain.model.RideMatchStatus
import com.giathinh.uthconnect.domain.model.RidePostDraft
import com.giathinh.uthconnect.domain.model.RideRole
import com.giathinh.uthconnect.domain.model.RideShareFailure
import com.giathinh.uthconnect.domain.model.RideTiming
import com.giathinh.uthconnect.domain.model.RideVehicle
import com.giathinh.uthconnect.domain.model.UthCampus
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.double
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.time.Instant

class RideShareWireMappingTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `toCreateRidePostPayload emits exact RPC keys`() {
        val departure = Instant.parse("2026-12-31T10:00:00Z")
        val draft = RidePostDraft(
            role = RideRole.DRIVER,
            direction = RideDirection.TO_CAMPUS,
            originCampus = null,
            destinationCampus = UthCampus.CS3_TO_KY,
            exactLocation = GeoPoint(10.83, 106.66),
            exactAddress = "  12 Quang Trung  ",
            areaLabel = "  Gò Vấp  ",
            timing = RideTiming.SCHEDULED,
            departureAt = departure,
            seatsTotal = 2,
            cost = RideCost.SPLIT_FUEL,
            authorGender = RideGender.MALE,
            genderPreference = GenderPreference.ANY,
            vehicle = RideVehicle.MOTORBIKE,
            hasSpareHelmet = true,
            vehiclePlate = "  59A1-12345  ",
            contactPhone = " 0901234567 ",
            contactZaloEnabled = false,
            note = " Đi đúng giờ ",
        )

        val payload = draft.toCreateRidePostPayload()
        assertEquals("DRIVER", payload["role"]?.jsonPrimitive?.content)
        assertEquals("TO_CAMPUS", payload["direction"]?.jsonPrimitive?.content)
        assertEquals(JsonNull, payload["origin_campus"])
        assertEquals("CS3_TO_KY", payload["destination_campus"]?.jsonPrimitive?.content)
        assertEquals(10.83, payload["exact_lat"]?.jsonPrimitive?.double ?: 0.0, 1e-6)
        assertEquals(106.66, payload["exact_lng"]?.jsonPrimitive?.double ?: 0.0, 1e-6)
        assertEquals("12 Quang Trung", payload["exact_address"]?.jsonPrimitive?.content)
        assertEquals("Gò Vấp", payload["area_label"]?.jsonPrimitive?.content)
        assertEquals("SCHEDULED", payload["timing"]?.jsonPrimitive?.content)
        assertEquals(departure.toString(), payload["departure_at"]?.jsonPrimitive?.content)
        assertEquals(2, payload["seats_total"]?.jsonPrimitive?.int)
        assertEquals("SPLIT_FUEL", payload["cost"]?.jsonPrimitive?.content)
        assertEquals("MALE", payload["author_gender"]?.jsonPrimitive?.content)
        assertEquals("ANY", payload["gender_preference"]?.jsonPrimitive?.content)
        assertEquals("MOTORBIKE", payload["vehicle"]?.jsonPrimitive?.content)
        assertTrue(payload["has_spare_helmet"]?.jsonPrimitive?.boolean == true)
        assertEquals("59A1-12345", payload["vehicle_plate"]?.jsonPrimitive?.content)
        assertEquals("0901234567", payload["contact_phone"]?.jsonPrimitive?.content)
        assertTrue(payload["contact_zalo_enabled"]?.jsonPrimitive?.boolean == false)
        assertEquals("Đi đúng giờ", payload["note"]?.jsonPrimitive?.content)
    }

    @Test
    fun `maps candidate row, match row, and reveal details including null zalo and coordinates`() {
        val candidateObj = json.parseToJsonElement(
            """
            {
              "post_id":"00000000-0000-0000-0000-000000000010",
              "author_id":"00000000-0000-0000-0000-000000000002",
              "display_name":"An",
              "avatar_url":null,
              "student_verified":true,
              "role":"PASSENGER",
              "public_lat":10.84,
              "public_lng":106.65,
              "area_label":"Quang Trung",
              "departure_at":"2026-12-31T08:30:00+00:00",
              "seats_left":1,
              "cost":"FREE",
              "vehicle":null,
              "has_spare_helmet":false,
              "gender_preference":"ANY",
              "note":"Gọn nhẹ",
              "cross_track_m":240,
              "time_gap_min":5
            }
            """.trimIndent(),
        ).jsonObject
        val candidate = candidateObj.toRideCandidate()
        assertEquals("00000000-0000-0000-0000-000000000010", candidate.post.id)
        assertEquals(240, candidate.crossTrackM)
        assertEquals(5, candidate.timeGapMin)
        assertNull(candidate.estimate)

        val matchObj = json.parseToJsonElement(
            """
            {
              "id":"00000000-0000-0000-0000-000000000020",
              "target_post_id":"00000000-0000-0000-0000-000000000010",
              "requester_id":"00000000-0000-0000-0000-000000000003",
              "status":"CONFIRMED",
              "seats_requested":1
            }
            """.trimIndent(),
        ).jsonObject
        assertEquals(RideMatchStatus.CONFIRMED, matchObj.toRideMatchSummary().status)

        val detailsObj = json.parseToJsonElement(
            """
            {
              "exact_lat":null,
              "exact_lng":null,
              "exact_address":"",
              "contact_phone":"0901234567",
              "zalo_url":null,
              "vehicle_plate":"59A1-12345"
            }
            """.trimIndent(),
        ).jsonObject
        val details = detailsObj.toRideMatchDetails()
        assertNull(details.exactLocation)
        assertNull(details.zaloUrl)
        assertEquals("59A1-12345", details.vehiclePlate)
    }

    @Test
    fun `maps all ride share server error codes and IOException`() {
        val expected = mapOf(
            "STUDENT_NOT_VERIFIED" to RideShareFailure.StudentNotVerified,
            "RIDE_POST_LIMIT" to RideShareFailure.PostLimitReached,
            "RIDE_POST_TIME_CONFLICT" to RideShareFailure.PostTimeConflict,
            "RIDE_INVALID_DEPARTURE" to RideShareFailure.InvalidDeparture,
            "RIDE_POST_NOT_OPEN" to RideShareFailure.PostNotOpen,
            "RIDE_POST_FULL" to RideShareFailure.PostFull,
            "RIDE_SELF_MATCH" to RideShareFailure.SelfMatch,
            "RIDE_ROLE_MISMATCH" to RideShareFailure.RoleMismatch,
            "RIDE_GENDER_MISMATCH" to RideShareFailure.GenderMismatch,
            "RIDE_BLOCKED" to RideShareFailure.Blocked,
            "RIDE_PENDING_LIMIT" to RideShareFailure.PendingLimitReached,
            "RIDE_MATCH_NOT_FOUND" to RideShareFailure.MatchNotFound,
            "RIDE_MATCH_FORBIDDEN" to RideShareFailure.MatchForbidden,
            "RIDE_MATCH_NOT_PENDING" to RideShareFailure.MatchNotPending,
            "RIDE_MATCH_NOT_CONFIRMED" to RideShareFailure.MatchNotConfirmed,
            "RIDE_CHAT_CLOSED" to RideShareFailure.ChatClosed,
            "RIDE_CHAT_RATE_LIMIT" to RideShareFailure.ChatRateLimited,
            "RIDE_REPORT_LIMIT" to RideShareFailure.ReportLimitReached,
        )
        expected.forEach { (token, failure) ->
            assertEquals(failure, SupabaseHttpException(400, token).toRideShareException().failure)
        }
        assertEquals(RideShareFailure.Network, IOException("offline").toRideShareException().failure)
    }
}
