package com.giathinh.uthconnect.presentation.eventdetail

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
fun EventDetailRoute(
    onBack: () -> Unit,
    onFindRide: (String, Long) -> Unit,
    viewModel: EventDetailViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    EventDetailScreen(
        state = state,
        onBack = onBack,
        onFindRide = onFindRide,
        onRetry = viewModel::reload,
        onRegister = viewModel::register,
        onCancelRegistration = viewModel::cancelRegistration,
    )
}
