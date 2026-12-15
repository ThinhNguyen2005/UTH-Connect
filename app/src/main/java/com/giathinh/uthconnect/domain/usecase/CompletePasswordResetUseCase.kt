package com.giathinh.uthconnect.domain.usecase

import com.giathinh.uthconnect.domain.repository.AuthRepository
import com.giathinh.uthconnect.domain.repository.isOtpExpiredCode
import com.giathinh.uthconnect.domain.validation.LoginValidator
import javax.inject.Inject

sealed interface CompletePasswordResetOutcome {
    data object Success : CompletePasswordResetOutcome
    data class InvalidForm(val error: PasswordResetFormError) : CompletePasswordResetOutcome
    data object InvalidOtp : CompletePasswordResetOutcome
    data object TokenExpired : CompletePasswordResetOutcome
    data object Failure : CompletePasswordResetOutcome
}

enum class PasswordResetFormError { RequiredPassword, WeakPassword, RequiredConfirmation, Mismatch }

class CompletePasswordResetUseCase @Inject constructor(
    private val authRepository: AuthRepository,
) {
    suspend operator fun invoke(
        email: String,
        otp: String,
        password: String,
        confirmPassword: String,
        recoveryToken: String? = null,
    ): CompletePasswordResetOutcome {
        val formError = validateForm(password.trim(), confirmPassword.trim(), email.trim(), otp.trim(), recoveryToken)
        if (formError != null) return formError

        return authRepository.completePasswordReset(
            email = email.trim(),
            otp = otp.trim(),
            newPassword = password.trim(),
            recoveryToken = recoveryToken,
        ).fold(
            onSuccess = { CompletePasswordResetOutcome.Success },
            onFailure = { error ->
                val msg = error.message.orEmpty()
                val expiredOrInvalid = error.isOtpExpiredCode() ||
                    msg.contains("expired", ignoreCase = true) ||
                    msg.contains("invalid", ignoreCase = true)
                if (expiredOrInvalid) {
                    CompletePasswordResetOutcome.TokenExpired
                } else {
                    CompletePasswordResetOutcome.Failure
                }
            },
        )
    }

    private fun validateForm(
        password: String,
        confirm: String,
        email: String,
        otp: String,
        token: String?,
    ): CompletePasswordResetOutcome? {
        val formError = when {
            password.isBlank() -> PasswordResetFormError.RequiredPassword
            !isStrongPassword(password) -> PasswordResetFormError.WeakPassword
            confirm.isBlank() -> PasswordResetFormError.RequiredConfirmation
            password != confirm -> PasswordResetFormError.Mismatch
            else -> null
        }
        val validOtp = LoginValidator().isUniversityEmail(email) && otp.matches(Regex("[0-9]{6,8}"))
        return when {
            formError != null -> CompletePasswordResetOutcome.InvalidForm(formError)
            token.isNullOrBlank() && !validOtp -> CompletePasswordResetOutcome.InvalidOtp
            else -> null
        }
    }

    private fun isStrongPassword(password: String): Boolean = password.length in 8..64 &&
        password.none(Char::isWhitespace) &&
        password.any(Char::isUpperCase) &&
        password.any(Char::isLowerCase) &&
        password.any(Char::isDigit) &&
        password.any { !it.isLetterOrDigit() && !it.isWhitespace() }
}
