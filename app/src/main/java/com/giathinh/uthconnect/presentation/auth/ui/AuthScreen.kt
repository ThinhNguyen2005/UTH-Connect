package com.giathinh.uthconnect.presentation.auth.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.theme.UthDimens
import com.giathinh.uthconnect.domain.validation.LoginFieldError
import com.giathinh.uthconnect.presentation.auth.contract.AuthAction
import com.giathinh.uthconnect.presentation.auth.contract.AuthFailure
import com.giathinh.uthconnect.presentation.auth.contract.AuthScreenStep
import com.giathinh.uthconnect.presentation.auth.contract.AuthUiState
import com.giathinh.uthconnect.presentation.auth.ui.components.AuthGoogleFooter
import com.giathinh.uthconnect.presentation.auth.ui.components.AuthTopBar
import com.giathinh.uthconnect.presentation.auth.ui.screens.FirstTimeSetupScreen
import com.giathinh.uthconnect.presentation.auth.ui.screens.IdentifierScreen
import com.giathinh.uthconnect.presentation.auth.ui.screens.ModernResetPasswordContent
import com.giathinh.uthconnect.presentation.auth.ui.screens.ModernVerifyEmailContent
import com.giathinh.uthconnect.presentation.auth.ui.screens.PasswordScreen
import com.giathinh.uthconnect.presentation.auth.ui.sheets.ForgotPasswordSheet

/** Renders the selected auth step and coordinates its shared presentation slots. */
@Composable
fun AuthScreen(
    uiState: AuthUiState,
    onAction: (AuthAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val enabled = !uiState.isSigningIn && !uiState.isSigningInWithGoogle && !uiState.isSwitchingAccount
    val largeText = LocalDensity.current.fontScale >= UthDimens.Layout.LargeTextScale
    val showGoogleFooter = uiState.screenStep == AuthScreenStep.Password && uiState.googleSignInAvailable
    val googleFooter: (@Composable () -> Unit)? = if (showGoogleFooter) {
        {
            AuthGoogleFooter(
                onClick = { onAction(AuthAction.RequestGoogleSignIn) },
                enabled = enabled && uiState.pendingStudentVerification == null,
                loading = uiState.isSigningInWithGoogle,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    } else {
        null
    }

    AuthScaffold(
        header = {
            AuthTopBar(
                selectedLanguage = uiState.selectedLanguage,
                onSelectLanguage = { onAction(AuthAction.SelectLanguage(it)) },
                modifier = Modifier.fillMaxWidth(),
            )
        },
        backdrop = {
            AuthWave(
                step = uiState.screenStep,
                paused = !enabled || uiState.forgotDialogOpen,
            )
        },
        modifier = modifier,
        footer = googleFooter,
    ) {
        AnimatedContent(
            targetState = uiState.screenStep,
            transitionSpec = {
                val direction = authDirection(initialState, targetState)
                if (direction == 0) {
                    fadeIn() togetherWith fadeOut()
                } else {
                    val slide = slideInVertically(tween(370, 60)) { direction * it / 18 }
                    (fadeIn(tween(250, 90)) + slide) togetherWith fadeOut(tween(130))
                }
            },
            modifier = Modifier.fillMaxWidth(),
            label = "auth_screen_step_transition",
        ) { step ->
            when (step) {
                AuthScreenStep.Password -> PasswordScreen(
                    uiState = uiState,
                    onAction = onAction,
                    enabled = enabled,
                    largeText = largeText,
                    modifier = Modifier.fillMaxWidth(),
                )

                AuthScreenStep.Identifier -> IdentifierScreen(
                    uiState = uiState,
                    onAction = onAction,
                    enabled = enabled,
                    modifier = Modifier.fillMaxWidth(),
                )

                AuthScreenStep.FirstTimeSetup -> FirstTimeSetupScreen(
                    uiState = uiState,
                    onAction = onAction,
                    enabled = enabled,
                    modifier = Modifier.fillMaxWidth(),
                )

                AuthScreenStep.ResetPassword -> ModernResetPasswordContent(
                    uiState = uiState,
                    onAction = onAction,
                    enabled = enabled,
                    modifier = Modifier.fillMaxWidth(),
                )

                AuthScreenStep.VerifyEmail -> ModernVerifyEmailContent(
                    uiState = uiState,
                    onAction = onAction,
                    enabled = enabled,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }

    if (uiState.forgotDialogOpen) {
        ForgotPasswordSheet(uiState = uiState, onAction = onAction)
    }
}

internal fun identifierErrorRes(error: LoginFieldError) = when (error) {
    LoginFieldError.Required -> R.string.auth_required
    LoginFieldError.InvalidIdentifier -> R.string.auth_invalid_identifier
}

internal fun failureRes(failure: AuthFailure) = when (failure) {
    AuthFailure.InvalidCredentials -> R.string.auth_invalid_credentials
    AuthFailure.Unexpected -> R.string.auth_unexpected
    AuthFailure.SessionRestore -> R.string.auth_restore_failed
    AuthFailure.GoogleUnavailable -> R.string.auth_google_unavailable
    AuthFailure.GoogleRejected -> R.string.auth_google_rejected
    AuthFailure.RateLimited -> R.string.auth_forgot_rate_limit
    AuthFailure.NetworkError -> R.string.auth_network_error
    AuthFailure.TokenExpired -> R.string.auth_reset_token_expired
    AuthFailure.VerificationRequired -> R.string.auth_verify_email
}
