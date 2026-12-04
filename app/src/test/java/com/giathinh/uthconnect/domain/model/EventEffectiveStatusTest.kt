package com.giathinh.uthconnect.domain.model

import org.junit.Assert.assertEquals
import org.junit.Test

class EventEffectiveStatusTest {
    private val start = 1_800_000_000_000L
    private val end = start + 3_600_000L

    private fun event(
        status: EventStatus,
        registrationDeadline: Long? = null,
    ) = Event(
        id = "evt",
        title = "Sự kiện",
        description = "",
        orgId = "org",
        location = "Hội trường",
        campus = "Cơ sở 1",
        startAt = start,
        endAt = end,
        capacity = 50,
        status = status,
        registrationDeadline = registrationDeadline,
    )

    @Test
    fun `published trước giờ bắt đầu vẫn là sắp diễn ra`() {
        assertEquals(EventStatus.PUBLISHED, event(EventStatus.PUBLISHED).effectiveStatus(start - 1))
    }

    @Test
    fun `published qua giờ bắt đầu tự chuyển đang diễn ra`() {
        assertEquals(EventStatus.HAPPENING, event(EventStatus.PUBLISHED).effectiveStatus(start))
    }

    @Test
    fun `happening qua giờ kết thúc tự chuyển đã kết thúc`() {
        assertEquals(EventStatus.COMPLETED, event(EventStatus.HAPPENING).effectiveStatus(end))
        assertEquals(EventStatus.HAPPENING, event(EventStatus.HAPPENING).effectiveStatus(end - 1))
    }

    @Test
    fun `draft cancelled và đã kết thúc thủ công giữ nguyên`() {
        assertEquals(EventStatus.DRAFT, event(EventStatus.DRAFT).effectiveStatus(start))
        assertEquals(EventStatus.CANCELLED, event(EventStatus.CANCELLED).effectiveStatus(start))
        assertEquals(EventStatus.COMPLETED, event(EventStatus.COMPLETED).effectiveStatus(start))
    }

    @Test
    fun `hạn đăng ký mặc định là giờ bắt đầu`() {
        assertEquals(start, event(EventStatus.PUBLISHED).registrationEndsAt())
    }

    @Test
    fun `hạn đăng ký riêng được dùng thay giờ bắt đầu`() {
        val deadline = start - 86_400_000L
        assertEquals(deadline, event(EventStatus.PUBLISHED, deadline).registrationEndsAt())
    }

    @Test
    fun `điểm danh mở trước 30 phút và đóng sau giờ bắt đầu 30 phút`() {
        val event = event(EventStatus.PUBLISHED)
        assertEquals(start - 1_800_000L, event.checkInOpensAt())
        assertEquals(start + 1_800_000L, event.checkInClosesAt())
    }
}
