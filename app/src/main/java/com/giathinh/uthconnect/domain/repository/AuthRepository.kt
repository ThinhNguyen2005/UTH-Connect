package com.giathinh.uthconnect.domain.repository

import com.giathinh.uthconnect.domain.model.StudentProfile

// The added auth-link operations share the same provider and session lifecycle as these auth operations.
@Suppress("TooManyFunctions")
interface AuthRepository {
    suspend fun authenticate(identifier: String, password: String): Result<StudentProfile?>
    suspend fun findStudent(studentId: String): Result<StudentProfile?>

    /** False if old password does not match. Result.failure means storage failure. */
    suspend fun changePassword(studentId: String, oldPassword: String, newPassword: String): Result<Boolean>
    suspend fun signOut() {}

    /**
     * Registers a new student account.
     */
    suspend fun signUp(
        email: String,
        password: String,
        displayName: String,
        faculty: String,
        studentId: String? = null,
    ): Result<SignUpResult> = Result.failure(UnsupportedOperationException("signUp not implemented"))

    /**
     * Sends password recovery instructions to the student email.
     */
    suspend fun sendPasswordReset(email: String): Result<Unit> = Result.failure(UnsupportedOperationException("sendPasswordReset not implemented"))

    /** Sends a signup confirmation email to an existing account. */
    suspend fun resendSignupConfirmation(email: String): Result<Unit> = Result.failure(UnsupportedOperationException("resendSignupConfirmation not implemented"))

    /** Verifies a provider token hash and returns any short-lived recovery token without persisting it. */
    suspend fun verifyEmailTokenHash(tokenHash: String, type: String): Result<VerifiedEmailLink> = Result.failure(UnsupportedOperationException("verifyEmailTokenHash not implemented"))

    /** Verify a recovery OTP or token with the provider before changing a password. */
    suspend fun completePasswordReset(
        email: String,
        otp: String,
        newPassword: String,
        recoveryToken: String? = null,
    ): Result<Unit> = Result.failure(UnsupportedOperationException("completePasswordReset not implemented"))

    /**
     * Submits a student ID verification request.
     */
    suspend fun submitVerificationRequest(studentId: String): Result<VerificationRequestResult> = Result.failure(UnsupportedOperationException("submitVerificationRequest not implemented"))

    /**
     * Checks the latest student ID verification request status.
     */
    suspend fun checkVerificationStatus(): Result<VerificationStatus?> = Result.failure(UnsupportedOperationException("checkVerificationStatus not implemented"))

    /**
     * Redeems a Google ID token from Credential Manager for a Supabase session and returns the
     * verified student profile behind it.
     *
     * The failure is part of the contract, not noise:
     * [StudentVerificationRequiredException] means the identity exists but no administrator has
     * confirmed its MSSV, so every student RPC still refuses it — callers must show a pending
     * state instead of a generic error. Backends without Google support fail with
     * [GoogleSignInUnsupportedException].
     */
    suspend fun authenticateWithGoogle(idToken: String, rawNonce: String): Result<StudentProfile> = Result.failure(GoogleSignInUnsupportedException())
}

data class SignUpResult(val needsEmailConfirmation: Boolean, val email: String)
data class VerifiedEmailLink(val recoveryToken: String?)
enum class VerificationStatus { PENDING, APPROVED, REJECTED }
data class VerificationRequestResult(val requestId: String, val status: VerificationStatus)

sealed interface EmailOtpVerificationResult {
    data class Authenticated(val profile: StudentProfile) : EmailOtpVerificationResult
    data class VerificationRequired(val email: String, val displayName: String) : EmailOtpVerificationResult
}

/** Thrown when signup is attempted for an already confirmed email. */
class EmailAlreadyRegisteredException(val email: String) : IllegalStateException("Email đã được đăng ký trước đó")

/** Thrown when password login fails because the user's email has not been confirmed yet. */
class EmailNotConfirmedException(val email: String) : IllegalStateException("Email chưa được xác thực")

/** Thrown when an identity has no verified MSSV yet. */
class StudentVerificationRequiredException(
    val email: String,
    val displayName: String,
) : IllegalStateException("Chưa bổ sung MSSV")

/** Thrown by backends that do not offer Google sign-in (demo data, Firebase). */
class GoogleSignInUnsupportedException : IllegalStateException("Google Sign-In requires the Supabase backend")

/** Thrown when an account does not belong to the .edu.vn student domain. */
class DomainRestrictionException(
    val email: String,
) : IllegalArgumentException("Chỉ chấp nhận tài khoản Google sinh viên (.edu.vn, ví dụ @ut.edu.vn)")

/** Transport-agnostic HTTP error metadata implemented by data-layer HTTP exceptions. */
interface HttpStatusError {
    val status: Int
    val errorCode: String?
}

internal const val HTTP_FORBIDDEN = 403
internal const val HTTP_TOO_MANY_REQUESTS = 429

internal fun Throwable.isRateLimitedError(): Boolean {
    val http = this as? HttpStatusError
    val code = http?.errorCode.orEmpty()
    val msg = message.orEmpty()
    return http?.status == HTTP_TOO_MANY_REQUESTS ||
        code.equals("over_email_send_rate_limit", ignoreCase = true) ||
        code.contains("rate_limit", ignoreCase = true) ||
        msg.contains("429", ignoreCase = true) ||
        msg.contains("rate limit", ignoreCase = true) ||
        msg.contains("rate_limit", ignoreCase = true) ||
        msg.contains("over_email_send_rate_limit", ignoreCase = true)
}

internal fun Throwable.isOtpExpiredCode(): Boolean {
    val http = this as? HttpStatusError
    val code = http?.errorCode.orEmpty()
    val msg = message.orEmpty()
    return http?.status == HTTP_FORBIDDEN ||
        code.equals("otp_expired", ignoreCase = true) ||
        msg.contains("otp_expired", ignoreCase = true)
}
