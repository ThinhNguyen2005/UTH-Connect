package com.giathinh.uthconnect.domain.repository

import com.giathinh.uthconnect.domain.model.StudentProfile

interface StudentContactRepository {
    /** Null omits a field from the patch. An empty string clears it. */
    suspend fun updateContact(
        studentId: String,
        phone: String?,
        personalEmail: String?,
        currentAddress: String?,
        major: String?,
    ): Result<StudentProfile>
}
