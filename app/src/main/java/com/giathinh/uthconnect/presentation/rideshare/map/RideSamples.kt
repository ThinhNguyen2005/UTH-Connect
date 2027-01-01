package com.giathinh.uthconnect.presentation.rideshare.map

import com.giathinh.uthconnect.domain.model.GeoPoint
import com.giathinh.uthconnect.domain.model.RideAuthorSummary
import com.giathinh.uthconnect.domain.model.RideCost
import com.giathinh.uthconnect.domain.model.RideDirection
import com.giathinh.uthconnect.domain.model.RidePostSummary
import com.giathinh.uthconnect.domain.model.RideRole
import com.giathinh.uthconnect.domain.model.RideTiming
import com.giathinh.uthconnect.domain.model.RideVehicle
import com.giathinh.uthconnect.domain.model.UthCampus
import java.time.Instant
import java.time.temporal.ChronoUnit

private const val SAMPLE_PREFIX = "sample-"
private const val MINUTES_PER_SLOT = 30L
private val stops = listOf(
    "Hàng Xanh" to GeoPoint(10.80139, 106.71139),
    "Ga Bến Thành" to GeoPoint(10.770372, 106.696895),
    "Ga Bến xe Suối Tiên" to GeoPoint(10.87961, 106.81407),
)

internal val RidePostSummary.isSample: Boolean get() = id.startsWith(SAMPLE_PREFIX)

internal fun RideMapFilters.sampleRides(
    email: String?,
    sampleEmail: String,
    now: Instant,
): List<RidePostSummary> {
    val enabled = sampleEmail.isNotBlank() && sampleEmail.equals(email, ignoreCase = true)
    val toMainCampus = campus == UthCampus.CS1_QUANG_TRUNG && direction == RideDirection.TO_CAMPUS
    if (!enabled || !toMainCampus || eventStart != null) return emptyList()
    return stops.mapIndexed { index, (area, point) ->
        val driver = index != 1
        val id = "$SAMPLE_PREFIX$index"
        RidePostSummary(
            id = id,
            author = RideAuthorSummary(id, "[DEMO] UTH ${index + 1}"),
            role = if (driver) RideRole.DRIVER else RideRole.PASSENGER,
            direction = direction,
            destinationCampus = campus,
            publicLocation = point,
            areaLabel = "[DEMO] $area",
            departureAt = now.truncatedTo(ChronoUnit.MINUTES).plus((index + 1) * MINUTES_PER_SLOT, ChronoUnit.MINUTES),
            timing = RideTiming.SCHEDULED,
            seatsLeft = 1,
            cost = if (index == 0) RideCost.FREE else RideCost.SPLIT_FUEL,
            vehicle = if (driver) RideVehicle.MOTORBIKE else null,
        )
    }.filter { role == null || it.role == role }
}
