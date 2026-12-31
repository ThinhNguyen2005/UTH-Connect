package com.giathinh.uthconnect.presentation.rideshare.match

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class RideTripShareTest {

    @Test
    fun `buildText formats ho chi minh time plate counterpart route and excludes phone`() {
        val text = RideTripShare.buildText(
            counterpartName = "Nguyễn Văn A",
            roleLabel = "Tài xế",
            vehicleLabel = "Xe máy",
            vehiclePlate = "59X1-678.90",
            plateFallback = "Chưa cập nhật",
            pickupLabel = "600 Điện Biên Phủ",
            routeLabel = "Hàng Xanh → CS1",
            departureAt = Instant.parse("2026-12-31T01:30:00Z"),
        )

        assertTrue(text.contains("UTH Connect"))
        assertTrue(text.contains("Nguyễn Văn A"))
        assertTrue(text.contains("59X1-678.90"))
        assertTrue(text.contains("Hàng Xanh → CS1"))
        assertTrue(text.contains("08:30"))
        assertFalse(text.contains("0901234567"))
        assertFalse(text.contains("tel:"))
    }

    @Test
    fun `buildText uses fallback plate when missing and supports localized template`() {
        val template = "UTH Connect Ride-share\nCompanion: %1\$s\nPlate: %2\$s\n" +
            "Pickup: %3\$s\nRoute: %4\$s\nTime: %5\$s"
        val text = RideTripShare.buildText(
            counterpartName = "Trần B",
            roleLabel = "Driver",
            vehiclePlate = "  ",
            plateFallback = "Not provided",
            pickupLabel = "Main Gate",
            routeLabel = "CS1 → CS2",
            departureAt = Instant.parse("2026-12-31T01:30:00Z"),
            template = template,
        )

        assertTrue(text.contains("UTH Connect"))
        assertTrue(text.contains("Trần B (Driver)"))
        assertTrue(text.contains("Not provided"))
        assertTrue(text.contains("CS1 → CS2"))
        assertTrue(text.contains("08:30"))
        assertEquals("08:30", RideTripShare.formatDepartureTime(Instant.parse("2026-12-31T01:30:00Z")))
    }
}
