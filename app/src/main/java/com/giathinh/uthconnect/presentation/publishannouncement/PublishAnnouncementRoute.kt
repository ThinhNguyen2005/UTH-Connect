package com.giathinh.uthconnect.presentation.publishannouncement

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
fun PublishAnnouncementRoute(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: PublishAnnouncementViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    PublishAnnouncementScreen(state, viewModel::onAction, onBack, modifier)
}
