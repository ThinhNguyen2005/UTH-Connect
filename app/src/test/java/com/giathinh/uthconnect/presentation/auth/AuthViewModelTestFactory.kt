package com.giathinh.uthconnect.presentation.auth

import com.giathinh.uthconnect.domain.model.AppSettings
import com.giathinh.uthconnect.domain.model.LANGUAGE_TAG_VIETNAMESE
import com.giathinh.uthconnect.domain.model.StudentProfile
import com.giathinh.uthconnect.domain.model.ThemeMode
import com.giathinh.uthconnect.domain.repository.AuthRepository
import com.giathinh.uthconnect.domain.repository.SettingsRepository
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
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

private object TestNoopSettingsRepository : SettingsRepository {
    override fun getSettings(): Flow<AppSettings> = flowOf(AppSettings())
    override fun currentLanguageTag(): String = LANGUAGE_TAG_VIETNAMESE
    override suspend fun updateTuitionReminder(enabled: Boolean): Unit = Unit
    override suspend fun updateTrainingPointNotif(enabled: Boolean): Unit = Unit
    override suspend fun setLanguageTag(languageTag: String): Unit = Unit
    override suspend fun setThemeMode(themeMode: ThemeMode): Unit = Unit
}

private object TestNoopAuthRepository : AuthRepository {
    override suspend fun authenticate(
        identifier: String,
        password: String,
    ): Result<StudentProfile?> = Result.success(null)

    override suspend fun findStudent(studentId: String): Result<StudentProfile?> = Result.success(null)

    override suspend fun changePassword(
        studentId: String,
        oldPassword: String,
        newPassword: String,
    ): Result<Boolean> = Result.success(false)
}

internal fun createTestAuthViewModel(
    signIn: SignInUseCase,
    sessions: AccessStudentSessionUseCase,
    signInWithGoogle: SignInWithGoogleUseCase,
): AuthViewModel = AuthViewModel(
    signIn = signIn,
    sessions = sessions,
    signInWithGoogle = signInWithGoogle,
    signUp = SignUpUseCase(TestNoopAuthRepository),
    forgotPassword = ForgotPasswordUseCase(TestNoopAuthRepository),
    completePasswordReset = CompletePasswordResetUseCase(TestNoopAuthRepository),
    submitVerification = SubmitVerificationRequestUseCase(TestNoopAuthRepository),
    resendSignupConfirmation = ResendSignupConfirmationUseCase(TestNoopAuthRepository),
    verifyEmailTokenHash = VerifyEmailTokenHashUseCase(TestNoopAuthRepository),
    getSettings = GetSettingsUseCase(TestNoopSettingsRepository),
    updateSettings = UpdateSettingsUseCase(TestNoopSettingsRepository),
)
