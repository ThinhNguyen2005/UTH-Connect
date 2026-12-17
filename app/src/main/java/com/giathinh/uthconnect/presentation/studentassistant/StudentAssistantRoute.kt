package com.giathinh.uthconnect.presentation.studentassistant

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.giathinh.uthconnect.domain.model.StudentAssistantTopic

@Composable
fun StudentAssistantRoute(
    onBack: () -> Unit,
    onOpenItem: (StudentAssistantTopic, String) -> Unit,
    modifier: Modifier = Modifier,
    aiEnabled: Boolean = true,
    viewModel: StudentAssistantViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val uriHandler = LocalUriHandler.current
    LaunchedEffect(aiEnabled) {
        viewModel.onAction(StudentAssistantAction.RemoteAiEnabledChanged(aiEnabled))
    }
    StudentAssistantScreen(
        state = state,
        onAction = viewModel::onAction,
        onBack = onBack,
        onOpenItem = onOpenItem,
        modifier = modifier,
        onOpenSource = { url -> runCatching { uriHandler.openUri(url) } },
    )
}
