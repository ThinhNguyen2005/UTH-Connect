package com.giathinh.uthconnect.presentation.publishannouncement

import androidx.compose.runtime.Immutable
import com.giathinh.uthconnect.domain.model.AnnouncementRecipient
import com.giathinh.uthconnect.domain.model.NotificationCategory

enum class PublishAnnouncementScope { GENERAL, PERSONAL }
enum class PublishAnnouncementAccess { LOADING, ALLOWED, DENIED }
enum class RecipientLookupFailure { NOT_FOUND, UNAVAILABLE }

@Immutable
data class PublishAnnouncementUiState(
    val access: PublishAnnouncementAccess = PublishAnnouncementAccess.LOADING,
    val scope: PublishAnnouncementScope = PublishAnnouncementScope.GENERAL,
    val title: String = "",
    val content: String = "",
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
            return hasText && hasAudience && !isPublishing
        }

    val recipientLabel: String
        get() = recipient?.let { match ->
            listOfNotNull(match.displayName.takeIf(String::isNotBlank), match.studentId)
                .joinToString(" · ")
                .ifBlank { recipientQuery }
        }.orEmpty()
}
