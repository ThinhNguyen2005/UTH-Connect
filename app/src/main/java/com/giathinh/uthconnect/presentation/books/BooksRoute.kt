package com.giathinh.uthconnect.presentation.books

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
fun BooksRoute(
    onBack: () -> Unit,
    initialListingId: String? = null,
    modifier: Modifier = Modifier,
    viewModel: BooksViewModel = hiltViewModel(),
) {
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.onAction(BooksAction.Resumed) }
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    androidx.compose.runtime.LaunchedEffect(initialListingId, uiState.currentUserUid) {
        if (initialListingId != null && uiState.currentUserUid != null) {
            viewModel.onAction(BooksAction.OpenDeepLink(initialListingId))
        }
    }
    androidx.compose.runtime.key(uiState.currentUserUid) {
        BooksScreen(
            uiState,
            viewModel::onAction,
            onBack,
            modifier,
            initialListingId,
            onRefreshSuccessShown = viewModel::consumeRefreshSuccess,
        )
    }
}
