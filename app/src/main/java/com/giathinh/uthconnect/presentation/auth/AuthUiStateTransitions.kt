package com.giathinh.uthconnect.presentation.auth

import com.giathinh.uthconnect.domain.usecase.PasswordResetFormError
import com.giathinh.uthconnect.domain.usecase.SignUpOutcome
import com.giathinh.uthconnect.presentation.auth.contract.AuthFailure
import com.giathinh.uthconnect.presentation.auth.contract.AuthMessage
import com.giathinh.uthconnect.presentation.auth.contract.AuthScreenStep
import com.giathinh.uthconnect.presentation.auth.contract.AuthUiState

private const val VERIFY_EMAIL_COOLDOWN_SECONDS = 60

internal fun PasswordResetFormError.toAuthMessage(): AuthMessage = when (this) {
    PasswordResetFormError.RequiredPassword -> AuthMessage.PasswordRequired
    PasswordResetFormError.WeakPassword -> AuthMessage.PasswordWeak
    PasswordResetFormError.RequiredConfirmation -> AuthMessage.PasswordConfirmationRequired
    PasswordResetFormError.Mismatch -> AuthMessage.PasswordMismatch
}

internal fun SignUpOutcome.InvalidForm.firstFieldMessage(): AuthMessage = when {
    nameError != null -> AuthMessage.NameRequired
    emailError != null -> AuthMessage.InvalidIdentifier
    studentIdError != null -> AuthMessage.InvalidStudentId
    passwordError != null -> AuthMessage.SignupPasswordShort
    else -> AuthMessage.PasswordMismatch
}

internal fun AuthUiState.withSignUpFailure(
    message: AuthMessage,
    failure: AuthFailure? = AuthFailure.Unexpected,
): AuthUiState = copy(isSigningIn = false, failure = failure, setupError = message)

internal fun AuthUiState.withPendingEmailVerification(email: String): AuthUiState = copy(
    isSigningIn = false,
    screenStep = AuthScreenStep.VerifyEmail,
    registeredEmail = email,
    verifyEmailSent = true,
    verifyEmailCooldownSeconds = VERIFY_EMAIL_COOLDOWN_SECONDS,
    verifyOtp = "",
    verifyOtpError = null,
    setupError = null,
)

internal fun AuthUiState.withSetupComplete(): AuthUiState = copy(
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

internal fun AuthUiState.withResetSuccess(): AuthUiState = copy(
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

internal fun AuthUiState.withResetInvalidOtp(): AuthUiState = copy(
    isResettingPassword = false,
    resetPasswordError = AuthMessage.InvalidOtp,
    showManualOtpField = if (recoveryAccessToken == null) true else showManualOtpField,
)

internal fun AuthUiState.withSignInSuccess(): AuthUiState = copy(
    isSigningIn = false,
    password = "",
    identifierError = null,
    passwordError = null,
    setupSuccessNotice = false,
    resetSuccessNotice = false,
)

internal fun AuthUiState.withSelectedStep(step: AuthScreenStep, staysInRecovery: Boolean): AuthUiState {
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

internal fun AuthUiState.canStartGoogleSignIn(): Boolean {
    val activeAuthBusy = isRestoring || isSigningIn || isSigningInWithGoogle || isSwitchingAccount
    val recoveryBusy = isVerifyingOtp || isResettingPassword || isVerifyingAuthLink
    val hasAccount = student != null || pendingStudentVerification != null
    return !activeAuthBusy && !recoveryBusy && !hasAccount
}
