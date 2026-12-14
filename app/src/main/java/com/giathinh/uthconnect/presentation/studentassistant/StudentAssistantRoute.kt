package com.giathinh.uthconnect.presentation.studentassistant

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.giathinh.uthconnect.domain.model.StudentAssistantTopic

@Composable
fun StudentAssistantRoute(
    onBack: () -> Unit,
    onOpenItem: (StudentAssistantTopic, String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: StudentAssistantViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    StudentAssistantScreen(
        state = state,
        onAction = viewModel::onAction,
        onBack = onBack,
        onOpenItem = onOpenItem,
        modifier = modifier,
    )
}
