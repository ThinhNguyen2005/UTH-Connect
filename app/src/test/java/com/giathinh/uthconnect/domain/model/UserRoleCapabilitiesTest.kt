package com.giathinh.uthconnect.domain.model

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UserRoleCapabilitiesTest {
    @Test fun `each role has separated capabilities`() {
        // Student: participant only
        assertFalse(UserRole.STUDENT.canManageEvents)
        assertFalse(UserRole.STUDENT.canCheckInTickets)
        assertFalse(UserRole.STUDENT.canPublishAnnouncements)

        // Organizer: event management & ticket check-in only (no campus announcements)
        assertTrue(UserRole.ORGANIZER.canManageEvents)
        assertTrue(UserRole.ORGANIZER.canCheckInTickets)
        assertFalse(UserRole.ORGANIZER.canPublishAnnouncements)

        // Lecturer: announcement publishing only (no club event management or ticket check-in)
        assertFalse(UserRole.LECTURER.canManageEvents)
        assertFalse(UserRole.LECTURER.canCheckInTickets)
        assertTrue(UserRole.LECTURER.canPublishAnnouncements)

        // Admin: full oversight across both events and announcements
        assertTrue(UserRole.ADMIN.canManageEvents)
        assertTrue(UserRole.ADMIN.canCheckInTickets)
        assertTrue(UserRole.ADMIN.canPublishAnnouncements)
    }
}
