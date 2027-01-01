package com.giathinh.uthconnect.data.repository

import android.content.Context
import com.giathinh.uthconnect.core.util.parseSupabaseTimestamp
import com.giathinh.uthconnect.data.ride.RevokeRideLinkWorker
import com.giathinh.uthconnect.domain.model.CurrentRide
import com.giathinh.uthconnect.domain.model.GeoPoint
import com.giathinh.uthconnect.domain.model.RideLocation
import com.giathinh.uthconnect.domain.model.RideOperation
import com.giathinh.uthconnect.domain.model.RidePhase
import com.giathinh.uthconnect.domain.model.RideResult
import com.giathinh.uthconnect.domain.model.RideTracking
import com.giathinh.uthconnect.domain.model.RideUpdate
import com.giathinh.uthconnect.domain.repository.RideTrackingRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.double
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import javax.inject.Inject

class SupabaseRideTrackingRepository @Inject constructor(
    private val client: SupabaseRestClient,
    @ApplicationContext private val context: Context,
) : RideTrackingRepository {
    override val account get() = client.userIdOrNull

    override suspend fun current(user: String) = suspendResult {
        val data = client.rpc("my_ride_tracking", buildJsonObject {}, expectedUserId = user)
        data.jsonObject.getValue("items").jsonArray.map {
            val row = it.jsonObject
            CurrentRide(row.string("id").orEmpty(), row.string("name").orEmpty(), row.phase())
        }
    }

    override suspend fun read(user: String, id: String) = suspendResult {
        val body = buildJsonObject { put("p_id", id) }
        client.rpc("my_ride_tracking", body, expectedUserId = user).jsonObject.tracking()
    }

    override suspend fun act(user: String, id: String, update: RideUpdate) = suspendResult {
        val body = buildJsonObject {
            put("p_id", id)
            put("p_op", update.operation.name)
            put("p_val", update.value)
            put("p_info", update.info)
        }
        val request = suspendResult { client.rpc("ride_action", body, expectedUserId = user) }
        if (request.isFailure && update.operation == RideOperation.REVOKE && update.value.isNotBlank()) {
            RevokeRideLinkWorker.enqueue(context, user, id, update.value)
            return@suspendResult RideResult(queued = true)
        }
        val row = request.getOrThrow().jsonObject
        RideResult(
            token = row.string("token"),
            child = row.string("child"),
            remaining = if (row.bool("wrong")) row.int("remaining") else null,
            preview = if (update.operation == RideOperation.PREVIEW) {
                listOfNotNull(row.string("driver"), row.string("plate"), row.string("vehicle")).joinToString(" · ")
            } else {
                null
            },
        )
    }

    override suspend fun locate(user: String, id: String, help: Boolean, fix: RideLocation) = suspendResult {
        val body = buildJsonObject {
            put("p_id", id)
            put("p_help", help)
            put("p_lat", fix.point.latitude)
            put("p_lng", fix.point.longitude)
            put("p_time", fix.at.toString())
        }
        client.rpc("ride_point", body, expectedUserId = user).jsonPrimitive.boolean
    }
}

private fun JsonObject.phase() = RidePhase.valueOf(requireNotNull(string("phase")))

internal fun JsonObject.tracking(): RideTracking {
    val link = get("link") as? JsonObject
    val incident = get("incident") as? JsonObject
    return RideTracking(
        phase = phase(),
        driver = bool("driver"),
        name = string("name"),
        campus = string("campus"),
        departure = string("departure")?.let(::parseSupabaseTimestamp),
        deadline = string("deadline")?.let(::parseSupabaseTimestamp),
        canStart = bool("canStart"),
        extend = bool("extend"),
        seats = int("seats"),
        pending = int("pending"),
        pin = string("pin"),
        renew = bool("renew"),
        locked = bool("locked"),
        noShow = bool("noShow"),
        canEnd = bool("canEnd"),
        gps = bool("gps"),
        identify = bool("identify"),
        forward = bool("forward"),
        location = (get("location") as? JsonObject)?.let {
            val point = GeoPoint(it.getValue("lat").jsonPrimitive.double, it.getValue("lng").jsonPrimitive.double)
            RideLocation(point, parseSupabaseTimestamp(requireNotNull(it.string("at"))))
        },
        linkExpiry = link?.string("expires")?.let(::parseSupabaseTimestamp),
        views = link?.int("opened") ?: 0,
        linkKey = link?.string("key").orEmpty(),
        estimatedMinutes = (get("estimate") as? JsonObject)?.int("minutes"),
        distance = (get("estimate") as? JsonObject)?.get("distance")?.jsonPrimitive?.double,
        incident = incident != null,
        assigned = incident?.bool("assigned") == true,
        sharing = incident?.bool("sharing") == true,
        viewing = incident?.bool("viewing") == true,
        history = get("timeline")?.jsonArray.orEmpty().map {
            val row = it.jsonObject
            RidePhase.valueOf(requireNotNull(row.string("action"))) to parseSupabaseTimestamp(
                requireNotNull(row.string("time")),
            )
        },
    )
}
