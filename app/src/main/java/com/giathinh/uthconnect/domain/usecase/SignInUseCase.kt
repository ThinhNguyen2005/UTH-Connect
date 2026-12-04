package com.giathinh.uthconnect.domain.usecase

import com.giathinh.uthconnect.domain.model.StudentProfile
import com.giathinh.uthconnect.domain.repository.AuthRepository
import com.giathinh.uthconnect.domain.repository.EmailNotConfirmedException
import com.giathinh.uthconnect.domain.repository.EmailOtpVerificationResult
import com.giathinh.uthconnect.domain.repository.SessionRepository
import com.giathinh.uthconnect.domain.repository.StudentVerificationRequiredException
import com.giathinh.uthconnect.domain.repository.isOtpExpiredCode
import com.giathinh.uthconnect.domain.repository.isRateLimitedError
import com.giathinh.uthconnect.domain.validation.LoginFieldError
import com.giathinh.uthconnect.domain.validation.LoginValidator
import java.io.IOException
import javax.inject.Inject

/** Kiểm tra dữ liệu trước khi gọi kho xác thực. */
class SignInUseCase @Inject constructor(
    private val auth: AuthRepository,
    private val session: SessionRepository,
) {
    private val validator = LoginValidator()

    suspend fun discardPendingSession() = auth.signOut()

    suspend operator fun invoke(identifier: String, password: String, remember: Boolean): SignInResult {
        val idError = validator.identifierError(identifier)
        val passwordError = validator.passwordError(password)
        if (idError != null || passwordError != null) {
            return SignInResult.InvalidForm(idError, passwordError)
        }
        return auth.authenticate(identifier.trim(), password).fold(
            onSuccess = { student ->
                if (student == null) {
                    SignInResult.InvalidCredentials
                } else {
                    session.start(student, remember)
                    SignInResult.Success(student)
                }
            },
            onFailure = { error ->
                when (error) {
                    is EmailNotConfirmedException -> SignInResult.EmailNotConfirmed(error.email)

                    is StudentVerificationRequiredException ->
                        SignInResult.VerificationRequired(error.email, error.displayName)

                    else -> SignInResult.Failure
                }
            },
        )
    }

    suspend fun verifyEmailOtp(email: String, otp: String, remember: Boolean): VerifyEmailOtpOutcome {
        val trimmedOtp = otp.trim()
        if (trimmedOtp.length !in EMAIL_OTP_MIN_LENGTH..EMAIL_OTP_MAX_LENGTH || !trimmedOtp.all(Char::isDigit)) {
            return VerifyEmailOtpOutcome.InvalidOtp
        }
        return session.verifyEmailOtp(email.trim(), trimmedOtp).fold(
            onSuccess = { result ->
                when (result) {
                    is EmailOtpVerificationResult.Authenticated -> {
                        session.start(result.profile, remember)
                        VerifyEmailOtpOutcome.Authenticated(result.profile)
                    }

                    is EmailOtpVerificationResult.VerificationRequired ->
                        VerifyEmailOtpOutcome.NeedsStudentId(result.email, result.displayName)
                }
            },
            onFailure = { error ->
                val msg = error.message.orEmpty()
                when {
                    error is IOException -> VerifyEmailOtpOutcome.NetworkError

                    error.isRateLimitedError() ->
                        VerifyEmailOtpOutcome.RateLimited

                    error.isOtpExpiredCode() ||
                        msg.contains("otp", ignoreCase = true) ||
                        msg.contains("expired", ignoreCase = true) ||
                        msg.contains("token", ignoreCase = true) ->
                        VerifyEmailOtpOutcome.InvalidOtp

                    else -> VerifyEmailOtpOutcome.Failure
                }
            },
        )
    }

    private companion object {
        const val EMAIL_OTP_MIN_LENGTH = 6
        const val EMAIL_OTP_MAX_LENGTH = 8
    }
}

sealed interface VerifyEmailOtpOutcome {
    data class Authenticated(val student: StudentProfile) : VerifyEmailOtpOutcome
    data class NeedsStudentId(val email: String, val displayName: String) : VerifyEmailOtpOutcome
    data object InvalidOtp : VerifyEmailOtpOutcome
    data object RateLimited : VerifyEmailOtpOutcome
    data object NetworkError : VerifyEmailOtpOutcome
    data object Failure : VerifyEmailOtpOutcome
}

sealed interface SignInResult {
    data class Success(val student: StudentProfile) : SignInResult
    data class InvalidForm(
        val identifier: LoginFieldError?,
        val password: LoginFieldError?,
    ) : SignInResult
    data object InvalidCredentials : SignInResult
    data class EmailNotConfirmed(val email: String) : SignInResult
    data class VerificationRequired(val email: String, val displayName: String) : SignInResult
    data object Failure : SignInResult
}
