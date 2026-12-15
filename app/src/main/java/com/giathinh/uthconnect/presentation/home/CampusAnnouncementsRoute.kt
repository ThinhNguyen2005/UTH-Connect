package com.giathinh.uthconnect.presentation.home

import android.os.Bundle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.giathinh.uthconnect.presentation.announcement.ANNOUNCEMENT_PIN_ID
import com.giathinh.uthconnect.presentation.announcement.ANNOUNCEMENT_PIN_RESULT
import com.giathinh.uthconnect.presentation.announcement.ANNOUNCEMENT_PIN_VALUE

@Composable
internal fun CampusAnnouncementsRoute(
    onOpen: (String) -> Unit,
    onBack: () -> Unit,
    results: SavedStateHandle,
    viewModel: CampusAnnouncementsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val pinResult by results.getStateFlow<Bundle?>(ANNOUNCEMENT_PIN_RESULT, null).collectAsStateWithLifecycle()
    LaunchedEffect(pinResult) {
        val result = pinResult ?: return@LaunchedEffect
        result.getString(ANNOUNCEMENT_PIN_ID)?.let { id ->
            viewModel.updatePin(id, result.getBoolean(ANNOUNCEMENT_PIN_VALUE))
        }
        results.set<Bundle?>(ANNOUNCEMENT_PIN_RESULT, null)
    }
    CampusAnnouncementsScreen(
        state = state,
        onQueryChange = viewModel::updateQuery,
        onRetry = viewModel::retry,
        onLoadMore = viewModel::loadMore,
        onOpen = onOpen,
        onBack = onBack,
    )
}
