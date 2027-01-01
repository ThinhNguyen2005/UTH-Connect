package com.giathinh.uthconnect.presentation.rideshare.mine

import androidx.compose.runtime.Immutable
import com.giathinh.uthconnect.domain.model.RideMatchSummary
import com.giathinh.uthconnect.domain.model.RidePostSummary
import com.giathinh.uthconnect.domain.model.RideShareFailure
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

enum class MyRideActivityTab {
    POSTS,
    MATCHES,
}

sealed interface MyRideActivityAction {
    data object Refresh : MyRideActivityAction
    data class SelectTab(val tab: MyRideActivityTab) : MyRideActivityAction
    data class RequestCancelPost(val postId: String) : MyRideActivityAction
    data object DismissCancelPostDialog : MyRideActivityAction
    data object ConfirmCancelPost : MyRideActivityAction
}

@Immutable
data class MyRideActivityUiState(
    val selectedTab: MyRideActivityTab = MyRideActivityTab.POSTS,
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val failure: RideShareFailure? = null,
    val posts: ImmutableList<RidePostSummary> = persistentListOf(),
    val matches: ImmutableList<RideMatchSummary> = persistentListOf(),
    val pendingCancelPostId: String? = null,
    val isCancellingPost: Boolean = false,
) {
    val isCurrentTabEmpty: Boolean
        get() = when (selectedTab) {
            MyRideActivityTab.POSTS -> posts.isEmpty()
            MyRideActivityTab.MATCHES -> matches.isEmpty()
        }
}
