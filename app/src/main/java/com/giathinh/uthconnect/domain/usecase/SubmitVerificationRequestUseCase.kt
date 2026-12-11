package com.giathinh.uthconnect.domain.usecase

import com.giathinh.uthconnect.domain.repository.AuthRepository
import com.giathinh.uthconnect.domain.repository.VerificationStatus
import com.giathinh.uthconnect.domain.validation.LoginValidator
import javax.inject.Inject

sealed interface VerificationStatusOutcome {
    data class Resolved(val status: VerificationStatus?) : VerificationStatusOutcome
    data object Failed : VerificationStatusOutcome
}

sealed interface SubmitVerificationOutcome {
    data class Success(
        val requestId: String,
        val status: VerificationStatus = VerificationStatus.PENDING,
    ) : SubmitVerificationOutcome
    data class InvalidStudentId(val message: String) : SubmitVerificationOutcome
    data object AlreadyVerified : SubmitVerificationOutcome
    data object AlreadyTaken : SubmitVerificationOutcome
    data class Failure(val message: String) : SubmitVerificationOutcome
}

class SubmitVerificationRequestUseCase @Inject constructor(
    private val authRepository: AuthRepository,
) {
    private val validator = LoginValidator()

    suspend fun checkStatus(): VerificationStatusOutcome = authRepository.checkVerificationStatus().fold(
        onSuccess = { VerificationStatusOutcome.Resolved(it) },
        onFailure = { error ->
            if (error is UnsupportedOperationException) {
                VerificationStatusOutcome.Resolved(null)
            } else {
                VerificationStatusOutcome.Failed
            }
        },
    )

    suspend operator fun invoke(rawStudentId: String): SubmitVerificationOutcome {
        val studentId = rawStudentId.trim()
        if (!validator.isValidStudentId(studentId)) {
            return SubmitVerificationOutcome.InvalidStudentId("Mã số sinh viên phải gồm 8 đến 12 chữ số")
        }

        return authRepository.submitVerificationRequest(studentId).fold(
            onSuccess = { result ->
                SubmitVerificationOutcome.Success(result.requestId, result.status)
            },
            onFailure = { error ->
                val msg = error.message.orEmpty()
                when {
                    msg.contains("STUDENT_ALREADY_VERIFIED", ignoreCase = true) ->
                        SubmitVerificationOutcome.AlreadyVerified

                    msg.contains("STUDENT_ID_ALREADY_TAKEN", ignoreCase = true) || msg.contains("23505") ->
                        SubmitVerificationOutcome.AlreadyTaken

                    msg.contains("INVALID_STUDENT_ID", ignoreCase = true) ->
                        SubmitVerificationOutcome.InvalidStudentId("Mã số sinh viên không hợp lệ")

                    else ->
                        SubmitVerificationOutcome.Failure(msg.ifEmpty { "Gửi yêu cầu thất bại" })
                }
            },
        )
    }
}
