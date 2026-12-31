package com.giathinh.uthconnect.domain.model

import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

object RideShareRules {
    const val SEATS_MIN = 1
    const val SEATS_MAX = 4
    val SEATS_RANGE: IntRange = SEATS_MIN..SEATS_MAX

    const val NOW_EXPIRE_MINUTES = 45L
    const val SCHEDULED_EXPIRE_MINUTES = 15L
    const val MAX_OPEN_POSTS_PER_DAY = 3
    const val MIN_POST_GAP_MINUTES = 45L
    const val MAX_OSRM_CANDIDATES = 8
    const val MAX_CONSECUTIVE_PENDING_MESSAGES = 3
    const val CHAT_CLOSE_HOURS = 24L

    const val MAX_AREA_LABEL_LENGTH = 120
    const val MAX_EXACT_ADDRESS_LENGTH = 300
    const val MAX_NOTE_LENGTH = 300
    const val MAX_VEHICLE_PLATE_LENGTH = 20
    const val MAX_PHONE_LENGTH = 30
    const val MAX_MESSAGE_LENGTH = 500

    private const val DEPARTURE_GRACE_SECONDS = 60L
    private const val MAX_LATITUDE = 90.0
    private const val MAX_LONGITUDE = 180.0
    private const val EARTH_RADIUS_M = 6_371_000.0

    val HO_CHI_MINH_ZONE: ZoneId = ZoneId.of("Asia/Ho_Chi_Minh")

    fun expiresAt(timing: RideTiming, departureAt: Instant): Instant = when (timing) {
        RideTiming.NOW -> departureAt.plus(Duration.ofMinutes(NOW_EXPIRE_MINUTES))
        RideTiming.SCHEDULED -> departureAt.plus(Duration.ofMinutes(SCHEDULED_EXPIRE_MINUTES))
    }

    fun isDepartureAllowed(timing: RideTiming, departureAt: Instant?, now: Instant): Boolean = when (timing) {
        RideTiming.NOW -> true

        RideTiming.SCHEDULED -> {
            if (departureAt == null) {
                false
            } else {
                val earliest = now.minusSeconds(DEPARTURE_GRACE_SECONDS)
                val today = now.atZone(HO_CHI_MINH_ZONE).toLocalDate()
                val departureDate = departureAt.atZone(HO_CHI_MINH_ZONE).toLocalDate()
                !departureAt.isBefore(earliest) && departureDate in today..today.plusDays(1)
            }
        }
    }

    fun isValidCoordinate(point: GeoPoint): Boolean = point.latitude.isFinite() &&
        point.longitude.isFinite() &&
        point.latitude in -MAX_LATITUDE..MAX_LATITUDE &&
        point.longitude in -MAX_LONGITUDE..MAX_LONGITUDE &&
        (point.latitude != 0.0 || point.longitude != 0.0)

    fun validateDraft(draft: RidePostDraft, now: Instant = Instant.now()): RideInputField? = validateRoute(draft)
        ?: validateScheduleAndSeats(draft, now)
        ?: validateTextFields(draft)

    private fun validateRoute(draft: RidePostDraft): RideInputField? = when (draft.direction) {
        RideDirection.TO_CAMPUS -> when {
            draft.destinationCampus == null -> RideInputField.CAMPUS
            !isValidCoordinate(draft.exactLocation) -> RideInputField.LOCATION
            else -> null
        }

        RideDirection.FROM_CAMPUS -> when {
            draft.originCampus == null -> RideInputField.CAMPUS
            !isValidCoordinate(draft.exactLocation) -> RideInputField.LOCATION
            else -> null
        }

        RideDirection.CAMPUS_TO_CAMPUS -> when {
            draft.originCampus == null || draft.destinationCampus == null -> RideInputField.CAMPUS
            draft.originCampus == draft.destinationCampus -> RideInputField.CAMPUS
            else -> null
        }
    }

    private fun validateScheduleAndSeats(draft: RidePostDraft, now: Instant): RideInputField? = when {
        !isDepartureAllowed(draft.timing, draft.departureAt, now) -> RideInputField.DEPARTURE
        draft.seatsTotal !in SEATS_RANGE -> RideInputField.SEATS
        draft.role == RideRole.DRIVER && draft.vehicle == null -> RideInputField.VEHICLE
        else -> null
    }

    private fun validateTextFields(draft: RidePostDraft): RideInputField? = when {
        draft.exactAddress.length > MAX_EXACT_ADDRESS_LENGTH -> RideInputField.EXACT_ADDRESS
        draft.areaLabel.length > MAX_AREA_LABEL_LENGTH -> RideInputField.AREA_LABEL
        (draft.vehiclePlate?.length ?: 0) > MAX_VEHICLE_PLATE_LENGTH -> RideInputField.VEHICLE_PLATE
        draft.contactPhone.length > MAX_PHONE_LENGTH -> RideInputField.CONTACT_PHONE
        draft.note.length > MAX_NOTE_LENGTH -> RideInputField.NOTE
        else -> null
    }

    fun haversineMeters(a: GeoPoint, b: GeoPoint): Double {
        if (!isValidCoordinate(a) || !isValidCoordinate(b)) return 0.0
        val dLat = Math.toRadians(b.latitude - a.latitude)
        val dLng = Math.toRadians(b.longitude - a.longitude)
        val sinLat = sin(dLat / 2.0)
        val sinLng = sin(dLng / 2.0)
        val h = sinLat.pow(2.0) +
            cos(Math.toRadians(a.latitude)) * cos(Math.toRadians(b.latitude)) * sinLng.pow(2.0)
        val clamped = h.coerceIn(0.0, 1.0)
        return EARTH_RADIUS_M * 2.0 * atan2(sqrt(clamped), sqrt(1.0 - clamped))
    }
}
