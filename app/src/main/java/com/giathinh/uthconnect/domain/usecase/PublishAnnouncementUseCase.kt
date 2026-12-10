package com.giathinh.uthconnect.domain.usecase

import com.giathinh.uthconnect.domain.model.AnnouncementAudience
import com.giathinh.uthconnect.domain.model.AnnouncementDraft
import com.giathinh.uthconnect.domain.model.AnnouncementRecipient
import com.giathinh.uthconnect.domain.model.NotificationCategory
import com.giathinh.uthconnect.domain.model.StudentProfile
import com.giathinh.uthconnect.domain.repository.AnnouncementPublishingRepository
import com.giathinh.uthconnect.domain.repository.SessionRepository
import javax.inject.Inject

class PublishAnnouncementUseCase @Inject constructor(
    private val repository: AnnouncementPublishingRepository,
    private val sessions: SessionRepository,
) {
    fun observeSession() = sessions.session

    suspend fun findRecipient(publisherEmail: String, identifier: String): Result<AnnouncementRecipient?> {
        if (publisher(publisherEmail) == null) return Result.failure(denied())
        return repository.findRecipient(identifier.trim())
    }

    suspend fun publish(publisherEmail: String, draft: AnnouncementDraft): Result<Unit> {
        val author = publisher(publisherEmail) ?: return Result.failure(denied())
        val normalized = draft.copy(title = draft.title.trim(), content = draft.content.trim())
        val hasText = normalized.title.isNotEmpty() && normalized.content.isNotEmpty()
        val hasValidCoverScope = normalized.coverImage == null || normalized.audience == AnnouncementAudience.Campus
        return if (hasText && hasValidCoverScope && normalized.category != NotificationCategory.ALL) {
            repository.publish(normalized, author.displayName.ifBlank { author.email })
        } else {
            Result.failure(IllegalArgumentException("Nội dung thông báo không hợp lệ"))
        }
    }

    private fun publisher(email: String): StudentProfile? = sessions.session.value
        .takeUnless { it.isRestoring }
        ?.profile
        ?.takeIf { it.email == email && it.role.canPublishAnnouncements }

    private fun denied() = IllegalStateException("Phiên hiện tại không có quyền đăng thông báo")
}
