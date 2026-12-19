package com.giathinh.uthconnect.presentation.publishannouncement

import androidx.compose.runtime.Immutable
import com.giathinh.uthconnect.domain.model.AnnouncementCoverImage
import com.giathinh.uthconnect.domain.model.AnnouncementRecipient
import com.giathinh.uthconnect.domain.model.NotificationCategory

enum class PublishAnnouncementScope { GENERAL, PERSONAL }
enum class PublishAnnouncementAccess { LOADING, ALLOWED, DENIED }
enum class RecipientLookupFailure { NOT_FOUND, UNAVAILABLE }

@Immutable
data class PublishAnnouncementUiState(
    val access: PublishAnnouncementAccess = PublishAnnouncementAccess.LOADING,
    val organizerOnly: Boolean = false,
    val scope: PublishAnnouncementScope = PublishAnnouncementScope.GENERAL,
    val title: String = "",
    val summary: String = "",
    val content: String = "",
    val coverImage: AnnouncementCoverImage? = null,
    val isPreparingCover: Boolean = false,
    val coverImageFailed: Boolean = false,
    val category: NotificationCategory = NotificationCategory.GENERAL,
    val recipientQuery: String = "",
    val recipient: AnnouncementRecipient? = null,
    val isLookingUp: Boolean = false,
    val lookupFailure: RecipientLookupFailure? = null,
    val showConfirmation: Boolean = false,
    val isPublishing: Boolean = false,
    val publishFailed: Boolean = false,
    val published: Boolean = false,
) {
    val canPublish: Boolean
        get() {
            val hasText = title.isNotBlank() && content.isNotBlank()
            val hasAudience = scope == PublishAnnouncementScope.GENERAL || recipient != null
            val isBusy = isPublishing || isPreparingCover
            return hasText && hasAudience && !isBusy
        }

    val recipientLabel: String
        get() = recipient?.let { match ->
            listOfNotNull(match.displayName.takeIf(String::isNotBlank), match.studentId)
                .joinToString(" · ")
                .ifBlank { recipientQuery }
        }.orEmpty()
}
