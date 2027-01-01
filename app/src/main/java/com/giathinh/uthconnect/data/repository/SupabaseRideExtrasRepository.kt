package com.giathinh.uthconnect.data.repository

import com.giathinh.uthconnect.core.util.parseSupabaseTimestamp
import com.giathinh.uthconnect.domain.model.RideDirection
import com.giathinh.uthconnect.domain.model.RideRating
import com.giathinh.uthconnect.domain.model.RideRole
import com.giathinh.uthconnect.domain.model.UthCampus
import com.giathinh.uthconnect.domain.model.WeeklyRide
import com.giathinh.uthconnect.domain.repository.RideExtrasRepository
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import java.time.DayOfWeek
import javax.inject.Inject

private const val MAX_STARS = 5

class SupabaseRideExtrasRepository @Inject constructor(
    private val client: SupabaseRestClient,
) : RideExtrasRepository {
    override suspend fun rating(matchId: String, stars: Int?): Result<RideRating> = suspendResult {
        val body = buildJsonObject {
            put("p_match_id", matchId)
            stars?.let { put("p_stars", it) }
        }
        val row = client.rpc("ride_match_rating", body, expectedUserId = client.userId).jsonObject
        RideRating(
            average = (row["average"] as? JsonPrimitive)?.doubleOrNull ?: 0.0,
            count = row.int("count"),
            mine = row.int("mine").takeIf { it in 1..MAX_STARS },
        )
    }

    override suspend fun schedules(): Result<List<WeeklyRide>> = suspendResult {
        client.rpc("my_ride_schedules", buildJsonObject {}, expectedUserId = client.userId).jsonArray.map {
            val row = it.jsonObject
            WeeklyRide(
                postId = requireNotNull(row.string("post_id")),
                days = row.getValue("weekdays").jsonArray.map { day -> DayOfWeek.of(day.jsonPrimitive.int) }.toSet(),
                area = row.string("area_label").orEmpty(),
                direction = RideDirection.valueOf(requireNotNull(row.string("direction"))),
                origin = row.string("origin_campus")?.let(UthCampus::valueOf),
                destination = row.string("destination_campus")?.let(UthCampus::valueOf),
                role = RideRole.valueOf(requireNotNull(row.string("role"))),
                next = parseSupabaseTimestamp(requireNotNull(row.string("next_departure"))),
            )
        }
    }

    override suspend fun setDays(postId: String, days: Set<DayOfWeek>): Result<Unit> = suspendResult {
        val body = buildJsonObject {
            put("p_post_id", postId)
            putJsonArray("p_days") { days.forEach { add(it.value) } }
        }
        client.rpc("set_ride_weekdays", body, expectedUserId = client.userId)
    }

    override suspend fun confirm(schedule: WeeklyRide): Result<Unit> = suspendResult {
        val body = buildJsonObject {
            put("p_post_id", schedule.postId)
            put("p_departure", schedule.next.toString())
        }
        client.rpc("confirm_weekly_ride", body, expectedUserId = client.userId)
    }
}
