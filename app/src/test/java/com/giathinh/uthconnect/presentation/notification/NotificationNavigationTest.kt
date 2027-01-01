package com.giathinh.uthconnect.presentation.notification

import com.giathinh.uthconnect.presentation.announcement.AnnouncementDetailDestination
import com.giathinh.uthconnect.presentation.eventdetail.EventDetailDestination
import com.giathinh.uthconnect.presentation.housing.HousingDetailDestination
import com.giathinh.uthconnect.presentation.incidents.IncidentsDestination
import com.giathinh.uthconnect.presentation.rideshare.RideMatchDestination
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NotificationNavigationTest {

    @Test
    fun `RIDE_SHARE resolves to RideMatchDestination with target id`() {
        val destination = resolveNotificationDestination(type = "RIDE_SHARE", id = "match-42")
        assertEquals(RideMatchDestination(matchId = "match-42"), destination)
    }

    @Test
    fun `existing notification types keep their destinations`() {
        assertEquals(
            AnnouncementDetailDestination("ann-1"),
            resolveNotificationDestination("ANNOUNCEMENT", "ann-1"),
        )
        assertEquals(
            EventDetailDestination("evt-1"),
            resolveNotificationDestination("EVENT", "evt-1"),
        )
        assertEquals(
            HousingDetailDestination(listingId = "house-1"),
            resolveNotificationDestination("HOUSING", "house-1"),
        )
        assertEquals(
            IncidentsDestination,
            resolveNotificationDestination("INCIDENT", "inc-1"),
        )
    }

    @Test
    fun `unknown notification type resolves to null`() {
        assertNull(resolveNotificationDestination("UNKNOWN", "id-1"))
    }
}
