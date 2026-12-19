package com.giathinh.uthconnect.domain.usecase

import com.giathinh.uthconnect.domain.model.AnnouncementAudience
import com.giathinh.uthconnect.domain.model.AnnouncementDraft
import com.giathinh.uthconnect.domain.model.AnnouncementRecipient
import com.giathinh.uthconnect.domain.model.NotificationCategory
import com.giathinh.uthconnect.domain.model.StudentProfile
import com.giathinh.uthconnect.domain.model.UserRole
import com.giathinh.uthconnect.domain.repository.AnnouncementPublishingRepository
import com.giathinh.uthconnect.domain.repository.SessionRepository
import javax.inject.Inject

class PublishAnnouncementUseCase @Inject constructor(
    private val repository: AnnouncementPublishingRepository,
    private val sessions: SessionRepository,
) {
    fun observeSession() = sessions.session

    suspend fun findRecipient(publisherEmail: String, identifier: String): Result<AnnouncementRecipient?> {
        if (publisher(publisherEmail)?.role?.canSendPersonalAnnouncements != true) return Result.failure(denied())
        return repository.findRecipient(identifier.trim())
    }

    suspend fun publish(publisherEmail: String, draft: AnnouncementDraft): Result<Unit> {
        val author = publisher(publisherEmail) ?: return Result.failure(denied())
        val normalized = draft.copy(title = draft.title.trim(), content = draft.content.trim())
        return if (isValidDraft(author, normalized)) {
            repository.publish(normalized, author.displayName.ifBlank { author.email })
        } else {
            invalidDraft()
        }
    }

    private fun isValidDraft(author: StudentProfile, draft: AnnouncementDraft): Boolean = when {
        draft.title.isEmpty() || draft.content.isEmpty() -> false
        draft.coverImage != null && draft.audience != AnnouncementAudience.Campus -> false
        draft.category == NotificationCategory.ALL -> false
        author.role == UserRole.ORGANIZER && !isOrganizerDraft(draft) -> false
        else -> true
    }

    private fun isOrganizerDraft(draft: AnnouncementDraft) = draft.audience == AnnouncementAudience.Campus &&
        draft.category == NotificationCategory.ACTIVITIES

    private fun invalidDraft() = Result.failure<Unit>(
        IllegalArgumentException("Nội dung thông báo không hợp lệ"),
    )

    private fun publisher(email: String): StudentProfile? = sessions.session.value
        .takeUnless { it.isRestoring }
        ?.profile
        ?.takeIf { it.email == email && it.role.canPublishAnnouncements }

    private fun denied() = IllegalStateException("Phiên hiện tại không có quyền đăng thông báo")
}
