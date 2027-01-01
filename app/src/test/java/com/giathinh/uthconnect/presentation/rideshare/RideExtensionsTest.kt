package com.giathinh.uthconnect.presentation.rideshare

import com.giathinh.uthconnect.domain.model.Event
import com.giathinh.uthconnect.domain.model.EventStatus
import com.giathinh.uthconnect.domain.model.RideDirection
import com.giathinh.uthconnect.domain.model.RideRole
import com.giathinh.uthconnect.domain.model.RideTiming
import com.giathinh.uthconnect.domain.model.UthCampus
import com.giathinh.uthconnect.domain.model.WeeklyRide
import com.giathinh.uthconnect.presentation.eventdetail.rideCampus
import com.giathinh.uthconnect.presentation.rideshare.create.CreateRidePostUiState
import com.giathinh.uthconnect.presentation.rideshare.create.withRideDestination
import com.giathinh.uthconnect.presentation.rideshare.map.RideMapFilters
import com.giathinh.uthconnect.presentation.rideshare.map.includesDeparture
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.Instant
import java.time.temporal.ChronoUnit

class RideExtensionsTest {
    private val now = Instant.parse("2026-12-31T16:30:00Z")
    private val start = Instant.parse("2027-01-01T01:00:00Z")
    private val event = Event(
        id = "event",
        title = "UTH",
        description = "",
        orgId = "org",
        location = "Hall",
        campus = "Cơ sở 3",
        startAt = start.toEpochMilli(),
        endAt = start.plusSeconds(3600).toEpochMilli(),
        capacity = 50,
    )

    @Test
    fun onlyUpcomingCampusEventsOfferRidesInThePublishingWindow() {
        val time = now.toEpochMilli()
        assertEquals(UthCampus.CS3_TO_KY, event.rideCampus(time))
        assertNull(event.copy(campus = "Online").rideCampus(time))
        assertNull(event.copy(status = EventStatus.CANCELLED).rideCampus(time))
        assertNull(event.rideCampus(event.startAt))
        assertNull(event.rideCampus(now.minus(1, ChronoUnit.DAYS).toEpochMilli()))
    }

    @Test
    fun eventWindowIncludesTwoHoursBeforeButExcludesStartAndPastDepartures() {
        val filters = RideMapFilters(eventStart = event.startAt)
        assertTrue(filters.includesDeparture(start.minusSeconds(7200), now))
        assertFalse(filters.includesDeparture(start.minusSeconds(7201), now))
        assertFalse(filters.includesDeparture(start, now))
        assertFalse(filters.includesDeparture(start.minusSeconds(600), start.minusSeconds(300)))
        assertTrue(RideMapFilters().includesDeparture(start, now))
    }

    @Test
    fun creationPresetUsesLocalDayAndAvoidsPastDeparture() {
        val campus = UthCampus.CS3_TO_KY
        val preset = CreateRidePostUiState().withRideDestination(campus.name, event.startAt, now)
        assertEquals(campus, preset.destinationCampus)
        assertEquals(RideTiming.SCHEDULED, preset.timing)
        assertEquals(1, preset.dayOffset)
        assertEquals(7, preset.hour)
        val late = CreateRidePostUiState().withRideDestination(campus.name, event.startAt, start.minusSeconds(60))
        assertEquals(RideTiming.NOW, late.timing)
    }

    @Test
    fun weeklyConfirmationIsOnlyAvailableTodayOrTomorrowVietnamTime() {
        val trip = WeeklyRide(
            "post",
            setOf(DayOfWeek.FRIDAY),
            "Hàng Xanh",
            RideDirection.TO_CAMPUS,
            null,
            UthCampus.CS1_QUANG_TRUNG,
            RideRole.DRIVER,
            start,
        )
        assertTrue(trip.canConfirm(now))
        assertFalse(trip.canConfirm(start))
        assertFalse(trip.canConfirm(now.minus(1, ChronoUnit.DAYS)))
    }
}
