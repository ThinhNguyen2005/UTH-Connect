package com.giathinh.uthconnect.domain.usecase

import com.giathinh.uthconnect.domain.repository.AnnouncementRepository
import com.giathinh.uthconnect.domain.repository.SessionRepository
import com.giathinh.uthconnect.domain.repository.StudentSession
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import javax.inject.Inject

class SetAnnouncementPinnedUseCase @Inject constructor(
    private val repository: AnnouncementRepository,
    private val sessions: SessionRepository,
) {
    fun observePermission() = sessions.session.map { it.canPin() }.distinctUntilChanged()

    suspend operator fun invoke(id: String, pinned: Boolean): Result<Unit> {
        if (!sessions.session.value.canPin()) {
            return Result.failure(IllegalStateException("The current session cannot pin announcements"))
        }
        return repository.setPinned(id, pinned)
    }

    private fun StudentSession.canPin(): Boolean = !isRestoring && profile?.role?.canPublishAnnouncements == true
}
