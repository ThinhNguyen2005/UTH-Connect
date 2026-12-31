package com.giathinh.uthconnect.presentation.rideshare.create

import com.giathinh.uthconnect.domain.model.GenderPreference
import com.giathinh.uthconnect.domain.model.RideCost
import com.giathinh.uthconnect.domain.model.RideDirection
import com.giathinh.uthconnect.domain.model.RideGender
import com.giathinh.uthconnect.domain.model.RideRole
import com.giathinh.uthconnect.domain.model.RideShareFailure
import com.giathinh.uthconnect.domain.model.RideTiming
import com.giathinh.uthconnect.domain.model.RideVehicle
import com.giathinh.uthconnect.domain.model.UthCampus

sealed interface CreateRidePostAction {
    data class ApplyInitialRole(val role: String?) : CreateRidePostAction
    data class ChangeRole(val role: RideRole) : CreateRidePostAction
    data class ChangeDirection(val direction: RideDirection) : CreateRidePostAction
    data class ChangeOriginCampus(val campus: UthCampus) : CreateRidePostAction
    data class ChangeDestinationCampus(val campus: UthCampus) : CreateRidePostAction
    data class ChangeLocation(
        val latitude: Double,
        val longitude: Double,
        val address: String,
    ) : CreateRidePostAction

    data class ChangeAreaLabel(val value: String) : CreateRidePostAction
    data class ChangeTiming(val timing: RideTiming) : CreateRidePostAction
    data class ChangeDayOffset(val dayOffset: Int) : CreateRidePostAction
    data class ChangeTime(val hour: Int, val minute: Int) : CreateRidePostAction
    data class ChangeSeats(val seats: Int) : CreateRidePostAction
    data class ChangeCost(val cost: RideCost) : CreateRidePostAction
    data class ChangeAuthorGender(val gender: RideGender) : CreateRidePostAction
    data class ChangeGenderPreference(val preference: GenderPreference) : CreateRidePostAction
    data class ChangeVehicle(val vehicle: RideVehicle?) : CreateRidePostAction
    data class ChangeSpareHelmet(val hasSpareHelmet: Boolean) : CreateRidePostAction
    data class ChangeVehiclePlate(val plate: String) : CreateRidePostAction
    data class ChangeContactPhone(val phone: String) : CreateRidePostAction
    data class ChangeZaloEnabled(val enabled: Boolean) : CreateRidePostAction
    data class ChangeNote(val note: String) : CreateRidePostAction
    data object Submit : CreateRidePostAction
}

sealed interface CreateRidePostEvent {
    data class Posted(val postId: String) : CreateRidePostEvent
    data class SubmitFailed(val failure: RideShareFailure) : CreateRidePostEvent
}
