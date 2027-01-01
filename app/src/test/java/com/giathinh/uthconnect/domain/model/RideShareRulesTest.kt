package com.giathinh.uthconnect.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class RideShareRulesTest {
    private val now = Instant.parse("2026-12-31T08:00:00Z") // 15:00 Asia/Ho_Chi_Minh

    @Test
    fun `expiresAt adds 45m for NOW and 15m for SCHEDULED`() {
        assertEquals(
            now.plusSeconds(45L * 60L),
            RideShareRules.expiresAt(RideTiming.NOW, now),
        )
        assertEquals(
            now.plusSeconds(15L * 60L),
            RideShareRules.expiresAt(RideTiming.SCHEDULED, now),
        )
    }

    @Test
    fun `isDepartureAllowed accepts today and tomorrow in Ho Chi Minh zone only`() {
        assertTrue(RideShareRules.isDepartureAllowed(RideTiming.NOW, null, now))
        assertFalse(RideShareRules.isDepartureAllowed(RideTiming.SCHEDULED, null, now))
        // 1 minute grace before now
        assertTrue(RideShareRules.isDepartureAllowed(RideTiming.SCHEDULED, now.minusSeconds(30L), now))
        assertFalse(RideShareRules.isDepartureAllowed(RideTiming.SCHEDULED, now.minusSeconds(120L), now))
        // Tomorrow 23:30 VN time = 2027-01-01T16:30:00Z
        assertTrue(
            RideShareRules.isDepartureAllowed(
                RideTiming.SCHEDULED,
                Instant.parse("2027-01-01T16:30:00Z"),
                now,
            ),
        )
        // Day after tomorrow 00:05 VN time = 2027-01-01T17:05:00Z
        assertFalse(
            RideShareRules.isDepartureAllowed(
                RideTiming.SCHEDULED,
                Instant.parse("2027-01-01T17:05:00Z"),
                now,
            ),
        )
    }

    @Test
    fun `validateDraft checks route campus, location, seats, driver vehicle, and field lengths`() {
        assertNull(RideShareRules.validateDraft(validDraft(), now))

        assertEquals(
            RideInputField.CAMPUS,
            RideShareRules.validateDraft(validDraft().copy(destinationCampus = null), now),
        )
        assertEquals(
            RideInputField.CAMPUS,
            RideShareRules.validateDraft(
                validDraft().copy(
                    direction = RideDirection.CAMPUS_TO_CAMPUS,
                    originCampus = UthCampus.CS1_QUANG_TRUNG,
                    destinationCampus = UthCampus.CS1_QUANG_TRUNG,
                ),
                now,
            ),
        )
        assertNull(
            RideShareRules.validateDraft(
                validDraft().copy(
                    direction = RideDirection.CAMPUS_TO_CAMPUS,
                    originCampus = UthCampus.CS1_QUANG_TRUNG,
                    destinationCampus = UthCampus.CS3_TO_KY,
                    exactLocation = GeoPoint(0.0, 0.0),
                ),
                now,
            ),
        )
        assertEquals(
            RideInputField.LOCATION,
            RideShareRules.validateDraft(validDraft().copy(exactLocation = GeoPoint(0.0, 0.0)), now),
        )
        assertEquals(
            RideInputField.SEATS,
            RideShareRules.validateDraft(validDraft().copy(seatsTotal = 5), now),
        )
        assertEquals(
            RideInputField.VEHICLE,
            RideShareRules.validateDraft(validDraft().copy(role = RideRole.DRIVER, vehicle = null), now),
        )
        assertNull(
            RideShareRules.validateDraft(validDraft().copy(role = RideRole.PASSENGER, vehicle = null), now),
        )
        assertEquals(
            RideInputField.NOTE,
            RideShareRules.validateDraft(validDraft().copy(note = "a".repeat(301)), now),
        )
        assertEquals(
            RideInputField.VEHICLE_PLATE,
            RideShareRules.validateDraft(validDraft().copy(vehiclePlate = "59A-".repeat(6)), now),
        )
    }

    @Test
    fun `haversineMeters matches known distance near CS1`() {
        val cs1 = CampusReference.of(UthCampus.CS1_QUANG_TRUNG).let { GeoPoint(it.first, it.second) }
        val north800m = GeoPoint(10.812095, 106.7168)
        val meters = RideShareRules.haversineMeters(cs1, north800m)
        assertTrue("Expected ~800m but was $meters", meters in 795.0..805.0)
    }

    private fun validDraft(): RidePostDraft = RidePostDraft(
        role = RideRole.DRIVER,
        direction = RideDirection.TO_CAMPUS,
        destinationCampus = UthCampus.CS3_TO_KY,
        exactLocation = GeoPoint(10.8300, 106.6600),
        exactAddress = "Gò Vấp",
        areaLabel = "Ngã 5 Chuồng Chó",
        timing = RideTiming.NOW,
        seatsTotal = 1,
        cost = RideCost.SPLIT_FUEL,
        authorGender = RideGender.MALE,
        genderPreference = GenderPreference.ANY,
        vehicle = RideVehicle.MOTORBIKE,
        hasSpareHelmet = true,
        vehiclePlate = "59A1-12345",
        contactPhone = "0901234567",
        note = "Đúng giờ",
    )
}
