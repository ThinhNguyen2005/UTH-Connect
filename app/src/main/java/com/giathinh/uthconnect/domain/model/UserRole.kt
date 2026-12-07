package com.giathinh.uthconnect.domain.model

/** Local demo role. In production, authorization is checked by trusted server claims. */
enum class UserRole {
    STUDENT,
    ORGANIZER,
    LECTURER,
    ADMIN,
    ;

    /** Event lifecycle management (create/edit/status/roster) belongs to Organizers and Admin oversight. */
    val canManageEvents: Boolean get() = this == ORGANIZER || this == ADMIN

    /** Ticket QR scanning for attendance belongs strictly to Organizers and Admin oversight. */
    val canCheckInTickets: Boolean get() = canManageEvents

    /** Campus-wide and targeted announcements belong to Lecturers and Administrators. */
    val canPublishAnnouncements: Boolean get() = this == LECTURER || this == ADMIN
}
