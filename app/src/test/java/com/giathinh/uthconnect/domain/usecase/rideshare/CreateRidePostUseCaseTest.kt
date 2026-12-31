package com.giathinh.uthconnect.domain.usecase.rideshare

import com.giathinh.uthconnect.domain.model.GeoPoint
import com.giathinh.uthconnect.domain.model.RideDirection
import com.giathinh.uthconnect.domain.model.RideGender
import com.giathinh.uthconnect.domain.model.RideInputField
import com.giathinh.uthconnect.domain.model.RidePostDraft
import com.giathinh.uthconnect.domain.model.RideRole
import com.giathinh.uthconnect.domain.model.RideShareException
import com.giathinh.uthconnect.domain.model.RideShareFailure
import com.giathinh.uthconnect.domain.model.RideTiming
import com.giathinh.uthconnect.domain.model.RideVehicle
import com.giathinh.uthconnect.domain.model.UthCampus
import com.giathinh.uthconnect.fake.FakeRideShareRepository
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class CreateRidePostUseCaseTest {
    private val now = Instant.parse("2026-12-31T08:00:00Z")

    @Test
    fun `rejects invalid draft without calling repository`() = runTest {
        val repo = FakeRideShareRepository()
        val useCase = CreateRidePostUseCase(repo)
        val invalid = RidePostDraft(
            role = RideRole.DRIVER,
            direction = RideDirection.TO_CAMPUS,
            destinationCampus = UthCampus.CS1_QUANG_TRUNG,
            exactLocation = GeoPoint(10.81, 106.71),
            timing = RideTiming.NOW,
            authorGender = RideGender.MALE,
            vehicle = null,
        )

        val result = useCase(invalid, now)

        assertTrue(result.isFailure)
        assertTrue(repo.createdDrafts.isEmpty())
        val failure = (result.exceptionOrNull() as RideShareException).failure
        assertEquals(RideShareFailure.InvalidInput(RideInputField.VEHICLE), failure)
    }

    @Test
    fun `forwards valid draft to repository and returns id`() = runTest {
        val repo = FakeRideShareRepository().apply {
            createPostResult = Result.success("post-123")
        }
        val useCase = CreateRidePostUseCase(repo)
        val valid = RidePostDraft(
            role = RideRole.DRIVER,
            direction = RideDirection.TO_CAMPUS,
            destinationCampus = UthCampus.CS1_QUANG_TRUNG,
            exactLocation = GeoPoint(10.81, 106.71),
            timing = RideTiming.NOW,
            authorGender = RideGender.FEMALE,
            vehicle = RideVehicle.MOTORBIKE,
        )

        val result = useCase(valid, now)

        assertEquals(Result.success("post-123"), result)
        assertEquals(listOf(valid), repo.createdDrafts)
    }
}
