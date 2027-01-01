package com.giathinh.uthconnect.domain.model

import java.time.Instant

enum class RidePhase {
    INVITED,
    CONFIRMED,
    PICKUP,
    WAITING,
    RIDING,
    ENDING,
    DONE,
    CANCELLED,
    UNCONFIRMED,
    EXPIRED,
    NO_SHOW,
    COMPLETED,
    ;

    val active get() = this in setOf(PICKUP, WAITING, RIDING, ENDING)
}

enum class RideOperation {
    START,
    ARRIVE,
    PIN,
    RENEW,
    END,
    NO_SHOW,
    EXTEND,
    INVITE,
    ACCEPT,
    DECLINE,
    RELEASE,
    GPS,
    STOP_GPS,
    OPTIONS,
    PREVIEW,
    SHARE,
    REVOKE,
    REPORT,
    HELP,
    ONCE,
    STOP_HELP,
}

data class RideUpdate(val operation: RideOperation, val value: String = "", val info: String = "")

data class RideResult(
    val queued: Boolean = false,
    val token: String? = null,
    val child: String? = null,
    val remaining: Int? = null,
    val preview: String? = null,
)

data class CurrentRide(val id: String, val name: String, val phase: RidePhase)

private const val FRESH_SECONDS = 30L
private const val VISIBLE_SECONDS = 120L

data class RideLocation(val point: GeoPoint, val at: Instant) {
    fun freshAt(now: Instant) = at.plusSeconds(FRESH_SECONDS).isAfter(now)
    fun visibleAt(now: Instant) = at.plusSeconds(VISIBLE_SECONDS).isAfter(now)
}

data class RideTracking(
    val phase: RidePhase,
    val driver: Boolean = false,
    val name: String? = null,
    val campus: String? = null,
    val departure: Instant? = null,
    val deadline: Instant? = null,
    val canStart: Boolean = false,
    val extend: Boolean = false,
    val seats: Int = 1,
    val pending: Int = 0,
    val pin: String? = null,
    val renew: Boolean = false,
    val locked: Boolean = false,
    val noShow: Boolean = false,
    val canEnd: Boolean = false,
    val gps: Boolean = false,
    val identify: Boolean = false,
    val forward: Boolean = false,
    val location: RideLocation? = null,
    val linkExpiry: Instant? = null,
    val views: Int = 0,
    val linkKey: String = "",
    val estimatedMinutes: Int? = null,
    val distance: Double? = null,
    val incident: Boolean = false,
    val assigned: Boolean = false,
    val sharing: Boolean = false,
    val viewing: Boolean = false,
    val history: List<Pair<RidePhase, Instant>> = emptyList(),
) {
    val mayEnd get() = phase == RidePhase.RIDING || (phase == RidePhase.ENDING && canEnd)
    val canInvite get() = !driver && seats > pending + 1 && phase == RidePhase.CONFIRMED
}
