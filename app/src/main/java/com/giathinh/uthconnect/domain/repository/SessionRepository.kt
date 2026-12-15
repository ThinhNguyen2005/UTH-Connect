package com.giathinh.uthconnect.domain.repository

import com.giathinh.uthconnect.domain.model.StudentProfile
import kotlinx.coroutines.flow.StateFlow

interface SessionRepository {
    val session: StateFlow<StudentSession>
    suspend fun restore()
    suspend fun start(profile: StudentProfile, remember: Boolean)
    suspend fun completePendingSession(
        remember: Boolean,
    ): Result<StudentProfile> = Result.failure(UnsupportedOperationException("Not implemented"))

    suspend fun verifyEmailOtp(
        email: String,
        otp: String,
    ): Result<EmailOtpVerificationResult> = Result.failure(UnsupportedOperationException("Not implemented"))
    suspend fun updateProfile(profile: StudentProfile)

    /** Removes the remembered sign-in session for this device. */
    suspend fun signOut()
}

data class StudentSession(
    val isRestoring: Boolean = true,
    val profile: StudentProfile? = null,
    val remembered: Boolean = false,
    val failure: SessionFailure? = null,
)

enum class SessionFailure { RestoreFailed, WriteFailed }
