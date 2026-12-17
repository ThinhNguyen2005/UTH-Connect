package com.giathinh.uthconnect.presentation.auth

import com.giathinh.uthconnect.domain.analytics.AnalyticsEvent
import com.giathinh.uthconnect.domain.analytics.AnalyticsScreen
import com.giathinh.uthconnect.domain.analytics.AnalyticsTracker
import com.giathinh.uthconnect.domain.analytics.CheckInFailureReason
import com.giathinh.uthconnect.domain.model.AppSettings
import com.giathinh.uthconnect.domain.model.LANGUAGE_TAG_VIETNAMESE
import com.giathinh.uthconnect.domain.model.StudentProfile
import com.giathinh.uthconnect.domain.model.ThemeMode
import com.giathinh.uthconnect.domain.model.UserRole
import com.giathinh.uthconnect.domain.repository.AuthRepository
import com.giathinh.uthconnect.domain.repository.HttpStatusError
import com.giathinh.uthconnect.domain.repository.SessionRepository
import com.giathinh.uthconnect.domain.repository.SettingsRepository
import com.giathinh.uthconnect.domain.repository.SignUpResult
import com.giathinh.uthconnect.domain.repository.StudentSession
import com.giathinh.uthconnect.domain.repository.StudentVerificationRequiredException
import com.giathinh.uthconnect.domain.repository.VerificationRequestResult
import com.giathinh.uthconnect.domain.repository.VerificationStatus
import com.giathinh.uthconnect.domain.repository.VerifiedEmailLink
import com.giathinh.uthconnect.domain.usecase.AccessStudentSessionUseCase
import com.giathinh.uthconnect.domain.usecase.CompletePasswordResetUseCase
import com.giathinh.uthconnect.domain.usecase.ForgotPasswordUseCase
import com.giathinh.uthconnect.domain.usecase.GetSettingsUseCase
import com.giathinh.uthconnect.domain.usecase.ResendSignupConfirmationUseCase
import com.giathinh.uthconnect.domain.usecase.SignInUseCase
import com.giathinh.uthconnect.domain.usecase.SignInWithGoogleUseCase
import com.giathinh.uthconnect.domain.usecase.SignUpUseCase
import com.giathinh.uthconnect.domain.usecase.SubmitVerificationRequestUseCase
import com.giathinh.uthconnect.domain.usecase.UpdateSettingsUseCase
import com.giathinh.uthconnect.domain.usecase.VerifyEmailTokenHashUseCase
import com.giathinh.uthconnect.domain.validation.LoginFieldError
import com.giathinh.uthconnect.presentation.auth.contract.AuthAction
import com.giathinh.uthconnect.presentation.auth.contract.AuthEvent
import com.giathinh.uthconnect.presentation.auth.contract.AuthFailure
import com.giathinh.uthconnect.presentation.auth.contract.AuthMessage
import com.giathinh.uthconnect.presentation.auth.contract.AuthScreenStep
import com.giathinh.uthconnect.presentation.auth.navigation.AuthDeepLinkParser
import com.giathinh.uthconnect.presentation.auth.navigation.AuthDeepLinkTarget
import com.giathinh.uthconnect.testing.MainDispatcherRule
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AuthViewModelTest {
    @get:Rule val dispatcherRule = MainDispatcherRule()

    private val demo = StudentProfile(
        "2023040123",
        "demo@ut.edu.vn",
        "Nguyễn Minh Anh",
        "CN23A",
        "Công nghệ thông tin",
        "Khoa Công nghệ thông tin",
    )

    private class RecordingAnalytics : AnalyticsTracker {
        val events = mutableListOf<AnalyticsEvent>()
        override fun track(event: AnalyticsEvent) {
            events += event
        }
        override fun trackScreen(screen: AnalyticsScreen) = Unit
        override fun trackCheckInFailure(reason: CheckInFailureReason) = Unit
        override fun setRole(role: UserRole?) = Unit
    }

    private inner class FakeSession : SessionRepository {
        private val state = MutableStateFlow(StudentSession())
        var pendingSessionResult: Result<StudentProfile> = Result.success(demo)
        override val session: StateFlow<StudentSession> = state
        override suspend fun restore() {
            state.value = StudentSession(isRestoring = false)
        }
        override suspend fun start(profile: StudentProfile, remember: Boolean) {
            state.value = StudentSession(isRestoring = false, profile = profile, remembered = remember)
        }
        override suspend fun completePendingSession(remember: Boolean): Result<StudentProfile> {
            pendingSessionResult.exceptionOrNull()?.let { return Result.failure(it) }
            state.value = StudentSession(isRestoring = false, profile = demo, remembered = remember)
            return pendingSessionResult
        }
        override suspend fun updateProfile(profile: StudentProfile) {
            state.value = state.value.copy(profile = profile)
        }
        override suspend fun signOut() {
            state.value = StudentSession(isRestoring = false)
        }
    }

    private fun newViewModel(session: FakeSession): AuthViewModel {
        val auth = object : AuthRepository {
            override suspend fun authenticate(identifier: String, password: String): Result<StudentProfile?> = Result.success(demo.takeIf { identifier == it.studentId && password == "secret" })
            override suspend fun findStudent(studentId: String): Result<StudentProfile?> = Result.success(demo)
            override suspend fun changePassword(studentId: String, oldPassword: String, newPassword: String) = Result.success(false)
        }
        return createTestAuthViewModel(
            SignInUseCase(auth, session),
            AccessStudentSessionUseCase(session),
            SignInWithGoogleUseCase(auth, session),
        )
    }

    @Test fun `Google token never creates a session when the backend lacks Google`() = runTest {
        val vm = newViewModel(FakeSession())
        advanceUntilIdle()
        vm.onAction(AuthAction.GoogleIdTokenReceived("id-token", "raw-nonce"))
        advanceUntilIdle()
        assertNull(vm.uiState.value.student)
        assertFalse(vm.uiState.value.isSigningInWithGoogle)
    }

    @Test fun `Tai man hinh dau loading sau do hien form rong`() = runTest {
        val vm = newViewModel(FakeSession())
        advanceUntilIdle()
        assertFalse(vm.uiState.value.isRestoring)
        assertNull(vm.uiState.value.student)
    }

    @Test fun `Bo trong form thi bao loi hai truong`() = runTest {
        val vm = newViewModel(FakeSession())
        advanceUntilIdle()
        vm.onAction(AuthAction.Submit)
        advanceUntilIdle()
        assertEquals(
            com.giathinh.uthconnect.domain.validation.LoginFieldError.Required,
            vm.uiState.value.identifierError,
        )
        assertEquals(
            com.giathinh.uthconnect.domain.validation.LoginFieldError.Required,
            vm.uiState.value.passwordError,
        )
    }

    @Test fun `Dang nhap thanh cong se xoa mat khau trong state`() = runTest {
        val vm = newViewModel(FakeSession())
        advanceUntilIdle()
        vm.onAction(AuthAction.IdentifierChanged("2023040123"))
        vm.onAction(AuthAction.PasswordChanged("secret"))
        vm.onAction(AuthAction.RememberChanged(true))
        vm.onAction(AuthAction.Submit)
        advanceUntilIdle()
        assertEquals("2023040123", vm.uiState.value.student?.studentId)
        assertEquals("", vm.uiState.value.password)
    }

    @Test fun `Sai mat khau hien thong bao va khong vao app`() = runTest {
        val vm = newViewModel(FakeSession())
        advanceUntilIdle()
        vm.onAction(AuthAction.IdentifierChanged("2023040123"))
        vm.onAction(AuthAction.PasswordChanged("wrong"))
        vm.onAction(AuthAction.Submit)
        advanceUntilIdle()
        assertEquals(AuthFailure.InvalidCredentials, vm.uiState.value.failure)
        assertNull(vm.uiState.value.student)
    }

    @Test fun `wrong password emits single one off event`() = runTest {
        val vm = newViewModel(FakeSession())
        advanceUntilIdle()
        val event = async { vm.events.first() }
        vm.onAction(AuthAction.IdentifierChanged("2023040123"))
        vm.onAction(AuthAction.PasswordChanged("wrong"))
        vm.onAction(AuthAction.Submit)
        advanceUntilIdle()
        assertEquals(AuthEvent.InvalidCredentials, event.await())
        assertEquals(AuthFailure.InvalidCredentials, vm.uiState.value.failure)
        assertNull(vm.uiState.value.student)
    }

    @Test fun `Retry tries previous credentials and preserves error after failure`() = runTest {
        val vm = newViewModel(FakeSession())
        advanceUntilIdle()
        vm.onAction(AuthAction.IdentifierChanged("2023040123"))
        vm.onAction(AuthAction.PasswordChanged("wrong"))
        vm.onAction(AuthAction.Submit)
        advanceUntilIdle()
        assertEquals(AuthFailure.InvalidCredentials, vm.uiState.value.failure)
        vm.onAction(AuthAction.Retry)
        advanceUntilIdle()
        assertEquals(AuthFailure.InvalidCredentials, vm.uiState.value.failure)
        assertNull(vm.uiState.value.student)
        assertFalse(vm.uiState.value.isSigningIn)
    }

    @Test fun `Retry with corrected password signs in and clears secret`() = runTest {
        val vm = newViewModel(FakeSession())
        advanceUntilIdle()
        vm.onAction(AuthAction.IdentifierChanged("2023040123"))
        vm.onAction(AuthAction.PasswordChanged("wrong"))
        vm.onAction(AuthAction.Submit)
        advanceUntilIdle()
        assertEquals(AuthFailure.InvalidCredentials, vm.uiState.value.failure)
        vm.onAction(AuthAction.PasswordChanged("secret"))
        vm.onAction(AuthAction.Retry)
        advanceUntilIdle()
        assertEquals("2023040123", vm.uiState.value.student?.studentId)
        assertEquals("", vm.uiState.value.password)
        assertNull(vm.uiState.value.failure)
    }

    @Test fun `SelectLanguage switches between VI and EN`() = runTest {
        val vm = newViewModel(FakeSession())
        advanceUntilIdle()
        assertEquals("VI", vm.uiState.value.selectedLanguage)

        vm.onAction(AuthAction.SelectLanguage("EN"))
        assertEquals("EN", vm.uiState.value.selectedLanguage)

        vm.onAction(AuthAction.SelectLanguage("VI"))
        assertEquals("VI", vm.uiState.value.selectedLanguage)
    }

    @Test fun `SwitchAccount clears credentials, errors, and resets to Password step`() = runTest {
        val vm = newViewModel(FakeSession())
        advanceUntilIdle()
        vm.onAction(AuthAction.IdentifierChanged("2023040123"))
        vm.onAction(AuthAction.PasswordChanged("wrong"))
        vm.onAction(AuthAction.Submit)
        advanceUntilIdle()
        assertEquals(AuthFailure.InvalidCredentials, vm.uiState.value.failure)

        vm.onAction(AuthAction.SwitchAccount)
        assertEquals(AuthScreenStep.Password, vm.uiState.value.screenStep)
        assertEquals("", vm.uiState.value.identifier)
        assertEquals("", vm.uiState.value.password)
        assertNull(vm.uiState.value.failure)
    }

    @Test fun `ContinueIdentifier accepts uth edu vn domain and transitions to Password step`() = runTest {
        val vm = newViewModel(FakeSession())
        advanceUntilIdle()
        vm.onAction(AuthAction.IdentifierChanged("student@uth.edu.vn"))
        vm.onAction(AuthAction.ContinueIdentifier)
        assertEquals(AuthScreenStep.Password, vm.uiState.value.screenStep)
        assertNull(vm.uiState.value.identifierError)
    }

    @Test fun `Untrusted deep link cannot activate password reset`() = runTest {
        val vm = newViewModel(FakeSession())
        advanceUntilIdle()
        assertEquals(AuthScreenStep.Password, vm.uiState.value.screenStep)
        assertNull(vm.uiState.value.resetPasswordError)
    }

    @Test fun `ForgotPassword dialog opens and Submits successfully`() = runTest {
        val vm = newViewModel(FakeSession())
        advanceUntilIdle()
        vm.onAction(AuthAction.ForgotPassword)
        assertTrue(vm.uiState.value.forgotDialogOpen)

        vm.onAction(AuthAction.ForgotEmailChanged("student@ut.edu.vn"))
        vm.onAction(AuthAction.SubmitForgotPassword)
        advanceUntilIdle()
        assertTrue(vm.uiState.value.forgotSuccessNotice)
    }

    @Test fun `Opening VerifyEmail with blank identifier shows required error and stays on Password step`() = runTest {
        val vm = newViewModel(FakeSession())
        advanceUntilIdle()
        vm.onAction(AuthAction.SelectStep(AuthScreenStep.VerifyEmail))
        assertEquals(AuthScreenStep.Password, vm.uiState.value.screenStep)
        assertEquals(LoginFieldError.Required, vm.uiState.value.identifierError)
        assertFalse(vm.uiState.value.verifyEmailSent)
    }

    @Test fun `Opening VerifyEmail with invalid identifier shows format error and stays on Password step`() = runTest {
        val vm = newViewModel(FakeSession())
        advanceUntilIdle()
        vm.onAction(AuthAction.IdentifierChanged("abc"))
        vm.onAction(AuthAction.SelectStep(AuthScreenStep.VerifyEmail))
        assertEquals(AuthScreenStep.Password, vm.uiState.value.screenStep)
        assertEquals(LoginFieldError.InvalidIdentifier, vm.uiState.value.identifierError)
        assertFalse(vm.uiState.value.verifyEmailSent)
    }

    @Test fun `Opening VerifyEmail with valid MSSV enters pending VerifyEmail without fake sent notice`() = runTest {
        val vm = newViewModel(FakeSession())
        advanceUntilIdle()
        vm.onAction(AuthAction.IdentifierChanged("2023040123"))
        vm.onAction(AuthAction.SelectStep(AuthScreenStep.VerifyEmail))
        assertEquals(AuthScreenStep.VerifyEmail, vm.uiState.value.screenStep)
        assertEquals("2023040123@ut.edu.vn", vm.uiState.value.registeredEmail)
        assertFalse(vm.uiState.value.verifyEmailSent)
        assertEquals(0, vm.uiState.value.verifyEmailCooldownSeconds)
    }

    @Test fun `Opening VerifyEmail with valid uth edu vn email preserves domain and remains unsent`() = runTest {
        val vm = newViewModel(FakeSession())
        advanceUntilIdle()
        vm.onAction(AuthAction.IdentifierChanged("student@uth.edu.vn"))
        vm.onAction(AuthAction.SelectStep(AuthScreenStep.VerifyEmail))
        assertEquals(AuthScreenStep.VerifyEmail, vm.uiState.value.screenStep)
        assertEquals("student@uth.edu.vn", vm.uiState.value.registeredEmail)
        assertFalse(vm.uiState.value.verifyEmailSent)
    }

    @Test fun `ResendVerificationEmail with blank identifier emits guidance and skips sending`() = runTest {
        val vm = newViewModel(FakeSession())
        advanceUntilIdle()
        val firstEvent = async { vm.events.first() }
        vm.onAction(AuthAction.ResendVerificationEmail)
        advanceUntilIdle()
        val emitted = firstEvent.await()
        assertTrue(emitted is AuthEvent.GeneralMessage)
        assertFalse(vm.uiState.value.verifyEmailSent)
        assertEquals(0, vm.uiState.value.verifyEmailCooldownSeconds)
    }

    private fun newViewModelWithSignUp(
        session: FakeSession,
        authOverride: AuthRepository? = null,
        analytics: AnalyticsTracker = object : AnalyticsTracker {
            override fun track(event: AnalyticsEvent) = Unit
            override fun trackScreen(screen: AnalyticsScreen) = Unit
            override fun trackCheckInFailure(reason: CheckInFailureReason) = Unit
            override fun setRole(role: UserRole?) = Unit
        },
    ): AuthViewModel {
        val auth = authOverride ?: object : AuthRepository {
            override suspend fun authenticate(
                identifier: String,
                password: String,
            ): Result<StudentProfile?> = Result.success(
                demo.takeIf { identifier == it.studentId && password == "secret" },
            )

            override suspend fun findStudent(studentId: String): Result<StudentProfile?> = Result.success(demo)

            override suspend fun changePassword(
                studentId: String,
                oldPassword: String,
                newPassword: String,
            ) = Result.success(false)

            override suspend fun signUp(
                email: String,
                password: String,
                displayName: String,
                faculty: String,
                studentId: String?,
            ): Result<SignUpResult> = Result.success(SignUpResult(needsEmailConfirmation = true, email = email))
        }
        val settingsRepo = object : SettingsRepository {
            override fun getSettings(): Flow<AppSettings> = flowOf(AppSettings())
            override fun currentLanguageTag(): String = LANGUAGE_TAG_VIETNAMESE
            override suspend fun updateTuitionReminder(enabled: Boolean) = Unit
            override suspend fun updateTrainingPointNotif(enabled: Boolean) = Unit
            override suspend fun setLanguageTag(languageTag: String) = Unit
            override suspend fun setThemeMode(themeMode: ThemeMode) = Unit
        }
        return AuthViewModel(
            signIn = SignInUseCase(auth, session),
            sessions = AccessStudentSessionUseCase(session),
            signInWithGoogle = SignInWithGoogleUseCase(auth, session),
            signUp = SignUpUseCase(auth),
            forgotPassword = ForgotPasswordUseCase(auth),
            completePasswordReset = CompletePasswordResetUseCase(auth),
            submitVerification = SubmitVerificationRequestUseCase(auth),
            resendSignupConfirmation = ResendSignupConfirmationUseCase(auth),
            verifyEmailTokenHash = VerifyEmailTokenHashUseCase(auth),
            getSettings = GetSettingsUseCase(settingsRepo),
            updateSettings = UpdateSettingsUseCase(settingsRepo),
            analytics = analytics,
        )
    }

    @Test fun `SwitchAccount revokes pending credentials before showing the login form`() = runTest {
        val auth = PendingAuth()
        val vm = newViewModelWithSignUp(FakeSession(), auth)
        signInPending(vm)

        vm.onAction(AuthAction.SwitchAccount)
        advanceUntilIdle()

        assertFalse(auth.hasCredentials)
        assertNull(vm.uiState.value.pendingStudentVerification)
        assertEquals(AuthScreenStep.Password, vm.uiState.value.screenStep)
    }

    @Test fun `double tap on verification submits only one request`() = runTest {
        val auth = PendingAuth()
        val vm = newViewModelWithSignUp(FakeSession(), auth)
        signInPending(vm)
        vm.onAction(AuthAction.VerificationStudentIdChanged("2023040123"))
        repeat(2) { vm.onAction(AuthAction.SubmitVerificationRequest) }
        assertEquals(1, auth.verificationCalls)

        auth.requestGate.complete(Unit)
        advanceUntilIdle()
        assertEquals(VerificationStatus.PENDING, vm.uiState.value.verificationStatus)
    }

    @Test fun `accepted verification request tracks once and does not count pending as activated`() = runTest {
        val analytics = RecordingAnalytics()
        val auth = PendingAuth()
        val vm = newViewModelWithSignUp(FakeSession(), auth, analytics)
        signInPending(vm)
        vm.onAction(AuthAction.VerificationStudentIdChanged("2023040123"))
        vm.onAction(AuthAction.SubmitVerificationRequest)
        auth.requestGate.complete(Unit)
        advanceUntilIdle()

        assertEquals(listOf(AnalyticsEvent.VERIFICATION_SUBMITTED), analytics.events)
    }

    @Test fun `approved verification tracks activation only after pending session succeeds`() = runTest {
        val analytics = RecordingAnalytics()
        val auth = PendingAuth(submitStatus = VerificationStatus.APPROVED)
        val session = FakeSession()
        val vm = newViewModelWithSignUp(session, auth, analytics)
        signInPending(vm)
        vm.onAction(AuthAction.VerificationStudentIdChanged("2023040123"))
        vm.onAction(AuthAction.SubmitVerificationRequest)
        auth.requestGate.complete(Unit)
        advanceUntilIdle()

        assertEquals(
            listOf(
                AnalyticsEvent.VERIFICATION_SUBMITTED,
                AnalyticsEvent.AUTH_LOGIN_SUCCESS,
                AnalyticsEvent.VERIFICATION_ACTIVATED,
            ),
            analytics.events,
        )

        val failedAnalytics = RecordingAnalytics()
        val failedSession = FakeSession()
        failedSession.pendingSessionResult = Result.failure(IllegalStateException("offline"))
        val failedAuth = PendingAuth(submitStatus = VerificationStatus.APPROVED)
        val failedVm = newViewModelWithSignUp(failedSession, failedAuth, failedAnalytics)
        signInPending(failedVm)
        failedVm.onAction(AuthAction.VerificationStudentIdChanged("2023040123"))
        failedVm.onAction(AuthAction.SubmitVerificationRequest)
        failedAuth.requestGate.complete(Unit)
        advanceUntilIdle()

        assertEquals(listOf(AnalyticsEvent.VERIFICATION_SUBMITTED), failedAnalytics.events)
    }

    @Test fun `latest recovery link waits for pending account cleanup`() = runTest {
        val signOutGate = CompletableDeferred<Unit>()
        val auth = PendingAuth(signOutGate)
        val vm = newViewModelWithSignUp(FakeSession(), auth)
        signInPending(vm)

        vm.onAction(AuthAction.SwitchAccount)
        vm.onAction(AuthAction.HandleDeepLink("uthconnect://auth/reset-password#access_token=first"))
        vm.onAction(AuthAction.HandleDeepLink("uthconnect://auth/reset-password#access_token=latest"))
        assertTrue(vm.uiState.value.isSwitchingAccount)
        assertNull(vm.uiState.value.recoveryAccessToken)

        signOutGate.complete(Unit)
        advanceUntilIdle()
        assertFalse(auth.hasCredentials)
        assertEquals(AuthScreenStep.ResetPassword, vm.uiState.value.screenStep)
        assertEquals("latest", vm.uiState.value.recoveryAccessToken)
    }

    @Test fun `double tap on recovery submits only one password change`() = runTest {
        val auth = PendingAuth()
        val vm = newViewModelWithSignUp(FakeSession(), auth)
        vm.onAction(AuthAction.HandleDeepLink("uthconnect://auth/reset-password#type=recovery&access_token=token"))
        runCurrent()
        vm.onAction(AuthAction.ResetNewPasswordChanged("ExamplePass123!"))
        vm.onAction(AuthAction.ResetConfirmPasswordChanged("ExamplePass123!"))
        repeat(2) { vm.onAction(AuthAction.SubmitResetPassword) }
        assertEquals(1, auth.passwordResetCalls)

        auth.requestGate.complete(Unit)
        advanceUntilIdle()
        assertTrue(vm.uiState.value.resetSuccessNotice)
    }

    @Test fun `auth link preserves the verification type and rejects unrelated hosts`() {
        val link = AuthDeepLinkParser.parse("uthconnect://auth/verify?type=email&token_hash=fixture")
        assertEquals(AuthDeepLinkTarget.EmailVerification("email", "fixture", null), link)
        assertEquals(AuthDeepLinkTarget.Unknown, AuthDeepLinkParser.parse("uthconnect://other/reset-password"))
        val recovery = AuthDeepLinkParser.parse("uthconnect://reset-password?token_hash=fixture")
        assertEquals(AuthDeepLinkTarget.PasswordRecovery(null, "fixture"), recovery)
    }

    @Test fun `resending confirmation uses AuthRepository and preserves success cooldown state`() = runTest {
        val auth = PendingAuth()
        val vm = newViewModelWithSignUp(FakeSession(), auth)
        vm.onAction(AuthAction.IdentifierChanged("2023040123"))
        vm.onAction(AuthAction.SelectStep(AuthScreenStep.VerifyEmail))
        val event = async { vm.events.first() }

        vm.onAction(AuthAction.ResendVerificationEmail)
        runCurrent()

        assertEquals(1, auth.resendCalls)
        assertEquals("2023040123@ut.edu.vn", auth.resentEmail)
        assertTrue(vm.uiState.value.verifyEmailSent)
        assertEquals(60, vm.uiState.value.verifyEmailCooldownSeconds)
        assertEquals(AuthEvent.GeneralMessage(AuthMessage.VerificationEmailSent), event.await())
    }

    @Test fun `resend rate limit remains a UI owned failure with cooldown`() = runTest {
        val auth = PendingAuth().apply { resendResult = Result.failure(ProviderHttpError(429, "rate_limit")) }
        val vm = newViewModelWithSignUp(FakeSession(), auth)
        vm.onAction(AuthAction.IdentifierChanged("2023040123"))
        vm.onAction(AuthAction.SelectStep(AuthScreenStep.VerifyEmail))

        vm.onAction(AuthAction.ResendVerificationEmail)
        runCurrent()

        assertEquals(AuthFailure.RateLimited, vm.uiState.value.failure)
        assertEquals(60, vm.uiState.value.verifyEmailCooldownSeconds)
        assertFalse(vm.uiState.value.verifyEmailSent)
    }

    @Test fun `email verification hash reaches AuthRepository with provider type`() = runTest {
        val auth = PendingAuth()
        val vm = newViewModelWithSignUp(FakeSession(), auth)
        val event = async { vm.events.first() }

        vm.onAction(AuthAction.HandleDeepLink("uthconnect://auth/verify?type=signup&token_hash=signup-hash"))
        advanceUntilIdle()

        assertEquals(1, auth.tokenVerificationCalls)
        assertEquals("signup-hash", auth.verifiedTokenHash)
        assertEquals("signup", auth.verifiedTokenType)
        assertEquals(AuthEvent.GeneralMessage(AuthMessage.EmailVerified), event.await())
    }

    @Test fun `recovery hash yields only the one time recovery token`() = runTest {
        val auth = PendingAuth().apply {
            tokenVerificationResult = Result.success(VerifiedEmailLink("recovery-token"))
        }
        val vm = newViewModelWithSignUp(FakeSession(), auth)

        val recoveryLink = "uthconnect://auth/reset-password?type=recovery&token_hash=recovery-hash"
        vm.onAction(AuthAction.HandleDeepLink(recoveryLink))
        advanceUntilIdle()

        assertEquals("recovery-hash", auth.verifiedTokenHash)
        assertEquals("recovery", auth.verifiedTokenType)
        assertEquals("recovery-token", vm.uiState.value.recoveryAccessToken)
        assertEquals(AuthScreenStep.ResetPassword, vm.uiState.value.screenStep)
    }

    @Test fun `invalid email token hash maps provider client failure to expired link`() = runTest {
        val auth = PendingAuth().apply {
            tokenVerificationResult = Result.failure(ProviderHttpError(400, "otp_expired"))
        }
        val vm = newViewModelWithSignUp(FakeSession(), auth)
        val event = async { vm.events.first() }

        vm.onAction(AuthAction.HandleDeepLink("uthconnect://auth/verify?type=email&token_hash=expired"))
        advanceUntilIdle()

        assertEquals(AuthEvent.GeneralMessage(AuthMessage.LinkExpired), event.await())
    }

    private fun signInPending(vm: AuthViewModel) {
        vm.onAction(AuthAction.IdentifierChanged("2023040123"))
        vm.onAction(AuthAction.PasswordChanged("fixture"))
        vm.onAction(AuthAction.Submit)
        assertTrue(vm.uiState.value.pendingStudentVerification != null)
    }

    private class ProviderHttpError(
        override val status: Int,
        override val errorCode: String?,
    ) : IllegalStateException("provider request failed"),
        HttpStatusError

    private class PendingAuth(
        private val signOutGate: CompletableDeferred<Unit>? = null,
        private val existingStatusResult: Result<VerificationStatus?> = Result.success(null),
        private val submitStatus: VerificationStatus = VerificationStatus.PENDING,
    ) : AuthRepository {
        val requestGate = CompletableDeferred<Unit>()
        var resendCalls = 0
            private set
        var resentEmail: String? = null
            private set
        var resendResult: Result<Unit> = Result.success(Unit)
        var tokenVerificationCalls = 0
            private set
        var verifiedTokenHash: String? = null
            private set
        var verifiedTokenType: String? = null
            private set
        var tokenVerificationResult: Result<VerifiedEmailLink> = Result.success(VerifiedEmailLink(null))
        var hasCredentials = false
            private set
        var verificationCalls = 0
            private set
        var passwordResetCalls = 0
            private set
        var nextStatusResult: Result<VerificationStatus?> = existingStatusResult

        override suspend fun authenticate(identifier: String, password: String): Result<StudentProfile?> {
            hasCredentials = true
            return Result.failure(StudentVerificationRequiredException("student@ut.edu.vn", "Student"))
        }

        override suspend fun findStudent(studentId: String): Result<StudentProfile?> = Result.success(null)

        override suspend fun changePassword(
            studentId: String,
            oldPassword: String,
            newPassword: String,
        ): Result<Boolean> = Result.success(false)

        override suspend fun resendSignupConfirmation(email: String): Result<Unit> {
            resendCalls++
            resentEmail = email
            return resendResult
        }

        override suspend fun verifyEmailTokenHash(tokenHash: String, type: String): Result<VerifiedEmailLink> {
            tokenVerificationCalls++
            verifiedTokenHash = tokenHash
            verifiedTokenType = type
            return tokenVerificationResult
        }

        override suspend fun signOut() {
            signOutGate?.await()
            hasCredentials = false
        }

        override suspend fun submitVerificationRequest(studentId: String): Result<VerificationRequestResult> {
            verificationCalls++
            requestGate.await()
            return Result.success(VerificationRequestResult("fixture", submitStatus))
        }

        override suspend fun checkVerificationStatus(): Result<VerificationStatus?> = nextStatusResult

        override suspend fun completePasswordReset(
            email: String,
            otp: String,
            newPassword: String,
            recoveryToken: String?,
        ): Result<Unit> {
            passwordResetCalls++
            requestGate.await()
            return Result.success(Unit)
        }
    }

    @Test fun `Reopening VerifyEmail for same email keeps verifyEmailSent and active cooldown`() = runTest {
        val vm = newViewModelWithSignUp(FakeSession())
        runCurrent()
        vm.onAction(AuthAction.IdentifierChanged("2023040123"))
        vm.onAction(AuthAction.NewStudentNameChanged("Nguyễn Minh Anh"))
        vm.onAction(AuthAction.PasswordChanged("secret123"))
        vm.onAction(AuthAction.ConfirmPasswordChanged("secret123"))
        vm.onAction(AuthAction.SubmitFirstTimeSetup)
        runCurrent()

        assertEquals(AuthScreenStep.VerifyEmail, vm.uiState.value.screenStep)
        assertTrue(vm.uiState.value.verifyEmailSent)
        assertEquals(60, vm.uiState.value.verifyEmailCooldownSeconds)

        vm.onAction(AuthAction.SelectStep(AuthScreenStep.Password))
        vm.onAction(AuthAction.SelectStep(AuthScreenStep.VerifyEmail))

        assertEquals(AuthScreenStep.VerifyEmail, vm.uiState.value.screenStep)
        assertEquals("2023040123@ut.edu.vn", vm.uiState.value.registeredEmail)
        assertTrue(vm.uiState.value.verifyEmailSent)
        assertEquals(60, vm.uiState.value.verifyEmailCooldownSeconds)

        vm.onAction(AuthAction.SwitchAccount)
        runCurrent()
    }

    @Test fun `SwitchAccount during active cooldown cancels cooldownJob and clears sent state`() = runTest {
        val vm = newViewModelWithSignUp(FakeSession())
        runCurrent()
        vm.onAction(AuthAction.IdentifierChanged("2023040123"))
        vm.onAction(AuthAction.NewStudentNameChanged("Nguyễn Minh Anh"))
        vm.onAction(AuthAction.PasswordChanged("secret123"))
        vm.onAction(AuthAction.ConfirmPasswordChanged("secret123"))
        vm.onAction(AuthAction.SubmitFirstTimeSetup)
        runCurrent()
        assertEquals(60, vm.uiState.value.verifyEmailCooldownSeconds)

        vm.onAction(AuthAction.SwitchAccount)
        assertEquals(0, vm.uiState.value.verifyEmailCooldownSeconds)
        assertFalse(vm.uiState.value.verifyEmailSent)
        assertEquals("", vm.uiState.value.registeredEmail)

        advanceTimeBy(2_000)
        runCurrent()
        assertEquals(0, vm.uiState.value.verifyEmailCooldownSeconds)
    }

    @Test fun `IdentifierChanged during active cooldown cancels cooldown and opens clean VerifyEmail`() = runTest {
        val vm = newViewModelWithSignUp(FakeSession())
        runCurrent()
        vm.onAction(AuthAction.IdentifierChanged("2023040123"))
        vm.onAction(AuthAction.NewStudentNameChanged("Nguyễn Minh Anh"))
        vm.onAction(AuthAction.PasswordChanged("secret123"))
        vm.onAction(AuthAction.ConfirmPasswordChanged("secret123"))
        vm.onAction(AuthAction.SubmitFirstTimeSetup)
        runCurrent()
        assertEquals(60, vm.uiState.value.verifyEmailCooldownSeconds)

        vm.onAction(AuthAction.SelectStep(AuthScreenStep.Password))
        vm.onAction(AuthAction.IdentifierChanged("2023040999"))
        assertEquals(0, vm.uiState.value.verifyEmailCooldownSeconds)
        assertFalse(vm.uiState.value.verifyEmailSent)
        assertEquals("", vm.uiState.value.registeredEmail)

        advanceTimeBy(2_000)
        runCurrent()
        assertEquals(0, vm.uiState.value.verifyEmailCooldownSeconds)

        vm.onAction(AuthAction.SelectStep(AuthScreenStep.VerifyEmail))
        assertEquals(AuthScreenStep.VerifyEmail, vm.uiState.value.screenStep)
        assertEquals("2023040999@ut.edu.vn", vm.uiState.value.registeredEmail)
        assertFalse(vm.uiState.value.verifyEmailSent)
        assertEquals(0, vm.uiState.value.verifyEmailCooldownSeconds)
    }

    @Test fun `OTP paste strips spaces and dashes before enforcing length`() = runTest {
        val vm = newViewModelWithSignUp(FakeSession())
        runCurrent()

        vm.onAction(AuthAction.VerifyOtpChanged(" 123-456 "))
        assertEquals("123456", vm.uiState.value.verifyOtp)

        vm.onAction(AuthAction.VerifyOtpChanged("OTP: 22 07 72 80"))
        assertEquals("22077280", vm.uiState.value.verifyOtp)

        vm.onAction(AuthAction.VerifyOtpChanged("1234-5678-90"))
        assertEquals("12345678", vm.uiState.value.verifyOtp)

        vm.onAction(AuthAction.ResetOtpChanged(" 1234-5678-90 "))
        assertEquals("12345678", vm.uiState.value.resetOtp)
    }

    @Test fun `EmailAlreadyExists surfaces inline setupError on FirstTimeSetup and clears on edit`() = runTest {
        val existingAuth = object : AuthRepository {
            override suspend fun authenticate(identifier: String, password: String): Result<StudentProfile?> = Result.success(null)
            override suspend fun findStudent(studentId: String): Result<StudentProfile?> = Result.success(null)
            override suspend fun changePassword(studentId: String, oldPassword: String, newPassword: String) = Result.success(false)
            override suspend fun signUp(
                email: String,
                password: String,
                displayName: String,
                faculty: String,
                studentId: String?,
            ): Result<SignUpResult> = Result.failure(
                com.giathinh.uthconnect.domain.repository.EmailAlreadyRegisteredException(email),
            )
        }
        val vm = newViewModelWithSignUp(FakeSession(), existingAuth)
        runCurrent()
        vm.onAction(AuthAction.SelectStep(AuthScreenStep.FirstTimeSetup))
        vm.onAction(AuthAction.IdentifierChanged("student@ut.edu.vn"))
        vm.onAction(AuthAction.NewStudentNameChanged("Nguyễn Văn A"))
        vm.onAction(AuthAction.PasswordChanged("secret123"))
        vm.onAction(AuthAction.ConfirmPasswordChanged("secret123"))

        vm.onAction(AuthAction.SubmitFirstTimeSetup)
        runCurrent()

        assertEquals(AuthScreenStep.FirstTimeSetup, vm.uiState.value.screenStep)
        assertEquals(AuthMessage.EmailAlreadyExists, vm.uiState.value.setupError)
        assertNull(vm.uiState.value.failure)

        vm.onAction(AuthAction.IdentifierChanged("other@ut.edu.vn"))
        assertNull(vm.uiState.value.setupError)
    }

    @Test fun `SubmitResetPassword success sets resetSuccessNotice without setupSuccessNotice`() = runTest {
        val auth = PendingAuth()
        val vm = newViewModelWithSignUp(FakeSession(), auth)
        vm.onAction(AuthAction.HandleDeepLink("uthconnect://auth/reset-password#type=recovery&access_token=token"))
        runCurrent()
        vm.onAction(AuthAction.ResetNewPasswordChanged("ExamplePass123!"))
        vm.onAction(AuthAction.ResetConfirmPasswordChanged("ExamplePass123!"))
        vm.onAction(AuthAction.SubmitResetPassword)

        auth.requestGate.complete(Unit)
        advanceUntilIdle()

        assertEquals(AuthScreenStep.Password, vm.uiState.value.screenStep)
        assertTrue(vm.uiState.value.resetSuccessNotice)
        assertFalse(vm.uiState.value.setupSuccessNotice)
    }

    @Test fun `SubmitResetPassword with hidden manual OTP reveals manual OTP field on InvalidOtp`() = runTest {
        val vm = newViewModelWithSignUp(FakeSession())
        runCurrent()
        vm.onAction(AuthAction.SelectStep(AuthScreenStep.ResetPassword))
        vm.onAction(AuthAction.ForgotEmailChanged("student@ut.edu.vn"))
        vm.onAction(AuthAction.ResetNewPasswordChanged("ExamplePass123!"))
        vm.onAction(AuthAction.ResetConfirmPasswordChanged("ExamplePass123!"))
        assertFalse(vm.uiState.value.showManualOtpField)

        vm.onAction(AuthAction.SubmitResetPassword)
        runCurrent()

        assertEquals(AuthMessage.InvalidOtp, vm.uiState.value.resetPasswordError)
        assertTrue(vm.uiState.value.showManualOtpField)
    }

    @Test fun `Navigating from Login to FirstTimeSetup clears typed login password`() = runTest {
        val vm = newViewModelWithSignUp(FakeSession())
        runCurrent()
        vm.onAction(AuthAction.IdentifierChanged("student@ut.edu.vn"))
        vm.onAction(AuthAction.PasswordChanged("WrongPass1234"))

        vm.onAction(AuthAction.SelectStep(AuthScreenStep.FirstTimeSetup))

        assertEquals(AuthScreenStep.FirstTimeSetup, vm.uiState.value.screenStep)
        assertEquals("student@ut.edu.vn", vm.uiState.value.identifier)
        assertEquals("", vm.uiState.value.password)
        assertEquals("", vm.uiState.value.confirmPassword)
    }

    @Test fun `submitting MSSV keeps pending approval status without opening session`() = runTest {
        val session = FakeSession()
        val auth = PendingAuth()
        val vm = newViewModelWithSignUp(session, auth)
        signInPending(vm)

        vm.onAction(AuthAction.VerificationStudentIdChanged("2023040123"))
        vm.onAction(AuthAction.SubmitVerificationRequest)
        auth.requestGate.complete(Unit)
        advanceUntilIdle()

        assertEquals(VerificationStatus.PENDING, vm.uiState.value.verificationStatus)
        assertEquals(AuthMessage.VerificationPending, vm.uiState.value.verificationNotice)
        assertNull(vm.uiState.value.student)
        assertNull(session.session.value.profile)
    }

    @Test fun `signing in with existing pending MSSV request shows PENDING status immediately`() = runTest {
        val vm = newViewModelWithSignUp(
            FakeSession(),
            PendingAuth(existingStatusResult = Result.success(VerificationStatus.PENDING)),
        )

        vm.onAction(AuthAction.IdentifierChanged("student@ut.edu.vn"))
        vm.onAction(AuthAction.PasswordChanged("secret"))
        vm.onAction(AuthAction.Submit)
        advanceUntilIdle()

        assertEquals(VerificationStatus.PENDING, vm.uiState.value.verificationStatus)
        assertFalse(vm.uiState.value.verificationStatusCheckFailed)
        assertEquals(AuthMessage.VerificationPending, vm.uiState.value.verificationNotice)
        assertNull(vm.uiState.value.student)
    }

    @Test fun `verification status check failure blocks MSSV form and retry restores PENDING`() = runTest {
        val auth = PendingAuth(existingStatusResult = Result.failure(java.io.IOException("network down")))
        val vm = newViewModelWithSignUp(FakeSession(), auth)

        vm.onAction(AuthAction.IdentifierChanged("student@ut.edu.vn"))
        vm.onAction(AuthAction.PasswordChanged("secret"))
        vm.onAction(AuthAction.Submit)
        advanceUntilIdle()

        assertTrue(vm.uiState.value.verificationStatusCheckFailed)
        assertNull(vm.uiState.value.verificationStatus)
        assertEquals(AuthMessage.NetworkError, vm.uiState.value.verificationNotice)

        auth.nextStatusResult = Result.success(VerificationStatus.PENDING)
        vm.onAction(AuthAction.RetryVerificationStatus)
        advanceUntilIdle()

        assertFalse(vm.uiState.value.verificationStatusCheckFailed)
        assertEquals(VerificationStatus.PENDING, vm.uiState.value.verificationStatus)
        assertEquals(AuthMessage.VerificationPending, vm.uiState.value.verificationNotice)
    }

    @Test fun `approved verification status immediately activates pending student session`() = runTest {
        val session = FakeSession()
        val auth = PendingAuth(existingStatusResult = Result.success(VerificationStatus.APPROVED))
        val vm = newViewModelWithSignUp(session, auth)

        vm.onAction(AuthAction.IdentifierChanged("student@ut.edu.vn"))
        vm.onAction(AuthAction.PasswordChanged("secret"))
        vm.onAction(AuthAction.Submit)
        advanceUntilIdle()

        assertEquals(VerificationStatus.APPROVED, vm.uiState.value.verificationStatus)
        assertNull(vm.uiState.value.pendingStudentVerification)
        assertFalse(vm.uiState.value.verificationStatusCheckFailed)
        assertEquals(demo.studentId, session.session.value.profile?.studentId)
        assertTrue(session.session.value.remembered)
    }

    @Test fun `approved verification status keeps retry when pending session activation fails`() = runTest {
        val session = FakeSession().apply {
            pendingSessionResult = Result.failure(java.io.IOException("network down"))
        }
        val auth = PendingAuth(existingStatusResult = Result.success(VerificationStatus.APPROVED))
        val vm = newViewModelWithSignUp(session, auth)

        vm.onAction(AuthAction.RememberChanged(false))
        vm.onAction(AuthAction.IdentifierChanged("student@ut.edu.vn"))
        vm.onAction(AuthAction.PasswordChanged("secret"))
        vm.onAction(AuthAction.Submit)
        advanceUntilIdle()

        assertEquals(VerificationStatus.APPROVED, vm.uiState.value.verificationStatus)
        assertTrue(vm.uiState.value.verificationStatusCheckFailed)
        assertEquals(AuthMessage.VerificationFailed, vm.uiState.value.verificationNotice)
        assertNull(vm.uiState.value.student)

        session.pendingSessionResult = Result.success(demo)
        vm.onAction(AuthAction.RetryVerificationStatus)
        advanceUntilIdle()

        assertFalse(vm.uiState.value.verificationStatusCheckFailed)
        assertNull(vm.uiState.value.pendingStudentVerification)
        assertEquals(demo.studentId, session.session.value.profile?.studentId)
        assertFalse(session.session.value.remembered)
    }
}
