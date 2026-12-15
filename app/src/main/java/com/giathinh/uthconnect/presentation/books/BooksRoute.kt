package com.giathinh.uthconnect.presentation.books

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
fun BooksRoute(
    onBack: () -> Unit,
    initialListingId: String? = null,
    modifier: Modifier = Modifier,
    viewModel: BooksViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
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
