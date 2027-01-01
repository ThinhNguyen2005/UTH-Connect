package com.giathinh.uthconnect.presentation.rideshare.match

import com.giathinh.uthconnect.domain.model.RideShareRules
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.util.Locale

object RideTripShare {
    private const val APP_NAME = "UTH Connect"
    private val timeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
        .withZone(RideShareRules.HO_CHI_MINH_ZONE)

    fun formatDepartureTime(departureAt: Instant?): String = departureAt?.let(timeFormatter::format).orEmpty()

    /**
     * Builds shareable trip details for trusted contacts without including any phone number.
     */
    @Suppress("LongParameterList")
    fun buildText(
        counterpartName: String,
        roleLabel: String,
        vehicleLabel: String? = null,
        vehiclePlate: String?,
        plateFallback: String,
        pickupLabel: String,
        routeLabel: String,
        departureAt: Instant?,
        template: String? = null,
    ): String {
        val companion = if (roleLabel.isNotBlank()) "$counterpartName ($roleLabel)" else counterpartName
        val normalizedPlate = vehiclePlate?.trim()?.takeIf { it.isNotEmpty() } ?: plateFallback
        val vehicleSummary = vehicleLabel?.trim()?.takeIf { it.isNotEmpty() }
            ?.let { "$it · $normalizedPlate" }
            ?: normalizedPlate
        val pickup = pickupLabel.trim().ifEmpty { routeLabel }
        val formattedTime = formatDepartureTime(departureAt)
        if (template != null) {
            return String.format(
                Locale.getDefault(),
                template,
                companion,
                vehicleSummary,
                pickup,
                routeLabel,
                formattedTime,
            )
        }
        return buildString {
            appendLine("Chuyến đi chung $APP_NAME")
            appendLine("Người đi cùng: $companion")
            appendLine("Phương tiện / Biển số: $vehicleSummary")
            appendLine("Điểm đón: $pickup")
            appendLine("Lộ trình: $routeLabel")
            append("Giờ đi: $formattedTime")
        }
    }
}
