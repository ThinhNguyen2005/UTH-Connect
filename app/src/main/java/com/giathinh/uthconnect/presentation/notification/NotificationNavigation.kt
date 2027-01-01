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
import com.giathinh.uthconnect.presentation.rideshare.RideMatchDestination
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
            notificationId = args.notificationId,
        )
    }
}

internal fun resolveNotificationDestination(type: String, id: String): Any? = when (type) {
    "ANNOUNCEMENT" -> AnnouncementDetailDestination(id)
    "EVENT" -> EventDetailDestination(id)
    "HOUSING" -> HousingDetailDestination(listingId = id)
    "INCIDENT" -> IncidentsDestination
    "RIDE_SHARE" -> RideMatchDestination(matchId = id)
    else -> null
}

private fun NavHostController.openNotificationSource(type: String, id: String) {
    resolveNotificationDestination(type, id)?.let(::navigate)
}
