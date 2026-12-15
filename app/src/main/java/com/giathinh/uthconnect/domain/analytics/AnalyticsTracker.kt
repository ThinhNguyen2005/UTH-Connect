package com.giathinh.uthconnect.domain.analytics

import com.giathinh.uthconnect.domain.model.UserRole

enum class AnalyticsEvent(val eventName: String) {
    AUTH_LOGIN_SUCCESS("auth_login_success"),
    AUTH_SIGNUP_SUBMIT("auth_signup_submit"),
    AUTH_EMAIL_VERIFIED("auth_email_verified"),
    AUTH_PASSWORD_RESET_REQUEST("auth_password_reset_request"),
    EVENT_REGISTERED("event_registered"),
    EVENT_CHECKIN_SUCCESS("event_checkin_success"),
    EVENT_CHECKIN_DUPLICATE("event_checkin_duplicate"),
    EVENT_CHECKIN_FAILED("event_checkin_failed"),
    HOUSING_LISTING_VIEWED("housing_listing_viewed"),
    HOUSING_LISTING_CREATED("housing_listing_created"),
    BOOK_LISTING_CREATED("book_listing_created"),
    INCIDENT_SUBMITTED("incident_submitted"),
    NOTIFICATION_OPENED("notification_opened"),
    VERIFICATION_SUBMITTED("uth_verification_submitted"),
    VERIFICATION_ACTIVATED("uth_verification_activated"),
    TICKET_QR_ISSUED("ticket_qr_issued"),
    LOSTFOUND_POSTED("lostfound_posted"),
}

enum class CheckInFailureReason(val wireValue: String) {
    EXPIRED("expired"),
    NOT_REGISTERED("not_registered"),
    NETWORK("network"),
    OTHER("other"),
}

interface AnalyticsTracker {
    fun track(event: AnalyticsEvent)
    fun trackScreen(screen: AnalyticsScreen)
    fun trackCheckInFailure(reason: CheckInFailureReason)
    fun setRole(role: UserRole?)
}

object NoopAnalyticsTracker : AnalyticsTracker {
    override fun track(event: AnalyticsEvent) = Unit
    override fun trackScreen(screen: AnalyticsScreen) = Unit
    override fun trackCheckInFailure(reason: CheckInFailureReason) = Unit
    override fun setRole(role: UserRole?) = Unit
}
