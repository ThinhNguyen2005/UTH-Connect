package com.giathinh.uthconnect.presentation.rideshare.map

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.component.UthSnackbarHost
import com.giathinh.uthconnect.presentation.rideshare.RIDE_POSTED
import kotlinx.coroutines.delay

private const val SUGGESTION_INTERVAL_MS = 15_000L

@Composable
fun RideShareMapRoute(
    savedStateHandle: SavedStateHandle,
    onNavigateBack: () -> Unit,
    onCreatePost: (role: String?, filters: RideMapFilters) -> Unit,
    onOpenMyActivity: () -> Unit,
    onOpenMatch: (matchId: String, chat: Boolean) -> Unit,
    onNavigateToVerification: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: RideShareMapViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    val first = rememberSaveable { mutableStateOf(true) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle, viewModel) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            if (!first.value && savedStateHandle.get<Boolean>(RIDE_POSTED) != true) {
                viewModel.onAction(RideShareMapAction.Refresh)
            }
            first.value = false
            while (true) {
                delay(SUGGESTION_INTERVAL_MS)
                viewModel.checkSuggestions()
            }
        }
    }
    LaunchedEffect(savedStateHandle, viewModel) {
        savedStateHandle.getStateFlow(RIDE_POSTED, false).collect { posted ->
            if (posted) {
                savedStateHandle[RIDE_POSTED] = false
                viewModel.onAction(RideShareMapAction.Refresh)
            }
        }
    }

    LaunchedEffect(viewModel, context) {
        viewModel.events.collect { event ->
            when (event) {
                is RideShareMapEvent.NavigateToCreatePost -> onCreatePost(event.role, viewModel.uiState.value.filters)

                RideShareMapEvent.NavigateToMyActivity -> onOpenMyActivity()

                is RideShareMapEvent.NavigateToMatch -> onOpenMatch(event.matchId, event.chat)

                RideShareMapEvent.NavigateToVerification -> onNavigateToVerification()

                is RideShareMapEvent.RequestSent -> {
                    snackbarHostState.showSnackbar(context.getString(R.string.rideshare_detail_request_sent))
                }
            }
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        RideShareMapScreen(
            uiState = uiState,
            onAction = viewModel::onAction,
            onNavigateBack = onNavigateBack,
            modifier = Modifier.fillMaxSize(),
        )
        UthSnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    }
}
