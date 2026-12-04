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

    /** Only invoke after Android BiometricPrompt returned successful authentication. */
    suspend fun enableBiometric(studentId: String)
    suspend fun disableBiometric()

    /** Default implementation for backward compatibility; biometric login is removed from Auth UI. */
    suspend fun unlockWithBiometric() = Unit

    /** Removes both remembered and biometric sign-in grants for this device. */
    suspend fun signOut()
}

data class StudentSession(
    val isRestoring: Boolean = true,
    val profile: StudentProfile? = null,
    val remembered: Boolean = false,
    val failure: SessionFailure? = null,
    /** A pending biometric credential; does NOT mean the user is authenticated. */
    val biometricStudentId: String? = null,
)

enum class SessionFailure { RestoreFailed, WriteFailed }
