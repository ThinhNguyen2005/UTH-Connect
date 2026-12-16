package com.giathinh.uthconnect.domain.repository

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOf

interface UserNotificationRepository {
    val unreadCount: StateFlow<Int>

    val currentUserId: String? get() = null

    val userIds: Flow<String?> get() = flowOf(currentUserId)

    suspend fun refreshUnreadCount(): Result<Int>

    /** Keeps the unread badge in sync for the active foreground account. */
    suspend fun observeUnreadCount(userId: String) = Unit

    /** Schedules a badge refresh in the signed-in session scope after a read mutation. */
    fun scheduleUnreadCountRefresh() = Unit

    /** Clears account-scoped state when the signed-in navigation scope ends. */
    fun clearUnreadCount() = Unit

    fun beginBadgeRead(userId: String, notificationId: String)

    fun finishBadgeRead(userId: String, notificationId: String, confirmed: Boolean)
}
