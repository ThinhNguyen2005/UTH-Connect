@file:Suppress("MatchingDeclarationName")

package com.giathinh.uthconnect.presentation.eventdetail

import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import com.giathinh.uthconnect.presentation.rideshare.RideShareDestination
import kotlinx.serialization.Serializable

/** Điểm đến bài viết chi tiết sự kiện; dùng chung cho tab Sự kiện, Trang chủ và thông báo. */
@Serializable
data class EventDetailDestination(val eventId: String)

fun NavGraphBuilder.eventDetailGraph(navController: NavHostController) {
    composable<EventDetailDestination> {
        EventDetailRoute(
            onBack = { navController.popBackStack() },
            onFindRide = { campus, start -> navController.navigate(RideShareDestination(campus, start)) },
        )
    }
}
