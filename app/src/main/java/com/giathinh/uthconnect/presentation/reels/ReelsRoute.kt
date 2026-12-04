package com.giathinh.uthconnect.presentation.reels

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
fun ReelsRoute(
    modifier: Modifier = Modifier,
    viewModel: ReelsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    ReelsScreen(state = state, onAction = viewModel::onAction, modifier = modifier)
}
