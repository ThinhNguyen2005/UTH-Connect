package com.giathinh.uthconnect.presentation.home

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
internal fun CampusAnnouncementsRoute(
    onOpen: (String) -> Unit,
    onBack: () -> Unit,
    viewModel: CampusAnnouncementsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    CampusAnnouncementsScreen(
        state = state,
        onQueryChange = viewModel::updateQuery,
        onRetry = viewModel::retry,
        onLoadMore = viewModel::loadMore,
        onOpen = onOpen,
        onBack = onBack,
    )
}
