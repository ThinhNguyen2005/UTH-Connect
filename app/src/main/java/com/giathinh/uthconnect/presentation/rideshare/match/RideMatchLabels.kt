@file:Suppress("TooManyFunctions")

package com.giathinh.uthconnect.presentation.rideshare.match

import android.content.Context
import androidx.annotation.StringRes
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.component.BadgeTone
import com.giathinh.uthconnect.domain.model.RideDirection
import com.giathinh.uthconnect.domain.model.RideMatchStatus
import com.giathinh.uthconnect.domain.model.RidePostStatus
import com.giathinh.uthconnect.domain.model.RideReportReason
import com.giathinh.uthconnect.domain.model.RideRole
import com.giathinh.uthconnect.domain.model.RideShareException
import com.giathinh.uthconnect.domain.model.RideShareFailure
import com.giathinh.uthconnect.domain.model.RideShareRules
import com.giathinh.uthconnect.domain.model.RideVehicle
import com.giathinh.uthconnect.domain.model.UthCampus
import java.time.Instant
import java.time.format.DateTimeFormatter

private val rideTimeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
    .withZone(RideShareRules.HO_CHI_MINH_ZONE)

private val rideDateTimeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm · dd/MM")
    .withZone(RideShareRules.HO_CHI_MINH_ZONE)

internal fun formatRideClock(instant: Instant?): String = instant?.let(rideTimeFormatter::format).orEmpty()

internal fun formatRideDateTime(instant: Instant?): String = instant?.let(rideDateTimeFormatter::format).orEmpty()

internal fun Throwable.toRideShareFailure(): RideShareFailure = when (this) {
    is RideShareException -> failure
    else -> RideShareFailure.fromServerMessage(message) ?: RideShareFailure.Unknown(message)
}

@StringRes
internal fun RideShareFailure.labelRes(): Int = postFailureLabelRes()
    ?: matchFailureLabelRes()
    ?: safetyAndMiscFailureLabelRes()

@StringRes
private fun RideShareFailure.postFailureLabelRes(): Int? = when (this) {
    RideShareFailure.StudentNotVerified -> R.string.rideshare_error_student_not_verified
    RideShareFailure.PostLimitReached -> R.string.rideshare_error_post_limit
    RideShareFailure.AlreadyMatched -> R.string.ride_already_matched
    RideShareFailure.PostTimeConflict -> R.string.rideshare_error_post_time_conflict
    RideShareFailure.InvalidDeparture -> R.string.rideshare_error_invalid_departure
    RideShareFailure.PostNotOpen -> R.string.rideshare_error_post_not_open
    RideShareFailure.PostFull -> R.string.rideshare_error_post_full
    else -> null
}

@StringRes
private fun RideShareFailure.matchFailureLabelRes(): Int? = when (this) {
    RideShareFailure.SelfMatch -> R.string.rideshare_error_self_match
    RideShareFailure.RoleMismatch -> R.string.rideshare_error_role_mismatch
    RideShareFailure.GenderMismatch -> R.string.rideshare_error_gender_mismatch
    RideShareFailure.PendingLimitReached -> R.string.rideshare_error_pending_limit
    RideShareFailure.MatchNotFound -> R.string.rideshare_error_match_not_found
    RideShareFailure.MatchForbidden -> R.string.rideshare_error_match_forbidden
    RideShareFailure.MatchNotPending -> R.string.rideshare_error_match_not_pending
    RideShareFailure.MatchNotConfirmed -> R.string.rideshare_error_match_not_confirmed
    else -> null
}

@StringRes
private fun RideShareFailure.safetyAndMiscFailureLabelRes(): Int = when (this) {
    RideShareFailure.Blocked -> R.string.rideshare_error_blocked
    RideShareFailure.ChatClosed -> R.string.rideshare_error_chat_closed
    RideShareFailure.ChatRateLimited -> R.string.rideshare_error_chat_rate_limit
    RideShareFailure.ReportLimitReached -> R.string.rideshare_error_report_limit
    is RideShareFailure.InvalidInput -> R.string.rideshare_error_invalid_input
    RideShareFailure.Network -> R.string.rideshare_error_network
    is RideShareFailure.Unknown -> unknownTokenLabelRes(detail)
    else -> R.string.rideshare_error_unknown
}

@StringRes
private fun unknownTokenLabelRes(detail: String?): Int {
    val upper = detail.orEmpty().uppercase()
    return when {
        upper.contains("RIDE_INVALID_CAMPUS") -> R.string.rideshare_error_invalid_campus
        upper.contains("RIDE_SELF_REPORT") -> R.string.rideshare_error_self_report
        upper.contains("AUTH_REQUIRED") -> R.string.rideshare_error_auth_required
        upper.contains("RIDE_INVALID_INPUT") -> R.string.rideshare_error_invalid_input
        else -> R.string.rideshare_error_unknown
    }
}

@StringRes
internal fun RideMatchStatus.labelRes(): Int = when (this) {
    RideMatchStatus.PENDING -> R.string.rideshare_match_status_pending
    RideMatchStatus.CONFIRMED -> R.string.rideshare_match_status_confirmed
    RideMatchStatus.REJECTED -> R.string.rideshare_match_status_rejected
    RideMatchStatus.CANCELLED -> R.string.rideshare_match_status_cancelled
    RideMatchStatus.COMPLETED -> R.string.rideshare_match_status_completed
}

internal fun RideMatchStatus.badgeTone(): BadgeTone = when (this) {
    RideMatchStatus.PENDING -> BadgeTone.Warning
    RideMatchStatus.CONFIRMED -> BadgeTone.Success
    RideMatchStatus.COMPLETED -> BadgeTone.Info
    RideMatchStatus.REJECTED -> BadgeTone.Danger
    RideMatchStatus.CANCELLED -> BadgeTone.Neutral
}

@StringRes
internal fun RidePostStatus.labelRes(): Int = when (this) {
    RidePostStatus.OPEN -> R.string.rideshare_post_status_open
    RidePostStatus.MATCHED -> R.string.rideshare_post_status_matched
    RidePostStatus.COMPLETED -> R.string.rideshare_post_status_completed
    RidePostStatus.CANCELLED -> R.string.rideshare_post_status_cancelled
    RidePostStatus.EXPIRED -> R.string.rideshare_post_status_expired
}

internal fun RidePostStatus.badgeTone(): BadgeTone = when (this) {
    RidePostStatus.OPEN -> BadgeTone.Success
    RidePostStatus.MATCHED -> BadgeTone.Info
    RidePostStatus.COMPLETED -> BadgeTone.Neutral
    RidePostStatus.CANCELLED -> BadgeTone.Danger
    RidePostStatus.EXPIRED -> BadgeTone.Warning
}

@StringRes
internal fun RideDirection.labelRes(): Int = when (this) {
    RideDirection.TO_CAMPUS -> R.string.rideshare_direction_to_campus
    RideDirection.FROM_CAMPUS -> R.string.rideshare_direction_from_campus
    RideDirection.CAMPUS_TO_CAMPUS -> R.string.rideshare_direction_campus_to_campus
}

@StringRes
internal fun UthCampus.shortLabelRes(): Int = when (this) {
    UthCampus.CS1_QUANG_TRUNG -> R.string.rideshare_campus_cs1_short
    UthCampus.CS2_THU_DUC -> R.string.rideshare_campus_cs2_short
    UthCampus.CS3_TO_KY -> R.string.rideshare_campus_cs3_short
}

@StringRes
internal fun UthCampus.fullLabelRes(): Int = when (this) {
    UthCampus.CS1_QUANG_TRUNG -> R.string.rideshare_campus_cs1_full
    UthCampus.CS2_THU_DUC -> R.string.rideshare_campus_cs2_full
    UthCampus.CS3_TO_KY -> R.string.rideshare_campus_cs3_full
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
internal fun RideVehicle.labelRes(): Int = when (this) {
    RideVehicle.MOTORBIKE -> R.string.rideshare_vehicle_motorbike
    RideVehicle.CAR -> R.string.rideshare_vehicle_car
}

@StringRes
internal fun RideReportReason.labelRes(): Int = when (this) {
    RideReportReason.HARASSMENT -> R.string.rideshare_report_reason_harassment
    RideReportReason.NO_SHOW -> R.string.rideshare_report_reason_no_show
    RideReportReason.UNSAFE_DRIVING -> R.string.rideshare_report_reason_unsafe_driving
    RideReportReason.FAKE_INFO -> R.string.rideshare_report_reason_fake_info
    RideReportReason.COMMERCIAL -> R.string.rideshare_report_reason_commercial
    RideReportReason.OTHER -> R.string.rideshare_report_reason_other
}

internal fun formatRideRoute(
    context: Context,
    direction: RideDirection?,
    originCampus: UthCampus?,
    destinationCampus: UthCampus?,
    areaLabel: String,
): String {
    val cleanArea = areaLabel.trim()
    val origin = originCampus?.let { context.getString(it.shortLabelRes()) }
    val dest = destinationCampus?.let { context.getString(it.shortLabelRes()) }
    return when (direction) {
        RideDirection.CAMPUS_TO_CAMPUS -> formatPairOrFallback(
            context = context,
            from = origin,
            to = dest,
            fallbackRes = RideDirection.CAMPUS_TO_CAMPUS.labelRes(),
        )

        RideDirection.TO_CAMPUS -> formatEdgeRoute(
            context = context,
            from = cleanArea.ifEmpty { null },
            to = dest,
            fallbackRes = RideDirection.TO_CAMPUS.labelRes(),
        )

        RideDirection.FROM_CAMPUS -> formatEdgeRoute(
            context = context,
            from = origin,
            to = cleanArea.ifEmpty { null },
            fallbackRes = RideDirection.FROM_CAMPUS.labelRes(),
        )

        null -> cleanArea.ifEmpty { context.getString(R.string.rideshare_match_title) }
    }
}

private fun formatPairOrFallback(
    context: Context,
    from: String?,
    to: String?,
    @StringRes fallbackRes: Int,
): String = if (from != null && to != null) {
    context.getString(R.string.rideshare_route_format, from, to)
} else {
    context.getString(fallbackRes)
}

private fun formatEdgeRoute(
    context: Context,
    from: String?,
    to: String?,
    @StringRes fallbackRes: Int,
): String = when {
    from != null && to != null -> context.getString(R.string.rideshare_route_format, from, to)
    else -> from ?: to ?: context.getString(fallbackRes)
}
