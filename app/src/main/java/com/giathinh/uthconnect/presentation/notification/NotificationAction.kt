package com.giathinh.uthconnect.presentation.notification

import com.giathinh.uthconnect.domain.model.NotificationCategory

/**
 * Các hành động từ người dùng trên màn hình Thông Báo (MVI).
 */
sealed interface NotificationAction {
    /** Quay lại màn hình trước. */
    data object Back : NotificationAction

    /** Đánh dấu tất cả thông báo là đã đọc. */
    data object MarkAllAsRead : NotificationAction

    data class SelectTab(val tab: NotificationTab) : NotificationAction

    /** Chọn một tab danh mục bộ lọc. Null = Tất cả. */
    data class SelectCategory(val category: NotificationCategory?) : NotificationAction

    /** Bấm vào một thông báo để đọc chi tiết và đánh dấu đã đọc. */
    data class ClickNotification(val notificationId: String) : NotificationAction

    /** Làm mới danh sách thông báo. */
    data object Refresh : NotificationAction

    data object RetryInbox : NotificationAction

    /** Loads a notification opened directly from an FCM tap. */
    data class LoadDetail(
        val notificationId: String,
        val selectTab: Boolean = false,
        val markRead: Boolean = true,
    ) : NotificationAction

    data object CollapseNotification : NotificationAction

    /** Refreshes the currently open notification from the server. */
    data class RefreshDetail(val notificationId: String) : NotificationAction

    /** Retries inbox read-status updates that previously failed. */
    data object RetryReadMutations : NotificationAction

    /** Dismisses a notification for the current account. */
    data class DismissNotification(val notificationId: String) : NotificationAction
}
