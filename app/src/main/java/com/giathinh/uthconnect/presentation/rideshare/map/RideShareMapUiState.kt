package com.giathinh.uthconnect.presentation.rideshare.map

import androidx.compose.runtime.Immutable
import com.giathinh.uthconnect.domain.model.GeoPoint
import com.giathinh.uthconnect.domain.model.RideCandidate
import com.giathinh.uthconnect.domain.model.RideDirection
import com.giathinh.uthconnect.domain.model.RideMatchStatus
import com.giathinh.uthconnect.domain.model.RideMatchSummary
import com.giathinh.uthconnect.domain.model.RidePostSummary
import com.giathinh.uthconnect.domain.model.RideRole
import com.giathinh.uthconnect.domain.model.RideShareFailure
import com.giathinh.uthconnect.domain.model.UthCampus
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableSet
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentSetOf

enum class RideShareMapMode {
    BROWSE,
    MATCHING,
}

@Immutable
sealed interface RideShareMapLoadState {
    data object Loading : RideShareMapLoadState
    data object Content : RideShareMapLoadState
    data class Error(val failure: RideShareFailure) : RideShareMapLoadState
}

@Immutable
data class RideMapFilters(
    val direction: RideDirection = RideDirection.TO_CAMPUS,
    val campus: UthCampus = UthCampus.CS1_QUANG_TRUNG,
    val role: RideRole? = null,
    val eventStart: Long? = null,
)

@Immutable
data class RideShareMapUiState(
    val loadState: RideShareMapLoadState = RideShareMapLoadState.Loading,
    val mode: RideShareMapMode = RideShareMapMode.BROWSE,
    val isVerified: Boolean = false,
    val studentRoleRequired: Boolean = false,
    val filters: RideMapFilters = RideMapFilters(),
    val myOpenPost: RidePostSummary? = null,
    val ownPostIds: ImmutableSet<String> = persistentSetOf(),
    val candidates: ImmutableList<RideCandidate> = persistentListOf(),
    val activeMatch: RideMatchSummary? = null,
    val activeMatchCount: Int = 0,
    val isListExpanded: Boolean = true,
    val isFilterSheetOpen: Boolean = false,
    val selectedPostId: String? = null,
    val routePoints: ImmutableList<GeoPoint> = persistentListOf(),
    val requestSeats: Int = 1,
    val matches: ImmutableList<RideMatchSummary> = persistentListOf(),
    val suggestion: RideCandidate? = null,
    val isSendingRequest: Boolean = false,
    val requestError: RideShareFailure? = null,
    val showUnverifiedDialog: Boolean = false,
    val mapCenter: GeoPoint = campusGeoPoint(UthCampus.CS1_QUANG_TRUNG),
    val recenterNonce: Int = 0,
) {
    val connected: Boolean
        get() = activeMatch?.status == RideMatchStatus.CONFIRMED
    val myRole: RideRole
        get() = myOpenPost?.role ?: if (filters.role == RideRole.PASSENGER) RideRole.DRIVER else RideRole.PASSENGER
    val selectedCandidate: RideCandidate?
        get() = selectedPostId?.let { id -> candidates.firstOrNull { it.post.id == id } }

    val isSelectedOwnPost: Boolean
        get() = selectedPostId != null && selectedPostId in ownPostIds

    val isEmpty: Boolean
        get() = loadState is RideShareMapLoadState.Content && candidates.isEmpty()

    /**
     * `find_ride_candidates` omits direction/campuses, so display route metadata from `myOpenPost`
     * when matching and from `filters` when browsing rather than from `candidate.post`.
     */
    val displayDirection: RideDirection
        get() = myOpenPost?.direction ?: filters.direction

    val displayOriginCampus: UthCampus?
        get() = if (myOpenPost != null) {
            myOpenPost.originCampus
        } else {
            filters.campus.takeIf { filters.direction == RideDirection.FROM_CAMPUS }
        }

    val displayDestinationCampus: UthCampus?
        get() = if (myOpenPost != null) {
            myOpenPost.destinationCampus
        } else {
            filters.campus.takeIf { filters.direction == RideDirection.TO_CAMPUS }
        }
}
