package com.giathinh.uthconnect.domain.usecase

import com.giathinh.uthconnect.domain.repository.AuthRepository
import com.giathinh.uthconnect.domain.repository.EmailAlreadyRegisteredException
import com.giathinh.uthconnect.domain.repository.HttpStatusError
import com.giathinh.uthconnect.domain.repository.isRateLimitedError
import com.giathinh.uthconnect.domain.validation.LoginValidator
import javax.inject.Inject

sealed interface SignUpOutcome {
    data class Success(val needsEmailConfirmation: Boolean, val email: String) : SignUpOutcome
    data class InvalidForm(
        val nameError: String? = null,
        val emailError: String? = null,
        val studentIdError: String? = null,
        val passwordError: String? = null,
        val confirmError: String? = null,
    ) : SignUpOutcome
    data class DomainRestriction(val email: String) : SignUpOutcome
    data class EmailAlreadyExists(val email: String) : SignUpOutcome
    data object RateLimited : SignUpOutcome
    data class Failure(val message: String) : SignUpOutcome
}

class SignUpUseCase @Inject constructor(
    private val authRepository: AuthRepository,
) {
    private val validator = LoginValidator()

    @Suppress("LongParameterList")
    suspend operator fun invoke(
        identifier: String,
        password: String,
        confirmPassword: String,
        displayName: String,
        faculty: String,
        studentId: String = "",
    ): SignUpOutcome {
        val trimmedName = displayName.trim()
        val email = resolveEmail(identifier.trim())
        val trimmedPassword = password.trim()
        val trimmedConfirm = confirmPassword.trim()
        val trimmedFaculty = faculty.trim().ifEmpty { "Chưa cập nhật" }
        val trimmedStudentId = studentId.trim()

        validateForm(trimmedName, email, trimmedStudentId, trimmedPassword, trimmedConfirm)?.let {
            return it
        }

        return authRepository.signUp(
            email = email,
            password = trimmedPassword,
            displayName = trimmedName,
            faculty = trimmedFaculty,
            studentId = trimmedStudentId.ifEmpty { null },
        ).fold(
            onSuccess = { result ->
                SignUpOutcome.Success(
                    needsEmailConfirmation = result.needsEmailConfirmation,
                    email = result.email,
                )
            },
            onFailure = { error -> mapFailure(email, error) },
        )
    }

    private fun resolveEmail(trimmedIdentifier: String): String = when {
        '@' in trimmedIdentifier -> trimmedIdentifier
        validator.isValidStudentId(trimmedIdentifier) -> "$trimmedIdentifier@ut.edu.vn"
        else -> trimmedIdentifier
    }

    private fun validateForm(
        name: String,
        email: String,
        studentId: String,
        password: String,
        confirmPassword: String,
    ): SignUpOutcome.InvalidForm? {
        val nameError = if (name.isBlank()) "Vui lòng nhập họ và tên" else null
        val emailError = if (!validator.isUniversityEmail(email)) "Chỉ chấp nhận email sinh viên (.edu.vn)" else null
        val studentIdError = if (studentId.isNotEmpty() && !validator.isValidStudentId(studentId)) {
            "MSSV phải gồm 8–12 chữ số"
        } else {
            null
        }
        val passwordError = if (password.length < MIN_PASSWORD_LENGTH) "Mật khẩu phải có ít nhất 6 ký tự" else null
        val confirmError = if (password != confirmPassword) "Mật khẩu xác nhận không khớp" else null
        val hasError = listOf(nameError, emailError, studentIdError, passwordError, confirmError).any { it != null }
        return if (hasError) {
            SignUpOutcome.InvalidForm(
                nameError = nameError,
                emailError = emailError,
                studentIdError = studentIdError,
                passwordError = passwordError,
                confirmError = confirmError,
            )
        } else {
            null
        }
    }

    private fun mapFailure(email: String, error: Throwable): SignUpOutcome {
        val code = (error as? HttpStatusError)?.errorCode.orEmpty()
        val msg = error.message.orEmpty()
        return when {
            error is EmailAlreadyRegisteredException ||
                code.equals("user_already_exists", ignoreCase = true) ||
                msg.contains("user_already_exists", ignoreCase = true) ||
                msg.contains("User already registered", ignoreCase = true) ->
                SignUpOutcome.EmailAlreadyExists(email)

            error.isRateLimitedError() ->
                SignUpOutcome.RateLimited

            msg.contains("DOMAIN_RESTRICTION", ignoreCase = true) ->
                SignUpOutcome.DomainRestriction(email)

            else -> SignUpOutcome.Failure(msg.ifEmpty { "Đăng ký thất bại" })
        }
    }

    private companion object {
        const val MIN_PASSWORD_LENGTH = 6
    }
}
