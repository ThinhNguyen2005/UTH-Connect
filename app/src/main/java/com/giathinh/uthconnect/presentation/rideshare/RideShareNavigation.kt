package com.giathinh.uthconnect.presentation.rideshare

import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import com.giathinh.uthconnect.presentation.housing.HousingLocationPickerDestination
import com.giathinh.uthconnect.presentation.rideshare.create.CreateRidePostRoute
import com.giathinh.uthconnect.presentation.rideshare.map.RideShareMapRoute
import com.giathinh.uthconnect.presentation.rideshare.match.RideMatchRoute
import com.giathinh.uthconnect.presentation.rideshare.mine.MyRideActivityRoute
import com.giathinh.uthconnect.presentation.rideshare.tracking.RideTrackingRoute
import kotlinx.serialization.Serializable

internal const val RIDE_POSTED = "ride_posted"

/** Màn con của tab Tiện ích; bottom bar tự ẩn theo destination hiện tại. */
@Serializable
data class RideShareDestination(val campus: String? = null, val eventStart: Long = 0L)

@Serializable
data class CreateRidePostDestination(
    val role: String? = null,
    val campus: String? = null,
    val eventStart: Long = 0L,
    val direction: String? = null,
)

@Serializable
data class RideMatchDestination(val matchId: String, val chat: Boolean = false)

@Serializable
data class RideTrackingDestination(val matchId: String)

@Serializable
data object MyRideActivityDestination

/**
 * Graph điều hướng Đi chung xe: bản đồ, tạo chuyến, chi tiết ghép/chat và chuyến của tôi.
 */
fun NavGraphBuilder.rideShareGraph(
    navController: NavHostController,
    onNavigateToVerification: () -> Unit,
) {
    composable<RideShareDestination> { entry ->
        RideShareMapRoute(
            savedStateHandle = entry.savedStateHandle,
            onNavigateBack = { navController.popBackStack() },
            onCreatePost = { role, filters ->
                navController.navigate(
                    CreateRidePostDestination(
                        role,
                        filters.campus.name,
                        filters.eventStart ?: 0L,
                        filters.direction.name,
                    ),
                )
            },
            onOpenMyActivity = { navController.navigate(MyRideActivityDestination) },
            onOpenMatch = { id, chat -> navController.navigate(RideMatchDestination(id, chat)) },
            onNavigateToVerification = onNavigateToVerification,
        )
    }

    composable<CreateRidePostDestination> { entry ->
        val args = entry.toRoute<CreateRidePostDestination>()
        CreateRidePostRoute(
            initialRole = args.role,
            onNavigateBack = { navController.popBackStack() },
            onPickLocation = { navController.navigate(HousingLocationPickerDestination) },
            onPosted = {
                navController.previousBackStackEntry?.savedStateHandle?.set(RIDE_POSTED, true)
                navController.popBackStack()
            },
            savedStateHandle = entry.savedStateHandle,
        )
    }

    rideTrackingRoutes(navController)

    composable<MyRideActivityDestination> {
        MyRideActivityRoute(
            onNavigateBack = { navController.popBackStack() },
            onOpenMatch = { matchId -> navController.navigate(RideMatchDestination(matchId = matchId)) },
            onExploreMap = {
                val popped = navController.popBackStack<RideShareDestination>(inclusive = false)
                if (!popped) {
                    navController.navigate(RideShareDestination())
                }
            },
        )
    }
}

private fun NavGraphBuilder.rideTrackingRoutes(navController: NavHostController) {
    composable<RideTrackingDestination> {
        RideTrackingRoute(
            back = { navController.popBackStack() },
            openMatch = { id ->
                navController.popBackStack()
                navController.navigate(RideMatchDestination(id)) { launchSingleTop = true }
            },
        )
    }

    composable<RideMatchDestination> { entry ->
        RideMatchRoute(
            onInvitationAccepted = { id ->
                navController.popBackStack()
                navController.navigate(RideMatchDestination(id))
            },
            onTrack = {
                navController.navigate(RideTrackingDestination(entry.toRoute<RideMatchDestination>().matchId))
            },
            onNavigateBack = { navController.popBackStack() },
        )
    }
}
