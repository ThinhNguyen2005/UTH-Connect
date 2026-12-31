package com.giathinh.uthconnect.presentation.rideshare.create

import androidx.lifecycle.SavedStateHandle
import com.giathinh.uthconnect.domain.model.RideCost
import com.giathinh.uthconnect.domain.model.RideDirection
import com.giathinh.uthconnect.domain.model.RideGender
import com.giathinh.uthconnect.domain.model.RideInputField
import com.giathinh.uthconnect.domain.model.RideRole
import com.giathinh.uthconnect.domain.model.RideShareException
import com.giathinh.uthconnect.domain.model.RideShareFailure
import com.giathinh.uthconnect.domain.model.RideTiming
import com.giathinh.uthconnect.domain.model.RideVehicle
import com.giathinh.uthconnect.domain.model.StudentProfile
import com.giathinh.uthconnect.domain.model.UthCampus
import com.giathinh.uthconnect.domain.repository.SessionRepository
import com.giathinh.uthconnect.domain.repository.StudentSession
import com.giathinh.uthconnect.domain.usecase.AccessStudentSessionUseCase
import com.giathinh.uthconnect.domain.usecase.rideshare.CreateRidePostUseCase
import com.giathinh.uthconnect.fake.FakeRideShareRepository
import com.giathinh.uthconnect.testing.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CreateRidePostViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun missingPin_disablesSubmitExceptCampusToCampus() = runTest {
        val viewModel = createViewModel(FakeRideShareRepository())

        assertEquals(RideDirection.TO_CAMPUS, viewModel.uiState.value.direction)
        assertFalse(viewModel.uiState.value.canSubmit)

        viewModel.onAction(CreateRidePostAction.ChangeDirection(RideDirection.FROM_CAMPUS))
        assertFalse(viewModel.uiState.value.canSubmit)

        viewModel.onAction(CreateRidePostAction.ChangeDirection(RideDirection.CAMPUS_TO_CAMPUS))
        assertTrue(viewModel.uiState.value.canSubmit)
    }

    @Test
    fun driverMissingVehicle_setsVehicleFieldErrorWithoutCallingRepo() = runTest {
        val repo = FakeRideShareRepository()
        val viewModel = createViewModel(repo)

        fillValidCommonFields(viewModel)
        viewModel.onAction(CreateRidePostAction.ChangeRole(RideRole.DRIVER))
        viewModel.onAction(CreateRidePostAction.ChangeVehicle(null))
        viewModel.onAction(CreateRidePostAction.Submit)

        assertEquals(RideInputField.VEHICLE, viewModel.uiState.value.fieldError)
        assertTrue(repo.createdDrafts.isEmpty())
    }

    @Test
    fun validSubmit_emitsPostedEventAndSavesDraft() = runTest {
        val repo = FakeRideShareRepository().apply {
            createPostResult = Result.success("created-post-42")
        }
        val viewModel = createViewModel(repo, phoneNumber = "0909888777")
        assertEquals("0909888777", viewModel.uiState.value.contactPhone)

        fillValidCommonFields(viewModel)
        viewModel.onAction(CreateRidePostAction.ChangeVehicle(RideVehicle.MOTORBIKE))
        viewModel.onAction(CreateRidePostAction.ChangeSpareHelmet(true))
        viewModel.onAction(CreateRidePostAction.ChangeVehiclePlate("59X1-123.45"))
        viewModel.onAction(CreateRidePostAction.ChangeCost(RideCost.SPLIT_FUEL))
        viewModel.onAction(CreateRidePostAction.ChangeNote("Đón đúng giờ tại cổng"))

        var receivedEvent: CreateRidePostEvent? = null
        val job = launch {
            receivedEvent = viewModel.events.first()
        }
        viewModel.onAction(CreateRidePostAction.Submit)
        job.join()

        assertEquals(CreateRidePostEvent.Posted("created-post-42"), receivedEvent)
        assertEquals(1, repo.createdDrafts.size)
        val draft = repo.createdDrafts.first()
        assertEquals(RideVehicle.MOTORBIKE, draft.vehicle)
        assertTrue(draft.hasSpareHelmet)
        assertEquals("59X1-123.45", draft.vehiclePlate)
        assertEquals("0909888777", draft.contactPhone)
    }

    @Test
    fun timeConflictError_preservesAllFormFields() = runTest {
        val repo = FakeRideShareRepository().apply {
            createPostResult = Result.failure(RideShareException(RideShareFailure.PostTimeConflict))
        }
        val viewModel = createViewModel(repo)

        fillValidCommonFields(viewModel)
        viewModel.onAction(CreateRidePostAction.ChangeVehicle(RideVehicle.CAR))
        viewModel.onAction(CreateRidePostAction.ChangeSeats(3))
        viewModel.onAction(CreateRidePostAction.ChangeAreaLabel("Ngã tư Hàng Xanh"))
        viewModel.onAction(CreateRidePostAction.ChangeNote("Đi cao tốc"))
        viewModel.onAction(CreateRidePostAction.ChangeContactPhone("0912345678"))
        viewModel.onAction(CreateRidePostAction.Submit)

        val state = viewModel.uiState.value
        assertEquals(RideShareFailure.PostTimeConflict, state.submitError)
        assertFalse(state.isSubmitting)
        assertEquals(RideVehicle.CAR, state.vehicle)
        assertEquals(3, state.seatsTotal)
        assertEquals("Ngã tư Hàng Xanh", state.areaLabel)
        assertEquals("Đi cao tốc", state.note)
        assertEquals("0912345678", state.contactPhone)
        assertEquals(10.8021, state.pickedLocation?.latitude ?: 0.0, 0.0001)
    }

    private fun fillValidCommonFields(viewModel: CreateRidePostViewModel) {
        viewModel.onAction(CreateRidePostAction.ChangeDirection(RideDirection.TO_CAMPUS))
        viewModel.onAction(CreateRidePostAction.ChangeDestinationCampus(UthCampus.CS1_QUANG_TRUNG))
        viewModel.onAction(
            CreateRidePostAction.ChangeLocation(
                latitude = 10.8021,
                longitude = 106.7125,
                address = "12 Điện Biên Phủ, Bình Thạnh",
            ),
        )
        viewModel.onAction(CreateRidePostAction.ChangeTiming(RideTiming.NOW))
        viewModel.onAction(CreateRidePostAction.ChangeAuthorGender(RideGender.MALE))
    }

    private fun createViewModel(
        repo: FakeRideShareRepository,
        phoneNumber: String = "0901234567",
        initialRole: String? = null,
    ): CreateRidePostViewModel {
        val profile = StudentProfile(
            studentId = "2251120001",
            email = "sv@ut.edu.vn",
            displayName = "Nguyễn Văn A",
            className = "CN22",
            major = "CNTT",
            faculty = "CNTT",
            phoneNumber = phoneNumber,
            uthVerified = true,
        )
        val savedState = if (initialRole != null) {
            SavedStateHandle(mapOf("role" to initialRole))
        } else {
            SavedStateHandle()
        }
        return CreateRidePostViewModel(
            createRidePost = CreateRidePostUseCase(repo),
            sessions = AccessStudentSessionUseCase(FakeSessionRepository(profile)),
            savedStateHandle = savedState,
        )
    }

    private class FakeSessionRepository(profile: StudentProfile?) : SessionRepository {
        override val session = MutableStateFlow(StudentSession(isRestoring = false, profile = profile))
        override suspend fun start(profile: StudentProfile, remember: Boolean) = Unit
        override suspend fun restore() = Unit
        override suspend fun updateProfile(profile: StudentProfile) {
            session.value = StudentSession(isRestoring = false, profile = profile)
        }

        override suspend fun signOut() = Unit
    }
}
