package com.giathinh.uthconnect.data.repository

import com.giathinh.uthconnect.domain.model.GeoPoint
import com.giathinh.uthconnect.domain.model.RideLocation
import com.giathinh.uthconnect.domain.model.RidePhase
import com.giathinh.uthconnect.domain.model.RideTracking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class RideTrackingTest {
    @Test
    fun stopsDisplayingStaleLocations() {
        val time = Instant.parse("2027-01-01T01:00:00Z")
        val position = RideLocation(GeoPoint(10.0, 106.0), time)
        assertTrue(position.freshAt(time.plusSeconds(29)))
        assertFalse(position.freshAt(time.plusSeconds(30)))
        assertTrue(position.visibleAt(time.plusSeconds(119)))
        assertFalse(position.visibleAt(time.plusSeconds(120)))
    }

    @Test
    fun onlyOtherPartyCanComplete() {
        val ride = RideTracking(RidePhase.ENDING)
        assertFalse(ride.mayEnd)
        assertTrue(ride.copy(canEnd = true).mayEnd)
        assertFalse(ride.copy(phase = RidePhase.DONE, canEnd = true).mayEnd)
    }

    @Test
    fun canOnlyInviteForUnreservedSeats() {
        val ride = RideTracking(RidePhase.CONFIRMED, seats = 2)
        assertTrue(ride.canInvite)
        assertFalse(ride.copy(driver = true).canInvite)
        assertFalse(ride.copy(pending = 1).canInvite)
    }

    @Test
    fun pinStaysFourDigitsAndAbsentDataIsNotInvented() {
        val result = Json.parseToJsonElement("""{"phase":"WAITING","pin":"0043","seats":1}""").jsonObject.tracking()
        assertEquals("0043", result.pin)
        assertNull(result.location)
        assertNull(result.linkExpiry)
        assertFalse(result.sharing)
    }

    @Test
    fun mapsLiveRideAndConsentIndependently() {
        val result = Json.parseToJsonElement(
            """{
                "phase":"RIDING","gps":true,"incident":{"sharing":true},
                "location":{"lat":10.2,"lng":106.4,"at":"2027-01-01T01:00:00.234567+00:00"}
            }""",
        ).jsonObject.tracking()
        assertTrue(result.gps)
        assertTrue(result.sharing)
        assertFalse(result.forward)
        assertFalse(result.viewing)
        assertEquals(GeoPoint(10.2, 106.4), result.location?.point)
    }
}
