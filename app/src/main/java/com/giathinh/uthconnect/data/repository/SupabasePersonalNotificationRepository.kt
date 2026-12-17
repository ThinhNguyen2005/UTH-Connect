package com.giathinh.uthconnect.data.repository

import com.giathinh.uthconnect.domain.repository.UserNotificationRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import javax.inject.Inject
import javax.inject.Singleton

private const val BADGE_REFRESH_RETRY_DELAY_MS = 1_000L

@Singleton
class SupabasePersonalNotificationRepository @Inject constructor(
    private val client: SupabaseRestClient,
    private val badgeChanges: SupabaseNotificationBadgeChanges,
) : UserNotificationRepository {
    private val mutableUnreadCount = MutableStateFlow(0)
    private val countMutex = Mutex()
    private val badgeRefreshScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val badgeLock = Any()
    private var badgeRefreshJob: Job? = null
    private var countOwnerId: String? = null
    private var confirmedUnreadCount = 0
    private var badgeVersion = 0L
    private val pendingBadgeReads = mutableSetOf<String>()

    override val unreadCount = mutableUnreadCount.asStateFlow()
    override val currentUserId: String? get() = client.userIdOrNull
    override val userIds = client.userIds

    override suspend fun refreshUnreadCount(): Result<Int> = refreshUnreadCount(currentUserId)

    override suspend fun observeUnreadCount(userId: String) {
        badgeChanges.observe(userId).collect { refreshUnreadCountWithRetry(userId) }
    }

    private suspend fun refreshUnreadCountWithRetry(userId: String) {
        if (refreshUnreadCount(userId).isSuccess || currentUserId != userId) return
        delay(BADGE_REFRESH_RETRY_DELAY_MS)
        if (currentUserId == userId) refreshUnreadCount(userId)
    }

    private suspend fun refreshUnreadCount(expectedUserId: String?): Result<Int> = countMutex.withLock {
        suspendResult {
            val userId = requireNotNull(expectedUserId)
            val requestVersion = synchronized(badgeLock) {
                check(currentUserId == userId) { "Supabase session changed" }
                resetCountForUser(userId)
                badgeVersion
            }
            val count = client.rpc("count_unread_user_notifications", buildJsonObject {}, expectedUserId = userId)
                .jsonPrimitive.content.toInt()
            synchronized(badgeLock) {
                // An RPC may already include a read that is still pending locally.
                if (badgeVersion == requestVersion && pendingBadgeReads.isEmpty() && currentUserId == userId) {
                    confirmedUnreadCount = count
                    publishBadgeCount()
                }
            }
            count
        }
    }

    override fun beginBadgeRead(userId: String, notificationId: String) {
        synchronized(badgeLock) {
            if (currentUserId != userId) return
            resetCountForUser(userId)
            if (pendingBadgeReads.add(notificationId)) {
                badgeVersion++
                publishBadgeCount()
            }
        }
    }

    override fun finishBadgeRead(userId: String, notificationId: String, confirmed: Boolean) {
        synchronized(badgeLock) {
            if (countOwnerId != userId || !pendingBadgeReads.remove(notificationId)) return
            if (confirmed) confirmedUnreadCount = (confirmedUnreadCount - 1).coerceAtLeast(0)
            badgeVersion++
            publishBadgeCount()
        }
    }

    override fun scheduleUnreadCountRefresh() {
        val expectedUserId = currentUserId ?: return
        synchronized(badgeLock) {
            badgeRefreshJob?.cancel()
            badgeRefreshJob = badgeRefreshScope.launch {
                refreshUnreadCountWithRetry(expectedUserId)
            }
        }
    }

    override fun clearUnreadCount() {
        synchronized(badgeLock) {
            badgeRefreshJob?.cancel()
            badgeRefreshJob = null
            resetCountForUser(null)
        }
    }

    private fun resetCountForUser(userId: String?) {
        if (countOwnerId == userId) return
        countOwnerId = userId
        badgeVersion++
        pendingBadgeReads.clear()
        confirmedUnreadCount = 0
        publishBadgeCount()
    }

    private fun publishBadgeCount() {
        mutableUnreadCount.value = (confirmedUnreadCount - pendingBadgeReads.size).coerceAtLeast(0)
    }
}
