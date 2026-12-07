package com.giathinh.uthconnect.presentation.events

import com.giathinh.uthconnect.domain.model.Event
import com.giathinh.uthconnect.domain.model.EventStatus
import com.giathinh.uthconnect.domain.model.UserRole
import org.junit.Assert.assertEquals
import org.junit.Test

class EventsFilterTest {
    private val now = 1_800_000_000_000L

    private fun event(
        id: String,
        status: EventStatus = EventStatus.PUBLISHED,
        startAt: Long = now + 86_400_000L,
        capacity: Int = 100,
        registered: Int = 10,
        campus: String = "CS1",
        registrationDeadline: Long? = null,
    ) = Event(
        id = id,
        title = "Sự kiện $id",
        description = "",
        orgId = "org",
        orgName = "CLB",
        location = "Hội trường",
        campus = campus,
        startAt = startAt,
        endAt = startAt + 7_200_000L,
        capacity = capacity,
        registeredCount = registered,
        status = status,
        registrationDeadline = registrationDeadline,
    )

    @Test
    fun `sinh viên chỉ thấy sự kiện đang mở đăng ký`() {
        val events = listOf(
            event("open"),
            event("full", capacity = 10, registered = 10),
            event("happening", status = EventStatus.HAPPENING),
            event("completed", status = EventStatus.COMPLETED),
            event("draft", status = EventStatus.DRAFT),
            event("past", startAt = now - 1_000L),
        )

        val visible = visibleEventsFor(events, UserRole.STUDENT, null, now)

        assertEquals(listOf("open"), visible.map { it.id })
    }

    @Test
    fun `sinh viên không thấy sự kiện đã hết hạn đăng ký dù chưa bắt đầu`() {
        val events = listOf(
            event("deadline_passed", registrationDeadline = now - 1_000L),
            event("deadline_left", registrationDeadline = now + 1_000L),
        )

        val visible = visibleEventsFor(events, UserRole.STUDENT, null, now)

        assertEquals(listOf("deadline_left"), visible.map { it.id })
    }

    @Test
    fun `ban tổ chức vẫn thấy sự kiện đang diễn ra và sự kiện đầy`() {
        val events = listOf(
            event("open"),
            event("full", capacity = 10, registered = 10),
            event("happening", status = EventStatus.HAPPENING),
            event("past", startAt = now - 1_000L),
        )

        val visible = visibleEventsFor(events, UserRole.ORGANIZER, null, now)

        assertEquals(listOf("open", "full", "happening", "past"), visible.map { it.id })
    }

    @Test
    fun `giảng viên chỉ thấy sự kiện mở đăng ký như sinh viên`() {
        val events = listOf(
            event("open"),
            event("full", capacity = 10, registered = 10),
            event("happening", status = EventStatus.HAPPENING),
            event("draft", status = EventStatus.DRAFT),
        )

        val visible = visibleEventsFor(events, UserRole.LECTURER, null, now)

        assertEquals(listOf("open"), visible.map { it.id })
    }

    @Test
    fun `lọc theo cơ sở`() {
        val events = listOf(
            event("cs1", campus = "CS1"),
            event("cs2", campus = "CS2"),
        )

        assertEquals(
            listOf("cs2"),
            visibleEventsFor(events, UserRole.STUDENT, "CS2", now).map { it.id },
        )
        assertEquals(
            listOf("cs1", "cs2"),
            visibleEventsFor(events, UserRole.STUDENT, "Tất cả", now).map { it.id },
        )
    }
}
