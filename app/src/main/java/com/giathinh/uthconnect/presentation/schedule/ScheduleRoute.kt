package com.giathinh.uthconnect.presentation.schedule

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
fun ScheduleRoute(
    unreadNotificationCount: Int = 0,
    onOpenNotifications: () -> Unit = {},
    viewModel: ScheduleViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    ScheduleScreen(
        uiState = state,
        onAction = viewModel::onAction,
        unreadNotificationCount = unreadNotificationCount,
        onOpenNotifications = onOpenNotifications,
    )
}
