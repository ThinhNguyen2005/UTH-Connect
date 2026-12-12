package com.giathinh.uthconnect.presentation.auth.ui.preview

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.giathinh.uthconnect.core.designsystem.theme.UthPreview
import com.giathinh.uthconnect.presentation.auth.contract.AuthScreenStep
import com.giathinh.uthconnect.presentation.auth.contract.AuthUiState
import com.giathinh.uthconnect.presentation.auth.ui.AuthScreen

@Preview(name = "Light Mode - Password (Hello Again)", showBackground = true)
@Composable
internal fun PreviewAuthLightPassword() {
    UthPreview(darkTheme = false) {
        AuthScreen(
            uiState = AuthUiState(
                isRestoring = false,
                googleSignInAvailable = true,
                screenStep = AuthScreenStep.Password,
            ),
            onAction = {},
        )
    }
}

@Preview(name = "Dark Mode - Password (Hello Again)", showBackground = true)
@Composable
internal fun PreviewAuthDarkPassword() {
    UthPreview(darkTheme = true) {
        AuthScreen(
            uiState = AuthUiState(
                isRestoring = false,
                googleSignInAvailable = true,
                screenStep = AuthScreenStep.Password,
            ),
            onAction = {},
        )
    }
}

@Preview(name = "Light Mode - Identifier Step", showBackground = true)
@Composable
internal fun PreviewAuthIdentifierStep() {
    UthPreview(darkTheme = false) {
        AuthScreen(
            uiState = AuthUiState(
                isRestoring = false,
                googleSignInAvailable = true,
                screenStep = AuthScreenStep.Identifier,
            ),
            onAction = {},
        )
    }
}
