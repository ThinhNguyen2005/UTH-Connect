package com.giathinh.uthconnect.presentation.auth

import android.animation.ValueAnimator
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.util.Consumer
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.giathinh.uthconnect.BuildConfig
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.background.BackgroundEffect
import com.giathinh.uthconnect.core.designsystem.background.FallingBackground
import com.giathinh.uthconnect.core.designsystem.background.rememberBackgroundPreference
import com.giathinh.uthconnect.core.designsystem.component.UthStartupBrandMark
import com.giathinh.uthconnect.core.designsystem.component.uthScreenTransitionSpec
import com.giathinh.uthconnect.data.repository.GoogleIdTokenResult
import com.giathinh.uthconnect.data.repository.GoogleIdTokenSource
import com.giathinh.uthconnect.domain.analytics.AnalyticsScreen
import com.giathinh.uthconnect.presentation.auth.contract.AuthAction
import com.giathinh.uthconnect.presentation.auth.contract.AuthEvent
import com.giathinh.uthconnect.presentation.auth.contract.AuthScreenStep
import com.giathinh.uthconnect.presentation.auth.contract.AuthUiState
import com.giathinh.uthconnect.presentation.auth.integration.rememberGoogleIdTokenSource
import com.giathinh.uthconnect.presentation.auth.ui.AuthScreen
import com.giathinh.uthconnect.presentation.auth.ui.AuthWave
import com.giathinh.uthconnect.presentation.auth.ui.authDotMatrix
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Gate: validates student session before displaying signed-in content. */
@Composable
fun AuthRoute(
    signedInContent: @Composable () -> Unit,
    onScreen: (AnalyticsScreen) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: AuthViewModel = hiltViewModel(),
    backgroundPaused: Boolean = false,
    onRestoringChanged: (Boolean) -> Unit = {},
    showRestoringIndicator: Boolean = true,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val visibleScreen = state.visibleAnalyticsScreen()
    LaunchedEffect(visibleScreen) {
        visibleScreen?.let(onScreen)
    }
    LaunchedEffect(state.isRestoring) {
        onRestoringChanged(state.isRestoring)
    }
    val context = LocalContext.current
    val scopes = rememberCoroutineScope()
    val googleIdTokens = rememberGoogleIdTokenSource()
    val snackbars = remember { SnackbarHostState() }
    val activity = findAuthActivity(context)

    LaunchedEffect(activity, viewModel) {
        val uri = activity?.intent?.data
        if (uri != null) {
            viewModel.onAction(AuthAction.HandleDeepLink(uri.toString()))
            activity.intent?.data = null
        }
    }

    DisposableEffect(activity, viewModel) {
        val component = activity as? ComponentActivity
        val listener = Consumer<Intent> { intent ->
            intent.data?.let { uri ->
                viewModel.onAction(AuthAction.HandleDeepLink(uri.toString()))
                intent.data = null
            }
        }
        component?.addOnNewIntentListener(listener)
        onDispose { component?.removeOnNewIntentListener(listener) }
    }

    LaunchedEffect(viewModel, context) {
        viewModel.events.collect { event ->
            when (event) {
                AuthEvent.InvalidCredentials ->
                    snackbars.showSnackbar(context.getString(R.string.auth_invalid_credentials))

                is AuthEvent.GeneralMessage -> snackbars.showSnackbar(context.getString(event.message.labelRes))

                // Locale áp ở MainActivity.attachBaseContext → phải dựng lại activity,
                // không có thông điệp snackbar cho event này.
                AuthEvent.LanguageChanged -> findAuthActivity(context)?.recreate()
            }
        }
    }

    val effect = rememberBackgroundPreference().effect
    Box(
        modifier.fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .then(
                if (effect != BackgroundEffect.WAVES) {
                    Modifier
                } else {
                    Modifier.authDotMatrix(responsive = state.student == null && !state.isRestoring)
                },
            ),
    ) {
        if (state.isRestoring) {
            if (showRestoringIndicator) {
                UthStartupBrandMark(modifier = Modifier.align(Alignment.Center))
            }
            return@Box
        }
        val paused = state.isSigningIn || state.isSigningInWithGoogle ||
            state.isSwitchingAccount || state.forgotDialogOpen
        if (effect != BackgroundEffect.WAVES) {
            FallingBackground(effect, paused = paused || backgroundPaused)
        } else {
            AuthWave(step = state.screenStep, signedIn = state.student != null, paused = paused)
        }
        val animationsEnabled = ValueAnimator.areAnimatorsEnabled()
        AnimatedContent(
            targetState = state.student != null,
            transitionSpec = { uthScreenTransitionSpec(animationsEnabled) },
            modifier = Modifier.fillMaxSize(),
            label = "auth_to_signed_in_transition",
        ) { isSignedIn ->
            if (isSignedIn) {
                signedInContent()
            } else {
                Box(modifier = Modifier.fillMaxSize()) {
                    AuthScreen(
                        uiState = state,
                        onAction = { action ->
                            when (action) {
                                AuthAction.RequestGoogleSignIn -> if (state.canStartGoogleSignIn()) {
                                    launchGoogleSignIn(
                                        activity = findAuthActivity(context),
                                        source = googleIdTokens,
                                        scopes = scopes,
                                        viewModel = viewModel,
                                    )
                                }

                                else -> viewModel.onAction(action)
                            }
                        },
                        modifier = Modifier.fillMaxSize(),
                    )
                    SnackbarHost(
                        hostState = snackbars,
                        modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().imePadding(),
                    )
                }
            }
        }
    }
}

internal fun AuthUiState.visibleAnalyticsScreen(): AnalyticsScreen? = when {
    isRestoring -> AnalyticsScreen.AUTH_RESTORING

    student != null -> null

    pendingStudentVerification != null -> AnalyticsScreen.AUTH_PENDING_VERIFICATION

    else -> when (screenStep) {
        AuthScreenStep.Identifier -> AnalyticsScreen.AUTH_IDENTIFIER
        AuthScreenStep.Password -> AnalyticsScreen.AUTH_PASSWORD
        AuthScreenStep.FirstTimeSetup -> AnalyticsScreen.AUTH_FIRST_TIME_SETUP
        AuthScreenStep.ResetPassword -> AnalyticsScreen.AUTH_RESET_PASSWORD
        AuthScreenStep.VerifyEmail -> AnalyticsScreen.AUTH_VERIFY_EMAIL
    }
}

/**
 * Google's account picker is platform UI, so Credential Manager runs here and reports back as
 * actions — the ViewModel only ever sees a token, a cancellation, or an unavailable device.
 */
private fun launchGoogleSignIn(
    activity: Activity?,
    source: GoogleIdTokenSource,
    scopes: CoroutineScope,
    viewModel: AuthViewModel,
) {
    // Marks the button busy first: every early return below has to clear it again.
    viewModel.onAction(AuthAction.RequestGoogleSignIn)
    if (activity == null) {
        viewModel.onAction(AuthAction.GoogleSignInUnavailable)
        return
    }
    scopes.launch {
        val result = runCatching {
            source.request(activity, BuildConfig.GOOGLE_WEB_CLIENT_ID)
        }.getOrElse { error ->
            if (error is kotlinx.coroutines.CancellationException) {
                viewModel.onAction(AuthAction.GoogleSignInCancelled)
                throw error
            }
            GoogleIdTokenResult.Unavailable
        }
        when (result) {
            is GoogleIdTokenResult.Granted -> viewModel.onAction(
                AuthAction.GoogleIdTokenReceived(result.idToken, result.rawNonce),
            )

            GoogleIdTokenResult.Cancelled -> viewModel.onAction(AuthAction.GoogleSignInCancelled)

            GoogleIdTokenResult.Unavailable -> viewModel.onAction(AuthAction.GoogleSignInUnavailable)
        }
    }
}

private fun findAuthActivity(context: Context): Activity? {
    var current = context
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return null
}
