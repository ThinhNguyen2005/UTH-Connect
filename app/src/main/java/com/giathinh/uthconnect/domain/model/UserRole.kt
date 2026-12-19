package com.giathinh.uthconnect.domain.model

/** Local demo role. In production, authorization is checked by trusted server claims. */
enum class UserRole {
    STUDENT,
    ORGANIZER,
    ADMIN,
    ;

    /** Event lifecycle management (create/edit/status/roster) belongs to Organizers and Admin oversight. */
    val canManageEvents: Boolean get() = this == ORGANIZER || this == ADMIN

    /** Ticket QR scanning for attendance belongs strictly to Organizers and Admin oversight. */
    val canCheckInTickets: Boolean get() = canManageEvents

    /** Organizers publish scoped activity announcements; administrators manage all notices. */
    val canPublishAnnouncements: Boolean get() = this == ORGANIZER || this == ADMIN

    val canSendPersonalAnnouncements: Boolean get() = this == ADMIN

    val canPinAnnouncements: Boolean get() = this == ADMIN
}
