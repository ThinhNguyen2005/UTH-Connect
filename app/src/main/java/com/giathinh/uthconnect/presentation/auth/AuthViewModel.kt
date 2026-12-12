package com.giathinh.uthconnect.presentation.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.giathinh.uthconnect.BuildConfig
import com.giathinh.uthconnect.core.util.AppErrorReporter
import com.giathinh.uthconnect.core.util.launchReporting
import com.giathinh.uthconnect.data.repository.SupabaseRestClient
import com.giathinh.uthconnect.domain.analytics.AnalyticsEvent
import com.giathinh.uthconnect.domain.analytics.AnalyticsTracker
import com.giathinh.uthconnect.domain.analytics.NoopAnalyticsTracker
import com.giathinh.uthconnect.domain.model.AppSettings
import com.giathinh.uthconnect.domain.model.LANGUAGE_TAG_ENGLISH
import com.giathinh.uthconnect.domain.model.LANGUAGE_TAG_VIETNAMESE
import com.giathinh.uthconnect.domain.model.ThemeMode
import com.giathinh.uthconnect.domain.repository.SettingsRepository
import com.giathinh.uthconnect.domain.repository.VerificationStatus
import com.giathinh.uthconnect.domain.usecase.AccessStudentSessionUseCase
import com.giathinh.uthconnect.domain.usecase.CompletePasswordResetOutcome
import com.giathinh.uthconnect.domain.usecase.CompletePasswordResetUseCase
import com.giathinh.uthconnect.domain.usecase.ForgotPasswordOutcome
import com.giathinh.uthconnect.domain.usecase.ForgotPasswordUseCase
import com.giathinh.uthconnect.domain.usecase.GetSettingsUseCase
import com.giathinh.uthconnect.domain.usecase.PasswordResetFormError
import com.giathinh.uthconnect.domain.usecase.SignInResult
import com.giathinh.uthconnect.domain.usecase.SignInUseCase
import com.giathinh.uthconnect.domain.usecase.SignInWithGoogleResult
import com.giathinh.uthconnect.domain.usecase.SignInWithGoogleUseCase
import com.giathinh.uthconnect.domain.usecase.SignUpOutcome
import com.giathinh.uthconnect.domain.usecase.SignUpUseCase
import com.giathinh.uthconnect.domain.usecase.SubmitVerificationOutcome
import com.giathinh.uthconnect.domain.usecase.SubmitVerificationRequestUseCase
import com.giathinh.uthconnect.domain.usecase.UpdateSettingsUseCase
import com.giathinh.uthconnect.domain.usecase.VerificationStatusOutcome
import com.giathinh.uthconnect.domain.usecase.VerifyEmailOtpOutcome
import com.giathinh.uthconnect.domain.validation.LoginValidator
import com.giathinh.uthconnect.presentation.auth.contract.AuthAction
import com.giathinh.uthconnect.presentation.auth.contract.AuthEvent
import com.giathinh.uthconnect.presentation.auth.contract.AuthFailure
import com.giathinh.uthconnect.presentation.auth.contract.AuthMessage
import com.giathinh.uthconnect.presentation.auth.contract.AuthScreenStep
import com.giathinh.uthconnect.presentation.auth.contract.AuthUiState
import com.giathinh.uthconnect.presentation.auth.contract.LANGUAGE_CODE_ENGLISH
import com.giathinh.uthconnect.presentation.auth.contract.LANGUAGE_CODE_VIETNAMESE
import com.giathinh.uthconnect.presentation.auth.contract.PendingStudentVerificationNotice
import com.giathinh.uthconnect.presentation.auth.navigation.AuthDeepLinkHandler
import com.giathinh.uthconnect.presentation.auth.navigation.AuthDeepLinkParser
import com.giathinh.uthconnect.presentation.auth.navigation.AuthDeepLinkTarget
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import java.io.IOException
import javax.inject.Inject

@HiltViewModel
@Suppress("LongParameterList")
class AuthViewModel @Inject constructor(
    private val signIn: SignInUseCase,
    private val sessions: AccessStudentSessionUseCase,
    private val signInWithGoogle: SignInWithGoogleUseCase,
    private val signUp: SignUpUseCase,
    private val forgotPassword: ForgotPasswordUseCase,
    private val completePasswordReset: CompletePasswordResetUseCase,
    private val submitVerification: SubmitVerificationRequestUseCase,
    private val supabaseRestClient: SupabaseRestClient,
    private val getSettings: GetSettingsUseCase,
    private val updateSettings: UpdateSettingsUseCase,
    private val analytics: AnalyticsTracker = NoopAnalyticsTracker,
) : ViewModel() {

    constructor(
        signIn: SignInUseCase,
        sessions: AccessStudentSessionUseCase,
        signInWithGoogle: SignInWithGoogleUseCase,
    ) : this(
        signIn = signIn,
        sessions = sessions,
        signInWithGoogle = signInWithGoogle,
        signUp = SignUpUseCase(object : com.giathinh.uthconnect.domain.repository.AuthRepository {
            override suspend fun authenticate(identifier: String, password: String) = Result.success(null)
            override suspend fun findStudent(studentId: String) = Result.success(null)
            override suspend fun changePassword(studentId: String, oldPassword: String, newPassword: String) = Result.success(false)
        }),
        forgotPassword = ForgotPasswordUseCase(object : com.giathinh.uthconnect.domain.repository.AuthRepository {
            override suspend fun authenticate(identifier: String, password: String) = Result.success(null)
            override suspend fun findStudent(studentId: String) = Result.success(null)
            override suspend fun changePassword(studentId: String, oldPassword: String, newPassword: String) = Result.success(false)
        }),
        completePasswordReset = CompletePasswordResetUseCase(object : com.giathinh.uthconnect.domain.repository.AuthRepository {
            override suspend fun authenticate(identifier: String, password: String) = Result.success(null)
            override suspend fun findStudent(studentId: String) = Result.success(null)
            override suspend fun changePassword(studentId: String, oldPassword: String, newPassword: String) = Result.success(false)
        }),
        submitVerification = SubmitVerificationRequestUseCase(object : com.giathinh.uthconnect.domain.repository.AuthRepository {
            override suspend fun authenticate(identifier: String, password: String) = Result.success(null)
            override suspend fun findStudent(studentId: String) = Result.success(null)
            override suspend fun changePassword(studentId: String, oldPassword: String, newPassword: String) = Result.success(false)
        }),
        supabaseRestClient = SupabaseRestClient(),
        getSettings = GetSettingsUseCase(NoopSettingsRepository),
        updateSettings = UpdateSettingsUseCase(NoopSettingsRepository),
    )
    private val googleEnabled = BuildConfig.USE_SUPABASE && BuildConfig.GOOGLE_WEB_CLIENT_ID.isNotBlank()
    private val validator = LoginValidator()
    private val _uiState = MutableStateFlow(AuthUiState(googleSignInAvailable = googleEnabled))
    val uiState: StateFlow<AuthUiState> = _uiState.asStateFlow()
    private val eventChannel = Channel<AuthEvent>(Channel.BUFFERED)
    val events = eventChannel.receiveAsFlow()
    private var cooldownJob: Job? = null
    private var resendJob: Job? = null
    private var recoveryCooldownJob: Job? = null
    private var verificationJob: Job? = null
    private val deepLinks = AuthDeepLinkHandler(supabaseRestClient, analytics)
    private var pendingAuthLink: AuthDeepLinkTarget? = null
    private var verifyEmailGeneration: Long = 0L

    private fun invalidateVerifyEmailRequests() {
        verifyEmailGeneration++
        resendJob?.cancel()
        resendJob = null
        cooldownJob?.cancel()
        cooldownJob = null
    }

    /**
     * Ngôn ngữ đang thực sự bật (BCP-47). Giữ bản sao trong VM để pill VI/EN biết
     * đâu là lựa chọn hiện tại sau khi activity đã `recreate()`, và không phát
     * `recreate()` thừa khi người dùng bấm lại đúng ô đang chọn.
     */
    private var appliedLanguageTag = LANGUAGE_TAG_VIETNAMESE

    init {
        viewModelScope.launch {
            // Pill VI/EN phải phản ánh đúng ngôn ngữ đã lưu, không phải giá trị cứng "VI".
            val stored = getSettings().first()
            appliedLanguageTag = stored.languageTag
            _uiState.update { it.copy(selectedLanguage = stored.languageTag.toLanguageCode()) }
        }
        viewModelScope.launch {
            AppErrorReporter.runReporting(LOG_TAG, "restoreSessionOnInit", {
                _uiState.update { it.copy(isRestoring = false, failure = AuthFailure.SessionRestore) }
            }) { sessions.restore() }
            sessions.observe().collect { current ->
                val willLogOut = _uiState.value.student != null && current.profile == null
                if (willLogOut) invalidateVerifyEmailRequests()
                _uiState.update {
                    val justLoggedOut = it.student != null && current.profile == null
                    it.copy(
                        isRestoring = current.isRestoring,
                        student = current.profile,
                        identifier = if (justLoggedOut) "" else it.identifier,
                        password = if (justLoggedOut) "" else it.password,
                        registeredEmail = if (justLoggedOut) "" else it.registeredEmail,
                        verifyEmailSent = if (justLoggedOut) false else it.verifyEmailSent,
                        isSendingVerifyEmail = if (justLoggedOut) false else it.isSendingVerifyEmail,
                        verifyEmailCooldownSeconds = if (justLoggedOut) 0 else it.verifyEmailCooldownSeconds,
                        rememberMe = if (current.profile != null) current.remembered else it.rememberMe,
                        failure = when {
                            current.failure != null -> AuthFailure.SessionRestore
                            current.profile != null -> null
                            else -> it.failure
                        },
                    )
                }
            }
        }
    }

    fun onAction(action: AuthAction) {
        if (_uiState.value.isSwitchingAccount && action !is AuthAction.HandleDeepLink) return
        when (action) {
            is AuthAction.SelectLanguage -> selectLanguage(action.lang)

            AuthAction.SwitchAccount -> switchAccount()

            is AuthAction.IdentifierChanged -> {
                val changed = action.value != _uiState.value.identifier
                if (changed) invalidateVerifyEmailRequests()
                _uiState.update {
                    it.copy(
                        identifier = action.value,
                        identifierError = null,
                        failure = null,
                        setupError = null,
                        forgotEmail = action.value,
                        registeredEmail = if (changed) "" else it.registeredEmail,
                        verifyEmailSent = if (changed) false else it.verifyEmailSent,
                        isSendingVerifyEmail = if (changed) false else it.isSendingVerifyEmail,
                        verifyEmailCooldownSeconds = if (changed) 0 else it.verifyEmailCooldownSeconds,
                    )
                }
            }

            is AuthAction.PasswordChanged -> _uiState.update {
                it.copy(password = action.value, passwordError = null, failure = null, setupError = null)
            }

            is AuthAction.RememberChanged -> _uiState.update { it.copy(rememberMe = action.value) }

            AuthAction.TogglePassword -> _uiState.update { it.copy(passwordVisible = !it.passwordVisible) }

            AuthAction.ForgotPassword -> openForgotPassword()

            AuthAction.DismissForgotPassword -> _uiState.update { it.copy(forgotDialogOpen = false, forgotError = null) }

            is AuthAction.ForgotEmailChanged -> _uiState.update { it.copy(forgotEmail = action.value, forgotError = null) }

            AuthAction.SubmitForgotPassword -> submitForgotPassword()

            AuthAction.Submit -> submit()

            AuthAction.Retry -> if (_uiState.value.failure == AuthFailure.SessionRestore) retryRestore() else submit()

            AuthAction.RequestGoogleSignIn -> _uiState.update {
                val canStart = googleEnabled && it.student == null && it.pendingStudentVerification == null
                if (canStart) it.copy(isSigningInWithGoogle = true, failure = null) else it
            }

            is AuthAction.GoogleIdTokenReceived -> googleSignIn(action.idToken, action.rawNonce)

            AuthAction.GoogleSignInCancelled -> _uiState.update { it.copy(isSigningInWithGoogle = false) }

            AuthAction.GoogleSignInUnavailable -> _uiState.update {
                it.copy(isSigningInWithGoogle = false, failure = AuthFailure.GoogleUnavailable)
            }

            // Next-step flow actions
            AuthAction.ContinueIdentifier -> continueIdentifier()

            is AuthAction.SelectStep -> selectStep(action.step)

            is AuthAction.NewStudentIdChanged -> _uiState.update {
                it.copy(newStudentId = action.value, setupError = null)
            }

            is AuthAction.NewStudentNameChanged -> _uiState.update {
                it.copy(newStudentName = action.value, setupError = null)
            }

            is AuthAction.NewStudentFacultyChanged -> _uiState.update {
                it.copy(newStudentFaculty = action.value, setupError = null)
            }

            is AuthAction.ConfirmPasswordChanged -> _uiState.update {
                it.copy(confirmPassword = action.value, setupError = null)
            }

            AuthAction.SubmitFirstTimeSetup -> submitFirstTimeSetup()

            AuthAction.ClearSetupNotice -> _uiState.update {
                it.copy(setupSuccessNotice = false, resetSuccessNotice = false)
            }

            // Student ID verification actions
            is AuthAction.VerificationStudentIdChanged -> _uiState.update { it.copy(verificationStudentId = action.value) }

            AuthAction.SubmitVerificationRequest -> submitVerificationRequest()

            AuthAction.RetryVerificationStatus -> retryVerificationStatus()

            // Reset password actions
            is AuthAction.ResetOtpChanged -> _uiState.update {
                it.copy(
                    resetOtp = action.value.filter(Char::isDigit).take(RECOVERY_OTP_MAX_LENGTH),
                    resetPasswordError = null,
                )
            }

            is AuthAction.ResetNewPasswordChanged -> _uiState.update { it.copy(resetNewPassword = action.value, resetPasswordError = null) }

            is AuthAction.ResetConfirmPasswordChanged -> _uiState.update { it.copy(resetConfirmPassword = action.value, resetPasswordError = null) }

            AuthAction.ToggleResetPasswordVisibility -> _uiState.update { it.copy(resetPasswordVisible = !it.resetPasswordVisible) }

            AuthAction.ToggleManualOtpInput -> _uiState.update { it.copy(showManualOtpField = !it.showManualOtpField) }

            AuthAction.SubmitResetPassword -> submitResetPassword()

            // Email verification actions
            is AuthAction.VerifyOtpChanged -> _uiState.update {
                val filteredOtp = action.value.filter(Char::isDigit).take(EMAIL_OTP_MAX_LENGTH)
                it.copy(verifyOtp = filteredOtp, verifyOtpError = null, failure = null)
            }

            AuthAction.SubmitVerifyEmailOtp -> submitVerifyEmailOtp()

            AuthAction.ResendVerificationEmail -> resendVerificationEmail()

            is AuthAction.HandleDeepLink -> handleDeepLink(action.uriString)
        }
    }

    private fun selectStep(step: AuthScreenStep) {
        if (_uiState.value.pendingStudentVerification != null) {
            switchAccount(step)
            return
        }
        val staysInRecovery = step == AuthScreenStep.ResetPassword
        if (!staysInRecovery) {
            deepLinks.cancel()
            _uiState.update { it.copy(recoveryAccessToken = null, isVerifyingAuthLink = false) }
        }
        if (step == AuthScreenStep.VerifyEmail) {
            openVerifyEmail()
            return
        }
        _uiState.update { it.withSelectedStep(step, staysInRecovery) }
    }

    private fun openForgotPassword() {
        if (_uiState.value.pendingStudentVerification != null) {
            switchAccount(openRecovery = true)
            return
        }
        _uiState.update {
            it.copy(
                forgotDialogOpen = true,
                forgotEmail = it.forgotEmail.ifEmpty { it.identifier },
                forgotError = null,
                forgotSuccessNotice = false,
            )
        }
    }

    private fun handleDeepLink(uri: String) {
        val target = AuthDeepLinkParser.parse(uri)
        if (target == AuthDeepLinkTarget.Unknown) return
        val snapshot = _uiState.value
        if (!snapshot.isSwitchingAccount && snapshot.pendingStudentVerification == null) {
            deepLinks.handle(target, _uiState, eventChannel, viewModelScope)
            return
        }
        pendingAuthLink = target
        if (!snapshot.isSwitchingAccount) switchAccount()
    }

    private fun switchAccount(
        nextStep: AuthScreenStep = AuthScreenStep.Password,
        openRecovery: Boolean = false,
    ) {
        val snapshot = _uiState.value
        val isAuthenticating = snapshot.isSigningIn || snapshot.isSigningInWithGoogle
        if (snapshot.student != null || isAuthenticating) return
        invalidateVerifyEmailRequests()
        recoveryCooldownJob?.cancel()
        verificationJob?.cancel()
        deepLinks.cancel()
        _uiState.update { it.copy(isSwitchingAccount = true, isVerifyingAuthLink = false) }
        viewModelScope.launchReporting(LOG_TAG, "switchAccount", {
            _uiState.update { it.copy(isSwitchingAccount = false, failure = AuthFailure.Unexpected) }
        }) {
            withContext(NonCancellable) { signIn.discardPendingSession() }
            val link = pendingAuthLink
            pendingAuthLink = null
            _uiState.value = AuthUiState(
                isRestoring = false,
                selectedLanguage = snapshot.selectedLanguage,
                googleSignInAvailable = snapshot.googleSignInAvailable,
                rememberMe = snapshot.rememberMe,
                screenStep = nextStep,
                forgotDialogOpen = openRecovery && link == null,
                registeredEmail = if (nextStep == AuthScreenStep.VerifyEmail) {
                    snapshot.pendingStudentVerification?.email.orEmpty()
                } else {
                    ""
                },
            )
            link?.let { deepLinks.handle(it, _uiState, eventChannel, viewModelScope) }
        }
    }

    private fun openVerifyEmail() {
        val snapshot = _uiState.value
        val email = snapshot.registeredEmail.ifBlank {
            val id = snapshot.identifier.trim()
            validator.identifierError(id)?.let { error ->
                _uiState.update { it.copy(identifierError = error) }
                return
            }
            if ('@' in id) id else "$id@ut.edu.vn"
        }
        val sameEmail = snapshot.registeredEmail.equals(email, ignoreCase = true)
        _uiState.update {
            it.copy(
                screenStep = AuthScreenStep.VerifyEmail,
                registeredEmail = email,
                verifyEmailSent = snapshot.verifyEmailSent && sameEmail,
                verifyOtp = if (sameEmail) it.verifyOtp else "",
                verifyOtpError = null,
                setupError = null,
                failure = null,
                identifierError = null,
                passwordError = null,
            )
        }
    }

    private fun continueIdentifier() {
        val snapshot = _uiState.value
        val id = snapshot.identifier.trim()
        validator.identifierError(id)?.let { error ->
            _uiState.update { it.copy(identifierError = error) }
            return
        }
        _uiState.update { it.copy(identifierError = null, failure = null, forgotEmail = id) }
        // Whether an account exists can only be decided by Supabase; do not infer it from an MSSV.
        _uiState.update { it.copy(screenStep = AuthScreenStep.Password) }
    }

    private fun retryRestore() {
        if (_uiState.value.isRestoring) return
        _uiState.update { it.copy(isRestoring = true, failure = null) }
        viewModelScope.launch {
            val restored = AppErrorReporter.runReporting(LOG_TAG, "retryRestore", {
                _uiState.update { it.copy(isRestoring = false, failure = AuthFailure.SessionRestore) }
                false
            }) {
                sessions.restore()
                true
            }
            if (!restored) return@launch
            val current = sessions.observe().first()
            _uiState.update {
                it.copy(
                    isRestoring = current.isRestoring,
                    student = current.profile,
                    failure = if (current.failure != null) AuthFailure.SessionRestore else it.failure,
                )
            }
        }
    }

    private fun submitFirstTimeSetup() {
        analytics.track(AnalyticsEvent.AUTH_SIGNUP_SUBMIT)
        val snapshot = _uiState.value
        _uiState.update { it.copy(isSigningIn = true, failure = null, setupError = null) }
        viewModelScope.launchReporting(LOG_TAG, "submitFirstTimeSetup", {
            _uiState.update { it.withSignUpFailure(AuthMessage.RegistrationFailed) }
        }) {
            val outcome = signUp(
                identifier = snapshot.identifier,
                password = snapshot.password,
                confirmPassword = snapshot.confirmPassword,
                displayName = snapshot.newStudentName,
                faculty = snapshot.newStudentFaculty,
                studentId = snapshot.newStudentId,
            )
            handleSignUpOutcome(outcome)
        }
    }

    private suspend fun handleSignUpOutcome(outcome: SignUpOutcome) {
        when (outcome) {
            is SignUpOutcome.Success -> handleSignUpSuccess(outcome)
            is SignUpOutcome.InvalidForm -> notifySignUpFailure(outcome.firstFieldMessage())
            is SignUpOutcome.DomainRestriction -> notifySignUpFailure(AuthMessage.InvalidIdentifier)
            is SignUpOutcome.EmailAlreadyExists -> notifySignUpFailure(AuthMessage.EmailAlreadyExists, null)
            SignUpOutcome.RateLimited -> notifySignUpFailure(AuthMessage.RateLimited, AuthFailure.RateLimited)
            is SignUpOutcome.Failure -> notifySignUpFailure(AuthMessage.RegistrationFailed)
        }
    }

    private suspend fun notifySignUpFailure(
        message: AuthMessage,
        failure: AuthFailure? = AuthFailure.Unexpected,
    ) {
        _uiState.update { it.withSignUpFailure(message, failure) }
        eventChannel.send(AuthEvent.GeneralMessage(message))
    }

    private fun handleSignUpSuccess(outcome: SignUpOutcome.Success) {
        if (outcome.needsEmailConfirmation) {
            val currentGeneration = verifyEmailGeneration
            _uiState.update { it.withPendingEmailVerification(outcome.email) }
            startVerifyEmailCooldown(currentGeneration)
        } else {
            _uiState.update { it.withSetupComplete() }
        }
    }

    private fun submitForgotPassword() {
        val snapshot = _uiState.value
        if (snapshot.isSendingForgot) return
        if (snapshot.forgotCooldownSeconds > 0) {
            _uiState.update { it.copy(forgotError = AuthMessage.WaitToResend) }
            return
        }
        analytics.track(AnalyticsEvent.AUTH_PASSWORD_RESET_REQUEST)
        val email = snapshot.forgotEmail.trim().ifEmpty { snapshot.identifier.trim() }
        _uiState.update { it.copy(isSendingForgot = true, forgotError = null, forgotSuccessNotice = false) }
        viewModelScope.launchReporting(LOG_TAG, "forgotPassword", {
            _uiState.update { it.copy(isSendingForgot = false, failure = AuthFailure.Unexpected) }
        }) {
            when (val outcome = forgotPassword(email)) {
                ForgotPasswordOutcome.Success -> _uiState.update {
                    it.copy(
                        isSendingForgot = false,
                        forgotSuccessNotice = true,
                        forgotDialogOpen = false,
                        forgotEmail = if ('@' in email) email else "$email@ut.edu.vn",
                        screenStep = AuthScreenStep.ResetPassword,
                        resetOtp = "",
                        resetNewPassword = "",
                        resetConfirmPassword = "",
                        resetPasswordError = null,
                        recoveryAccessToken = null,
                    )
                }

                is ForgotPasswordOutcome.InvalidEmail -> _uiState.update {
                    it.copy(isSendingForgot = false, forgotError = AuthMessage.InvalidIdentifier)
                }

                ForgotPasswordOutcome.NetworkError -> _uiState.update {
                    it.copy(isSendingForgot = false, failure = AuthFailure.NetworkError)
                }

                ForgotPasswordOutcome.RateLimited -> _uiState.update {
                    it.copy(isSendingForgot = false, forgotError = AuthMessage.RateLimited)
                }

                is ForgotPasswordOutcome.Failure -> _uiState.update {
                    it.copy(isSendingForgot = false, forgotError = AuthMessage.Unexpected)
                }
            }
            if (_uiState.value.forgotSuccessNotice) startRecoveryCooldown()
        }
    }

    private fun startRecoveryCooldown() {
        recoveryCooldownJob?.cancel()
        recoveryCooldownJob = viewModelScope.launch {
            for (seconds in 60 downTo 1) {
                _uiState.update { it.copy(forgotCooldownSeconds = seconds) }
                delay(1_000)
            }
            _uiState.update { it.copy(forgotCooldownSeconds = 0) }
        }
    }

    private fun submitVerificationRequest() {
        val snapshot = _uiState.value
        val studentId = snapshot.verificationStudentId.trim()
        if (snapshot.isSubmittingVerification || studentId.isBlank()) return
        _uiState.update { it.copy(isSubmittingVerification = true, verificationNotice = null) }
        verificationJob = viewModelScope.launchReporting(LOG_TAG, "submitVerificationRequest", {
            _uiState.update {
                it.copy(isSubmittingVerification = false, verificationNotice = AuthMessage.VerificationFailed)
            }
        }) {
            when (val outcome = submitVerification(studentId)) {
                is SubmitVerificationOutcome.Success -> handleVerificationSuccess(outcome, snapshot.rememberMe)

                SubmitVerificationOutcome.AlreadyVerified ->
                    activatePendingStudentSession(snapshot.rememberMe, AuthMessage.AlreadyVerified)

                SubmitVerificationOutcome.AlreadyTaken -> _uiState.update {
                    it.copy(
                        isSubmittingVerification = false,
                        verificationNotice = AuthMessage.StudentIdTaken,
                    )
                }

                is SubmitVerificationOutcome.InvalidStudentId -> _uiState.update {
                    it.copy(isSubmittingVerification = false, verificationNotice = AuthMessage.InvalidStudentId)
                }

                is SubmitVerificationOutcome.Failure -> _uiState.update {
                    it.copy(isSubmittingVerification = false, verificationNotice = AuthMessage.VerificationFailed)
                }
            }
        }
    }

    private suspend fun handleVerificationSuccess(
        outcome: SubmitVerificationOutcome.Success,
        rememberMe: Boolean,
    ) {
        if (outcome.status == VerificationStatus.APPROVED) {
            activatePendingStudentSession(rememberMe, AuthMessage.VerificationFailed)
        } else {
            _uiState.update {
                it.copy(
                    isSubmittingVerification = false,
                    verificationStatus = outcome.status,
                    verificationNotice = AuthMessage.VerificationPending,
                )
            }
        }
    }

    private suspend fun activatePendingStudentSession(rememberMe: Boolean, fallbackNotice: AuthMessage) {
        sessions.completePendingSession(rememberMe).fold(
            onSuccess = {
                analytics.track(AnalyticsEvent.AUTH_LOGIN_SUCCESS)
                _uiState.update {
                    it.copy(
                        isSubmittingVerification = false,
                        isCheckingVerificationStatus = false,
                        verificationStatusCheckFailed = false,
                        verificationStatus = VerificationStatus.APPROVED,
                        pendingStudentVerification = null,
                        verificationStudentId = "",
                        verificationNotice = null,
                    )
                }
            },
            onFailure = {
                _uiState.update {
                    it.copy(
                        isSubmittingVerification = false,
                        isCheckingVerificationStatus = false,
                        verificationStatusCheckFailed = true,
                        verificationStatus = VerificationStatus.APPROVED,
                        verificationNotice = fallbackNotice,
                    )
                }
            },
        )
    }

    private suspend fun enterVerificationFlow(
        notice: PendingStudentVerificationNotice,
        rememberMe: Boolean,
        registeredEmail: String? = null,
        fromOtpVerification: Boolean = false,
        fromGoogleSignIn: Boolean = false,
    ) {
        val outcome = submitVerification.checkStatus()
        _uiState.update { state ->
            val cleared = state.copy(
                isVerifyingOtp = if (fromOtpVerification) false else state.isVerifyingOtp,
                verifyOtp = if (fromOtpVerification) "" else state.verifyOtp,
                verifyOtpError = if (fromOtpVerification) null else state.verifyOtpError,
                isSigningInWithGoogle = if (fromGoogleSignIn) false else state.isSigningInWithGoogle,
                isSigningIn = false,
                rememberMe = rememberMe,
                failure = null,
                screenStep = if (fromOtpVerification || fromGoogleSignIn) AuthScreenStep.Password else state.screenStep,
                pendingStudentVerification = notice,
                registeredEmail = registeredEmail ?: state.registeredEmail,
                verificationStudentId = "",
                isCheckingVerificationStatus = false,
            )
            when (outcome) {
                is VerificationStatusOutcome.Resolved -> cleared.copy(
                    verificationStatus = outcome.status,
                    verificationStatusCheckFailed = false,
                    verificationNotice = AuthMessage.VerificationPending.takeIf {
                        outcome.status == VerificationStatus.PENDING
                    },
                )

                VerificationStatusOutcome.Failed -> cleared.copy(
                    verificationStatusCheckFailed = true,
                    verificationNotice = AuthMessage.NetworkError,
                )
            }
        }
        if (outcome is VerificationStatusOutcome.Resolved && outcome.status == VerificationStatus.APPROVED) {
            activatePendingStudentSession(rememberMe, AuthMessage.VerificationFailed)
        }
    }

    private fun retryVerificationStatus() {
        val snapshot = _uiState.value
        val notice = snapshot.pendingStudentVerification ?: return
        if (snapshot.isCheckingVerificationStatus) return
        verificationJob?.cancel()
        _uiState.update {
            it.copy(
                isCheckingVerificationStatus = true,
                verificationStatusCheckFailed = false,
                verificationNotice = null,
            )
        }
        verificationJob = viewModelScope.launchReporting(LOG_TAG, "retryVerificationStatus", {
            _uiState.update {
                it.copy(
                    isCheckingVerificationStatus = false,
                    verificationStatusCheckFailed = true,
                    verificationNotice = AuthMessage.NetworkError,
                )
            }
        }) {
            enterVerificationFlow(
                notice = notice,
                rememberMe = snapshot.rememberMe,
            )
        }
    }

    private companion object {
        const val EMAIL_OTP_MAX_LENGTH = 8
        const val RECOVERY_OTP_MAX_LENGTH = 8
        const val HTTP_TOO_MANY_REQUESTS = 429
        const val LOG_TAG = "AuthViewModel"
    }

    private fun submitResetPassword() {
        val snapshot = _uiState.value
        if (snapshot.isResettingPassword || snapshot.isVerifyingAuthLink) return
        _uiState.update { it.copy(isResettingPassword = true, resetPasswordError = null) }
        viewModelScope.launchReporting(LOG_TAG, "submitResetPassword", {
            _uiState.update { it.copy(isResettingPassword = false, failure = AuthFailure.Unexpected) }
        }) {
            when (
                val outcome = completePasswordReset(
                    email = snapshot.forgotEmail,
                    otp = snapshot.resetOtp,
                    password = snapshot.resetNewPassword,
                    confirmPassword = snapshot.resetConfirmPassword,
                    recoveryToken = snapshot.recoveryAccessToken,
                )
            ) {
                CompletePasswordResetOutcome.Success -> {
                    _uiState.update { it.withResetSuccess() }
                    eventChannel.send(AuthEvent.GeneralMessage(AuthMessage.ResetSucceeded))
                }

                CompletePasswordResetOutcome.TokenExpired -> _uiState.update {
                    it.copy(isResettingPassword = false, resetPasswordError = AuthMessage.LinkExpired)
                }

                is CompletePasswordResetOutcome.InvalidForm -> _uiState.update {
                    it.copy(isResettingPassword = false, resetPasswordError = outcome.error.toAuthMessage())
                }

                CompletePasswordResetOutcome.InvalidOtp -> _uiState.update { it.withResetInvalidOtp() }

                CompletePasswordResetOutcome.Failure -> _uiState.update {
                    it.copy(isResettingPassword = false, resetPasswordError = AuthMessage.ResetFailed)
                }
            }
        }
    }

    private fun resendVerificationEmail() {
        val snapshot = _uiState.value
        if (snapshot.isSendingVerifyEmail || snapshot.verifyEmailCooldownSeconds > 0) return
        val rawTarget = snapshot.registeredEmail
            .ifBlank { snapshot.forgotEmail.ifBlank { snapshot.identifier } }
            .trim()
        if (validator.identifierError(rawTarget) != null) {
            viewModelScope.launch {
                eventChannel.send(
                    AuthEvent.GeneralMessage(AuthMessage.InvalidIdentifier),
                )
            }
            return
        }
        val targetEmail = if ('@' in rawTarget) rawTarget else "$rawTarget@ut.edu.vn"
        val requestGeneration = verifyEmailGeneration
        _uiState.update { it.copy(isSendingVerifyEmail = true, failure = null) }
        resendJob?.cancel()
        resendJob = viewModelScope.launch {
            sendVerificationRequest(targetEmail, requestGeneration)
        }
    }

    private suspend fun sendVerificationRequest(targetEmail: String, requestGeneration: Long) {
        try {
            val redirectTo = "${BuildConfig.WEB_BASE_URL.trimEnd('/')}/auth/callback"
            supabaseRestClient.resendSignupConfirmation(targetEmail, redirectTo)
            if (requestGeneration != verifyEmailGeneration) return
            _uiState.update {
                it.copy(
                    isSendingVerifyEmail = false,
                    registeredEmail = targetEmail,
                    verifyEmailSent = true,
                    failure = null,
                )
            }
            startVerifyEmailCooldown(requestGeneration)
            eventChannel.send(
                AuthEvent.GeneralMessage(AuthMessage.VerificationEmailSent),
            )
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: com.giathinh.uthconnect.data.repository.SupabaseHttpException) {
            AppErrorReporter.warn(LOG_TAG, "Resend verification rejected with HTTP ${error.status}", error)
            val isRateLimited = error.status == HTTP_TOO_MANY_REQUESTS ||
                error.errorCode?.contains("rate_limit", ignoreCase = true) == true
            applyVerificationError(
                requestGeneration = requestGeneration,
                failure = if (isRateLimited) AuthFailure.RateLimited else AuthFailure.Unexpected,
                startCooldown = isRateLimited,
            )
        } catch (error: IOException) {
            AppErrorReporter.warn(LOG_TAG, "Resend verification failed due to I/O error", error)
            applyVerificationError(requestGeneration, AuthFailure.NetworkError)
        } catch (error: SerializationException) {
            AppErrorReporter.recordUnexpected(LOG_TAG, "Resend verification response parse error", error)
            applyVerificationError(requestGeneration, AuthFailure.Unexpected)
        } catch (error: IllegalStateException) {
            AppErrorReporter.recordUnexpected(LOG_TAG, "Resend verification unexpected state", error)
            applyVerificationError(requestGeneration, AuthFailure.Unexpected)
        } catch (error: IllegalArgumentException) {
            AppErrorReporter.recordUnexpected(LOG_TAG, "Resend verification invalid argument", error)
            applyVerificationError(requestGeneration, AuthFailure.Unexpected)
        }
    }

    private fun submitVerifyEmailOtp() {
        val snapshot = _uiState.value
        val email = snapshot.registeredEmail.trim()
        if (snapshot.isVerifyingOtp || email.isBlank()) return
        _uiState.update { it.copy(isVerifyingOtp = true, verifyOtpError = null, failure = null) }
        viewModelScope.launchReporting(LOG_TAG, "submitVerifyEmailOtp", {
            _uiState.update { it.copy(isVerifyingOtp = false, verifyOtpError = AuthMessage.Unexpected) }
        }) {
            val outcome = signIn.verifyEmailOtp(email, snapshot.verifyOtp, snapshot.rememberMe)
            if (outcome is VerifyEmailOtpOutcome.Authenticated || outcome is VerifyEmailOtpOutcome.NeedsStudentId) {
                analytics.track(AnalyticsEvent.AUTH_EMAIL_VERIFIED)
            }
            if (outcome is VerifyEmailOtpOutcome.Authenticated) {
                analytics.track(AnalyticsEvent.AUTH_LOGIN_SUCCESS)
            }
            when (outcome) {
                is VerifyEmailOtpOutcome.Authenticated -> _uiState.update {
                    it.copy(
                        isVerifyingOtp = false,
                        verifyOtp = "",
                        verifyOtpError = null,
                        screenStep = AuthScreenStep.Password,
                    )
                }

                is VerifyEmailOtpOutcome.NeedsStudentId -> enterVerificationFlow(
                    notice = PendingStudentVerificationNotice(outcome.email, outcome.displayName),
                    rememberMe = snapshot.rememberMe,
                    fromOtpVerification = true,
                )

                VerifyEmailOtpOutcome.InvalidOtp -> _uiState.update {
                    it.copy(isVerifyingOtp = false, verifyOtpError = AuthMessage.InvalidOtp)
                }

                VerifyEmailOtpOutcome.RateLimited -> _uiState.update {
                    it.copy(isVerifyingOtp = false, verifyOtpError = AuthMessage.RateLimited)
                }

                VerifyEmailOtpOutcome.NetworkError -> _uiState.update {
                    it.copy(isVerifyingOtp = false, verifyOtpError = AuthMessage.NetworkError)
                }

                VerifyEmailOtpOutcome.Failure -> _uiState.update {
                    it.copy(isVerifyingOtp = false, verifyOtpError = AuthMessage.Unexpected)
                }
            }
        }
    }

    private fun applyVerificationError(
        requestGeneration: Long,
        failure: AuthFailure,
        startCooldown: Boolean = false,
    ) {
        if (requestGeneration != verifyEmailGeneration) return
        _uiState.update { it.copy(isSendingVerifyEmail = false, failure = failure) }
        if (startCooldown) startVerifyEmailCooldown(requestGeneration)
    }

    private fun startVerifyEmailCooldown(expectedGeneration: Long = verifyEmailGeneration) {
        cooldownJob?.cancel()
        cooldownJob = viewModelScope.launch {
            for (sec in 60 downTo 1) {
                if (expectedGeneration != verifyEmailGeneration) return@launch
                _uiState.update { it.copy(verifyEmailCooldownSeconds = sec) }
                delay(1000L)
            }
            if (expectedGeneration != verifyEmailGeneration) return@launch
            _uiState.update { it.copy(verifyEmailCooldownSeconds = 0) }
        }
    }

    private fun googleSignIn(idToken: String, rawNonce: String) {
        val snapshot = _uiState.value
        val hasAccount = snapshot.student != null || snapshot.pendingStudentVerification != null
        if (!googleEnabled || snapshot.isSigningIn || hasAccount) return
        _uiState.update {
            it.copy(isSigningInWithGoogle = true, failure = null, pendingStudentVerification = null)
        }
        viewModelScope.launchReporting(LOG_TAG, "googleSignIn", {
            _uiState.update { it.copy(isSigningInWithGoogle = false, failure = AuthFailure.GoogleRejected) }
        }) {
            when (val outcome = signInWithGoogle(idToken, rawNonce)) {
                is SignInWithGoogleResult.Success -> {
                    analytics.track(AnalyticsEvent.AUTH_LOGIN_SUCCESS)
                    _uiState.update { it.copy(isSigningInWithGoogle = false, identifier = "", password = "") }
                }

                is SignInWithGoogleResult.VerificationPending -> enterVerificationFlow(
                    notice = PendingStudentVerificationNotice(outcome.email, outcome.displayName),
                    rememberMe = false,
                    fromGoogleSignIn = true,
                )

                SignInWithGoogleResult.Rejected, SignInWithGoogleResult.Unsupported -> _uiState.update {
                    it.copy(isSigningInWithGoogle = false, failure = AuthFailure.GoogleRejected)
                }
            }
        }
    }

    private fun submit() {
        val snapshot = _uiState.value
        val hasAccount = snapshot.student != null || snapshot.pendingStudentVerification != null
        if (snapshot.isRestoring || snapshot.isSigningIn || hasAccount) return
        _uiState.update { it.copy(isSigningIn = true, failure = null) }
        viewModelScope.launchReporting(LOG_TAG, "signIn", {
            _uiState.update { it.copy(isSigningIn = false, failure = AuthFailure.Unexpected) }
        }) {
            when (val outcome = signIn(snapshot.identifier, snapshot.password, snapshot.rememberMe)) {
                is SignInResult.Success -> {
                    analytics.track(AnalyticsEvent.AUTH_LOGIN_SUCCESS)
                    _uiState.update { it.withSignInSuccess() }
                }

                is SignInResult.InvalidForm -> _uiState.update {
                    it.copy(isSigningIn = false, identifierError = outcome.identifier, passwordError = outcome.password)
                }

                is SignInResult.EmailNotConfirmed -> _uiState.update {
                    it.copy(
                        isSigningIn = false,
                        screenStep = AuthScreenStep.VerifyEmail,
                        registeredEmail = outcome.email,
                        verifyEmailSent = false,
                        verifyOtp = "",
                        verifyOtpError = null,
                        failure = AuthFailure.VerificationRequired,
                    )
                }

                is SignInResult.VerificationRequired -> enterVerificationFlow(
                    notice = PendingStudentVerificationNotice(outcome.email, outcome.displayName),
                    rememberMe = snapshot.rememberMe,
                    registeredEmail = outcome.email,
                )

                SignInResult.InvalidCredentials -> {
                    _uiState.update { it.copy(isSigningIn = false, failure = AuthFailure.InvalidCredentials) }
                    eventChannel.send(AuthEvent.InvalidCredentials)
                }

                SignInResult.Failure -> _uiState.update {
                    it.copy(isSigningIn = false, failure = AuthFailure.Unexpected)
                }
            }
        }
    }

    /**
     * Pill VI/EN đổi ngôn ngữ **thật**: ghi vào store rồi báo Route dựng lại activity,
     * vì Locale áp ở `MainActivity.attachBaseContext` chứ không phải trong Compose.
     *
     * Bấm lại đúng ngôn ngữ đang bật thì chỉ giữ nguyên uiState — `recreate()` có giá
     * của nó (mất trạng thái form) nên không phát event thừa.
     */
    private fun selectLanguage(languageCode: String) {
        val tag = if (languageCode == LANGUAGE_CODE_ENGLISH) LANGUAGE_TAG_ENGLISH else LANGUAGE_TAG_VIETNAMESE
        _uiState.update { it.copy(selectedLanguage = languageCode) }
        if (tag == appliedLanguageTag) return
        viewModelScope.launch {
            updateSettings.setLanguageTag(tag)
            appliedLanguageTag = tag
            eventChannel.send(AuthEvent.LanguageChanged)
        }
    }
}

/** Mã hiển thị trên pill ("VI"/"EN") tương ứng với BCP-47 tag đã lưu. */
private fun String.toLanguageCode(): String = when (this) {
    LANGUAGE_TAG_ENGLISH -> LANGUAGE_CODE_ENGLISH
    else -> LANGUAGE_CODE_VIETNAMESE
}

/**
 * Cài đặt không trạng thái, chỉ phục vụ constructor tiện lợi của [AuthViewModel] trong
 * test: đọc trả mặc định, ghi bỏ qua — test assert `uiState`, không cần giá trị đã lưu.
 */
private object NoopSettingsRepository : SettingsRepository {
    override fun getSettings(): Flow<AppSettings> = flowOf(AppSettings())
    override fun currentLanguageTag(): String = LANGUAGE_TAG_VIETNAMESE
    override suspend fun updateTuitionReminder(enabled: Boolean): Unit = Unit
    override suspend fun updateTrainingPointNotif(enabled: Boolean): Unit = Unit
    override suspend fun setLanguageTag(languageTag: String): Unit = Unit
    override suspend fun setThemeMode(themeMode: ThemeMode): Unit = Unit
}

private fun PasswordResetFormError.toAuthMessage(): AuthMessage = when (this) {
    PasswordResetFormError.RequiredPassword -> AuthMessage.PasswordRequired
    PasswordResetFormError.WeakPassword -> AuthMessage.PasswordWeak
    PasswordResetFormError.RequiredConfirmation -> AuthMessage.PasswordConfirmationRequired
    PasswordResetFormError.Mismatch -> AuthMessage.PasswordMismatch
}

private fun SignUpOutcome.InvalidForm.firstFieldMessage(): AuthMessage = when {
    nameError != null -> AuthMessage.NameRequired
    emailError != null -> AuthMessage.InvalidIdentifier
    studentIdError != null -> AuthMessage.InvalidStudentId
    passwordError != null -> AuthMessage.SignupPasswordShort
    else -> AuthMessage.PasswordMismatch
}

private const val VERIFY_EMAIL_COOLDOWN_SECONDS = 60

private fun AuthUiState.withSignUpFailure(
    message: AuthMessage,
    failure: AuthFailure? = AuthFailure.Unexpected,
): AuthUiState = copy(isSigningIn = false, failure = failure, setupError = message)

private fun AuthUiState.withPendingEmailVerification(email: String): AuthUiState = copy(
    isSigningIn = false,
    screenStep = AuthScreenStep.VerifyEmail,
    registeredEmail = email,
    verifyEmailSent = true,
    verifyEmailCooldownSeconds = VERIFY_EMAIL_COOLDOWN_SECONDS,
    verifyOtp = "",
    verifyOtpError = null,
    setupError = null,
)

private fun AuthUiState.withSetupComplete(): AuthUiState = copy(
    isSigningIn = false,
    screenStep = AuthScreenStep.Password,
    setupSuccessNotice = true,
    resetSuccessNotice = false,
    setupError = null,
    password = "",
    confirmPassword = "",
    newStudentId = "",
    failure = null,
)

private fun AuthUiState.withResetSuccess(): AuthUiState = copy(
    isResettingPassword = false,
    resetSuccessNotice = true,
    setupSuccessNotice = false,
    screenStep = AuthScreenStep.Password,
    resetNewPassword = "",
    resetConfirmPassword = "",
    resetOtp = "",
    recoveryAccessToken = null,
    showManualOtpField = false,
    forgotEmail = "",
)

private fun AuthUiState.withResetInvalidOtp(): AuthUiState = copy(
    isResettingPassword = false,
    resetPasswordError = AuthMessage.InvalidOtp,
    showManualOtpField = if (recoveryAccessToken == null) true else showManualOtpField,
)

private fun AuthUiState.withSignInSuccess(): AuthUiState = copy(
    isSigningIn = false,
    password = "",
    identifierError = null,
    passwordError = null,
    setupSuccessNotice = false,
    resetSuccessNotice = false,
)

private fun AuthUiState.withSelectedStep(step: AuthScreenStep, staysInRecovery: Boolean): AuthUiState {
    val clearPassword = screenStep != step &&
        (step == AuthScreenStep.FirstTimeSetup || screenStep == AuthScreenStep.FirstTimeSetup)
    return copy(
        screenStep = step,
        password = if (clearPassword) "" else password,
        confirmPassword = if (clearPassword) "" else confirmPassword,
        resetOtp = if (staysInRecovery) resetOtp else "",
        resetNewPassword = if (staysInRecovery) resetNewPassword else "",
        resetConfirmPassword = if (staysInRecovery) resetConfirmPassword else "",
        resetPasswordError = null,
        setupError = null,
        setupSuccessNotice = false,
        resetSuccessNotice = false,
        failure = null,
        identifierError = null,
        passwordError = null,
    )
}
