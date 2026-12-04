package com.giathinh.uthconnect.domain.validation

/** Chấp nhận MSSV 8–12 chữ số hoặc email sinh viên thuộc hệ thống giáo dục (.edu.vn). */
class LoginValidator {
    private val studentIdPattern = Regex("^[0-9]{8,12}$")
    private val universityEmailPattern = Regex(
        "^[A-Za-z0-9._%+\\-]+@(?:[A-Za-z0-9-]+\\.)+edu\\.vn$",
        RegexOption.IGNORE_CASE,
    )

    fun identifierError(raw: String): LoginFieldError? {
        val input = raw.trim()
        return when {
            input.isEmpty() -> LoginFieldError.Required
            studentIdPattern.matches(input) || universityEmailPattern.matches(input) -> null
            else -> LoginFieldError.InvalidIdentifier
        }
    }

    fun isUniversityEmail(email: String): Boolean = universityEmailPattern.matches(email.trim())
    fun isValidStudentId(studentId: String): Boolean = studentIdPattern.matches(studentId.trim())

    fun passwordError(password: String): LoginFieldError? = if (password.isBlank()) LoginFieldError.Required else null
}

enum class LoginFieldError { Required, InvalidIdentifier }
