package com.giathinh.uthconnect.presentation.rideshare.map

import com.giathinh.uthconnect.domain.model.RideRole

sealed interface RideShareMapAction {
    data object Refresh : RideShareMapAction
    data object Retry : RideShareMapAction
    data class SelectPin(val postId: String) : RideShareMapAction
    data object DismissDetail : RideShareMapAction
    data object ToggleList : RideShareMapAction
    data object OpenFilterSheet : RideShareMapAction
    data object DismissFilterSheet : RideShareMapAction
    data class ApplyFilters(val filters: RideMapFilters) : RideShareMapAction
    data object ResetFilters : RideShareMapAction
    data object RecenterMap : RideShareMapAction
    data class OpenCreatePost(val role: RideRole? = null) : RideShareMapAction
    data object OpenMyActivity : RideShareMapAction
    data class OpenChat(val matchId: String) : RideShareMapAction
    data class OpenMatch(val matchId: String) : RideShareMapAction
    data class ChangeRequestSeats(val seats: Int) : RideShareMapAction
    data object DismissSuggestion : RideShareMapAction
    data object RequestMatch : RideShareMapAction
    data object ConfirmVerification : RideShareMapAction
    data object DismissUnverifiedDialog : RideShareMapAction
}

sealed interface RideShareMapEvent {
    data class NavigateToCreatePost(val role: String?) : RideShareMapEvent
    data object NavigateToMyActivity : RideShareMapEvent
    data class NavigateToMatch(val matchId: String, val chat: Boolean = false) : RideShareMapEvent
    data object NavigateToVerification : RideShareMapEvent
    data class RequestSent(val matchId: String) : RideShareMapEvent
}
