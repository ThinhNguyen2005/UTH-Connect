package com.giathinh.uthconnect.presentation.schedule

import com.giathinh.uthconnect.domain.model.EventCategory
import com.giathinh.uthconnect.domain.model.EventStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class ScheduleEventTest {
    private val date = LocalDate.of(2026, 12, 8)
    private val event = ScheduleEvent(
        id = "overnight",
        title = "AI in sports",
        organizer = "UTH",
        location = "Hall",
        startAt = date.atTime(23, 0),
        endAt = date.plusDays(1).atTime(2, 0),
        registration = EventRegistration.NOT_REGISTERED,
        accent = EventAccent.PRIMARY,
        category = EventCategory.CAREER,
    )

    @Test
    fun `overnight events appear on both days except when they end at midnight`() {
        assertFalse(event.takesPlaceOn(date.minusDays(1)))
        assertTrue(event.takesPlaceOn(date))
        assertTrue(event.takesPlaceOn(date.plusDays(1)))
        assertFalse(event.takesPlaceOn(date.plusDays(2)))
        assertFalse(event.copy(endAt = date.plusDays(1).atStartOfDay()).takesPlaceOn(date.plusDays(1)))
    }

    @Test
    fun `category filters use the saved value and not keywords in the title`() {
        val state = ScheduleUiState(selectedDate = date.plusDays(1), events = listOf(event))

        assertEquals(listOf(event), state.copy(selectedCategory = EventCategory.CAREER).filteredEvents)
        assertTrue(state.copy(selectedCategory = EventCategory.WORKSHOP).filteredEvents.isEmpty())
    }

    @Test
    fun `registration respects deadline capacity and manually completed status`() {
        val early = date.atTime(19, 0)
        val withDeadline = event.copy(registrationEndsAt = date.atTime(20, 0), remainingSeats = 2)
        assertTrue(withDeadline.canRegisterAt(early))
        assertFalse(withDeadline.canRegisterAt(date.atTime(20, 0)))
        assertFalse(withDeadline.copy(remainingSeats = 0).canRegisterAt(early))
        val completed = withDeadline.copy(status = EventStatus.COMPLETED)
        assertEquals(EventStatus.COMPLETED, completed.statusAt(early))
        assertFalse(completed.canRegisterAt(early))
    }
}
