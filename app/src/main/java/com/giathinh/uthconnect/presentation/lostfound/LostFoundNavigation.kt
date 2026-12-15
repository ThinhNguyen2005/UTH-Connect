package com.giathinh.uthconnect.presentation.lostfound

import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import com.giathinh.uthconnect.presentation.lostfound.detail.LostFoundDetailRoute
import kotlinx.serialization.Serializable

/** Màn con của tab Tiện ích; bottom bar tự ẩn theo destination hiện tại. */
@Serializable
data object LostFoundDestination

@Serializable
data class LostFoundDetailDestination(val listingId: String)

fun NavGraphBuilder.lostFoundGraph(navController: NavHostController) {
    composable<LostFoundDestination> {
        LostFoundRoute(
            onNavigateBack = { navController.popBackStack() },
            onListingClick = { listingId ->
                navController.navigate(LostFoundDetailDestination(listingId = listingId))
            },
        )
    }

    composable<LostFoundDetailDestination> {
        LostFoundDetailRoute(
            onNavigateBack = { navController.popBackStack() },
        )
    }
}
