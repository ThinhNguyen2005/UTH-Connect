package com.giathinh.uthconnect.presentation.rideshare.match

import androidx.compose.runtime.Immutable
import com.giathinh.uthconnect.domain.model.GeoPoint
import com.giathinh.uthconnect.domain.model.RideMatchDetails
import com.giathinh.uthconnect.domain.model.RideMatchStatus
import com.giathinh.uthconnect.domain.model.RideMatchSummary
import com.giathinh.uthconnect.domain.model.RideMessage
import com.giathinh.uthconnect.domain.model.RideShareFailure
import com.giathinh.uthconnect.domain.model.ZaloLink
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

@Immutable
data class RideMatchUiState(
    val isLoading: Boolean = true,
    val notFound: Boolean = false,
    val loadFailure: RideShareFailure? = null,
    val match: RideMatchSummary? = null,
    val currentUserId: String? = null,
    val revealedDetails: RideMatchDetails? = null,
    val routeGeometry: ImmutableList<GeoPoint> = persistentListOf(),
    val isLoadingDetails: Boolean = false,
    val detailsFailure: RideShareFailure? = null,
    val messages: ImmutableList<RideMessage> = persistentListOf(),
    val draftMessage: String = "",
    val isSendingMessage: Boolean = false,
    val isChatClosed: Boolean = false,
    val isSubmittingAction: Boolean = false,
    val showCancelDialog: Boolean = false,
    val showReportDialog: Boolean = false,
    val showBlockDialog: Boolean = false,
    val showReconnectedNotice: Boolean = false,
) {
    val validZaloUrl: String?
        get() = revealedDetails?.zaloUrl?.takeIf { it.isNotBlank() && ZaloLink.isValid(it) }

    val canShareTrip: Boolean
        get() = match?.status == RideMatchStatus.CONFIRMED || match?.status == RideMatchStatus.COMPLETED

    val showRevealedDetails: Boolean
        get() = match?.status == RideMatchStatus.CONFIRMED || match?.status == RideMatchStatus.COMPLETED
}
