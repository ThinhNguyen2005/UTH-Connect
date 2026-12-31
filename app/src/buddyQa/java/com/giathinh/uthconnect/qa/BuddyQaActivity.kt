package com.giathinh.uthconnect.qa

import android.os.Bundle
import android.view.WindowInsets
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.lifecycleScope
import com.giathinh.uthconnect.BuildConfig
import com.giathinh.uthconnect.core.designsystem.theme.UTHConnectTheme
import com.giathinh.uthconnect.domain.repository.SessionRepository
import com.giathinh.uthconnect.domain.usecase.SignInResult
import com.giathinh.uthconnect.domain.usecase.SignInUseCase
import com.giathinh.uthconnect.presentation.studentassistant.StudentAssistantRoute
import com.giathinh.uthconnect.presentation.studentassistant.StudentAssistantViewModel
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Focused route acceptance: actual app Auth, DI, repository, ViewModel and screen. */
@AndroidEntryPoint
class BuddyQaActivity : ComponentActivity() {
    @Inject
    lateinit var signIn: SignInUseCase

    @Inject
    lateinit var sessions: SessionRepository

    var lastOpenedSource: String? = null
        private set

    private var loginState by mutableStateOf(LoginState.Pending)
    private val buddyViewModel by viewModels<StudentAssistantViewModel>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        check(BuildConfig.DEBUG && BuildConfig.APPLICATION_ID.endsWith(".buddyqa"))
        check(BuildConfig.SUPABASE_URL.matches(Regex("https://10\\.0\\.2\\.2:[0-9]{4,5}")))
        setContent {
            UTHConnectTheme {
                when (loginState) {
                    LoginState.Pending -> Text("Isolated QA login pending", Modifier.testTag("buddy_qa_login_pending"))

                    LoginState.Failed -> Text("Isolated QA login failed", Modifier.testTag("buddy_qa_login_failed"))

                    LoginState.Success -> CompositionLocalProvider(
                        LocalUriHandler provides object : UriHandler {
                            override fun openUri(uri: String) {
                                // Capture real UI navigation without contacting the public site.
                                lastOpenedSource = uri
                            }
                        },
                    ) {
                        StudentAssistantRoute(onBack = {}, onOpenItem = { _, _ -> }, viewModel = buddyViewModel)
                    }
                }
            }
        }
    }

    fun authenticateForQa(identifier: String, password: String) {
        check(loginState == LoginState.Pending)
        lifecycleScope.launch {
            val result = signIn(identifier, password, remember = false)
            loginState = if (result is SignInResult.Success) LoginState.Success else LoginState.Failed
        }
    }

    fun hasActiveQaSession(email: String): Boolean {
        val session = sessions.session.value
        return loginState == LoginState.Success && !session.isRestoring && session.profile?.email == email
    }

    // No question/answer text, ID, account, provider payload, or token in diagnostics.
    fun categoricalBuddyState(): String {
        val state = buddyViewModel.uiState.value
        val response = state.response
        val opaque = response?.context
        val expiry = opaque?.split('.', limit = 3)?.getOrNull(1)?.toLongOrNull()
        val localNow = System.currentTimeMillis()
        val expiryCategory = when {
            opaque == null -> "missing"
            expiry == null -> "invalid"
            expiry <= localNow -> "behind_device"
            expiry > localNow + 300_000L -> "ahead_of_device_window"
            else -> "inside_device_window"
        }
        val imeVisible = window.decorView.rootWindowInsets?.isVisible(WindowInsets.Type.ime())
        return "submitting=${state.isSubmitting}, submitted=${state.submittedQuestion != null}, " +
            "failure=${state.failure?.name ?: "none"}, status=${response?.status?.name ?: "none"}, " +
            "topic=${response?.topic?.name ?: "none"}, message=${response?.messageCode?.name ?: "none"}, " +
            "citations=${response?.citations?.size ?: 0}, summary=${response?.aiSummary != null}, " +
            "context=${state.hasActiveContext}, contextReturned=${opaque != null}, expiryCategory=$expiryCategory, " +
            "imeVisible=$imeVisible, rootHeight=${window.decorView.height}, history=${state.history.size}"
    }

    fun switchAccountForQa(identifier: String, password: String) {
        check(loginState == LoginState.Success)
        loginState = LoginState.Pending
        lastOpenedSource = null
        lifecycleScope.launch {
            sessions.signOut()
            val result = signIn(identifier, password, remember = false)
            loginState = if (result is SignInResult.Success) LoginState.Success else LoginState.Failed
        }
    }

    private enum class LoginState { Pending, Failed, Success }
}
