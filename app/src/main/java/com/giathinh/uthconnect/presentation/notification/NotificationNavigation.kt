@file:Suppress("MatchingDeclarationName")

package com.giathinh.uthconnect.presentation.notification

import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import com.giathinh.uthconnect.presentation.announcement.AnnouncementDetailDestination
import com.giathinh.uthconnect.presentation.eventdetail.EventDetailDestination
import com.giathinh.uthconnect.presentation.housing.HousingDetailDestination
import com.giathinh.uthconnect.presentation.incidents.IncidentsDestination
import kotlinx.serialization.Serializable

/**
 * Điểm đến type-safe của màn hình Thông Báo.
 */
@Serializable
data class NotificationDestination(
    val notificationId: String? = null,
)

/**
 * Graph điều hướng của module Thông Báo.
 */
fun NavGraphBuilder.notificationGraph(
    navController: NavHostController,
) {
    composable<NotificationDestination> { entry ->
        val args = entry.toRoute<NotificationDestination>()
        NotificationRoute(
            onBack = { navController.popBackStack() },
            onOpenSource = { type, id -> navController.openNotificationSource(type, id) },
            onOpenAnnouncement = { id -> navController.navigate(AnnouncementDetailDestination(id)) },
            notificationId = args.notificationId,
        )
    }
}

private fun NavHostController.openNotificationSource(type: String, id: String) {
    when (type) {
        "EVENT" -> navigate(EventDetailDestination(id))
        "HOUSING" -> navigate(HousingDetailDestination(listingId = id))
        "INCIDENT" -> navigate(IncidentsDestination)
    }
}
