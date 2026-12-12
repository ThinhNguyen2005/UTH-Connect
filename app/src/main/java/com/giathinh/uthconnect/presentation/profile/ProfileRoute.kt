package com.giathinh.uthconnect.presentation.profile

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.theme.LocalUthBottomBarPadding
import kotlinx.coroutines.flow.collect

@Composable
fun ProfileRoute(
    modifier: Modifier = Modifier,
    onOpenTickets: () -> Unit = {},
    viewModel: ProfileViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbars = remember { SnackbarHostState() }
    LaunchedEffect(viewModel, context) {
        viewModel.events.collect { event ->
            val resId = when (event) {
                ProfileEvent.LogoutFailed -> R.string.auth_logout_failed
                ProfileEvent.PasswordChanged -> R.string.auth_password_changed
                ProfileEvent.ContactSaved -> R.string.auth_contact_saved
            }
            snackbars.showSnackbar(context.getString(resId))
        }
    }
    BackHandler(enabled = uiState.page != ProfilePage.Overview || uiState.confirmLogout) {
        if (uiState.confirmLogout) {
            viewModel.onAction(ProfileAction.CancelLogout)
        } else {
            viewModel.onAction(ProfileAction.Back)
        }
    }
    Box(modifier.fillMaxSize()) {
        ProfileScreen(
            uiState = uiState,
            onAction = viewModel::onAction,
            modifier = Modifier.fillMaxSize(),
            onOpenTickets = onOpenTickets,
        )
        SnackbarHost(
            hostState = snackbars,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = LocalUthBottomBarPadding.current),
        )
    }
}
