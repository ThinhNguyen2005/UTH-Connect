@file:Suppress("TooManyFunctions")

package com.giathinh.uthconnect.data.repository

import com.giathinh.uthconnect.core.util.parseSupabaseTimestamp
import com.giathinh.uthconnect.domain.model.GenderPreference
import com.giathinh.uthconnect.domain.model.GeoPoint
import com.giathinh.uthconnect.domain.model.RideAuthorSummary
import com.giathinh.uthconnect.domain.model.RideCandidate
import com.giathinh.uthconnect.domain.model.RideCost
import com.giathinh.uthconnect.domain.model.RideDirection
import com.giathinh.uthconnect.domain.model.RideGender
import com.giathinh.uthconnect.domain.model.RideMatchDetails
import com.giathinh.uthconnect.domain.model.RideMatchStatus
import com.giathinh.uthconnect.domain.model.RideMatchSummary
import com.giathinh.uthconnect.domain.model.RideMessage
import com.giathinh.uthconnect.domain.model.RidePostDraft
import com.giathinh.uthconnect.domain.model.RidePostStatus
import com.giathinh.uthconnect.domain.model.RidePostSummary
import com.giathinh.uthconnect.domain.model.RideRole
import com.giathinh.uthconnect.domain.model.RideShareException
import com.giathinh.uthconnect.domain.model.RideShareFailure
import com.giathinh.uthconnect.domain.model.RideTiming
import com.giathinh.uthconnect.domain.model.RideVehicle
import com.giathinh.uthconnect.domain.model.UthCampus
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put
import java.io.IOException
import java.time.Instant

internal fun RidePostDraft.toCreateRidePostPayload(): JsonObject = buildJsonObject {
    put("role", role.name)
    put("direction", direction.name)
    put("origin_campus", originCampus?.name?.let(::JsonPrimitive) ?: JsonNull)
    put("destination_campus", destinationCampus?.name?.let(::JsonPrimitive) ?: JsonNull)
    put("exact_lat", exactLocation.latitude)
    put("exact_lng", exactLocation.longitude)
    put("exact_address", exactAddress.trim())
    put("area_label", areaLabel.trim())
    put("timing", timing.name)
    put("departure_at", departureAt?.toString()?.let(::JsonPrimitive) ?: JsonNull)
    put("seats_total", seatsTotal)
    put("cost", cost.name)
    put("author_gender", authorGender.name)
    put("gender_preference", genderPreference.name)
    put("vehicle", vehicle?.name?.let(::JsonPrimitive) ?: JsonNull)
    put("has_spare_helmet", hasSpareHelmet)
    put("vehicle_plate", vehiclePlate?.trim()?.takeIf { it.isNotEmpty() }?.let(::JsonPrimitive) ?: JsonNull)
    put("contact_phone", contactPhone.trim())
    put("contact_zalo_enabled", contactZaloEnabled)
    put("note", note.trim())
}

internal fun JsonObject.toRidePostSummary(
    fallbackDirection: RideDirection? = null,
    fallbackOriginCampus: UthCampus? = null,
    fallbackDestinationCampus: UthCampus? = null,
): RidePostSummary {
    val (seatsTotal, seatsFilled, seatsLeft) = resolveSeats()
    return RidePostSummary(
        id = requireNotNull(string("post_id") ?: string("id")) { "Missing ride post id" },
        author = toRideAuthorSummary(),
        role = RideRole.valueOf(requireNotNull(string("role")) { "Missing ride role" }),
        direction = optionalEnum<RideDirection>("direction") ?: fallbackDirection ?: RideDirection.TO_CAMPUS,
        originCampus = optionalEnum<UthCampus>("origin_campus") ?: fallbackOriginCampus,
        destinationCampus = optionalEnum<UthCampus>("destination_campus") ?: fallbackDestinationCampus,
        publicLocation = GeoPoint(
            latitude = nullableDouble("public_lat") ?: 0.0,
            longitude = nullableDouble("public_lng") ?: 0.0,
        ),
        areaLabel = string("area_label").orEmpty(),
        departureAt = parseSupabaseTimestamp(requireNotNull(string("departure_at")) { "Missing departure_at" }),
        seatsLeft = seatsLeft,
        cost = optionalEnum<RideCost>("cost") ?: RideCost.FREE,
        vehicle = optionalEnum<RideVehicle>("vehicle"),
        hasSpareHelmet = bool("has_spare_helmet"),
        genderPreference = optionalEnum<GenderPreference>("gender_preference") ?: GenderPreference.ANY,
        note = string("note").orEmpty(),
        timing = optionalEnum<RideTiming>("timing") ?: RideTiming.NOW,
        expiresAt = optionalTimestamp("expires_at"),
        seatsTotal = seatsTotal,
        seatsFilled = seatsFilled,
        authorGender = optionalEnum<RideGender>("author_gender"),
        status = optionalEnum<RidePostStatus>("status") ?: RidePostStatus.OPEN,
        createdAt = optionalTimestamp("created_at"),
    )
}

private fun JsonObject.toRideAuthorSummary(): RideAuthorSummary = RideAuthorSummary(
    id = string("author_id").orEmpty(),
    displayName = string("display_name").orEmpty(),
    avatarUrl = string("avatar_url"),
    studentVerified = bool("student_verified"),
)

private fun JsonObject.resolveSeats(): Triple<Int, Int, Int> {
    val seatsTotal = nullableInt("seats_total")
    val seatsFilled = nullableInt("seats_filled") ?: 0
    val seatsLeft = nullableInt("seats_left") ?: seatsTotal?.minus(seatsFilled)?.coerceAtLeast(0) ?: 0
    return Triple(seatsTotal ?: (seatsLeft + seatsFilled), seatsFilled, seatsLeft)
}

private inline fun <reified T : Enum<T>> JsonObject.optionalEnum(name: String): T? {
    val raw = string(name) ?: return null
    return enumValueOf<T>(raw)
}

internal fun JsonObject.toRideCandidate(
    fallbackDirection: RideDirection? = null,
    fallbackOriginCampus: UthCampus? = null,
    fallbackDestinationCampus: UthCampus? = null,
): RideCandidate = RideCandidate(
    post = toRidePostSummary(
        fallbackDirection = fallbackDirection,
        fallbackOriginCampus = fallbackOriginCampus,
        fallbackDestinationCampus = fallbackDestinationCampus,
    ),
    crossTrackM = nullableInt("cross_track_m"),
    timeGapMin = nullableInt("time_gap_min"),
    estimate = null,
)

internal fun JsonObject.toRideMatchSummary(): RideMatchSummary = RideMatchSummary(
    id = requireNotNull(string("match_id") ?: string("id")) { "Missing ride match id" },
    targetPostId = requireNotNull(string("target_post_id")) { "Missing target_post_id" },
    requesterId = requireNotNull(string("requester_id")) { "Missing requester_id" },
    requesterPostId = string("requester_post_id"),
    counterpartId = string("counterpart_id").orEmpty(),
    counterpartName = string("counterpart_name").orEmpty(),
    counterpartAvatarUrl = string("counterpart_avatar_url"),
    seatsRequested = nullableInt("seats_requested") ?: 1,
    status = RideMatchStatus.valueOf(requireNotNull(string("status")) { "Missing ride match status" }),
    cancelledBy = string("cancelled_by"),
    cancelReason = string("cancel_reason"),
    confirmedAt = optionalTimestamp("confirmed_at"),
    completedAt = optionalTimestamp("completed_at"),
    chatClosesAt = optionalTimestamp("chat_closes_at"),
    createdAt = optionalTimestamp("created_at"),
    updatedAt = optionalTimestamp("updated_at"),
    targetAuthorId = string("target_author_id"),
    direction = string("direction")?.let { RideDirection.valueOf(it) },
    originCampus = string("origin_campus")?.let { UthCampus.valueOf(it) },
    destinationCampus = string("destination_campus")?.let { UthCampus.valueOf(it) },
    areaLabel = string("area_label").orEmpty(),
    departureAt = optionalTimestamp("departure_at"),
    targetRole = string("target_role")?.let { RideRole.valueOf(it) },
    counterpartVerified = bool("counterpart_verified"),
    isTargetAuthor = bool("is_target_author"),
)

internal fun JsonObject.toRideMatchDetails(): RideMatchDetails {
    val lat = nullableDouble("exact_lat")
    val lng = nullableDouble("exact_lng")
    val location = if (lat != null && lng != null) GeoPoint(latitude = lat, longitude = lng) else null
    return RideMatchDetails(
        exactLocation = location,
        exactAddress = string("exact_address").orEmpty(),
        contactPhone = string("contact_phone").orEmpty(),
        zaloUrl = string("zalo_url")?.takeIf { it.isNotBlank() },
        vehiclePlate = string("vehicle_plate")?.takeIf { it.isNotBlank() },
    )
}

internal fun JsonObject.toRideMessage(): RideMessage = RideMessage(
    id = requireNotNull(string("id")) { "Missing ride message id" },
    matchId = requireNotNull(string("match_id")) { "Missing ride message match_id" },
    senderId = requireNotNull(string("sender_id")) { "Missing ride message sender_id" },
    content = string("content").orEmpty(),
    quickReplyCode = string("quick_reply_code")?.takeIf { it.isNotBlank() },
    createdAt = parseSupabaseTimestamp(requireNotNull(string("created_at")) { "Missing ride message created_at" }),
)

internal fun Throwable.toRideShareException(): RideShareException {
    if (this is RideShareException) return this
    val mapped = RideShareFailure.fromServerMessage(message)
        ?: if (this is IOException) RideShareFailure.Network else RideShareFailure.Unknown(message)
    return RideShareException(failure = mapped, message = message, cause = this)
}

private fun JsonObject.nullableInt(name: String): Int? = (get(name) as? JsonPrimitive)?.intOrNull

private fun JsonObject.nullableDouble(name: String): Double? = (get(name) as? JsonPrimitive)?.doubleOrNull

private fun JsonObject.optionalTimestamp(name: String): Instant? {
    val raw = string(name)?.takeIf { it.isNotBlank() } ?: return null
    return parseSupabaseTimestamp(raw)
}
