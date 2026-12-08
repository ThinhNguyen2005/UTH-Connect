package com.giathinh.uthconnect.presentation.reels

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
fun ReelsRoute(
    modifier: Modifier = Modifier,
    isTabActive: Boolean = true,
    isHostResumed: Boolean? = null,
    viewModel: ReelsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    ReelsScreen(
        state = state,
        onAction = viewModel::onAction,
        isTabActive = isTabActive,
        isHostResumed = isHostResumed,
        nativePool = viewModel.nativePlayerPool,
        onPeekStream = viewModel::peekStream,
        onResolveStream = viewModel::resolveStream,
        onPrefetchStreams = viewModel::prefetchStreams,
        modifier = modifier,
    )
}
