package com.giathinh.uthconnect.presentation.schedule

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
fun ScheduleRoute(
    onOpenEventDetail: (String) -> Unit,
    onBack: (() -> Unit)? = null,
    viewModel: ScheduleViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    ScheduleScreen(
        uiState = state,
        onAction = viewModel::onAction,
        onOpenEventDetail = onOpenEventDetail,
        onBack = onBack,
    )
}
