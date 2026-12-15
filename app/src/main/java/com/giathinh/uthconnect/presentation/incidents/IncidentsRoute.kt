package com.giathinh.uthconnect.presentation.incidents

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.giathinh.uthconnect.core.designsystem.component.UthHapticEvent
import com.giathinh.uthconnect.core.designsystem.component.rememberUthHapticPerformer
import com.giathinh.uthconnect.core.util.ImageCompressor
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch

@Composable
fun IncidentsRoute(
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: IncidentsViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    IncidentsFeedbackEffect(
        feedbackEvent = uiState.feedbackEvent,
        snackbarHostState = snackbarHostState,
        onConsume = { eventId -> viewModel.onAction(IncidentsAction.ConsumeFeedback(eventId)) },
    )

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(MAX_INCIDENT_IMAGES),
    ) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        val remaining = (MAX_INCIDENT_IMAGES - uiState.form.activeImageSlots).coerceAtLeast(0)
        if (remaining == 0) return@rememberLauncherForActivityResult
        viewModel.onAction(IncidentsAction.ImagePreparationChanged(true))
        scope.launch {
            try {
                uris.take(remaining).forEach { uri ->
                    when (val compressed = ImageCompressor.compress(context.contentResolver, uri)) {
                        is ImageCompressor.Result.Success ->
                            viewModel.onAction(IncidentsAction.UploadCompressedImage(compressed.bytes))

                        is ImageCompressor.Result.Failure ->
                            viewModel.onAction(IncidentsAction.ImageCompressionFailed())
                    }
                }
            } finally {
                viewModel.onAction(IncidentsAction.ImagePreparationChanged(false))
            }
        }
    }

    IncidentsScreen(
        uiState = uiState,
        onAction = viewModel::onAction,
        onPickPhotos = {
            photoPicker.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
            )
        },
        onNavigateBack = onNavigateBack,
        snackbarHostState = snackbarHostState,
        modifier = modifier,
    )
}

@Composable
internal fun IncidentsFeedbackEffect(
    feedbackEvent: IncidentFeedbackEvent?,
    snackbarHostState: SnackbarHostState,
    onConsume: (Long) -> Unit,
) {
    val context = LocalContext.current
    val hapticPerformer = rememberUthHapticPerformer()
    val currentFeedback by rememberUpdatedState(feedbackEvent)
    val currentOnConsume by rememberUpdatedState(onConsume)

    LaunchedEffect(snackbarHostState) {
        snapshotFlow { currentFeedback }
            .filterNotNull()
            .distinctUntilChangedBy { it.id }
            .collectLatest { event ->
                val messageRes = event.errorCode?.messageRes() ?: event.kind?.messageRes()
                hapticPerformer.perform(
                    if (event.isError) UthHapticEvent.ERROR else UthHapticEvent.SUCCESS,
                )
                currentOnConsume(event.id)
                if (messageRes != null) {
                    snackbarHostState.currentSnackbarData?.dismiss()
                    snackbarHostState.showSnackbar(context.getString(messageRes))
                }
            }
    }
}
