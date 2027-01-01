package com.giathinh.uthconnect.presentation.rideshare.create

import androidx.compose.runtime.Immutable
import com.giathinh.uthconnect.domain.model.GenderPreference
import com.giathinh.uthconnect.domain.model.GeoPoint
import com.giathinh.uthconnect.domain.model.RideCost
import com.giathinh.uthconnect.domain.model.RideDirection
import com.giathinh.uthconnect.domain.model.RideGender
import com.giathinh.uthconnect.domain.model.RideInputField
import com.giathinh.uthconnect.domain.model.RideRole
import com.giathinh.uthconnect.domain.model.RideShareFailure
import com.giathinh.uthconnect.domain.model.RideShareRules
import com.giathinh.uthconnect.domain.model.RideTiming
import com.giathinh.uthconnect.domain.model.RideVehicle
import com.giathinh.uthconnect.domain.model.UthCampus

@Immutable
data class CreateRidePostUiState(
    val role: RideRole = RideRole.DRIVER,
    val direction: RideDirection = RideDirection.TO_CAMPUS,
    val originCampus: UthCampus = UthCampus.CS1_QUANG_TRUNG,
    val destinationCampus: UthCampus = UthCampus.CS2_THU_DUC,
    val pickedLocation: GeoPoint? = null,
    val exactAddress: String = "",
    val areaLabel: String = "",
    val timing: RideTiming = RideTiming.NOW,
    val dayOffset: Int = 0,
    val hour: Int = 8,
    val minute: Int = 0,
    val seatsTotal: Int = 1,
    val cost: RideCost = RideCost.FREE,
    val authorGender: RideGender? = null,
    val genderPreference: GenderPreference = GenderPreference.ANY,
    val vehicle: RideVehicle? = null,
    val hasSpareHelmet: Boolean = false,
    val vehiclePlate: String = "",
    val contactPhone: String = "",
    val contactZaloEnabled: Boolean = true,
    val note: String = "",
    val isSubmitting: Boolean = false,
    val fieldError: RideInputField? = null,
    val submitError: RideShareFailure? = null,
    val validationNonce: Int = 0,
) {
    val needsPin: Boolean
        get() = direction != RideDirection.CAMPUS_TO_CAMPUS

    val hasRequiredPin: Boolean
        get() = !needsPin || (pickedLocation != null && RideShareRules.isValidCoordinate(pickedLocation))

    val canSubmit: Boolean
        get() = hasRequiredPin && !isSubmitting

    val formattedTime: String
        get() = "%02d:%02d".format(hour, minute)
}
