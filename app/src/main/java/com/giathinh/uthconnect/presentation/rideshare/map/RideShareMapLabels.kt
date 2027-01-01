@file:Suppress("TooManyFunctions")

package com.giathinh.uthconnect.presentation.rideshare.map

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.domain.model.CampusReference
import com.giathinh.uthconnect.domain.model.GenderPreference
import com.giathinh.uthconnect.domain.model.GeoPoint
import com.giathinh.uthconnect.domain.model.RideCost
import com.giathinh.uthconnect.domain.model.RideDirection
import com.giathinh.uthconnect.domain.model.RideGender
import com.giathinh.uthconnect.domain.model.RideInputField
import com.giathinh.uthconnect.domain.model.RidePostSummary
import com.giathinh.uthconnect.domain.model.RideRole
import com.giathinh.uthconnect.domain.model.RideShareException
import com.giathinh.uthconnect.domain.model.RideShareFailure
import com.giathinh.uthconnect.domain.model.RideShareRules
import com.giathinh.uthconnect.domain.model.RideTiming
import com.giathinh.uthconnect.domain.model.RideVehicle
import com.giathinh.uthconnect.domain.model.UthCampus
import java.io.IOException
import java.time.Instant
import java.time.format.DateTimeFormatter

private val rideDepartureFormatter: DateTimeFormatter =
    DateTimeFormatter.ofPattern("HH:mm dd/MM").withZone(RideShareRules.HO_CHI_MINH_ZONE)

internal fun campusGeoPoint(campus: UthCampus): GeoPoint {
    val (lat, lng) = CampusReference.of(campus)
    return GeoPoint(latitude = lat, longitude = lng)
}

internal fun formatRideDeparture(instant: Instant): String = rideDepartureFormatter.format(instant)

internal fun Throwable.toRideShareFailure(): RideShareFailure = when (this) {
    is RideShareException -> failure
    is IOException -> RideShareFailure.Network
    else -> RideShareFailure.fromServerMessage(message) ?: RideShareFailure.Unknown(message)
}

private val failureMessageMap: Map<RideShareFailure, Int> = mapOf(
    RideShareFailure.StudentNotVerified to R.string.rideshare_error_student_not_verified,
    RideShareFailure.PostLimitReached to R.string.rideshare_error_post_limit,
    RideShareFailure.AlreadyMatched to R.string.ride_already_matched,
    RideShareFailure.PostTimeConflict to R.string.rideshare_error_post_time_conflict,
    RideShareFailure.InvalidDeparture to R.string.rideshare_error_invalid_departure,
    RideShareFailure.PostNotOpen to R.string.rideshare_error_post_not_open,
    RideShareFailure.PostFull to R.string.rideshare_error_post_full,
    RideShareFailure.SelfMatch to R.string.rideshare_error_self_match,
    RideShareFailure.RoleMismatch to R.string.rideshare_error_role_mismatch,
    RideShareFailure.GenderMismatch to R.string.rideshare_error_gender_mismatch,
    RideShareFailure.Blocked to R.string.rideshare_error_blocked,
    RideShareFailure.PendingLimitReached to R.string.rideshare_error_pending_limit,
    RideShareFailure.MatchNotFound to R.string.rideshare_error_match_not_found,
    RideShareFailure.MatchForbidden to R.string.rideshare_error_match_forbidden,
    RideShareFailure.MatchNotPending to R.string.rideshare_error_match_not_pending,
    RideShareFailure.MatchNotConfirmed to R.string.rideshare_error_match_not_confirmed,
    RideShareFailure.ChatClosed to R.string.rideshare_error_chat_closed,
    RideShareFailure.ChatRateLimited to R.string.rideshare_error_chat_rate_limit,
    RideShareFailure.ReportLimitReached to R.string.rideshare_error_report_limit,
    RideShareFailure.Network to R.string.rideshare_error_network,
)

@StringRes
internal fun RideShareFailure.messageRes(): Int = when (this) {
    is RideShareFailure.InvalidInput -> field.messageRes()
    is RideShareFailure.Unknown -> unknownDetailMessageRes(detail)
    else -> failureMessageMap[this] ?: R.string.rideshare_error_unknown
}

@StringRes
private fun unknownDetailMessageRes(detail: String?): Int {
    val normalized = detail?.uppercase().orEmpty()
    return when {
        "RIDE_INVALID_CAMPUS" in normalized -> R.string.rideshare_error_invalid_campus
        "RIDE_INVALID_INPUT" in normalized -> R.string.rideshare_error_invalid_input
        "RIDE_SELF_REPORT" in normalized -> R.string.rideshare_error_self_report
        "AUTH_REQUIRED" in normalized -> R.string.rideshare_error_auth_required
        else -> R.string.rideshare_error_unknown
    }
}

@StringRes
internal fun RideInputField.messageRes(): Int = when (this) {
    RideInputField.DIRECTION -> R.string.rideshare_field_error_direction
    RideInputField.CAMPUS -> R.string.rideshare_field_error_campus
    RideInputField.LOCATION -> R.string.rideshare_field_error_location
    RideInputField.DEPARTURE -> R.string.rideshare_field_error_departure
    RideInputField.SEATS -> R.string.rideshare_field_error_seats
    RideInputField.VEHICLE -> R.string.rideshare_field_error_vehicle
    RideInputField.AUTHOR_GENDER -> R.string.rideshare_field_error_author_gender
    RideInputField.EXACT_ADDRESS -> R.string.rideshare_field_error_exact_address
    RideInputField.AREA_LABEL -> R.string.rideshare_field_error_area_label
    RideInputField.VEHICLE_PLATE -> R.string.rideshare_field_error_vehicle_plate
    RideInputField.CONTACT_PHONE -> R.string.rideshare_field_error_contact_phone
    RideInputField.NOTE -> R.string.rideshare_field_error_note
}

@StringRes
internal fun UthCampus.rideShortLabelRes(): Int = when (this) {
    UthCampus.CS1_QUANG_TRUNG -> R.string.rideshare_campus_cs1_short
    UthCampus.CS2_THU_DUC -> R.string.rideshare_campus_cs2_short
    UthCampus.CS3_TO_KY -> R.string.rideshare_campus_cs3_short
}

@StringRes
internal fun UthCampus.rideFullLabelRes(): Int = when (this) {
    UthCampus.CS1_QUANG_TRUNG -> R.string.rideshare_campus_cs1_full
    UthCampus.CS2_THU_DUC -> R.string.rideshare_campus_cs2_full
    UthCampus.CS3_TO_KY -> R.string.rideshare_campus_cs3_full
}

@StringRes
internal fun RideDirection.labelRes(): Int = when (this) {
    RideDirection.TO_CAMPUS -> R.string.rideshare_direction_to_campus
    RideDirection.FROM_CAMPUS -> R.string.rideshare_direction_from_campus
    RideDirection.CAMPUS_TO_CAMPUS -> R.string.rideshare_direction_campus_to_campus
}

@StringRes
internal fun RideRole.labelRes(): Int = when (this) {
    RideRole.DRIVER -> R.string.rideshare_role_driver
    RideRole.PASSENGER -> R.string.rideshare_role_passenger
}

@StringRes
internal fun RideRole.shortLabelRes(): Int = when (this) {
    RideRole.DRIVER -> R.string.rideshare_role_driver_short
    RideRole.PASSENGER -> R.string.rideshare_role_passenger_short
}

@StringRes
internal fun RideTiming.labelRes(): Int = when (this) {
    RideTiming.NOW -> R.string.rideshare_timing_now
    RideTiming.SCHEDULED -> R.string.rideshare_timing_scheduled
}

@StringRes
internal fun RideCost.labelRes(): Int = when (this) {
    RideCost.FREE -> R.string.rideshare_cost_free
    RideCost.SPLIT_FUEL -> R.string.rideshare_cost_split_fuel
}

@StringRes
internal fun RideVehicle.labelRes(): Int = when (this) {
    RideVehicle.MOTORBIKE -> R.string.rideshare_vehicle_motorbike
    RideVehicle.CAR -> R.string.rideshare_vehicle_car
}

@StringRes
internal fun GenderPreference.rideLabelRes(): Int = when (this) {
    GenderPreference.ANY -> R.string.rideshare_gender_any
    GenderPreference.MALE -> R.string.rideshare_gender_male
    GenderPreference.FEMALE -> R.string.rideshare_gender_female
}

@StringRes
internal fun RideGender.labelRes(): Int = when (this) {
    RideGender.MALE -> R.string.rideshare_gender_male
    RideGender.FEMALE -> R.string.rideshare_gender_female
}

@Composable
internal fun RidePostSummary.seatsLabel(): String = if (role == RideRole.DRIVER) {
    stringResource(R.string.rideshare_seats_left_total, seatsLeft, seatsTotal)
} else {
    stringResource(R.string.ride_pickup_count, seatsTotal)
}
