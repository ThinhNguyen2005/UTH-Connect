package com.giathinh.uthconnect.domain.usecase

import com.giathinh.uthconnect.domain.repository.SessionRepository
import com.giathinh.uthconnect.domain.repository.StudentContactRepository
import com.giathinh.uthconnect.domain.validation.ContactValidation
import com.giathinh.uthconnect.domain.validation.StudentContactValidator
import javax.inject.Inject

sealed interface UpdateContactResult {
    data class InvalidForm(val validation: ContactValidation) : UpdateContactResult
    data object NoSession : UpdateContactResult
    data object Success : UpdateContactResult
    data object Failed : UpdateContactResult
}

class UpdateStudentContactUseCase @Inject constructor(
    private val contacts: StudentContactRepository,
    private val session: SessionRepository,
) {
    private val validator = StudentContactValidator()
    suspend operator fun invoke(phone: String, email: String, address: String, major: String): UpdateContactResult {
        val student = session.session.value.profile ?: return UpdateContactResult.NoSession
        val newPhone = phone.trim().takeUnless { it == student.phoneNumber.trim() }
        val newEmail = email.trim().takeUnless { it == student.personalEmail.trim() }
        val newAddress = address.trim().takeUnless { it == student.currentAddress.trim() }
        val newMajor = major.trim().takeUnless { it == student.major.trim() }
        val validation = validator.validate(
            newPhone.orEmpty(),
            newEmail.orEmpty(),
            newAddress.orEmpty(),
            newMajor.orEmpty(),
        )
        return when {
            !validation.valid -> UpdateContactResult.InvalidForm(validation)

            listOf(newPhone, newEmail, newAddress, newMajor).all { it == null } -> UpdateContactResult.Success

            else -> contacts.updateContact(student.studentId, newPhone, newEmail, newAddress, newMajor).fold(
                onSuccess = { profile ->
                    session.updateProfile(profile)
                    UpdateContactResult.Success
                },
                onFailure = { UpdateContactResult.Failed },
            )
        }
    }
}
