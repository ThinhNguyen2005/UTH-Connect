package com.giathinh.uthconnect.domain.repository

import com.giathinh.uthconnect.domain.model.NotificationCategory
import com.giathinh.uthconnect.domain.model.PostNotification
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow

data class InboxReadSnapshot(
    val userId: String,
    val readIds: Set<String>,
)

data class InboxSyncStatus(
    val userId: String,
    val requestId: Long,
    val isSyncing: Boolean,
)

/**
 * Interface Repository quản lý Bảng tin & Thông báo Nhà trường.
 * Phục vụ KAN-28 (Đức Dịch Viết).
 */
interface NotificationRepository {
    /** Lấy newsfeed bảng tin, có thể lọc theo danh mục */
    fun getNewsfeed(category: NotificationCategory = NotificationCategory.ALL): Flow<List<PostNotification>>

    /** Lấy chi tiết một thông báo */
    suspend fun getNotificationDetail(notificationId: String): Result<PostNotification?>

    /** Loads the signed-in user's persistent notification inbox. */
    fun getInbox(): Flow<List<PostNotification>> = getNewsfeed(NotificationCategory.ALL)

    /** Observes cached rows and reports the remote outcome of this subscription only. */
    fun observeInbox(onRemoteSync: (Result<Unit>) -> Unit): Flow<List<PostNotification>> = getInbox()

    /** Emits synchronization errors while the local inbox cache remains observed. */
    val inboxSyncErrors: Flow<String?>
        get() = emptyFlow()

    /** Emits read IDs confirmed by a successful remote sync or write, never optimistic cache state. */
    val inboxReadSnapshots: Flow<InboxReadSnapshot>
        get() = emptyFlow()

    /** Reports completion of the initial/refresh sync independently of immediate cache emissions. */
    val inboxSyncStatus: Flow<InboxSyncStatus?>
        get() = emptyFlow()

    /** Marks one inbox notification as read. */
    suspend fun markInboxNotificationRead(notificationId: String, expectedUserId: String): Result<Unit>

    /** Marks all notifications for the expected account as read across both inbox tabs. */
    suspend fun markAllInboxNotificationsRead(expectedUserId: String): Result<Unit>

    /** Hides one notification for the signed-in user without deleting a shared source row. */
    suspend fun dismissNotification(notificationId: String): Result<Unit> = Result.success(Unit)

    /** Loads one persistent inbox item for notification-tap navigation. */
    @Suppress("MaxLineLength")
    suspend fun getInboxNotification(notificationId: String): Result<PostNotification?> = getNotificationDetail(notificationId)

    /** Loads detail from the server, bypassing local cache for a user-requested refresh. */
    suspend fun refreshInboxNotification(
        notificationId: String,
    ): Result<PostNotification?> = getInboxNotification(notificationId)
}
