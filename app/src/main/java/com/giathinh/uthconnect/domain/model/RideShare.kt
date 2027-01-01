package com.giathinh.uthconnect.domain.model

import java.time.Instant

enum class RideRole {
    DRIVER,
    PASSENGER,
}

enum class RideDirection {
    TO_CAMPUS,
    FROM_CAMPUS,
    CAMPUS_TO_CAMPUS,
}

enum class RideTiming {
    NOW,
    SCHEDULED,
}

enum class RideCost {
    FREE,
    SPLIT_FUEL,
}

enum class RideVehicle {
    MOTORBIKE,
    CAR,
}

enum class RideGender {
    MALE,
    FEMALE,
}

enum class RidePostStatus {
    OPEN,
    MATCHED,
    COMPLETED,
    CANCELLED,
    EXPIRED,
}

enum class RideMatchStatus {
    PENDING,
    CONFIRMED,
    REJECTED,
    CANCELLED,
    COMPLETED,
}

enum class RideReportReason {
    HARASSMENT,
    NO_SHOW,
    UNSAFE_DRIVING,
    FAKE_INFO,
    COMMERCIAL,
    OTHER,
}

enum class RideInputField {
    DIRECTION,
    CAMPUS,
    LOCATION,
    DEPARTURE,
    SEATS,
    VEHICLE,
    AUTHOR_GENDER,
    EXACT_ADDRESS,
    AREA_LABEL,
    VEHICLE_PLATE,
    CONTACT_PHONE,
    NOTE,
}

data class GeoPoint(
    val latitude: Double,
    val longitude: Double,
)

data class RideAuthorSummary(
    val id: String,
    val displayName: String,
    val avatarUrl: String? = null,
    val studentVerified: Boolean = false,
)

data class RidePostSummary(
    val id: String,
    val author: RideAuthorSummary,
    val role: RideRole,
    val direction: RideDirection,
    val originCampus: UthCampus? = null,
    val destinationCampus: UthCampus? = null,
    val publicLocation: GeoPoint,
    val areaLabel: String,
    val departureAt: Instant,
    val seatsLeft: Int,
    val cost: RideCost,
    val vehicle: RideVehicle? = null,
    val hasSpareHelmet: Boolean = false,
    val genderPreference: GenderPreference = GenderPreference.ANY,
    val note: String = "",
    val timing: RideTiming = RideTiming.NOW,
    val expiresAt: Instant? = null,
    val seatsTotal: Int = seatsLeft,
    val seatsFilled: Int = 0,
    val authorGender: RideGender? = null,
    val status: RidePostStatus = RidePostStatus.OPEN,
    val createdAt: Instant? = null,
)

data class RidePostDraft(
    val role: RideRole,
    val direction: RideDirection,
    val originCampus: UthCampus? = null,
    val destinationCampus: UthCampus? = null,
    val exactLocation: GeoPoint,
    val exactAddress: String = "",
    val areaLabel: String = "",
    val timing: RideTiming,
    val departureAt: Instant? = null,
    val seatsTotal: Int = 1,
    val cost: RideCost = RideCost.FREE,
    val authorGender: RideGender,
    val genderPreference: GenderPreference = GenderPreference.ANY,
    val vehicle: RideVehicle? = null,
    val hasSpareHelmet: Boolean = false,
    val vehiclePlate: String? = null,
    val contactPhone: String = "",
    val contactZaloEnabled: Boolean = true,
    val note: String = "",
)

data class DetourEstimate(
    val extraMeters: Int,
    val extraMinutes: Int,
    val isEstimateFallback: Boolean,
)

data class RideCandidate(
    val post: RidePostSummary,
    val crossTrackM: Int? = null,
    val timeGapMin: Int? = null,
    val estimate: DetourEstimate? = null,
)

data class RideMatchSummary(
    val id: String,
    val targetPostId: String,
    val requesterId: String,
    val requesterPostId: String? = null,
    val counterpartId: String = "",
    val counterpartName: String = "",
    val counterpartAvatarUrl: String? = null,
    val seatsRequested: Int = 1,
    val status: RideMatchStatus,
    val cancelledBy: String? = null,
    val cancelReason: String? = null,
    val confirmedAt: Instant? = null,
    val completedAt: Instant? = null,
    val chatClosesAt: Instant? = null,
    val createdAt: Instant? = null,
    val updatedAt: Instant? = null,
    val targetAuthorId: String? = null,
    val direction: RideDirection? = null,
    val originCampus: UthCampus? = null,
    val destinationCampus: UthCampus? = null,
    val areaLabel: String = "",
    val departureAt: Instant? = null,
    val targetRole: RideRole? = null,
    val counterpartVerified: Boolean = false,
    val isTargetAuthor: Boolean = false,
)

data class RideMatchDetails(
    val exactLocation: GeoPoint? = null,
    val exactAddress: String = "",
    val contactPhone: String = "",
    val zaloUrl: String? = null,
    val vehiclePlate: String? = null,
)

data class RideMessage(
    val id: String,
    val matchId: String,
    val senderId: String,
    val content: String,
    val quickReplyCode: String? = null,
    val createdAt: Instant,
)

data class MyRideActivity(
    val posts: List<RidePostSummary>,
    val matches: List<RideMatchSummary>,
)

sealed interface RideMatchEvent {
    data class MessageInserted(val message: RideMessage) : RideMatchEvent
    data class MatchUpdated(val match: RideMatchSummary) : RideMatchEvent
    data object Reconnected : RideMatchEvent
}

sealed interface RideShareFailure {
    data object StudentNotVerified : RideShareFailure
    data object PostLimitReached : RideShareFailure
    data object AlreadyMatched : RideShareFailure
    data object PostTimeConflict : RideShareFailure
    data object InvalidDeparture : RideShareFailure
    data object PostNotOpen : RideShareFailure
    data object PostFull : RideShareFailure
    data object SelfMatch : RideShareFailure
    data object RoleMismatch : RideShareFailure
    data object GenderMismatch : RideShareFailure
    data object Blocked : RideShareFailure
    data object PendingLimitReached : RideShareFailure
    data object MatchNotFound : RideShareFailure
    data object MatchForbidden : RideShareFailure
    data object MatchNotPending : RideShareFailure
    data object MatchNotConfirmed : RideShareFailure
    data object ChatClosed : RideShareFailure
    data object ChatRateLimited : RideShareFailure
    data object ReportLimitReached : RideShareFailure
    data class InvalidInput(val field: RideInputField) : RideShareFailure
    data object Network : RideShareFailure
    data class Unknown(val detail: String? = null) : RideShareFailure

    companion object {
        private val serverTokenMap: List<Pair<String, RideShareFailure>> = listOf(
            "STUDENT_NOT_VERIFIED" to StudentNotVerified,
            "RIDE_ALREADY_MATCHED" to AlreadyMatched,
            "RIDE_POST_TIME_CONFLICT" to PostTimeConflict,
            "RIDE_POST_LIMIT" to PostLimitReached,
            "RIDE_INVALID_DEPARTURE" to InvalidDeparture,
            "RIDE_POST_NOT_OPEN" to PostNotOpen,
            "RIDE_POST_FULL" to PostFull,
            "RIDE_SELF_MATCH" to SelfMatch,
            "RIDE_ROLE_MISMATCH" to RoleMismatch,
            "RIDE_GENDER_MISMATCH" to GenderMismatch,
            "RIDE_BLOCKED" to Blocked,
            "RIDE_PENDING_LIMIT" to PendingLimitReached,
            "RIDE_MATCH_NOT_FOUND" to MatchNotFound,
            "RIDE_MATCH_FORBIDDEN" to MatchForbidden,
            "RIDE_MATCH_NOT_PENDING" to MatchNotPending,
            "RIDE_MATCH_NOT_CONFIRMED" to MatchNotConfirmed,
            "RIDE_CHAT_CLOSED" to ChatClosed,
            "RIDE_CHAT_RATE_LIMIT" to ChatRateLimited,
            "RIDE_REPORT_LIMIT" to ReportLimitReached,
        ).sortedByDescending { it.first.length }

        fun fromServerMessage(message: String?): RideShareFailure? {
            val normalized = message?.trim()?.takeIf { it.isNotEmpty() }?.uppercase() ?: return null
            return serverTokenMap.firstOrNull { (token, _) -> normalized.contains(token) }?.second
        }
    }
}

class RideShareException(
    val failure: RideShareFailure,
    message: String? = null,
    cause: Throwable? = null,
) : RuntimeException(message ?: failure.toString(), cause)
