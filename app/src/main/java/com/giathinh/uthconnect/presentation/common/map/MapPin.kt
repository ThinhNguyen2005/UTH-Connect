package com.giathinh.uthconnect.presentation.common.map

import androidx.compose.runtime.Immutable
import com.giathinh.uthconnect.domain.model.GeoPoint

enum class MapPinKind {
    DRIVER,
    PASSENGER,
    CAMPUS,
    ME,
}

@Immutable
data class MapPin(
    val id: String,
    val point: GeoPoint,
    val kind: MapPinKind,
    val selected: Boolean = false,
)
