package com.giathinh.uthconnect.domain.usecase

import com.giathinh.uthconnect.domain.repository.SessionRepository
import javax.inject.Inject

/** Authenticated profile-side session management. */
class ManageStudentSessionUseCase @Inject constructor(
    private val sessions: SessionRepository,
) {
    suspend fun signOut() = sessions.signOut()
}
