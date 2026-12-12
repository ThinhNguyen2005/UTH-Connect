package com.giathinh.uthconnect.presentation.auth.contract

import androidx.annotation.StringRes
import com.giathinh.uthconnect.R

enum class AuthMessage(@StringRes val labelRes: Int) {
    InvalidIdentifier(R.string.auth_invalid_identifier),
    Unexpected(R.string.auth_error_unexpected),
    NetworkError(R.string.auth_network_error),
    RateLimited(R.string.auth_forgot_rate_limit),
    WaitToResend(R.string.auth_wait_to_resend),
    VerificationPending(R.string.auth_verification_status_pending),
    AlreadyVerified(R.string.auth_student_already_verified),
    StudentIdTaken(R.string.auth_student_id_taken),
    InvalidStudentId(R.string.auth_student_id_invalid),
    VerificationFailed(R.string.auth_verification_submit_failed),
    ResetSucceeded(R.string.auth_reset_success),
    LinkExpired(R.string.auth_reset_token_expired),
    InvalidLink(R.string.auth_invalid_link),
    RecoveryVerified(R.string.auth_recovery_email_verified_title),
    EmailVerified(R.string.auth_email_verification_complete),
    VerificationEmailSent(R.string.auth_verify_email_sent),
    PasswordRequired(R.string.auth_reset_password_required),
    PasswordWeak(R.string.auth_password_policy),
    PasswordConfirmationRequired(R.string.auth_reset_confirmation_required),
    PasswordMismatch(R.string.auth_password_mismatch),
    InvalidOtp(R.string.auth_reset_otp_invalid),
    ResetFailed(R.string.auth_reset_failed),
    NameRequired(R.string.auth_name_required),
    RegistrationFailed(R.string.auth_registration_failed),
    EmailAlreadyExists(R.string.auth_email_already_exists),
    SignupPasswordShort(R.string.auth_signup_password_short),
}
