package com.giathinh.uthconnect.presentation.rideshare.create

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.giathinh.uthconnect.domain.model.CampusReference
import com.giathinh.uthconnect.domain.model.GeoPoint
import com.giathinh.uthconnect.domain.model.RideDirection
import com.giathinh.uthconnect.domain.model.RideGender
import com.giathinh.uthconnect.domain.model.RideInputField
import com.giathinh.uthconnect.domain.model.RidePostDraft
import com.giathinh.uthconnect.domain.model.RideRole
import com.giathinh.uthconnect.domain.model.RideShareFailure
import com.giathinh.uthconnect.domain.model.RideShareRules
import com.giathinh.uthconnect.domain.model.RideTiming
import com.giathinh.uthconnect.domain.model.RideVehicle
import com.giathinh.uthconnect.domain.model.UthCampus
import com.giathinh.uthconnect.domain.usecase.AccessStudentSessionUseCase
import com.giathinh.uthconnect.domain.usecase.rideshare.CreateRidePostUseCase
import com.giathinh.uthconnect.presentation.rideshare.map.toRideShareFailure
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalTime
import java.time.ZonedDateTime
import javax.inject.Inject

private const val INITIAL_ROLE_ARG = "role"
private const val DEFAULT_LEAD_MINUTES = 30L
private const val MINUTE_STEP = 5
private const val MINUTES_PER_HOUR = 60
private const val MAX_HOUR = 23
private const val MAX_MINUTE = 59

@HiltViewModel
class CreateRidePostViewModel @Inject constructor(
    private val createRidePost: CreateRidePostUseCase,
    private val sessions: AccessStudentSessionUseCase,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private var initialRoleApplied = false

    private val _uiState = MutableStateFlow(
        buildInitialState(savedStateHandle.get<String>(INITIAL_ROLE_ARG)).withRideDestination(
            savedStateHandle.get<String>("campus"),
            savedStateHandle.get<Long>("eventStart") ?: 0L,
            Instant.now(),
            savedStateHandle.get<String>("direction"),
        ),
    )
    val uiState: StateFlow<CreateRidePostUiState> = _uiState.asStateFlow()

    private val _events = Channel<CreateRidePostEvent>(Channel.BUFFERED)
    val events: Flow<CreateRidePostEvent> = _events.receiveAsFlow()

    fun onAction(action: CreateRidePostAction) {
        if (action is CreateRidePostAction.ApplyInitialRole) {
            val parsed = action.role?.let { raw ->
                RideRole.entries.firstOrNull { it.name.equals(raw.trim(), ignoreCase = true) }
            }
            if (!initialRoleApplied && parsed != null) {
                initialRoleApplied = true
                _uiState.update { it.copy(role = parsed) }
            }
            return
        }
        val handled = handleRouteAction(action) ||
            handleScheduleAction(action) ||
            handlePreferenceAction(action)
        if (!handled) {
            handleContactAction(action)
        }
    }

    private fun handleRouteAction(action: CreateRidePostAction): Boolean {
        when (action) {
            is CreateRidePostAction.ChangeRole -> updateField(RideInputField.VEHICLE) { state ->
                val isDriver = action.role == RideRole.DRIVER
                state.copy(
                    role = action.role,
                    vehicle = if (isDriver) state.vehicle else null,
                    hasSpareHelmet = if (isDriver) state.hasSpareHelmet else false,
                    vehiclePlate = if (isDriver) state.vehiclePlate else "",
                )
            }

            is CreateRidePostAction.ChangeDirection -> updateField(RideInputField.LOCATION) { state ->
                val campusToCampus = action.direction == RideDirection.CAMPUS_TO_CAMPUS
                state.copy(
                    direction = action.direction,
                    destinationCampus = distinctCampus(state.destinationCampus, state.originCampus, campusToCampus),
                )
            }

            is CreateRidePostAction.ChangeOriginCampus -> updateField(RideInputField.CAMPUS) { state ->
                val campusToCampus = state.direction == RideDirection.CAMPUS_TO_CAMPUS
                state.copy(
                    originCampus = action.campus,
                    destinationCampus = distinctCampus(state.destinationCampus, action.campus, campusToCampus),
                )
            }

            is CreateRidePostAction.ChangeDestinationCampus -> updateField(RideInputField.CAMPUS) { state ->
                val campusToCampus = state.direction == RideDirection.CAMPUS_TO_CAMPUS
                state.copy(
                    originCampus = distinctCampus(state.originCampus, action.campus, campusToCampus),
                    destinationCampus = action.campus,
                )
            }

            is CreateRidePostAction.ChangeLocation -> updateField(RideInputField.LOCATION) { state ->
                state.copy(
                    pickedLocation = GeoPoint(action.latitude, action.longitude),
                    exactAddress = action.address.take(RideShareRules.MAX_EXACT_ADDRESS_LENGTH),
                )
            }

            else -> return false
        }
        return true
    }

    private fun handleScheduleAction(action: CreateRidePostAction): Boolean {
        when (action) {
            is CreateRidePostAction.ChangeTiming -> updateField(RideInputField.DEPARTURE) {
                it.copy(timing = action.timing)
            }

            is CreateRidePostAction.ChangeDayOffset -> updateField(RideInputField.DEPARTURE) {
                it.copy(dayOffset = action.dayOffset.coerceIn(0, 1))
            }

            is CreateRidePostAction.ChangeTime -> updateField(RideInputField.DEPARTURE) {
                it.copy(hour = action.hour.coerceIn(0, MAX_HOUR), minute = action.minute.coerceIn(0, MAX_MINUTE))
            }

            is CreateRidePostAction.ChangeSeats -> updateField(RideInputField.SEATS) {
                val max = if (it.vehicle == RideVehicle.MOTORBIKE) 1 else RideShareRules.SEATS_MAX
                it.copy(seatsTotal = action.seats.coerceIn(RideShareRules.SEATS_MIN, max))
            }

            is CreateRidePostAction.ChangeCost -> _uiState.update { it.copy(cost = action.cost, submitError = null) }

            else -> return false
        }
        return true
    }

    private fun handlePreferenceAction(action: CreateRidePostAction): Boolean {
        when (action) {
            is CreateRidePostAction.ChangeAuthorGender -> updateField(RideInputField.AUTHOR_GENDER) {
                it.copy(authorGender = action.gender)
            }

            is CreateRidePostAction.ChangeGenderPreference -> _uiState.update {
                it.copy(genderPreference = action.preference, submitError = null)
            }

            is CreateRidePostAction.ChangeVehicle -> updateField(RideInputField.VEHICLE) {
                it.copy(
                    vehicle = action.vehicle,
                    seatsTotal = if (action.vehicle == RideVehicle.MOTORBIKE) 1 else it.seatsTotal,
                )
            }

            is CreateRidePostAction.ChangeSpareHelmet -> _uiState.update {
                it.copy(hasSpareHelmet = action.hasSpareHelmet, submitError = null)
            }

            is CreateRidePostAction.ChangeVehiclePlate -> updateField(RideInputField.VEHICLE_PLATE) {
                it.copy(vehiclePlate = action.plate.take(RideShareRules.MAX_VEHICLE_PLATE_LENGTH))
            }

            else -> return false
        }
        return true
    }

    private fun handleContactAction(action: CreateRidePostAction) {
        when (action) {
            is CreateRidePostAction.ChangeAreaLabel -> updateField(RideInputField.AREA_LABEL) {
                it.copy(areaLabel = action.value.take(RideShareRules.MAX_AREA_LABEL_LENGTH))
            }

            is CreateRidePostAction.ChangeContactPhone -> updateField(RideInputField.CONTACT_PHONE) {
                it.copy(contactPhone = action.phone.take(RideShareRules.MAX_PHONE_LENGTH))
            }

            is CreateRidePostAction.ChangeZaloEnabled -> _uiState.update {
                it.copy(contactZaloEnabled = action.enabled, submitError = null)
            }

            is CreateRidePostAction.ChangeNote -> updateField(RideInputField.NOTE) {
                it.copy(note = action.note.take(RideShareRules.MAX_NOTE_LENGTH))
            }

            CreateRidePostAction.Submit -> submit()

            else -> Unit
        }
    }

    private fun updateField(
        field: RideInputField,
        transform: (CreateRidePostUiState) -> CreateRidePostUiState,
    ) {
        _uiState.update { state ->
            transform(state).copy(
                fieldError = if (state.fieldError == field) null else state.fieldError,
                submitError = null,
            )
        }
    }

    private fun buildInitialState(argRole: String?): CreateRidePostUiState {
        val defaultPhone = sessions.observe().value.profile?.phoneNumber?.trim().orEmpty()
        val parsedRole = argRole?.let { raw ->
            RideRole.entries.firstOrNull { it.name.equals(raw.trim(), ignoreCase = true) }
        }
        if (parsedRole != null) {
            initialRoleApplied = true
        }
        val nowZoned = Instant.now().atZone(RideShareRules.HO_CHI_MINH_ZONE)
        val suggested = nowZoned.plusMinutes(DEFAULT_LEAD_MINUTES)
        val roundedMin = ((suggested.minute + MINUTE_STEP - 1) / MINUTE_STEP) * MINUTE_STEP
        val adjusted = if (roundedMin >= MINUTES_PER_HOUR) {
            suggested.plusHours(1).withMinute(0)
        } else {
            suggested.withMinute(roundedMin)
        }
        val dayOffset = if (adjusted.toLocalDate().isAfter(nowZoned.toLocalDate())) 1 else 0
        return CreateRidePostUiState(
            role = parsedRole ?: RideRole.DRIVER,
            dayOffset = dayOffset,
            hour = adjusted.hour,
            minute = adjusted.minute,
            contactPhone = defaultPhone.take(RideShareRules.MAX_PHONE_LENGTH),
        )
    }

    private fun submit() {
        val state = _uiState.value
        val authorGender = state.authorGender
        val now = Instant.now()
        val draft = authorGender?.let { buildDraft(state, it, now) }
        val validationError = when {
            state.isSubmitting -> return
            authorGender == null -> RideInputField.AUTHOR_GENDER
            draft != null -> RideShareRules.validateDraft(draft, now)
            else -> null
        }
        if (validationError != null || draft == null) {
            _uiState.update {
                it.copy(
                    fieldError = validationError,
                    submitError = null,
                    validationNonce = it.validationNonce + 1,
                )
            }
            return
        }
        _uiState.update { it.copy(isSubmitting = true, fieldError = null, submitError = null) }
        viewModelScope.launch {
            createRidePost(draft, now).fold(
                onSuccess = { postId ->
                    _uiState.update { it.copy(isSubmitting = false) }
                    _events.trySend(CreateRidePostEvent.Posted(postId))
                },
                onFailure = { error ->
                    val failure = error.toRideShareFailure()
                    _uiState.update {
                        it.copy(
                            isSubmitting = false,
                            fieldError = (failure as? RideShareFailure.InvalidInput)?.field,
                            submitError = failure,
                            validationNonce = it.validationNonce + 1,
                        )
                    }
                    _events.trySend(CreateRidePostEvent.SubmitFailed(failure))
                },
            )
        }
    }

    private fun buildDraft(state: CreateRidePostUiState, authorGender: RideGender, now: Instant): RidePostDraft {
        val originCampus = state.originCampus.takeIf { state.direction != RideDirection.TO_CAMPUS }
        val destinationCampus = state.destinationCampus.takeIf { state.direction != RideDirection.FROM_CAMPUS }
        val exactLocation = if (state.direction == RideDirection.CAMPUS_TO_CAMPUS) {
            val (lat, lng) = CampusReference.of(state.originCampus)
            GeoPoint(latitude = lat, longitude = lng)
        } else {
            state.pickedLocation ?: GeoPoint(0.0, 0.0)
        }
        val departureAt = when (state.timing) {
            RideTiming.NOW -> null

            RideTiming.SCHEDULED -> {
                val date = now.atZone(RideShareRules.HO_CHI_MINH_ZONE).toLocalDate().plusDays(state.dayOffset.toLong())
                val time = LocalTime.of(state.hour.coerceIn(0, MAX_HOUR), state.minute.coerceIn(0, MAX_MINUTE))
                ZonedDateTime.of(date, time, RideShareRules.HO_CHI_MINH_ZONE).toInstant()
            }
        }
        val isDriver = state.role == RideRole.DRIVER
        return RidePostDraft(
            role = state.role,
            direction = state.direction,
            originCampus = originCampus,
            destinationCampus = destinationCampus,
            exactLocation = exactLocation,
            exactAddress = if (state.direction == RideDirection.CAMPUS_TO_CAMPUS) "" else state.exactAddress.trim(),
            areaLabel = state.areaLabel.trim(),
            timing = state.timing,
            departureAt = departureAt,
            seatsTotal = state.seatsTotal,
            cost = state.cost,
            authorGender = authorGender,
            genderPreference = state.genderPreference,
            vehicle = if (isDriver) state.vehicle else null,
            hasSpareHelmet = isDriver && state.hasSpareHelmet,
            vehiclePlate = if (isDriver) state.vehiclePlate.trim().takeIf { it.isNotEmpty() } else null,
            contactPhone = state.contactPhone.trim(),
            contactZaloEnabled = state.contactZaloEnabled,
            note = state.note.trim(),
        )
    }

    private fun distinctCampus(candidate: UthCampus, other: UthCampus, campusToCampus: Boolean): UthCampus = if (
        campusToCampus && candidate == other
    ) {
        UthCampus.entries.firstOrNull { it != other } ?: candidate
    } else {
        candidate
    }
}
