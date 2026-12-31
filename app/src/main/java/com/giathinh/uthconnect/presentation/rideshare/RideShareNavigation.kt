package com.giathinh.uthconnect.presentation.rideshare

import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import kotlinx.serialization.Serializable

/** Màn con của tab Tiện ích; bottom bar tự ẩn theo destination hiện tại. */
@Serializable
data object RideShareDestination

@Serializable
data class CreateRidePostDestination(val role: String? = null)

@Serializable
data class RideMatchDestination(val matchId: String)

@Serializable
data object MyRideActivityDestination

/**
 * Graph điều hướng Đi chung xe; Wave 2b sẽ đăng ký các màn hình vào đây.
 */
@Suppress("UnusedParameter")
fun NavGraphBuilder.rideShareGraph(navController: NavHostController) = Unit
