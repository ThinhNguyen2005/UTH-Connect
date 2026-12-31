package com.giathinh.uthconnect.presentation.rideshare.create

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.giathinh.uthconnect.core.designsystem.component.UthSnackbarHost
import com.giathinh.uthconnect.core.designsystem.theme.UthDimens
import com.giathinh.uthconnect.presentation.housing.PICKED_ADDRESS_KEY
import com.giathinh.uthconnect.presentation.housing.PICKED_LATITUDE_KEY
import com.giathinh.uthconnect.presentation.housing.PICKED_LONGITUDE_KEY
import com.giathinh.uthconnect.presentation.rideshare.map.messageRes

@Composable
fun CreateRidePostRoute(
    initialRole: String?,
    onNavigateBack: () -> Unit,
    onPickLocation: () -> Unit,
    onPosted: (postId: String) -> Unit,
    savedStateHandle: SavedStateHandle,
    modifier: Modifier = Modifier,
    viewModel: CreateRidePostViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(initialRole) {
        viewModel.onAction(CreateRidePostAction.ApplyInitialRole(initialRole))
    }

    val pickedLatitude by savedStateHandle.getStateFlow(PICKED_LATITUDE_KEY, 0.0).collectAsStateWithLifecycle()
    LaunchedEffect(pickedLatitude) {
        if (pickedLatitude != 0.0) {
            val longitude = savedStateHandle.get<Double>(PICKED_LONGITUDE_KEY) ?: 0.0
            val address = savedStateHandle.get<String>(PICKED_ADDRESS_KEY).orEmpty()
            viewModel.onAction(CreateRidePostAction.ChangeLocation(pickedLatitude, longitude, address))
            savedStateHandle[PICKED_LATITUDE_KEY] = 0.0
        }
    }

    LaunchedEffect(viewModel, context) {
        viewModel.events.collect { event ->
            when (event) {
                is CreateRidePostEvent.Posted -> onPosted(event.postId)

                is CreateRidePostEvent.SubmitFailed -> {
                    snackbarHostState.showSnackbar(context.getString(event.failure.messageRes()))
                }
            }
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        CreateRidePostScreen(
            uiState = uiState,
            onAction = viewModel::onAction,
            onNavigateBack = onNavigateBack,
            onPickLocation = onPickLocation,
            modifier = Modifier.fillMaxSize(),
        )
        UthSnackbarHost(
            hostState = snackbarHostState,
            extraBottomPadding = UthDimens.Size.ButtonHeight + UthDimens.Spacing.Xl,
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    }
}
