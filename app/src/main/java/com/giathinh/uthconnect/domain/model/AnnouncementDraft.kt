package com.giathinh.uthconnect.domain.model

data class AnnouncementRecipient(
    val id: String,
    val displayName: String,
    val studentId: String?,
)

sealed interface AnnouncementAudience {
    data object Campus : AnnouncementAudience
    data class Personal(val recipient: AnnouncementRecipient) : AnnouncementAudience
}

data class AnnouncementDraft(
    val title: String,
    val content: String,
    val category: NotificationCategory,
    val audience: AnnouncementAudience,
)
