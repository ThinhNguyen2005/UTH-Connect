package com.giathinh.uthconnect.presentation.publishannouncement

import com.giathinh.uthconnect.domain.model.NotificationCategory

sealed interface PublishAnnouncementAction {
    data class SelectScope(val scope: PublishAnnouncementScope) : PublishAnnouncementAction
    data class EditTitle(val value: String) : PublishAnnouncementAction
    data class EditSummary(val value: String) : PublishAnnouncementAction
    data class EditContent(val value: String) : PublishAnnouncementAction
    data object RemoveCover : PublishAnnouncementAction
    data class SelectCategory(val category: NotificationCategory) : PublishAnnouncementAction
    data class EditRecipient(val value: String) : PublishAnnouncementAction
    data object FindRecipient : PublishAnnouncementAction
    data object RequestConfirmation : PublishAnnouncementAction
    data object CloseConfirmation : PublishAnnouncementAction
    data object Confirm : PublishAnnouncementAction
}
