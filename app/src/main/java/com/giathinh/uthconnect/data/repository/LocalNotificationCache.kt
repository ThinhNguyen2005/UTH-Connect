package com.giathinh.uthconnect.data.repository

import android.content.Context
import android.content.SharedPreferences
import com.giathinh.uthconnect.domain.model.NotificationCategory
import com.giathinh.uthconnect.domain.model.PostNotification
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import javax.inject.Inject
import javax.inject.Singleton

/** Persistent, account-scoped inbox cache shared by the UI and Firebase service. */
@Singleton
@Suppress("TooManyFunctions")
class LocalNotificationCache @Inject constructor(
    @ApplicationContext context: Context,
) {
    private val preferences: SharedPreferences =
        context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
    private val lock = Any()
    private val states = mutableMapOf<String, MutableStateFlow<List<PostNotification>>>()
    private val pendingReadIds = mutableMapOf<String, MutableSet<String>>()

    fun observe(userId: String): Flow<List<PostNotification>> = stateFor(userId).asStateFlow()

    fun current(userId: String): List<PostNotification> = synchronized(lock) {
        stateFor(userId).value
    }

    fun replaceFromServer(
        userId: String,
        remote: List<PostNotification>,
        serverDismissedKeys: Set<String> = emptySet(),
    ) {
        synchronized(lock) {
            val state = stateFor(userId)
            val existing = state.value.associateBy { it.cacheKey() }
            val remoteKeys = remote.mapTo(mutableSetOf()) { it.cacheKey() }
            val hiddenIds = dismissedIds(userId)
            val merged = (
                remote.filterNot { item ->
                    item.id in hiddenIds || item.cacheKey() in serverDismissedKeys ||
                        item.isDismissedBySourceIds(hiddenIds)
                }.map { serverItem ->
                    val cached = existing[serverItem.cacheKey()]
                    val cachedSource = serverItem.sourceId
                        ?.takeIf {
                            serverItem.sourceTable == INBOX_TABLE && serverItem.sourceOriginTable == "notifications"
                        }
                        ?.let { sourceId -> existing["notifications:$sourceId"] }
                    val pendingForUser = pendingReadIds[userId].orEmpty()
                    val cachedReadAt = cached?.takeIf { it.id in pendingForUser }?.readAt
                        ?: cachedSource?.takeIf { it.id in pendingForUser }?.readAt
                    if (cachedReadAt != null && serverItem.readAt == null) {
                        serverItem.copy(readAt = cachedReadAt)
                    } else {
                        serverItem
                    }
                } + state.value.filter { item ->
                    item.sourceTable == INBOX_TABLE &&
                        item.cacheKey() !in remoteKeys &&
                        item.cacheKey() !in serverDismissedKeys &&
                        item.id !in hiddenIds &&
                        !item.isDismissedBySource(serverDismissedKeys) &&
                        !item.isDismissedBySourceIds(hiddenIds)
                }
                )
                .distinctBy { it.cacheKey() }
                .sortedByDescending(PostNotification::publishedAt)
                .take(MAX_CACHED_ITEMS)
            val visibleCacheIds = merged.mapTo(mutableSetOf()) { it.id }
            retainConfirmedReadIds(
                userId,
                remote.filter { it.readAt != null && it.id in visibleCacheIds }.mapTo(mutableSetOf()) { it.id },
            )
            publish(userId, state, merged)
        }
    }

    fun upsertFromPush(userId: String, item: PostNotification) {
        synchronized(lock) {
            val state = stateFor(userId)
            val hiddenIds = dismissedIds(userId)
            if (item.id in hiddenIds || item.isDismissedBySourceIds(hiddenIds)) return
            val existing = state.value.firstOrNull { it.cacheKey() == item.cacheKey() }
            val cachedItem = existing?.copy(readAt = existing.readAt ?: item.readAt) ?: item
            val updated = (listOf(cachedItem) + state.value.filterNot { it.cacheKey() == item.cacheKey() })
                .sortedByDescending(PostNotification::publishedAt)
                .take(MAX_CACHED_ITEMS)
            publish(userId, state, updated)
        }
    }

    fun replaceFromServerItem(userId: String, item: PostNotification) {
        synchronized(lock) {
            val state = stateFor(userId)
            val hiddenIds = dismissedIds(userId)
            if (item.id in hiddenIds || item.isDismissedBySourceIds(hiddenIds)) return
            val existing = state.value.firstOrNull { it.cacheKey() == item.cacheKey() }
            val pendingRead = item.id in pendingReadIds[userId].orEmpty()
            val freshItem = item.copy(readAt = existing?.readAt?.takeIf { pendingRead } ?: item.readAt)
            val updated = (listOf(freshItem) + state.value.filterNot { it.cacheKey() == item.cacheKey() })
                .sortedByDescending(PostNotification::publishedAt)
                .take(MAX_CACHED_ITEMS)
            publish(userId, state, updated)
        }
    }

    fun markRead(userId: String, notificationId: String) {
        synchronized(lock) {
            val state = stateFor(userId)
            pendingReadIds.getOrPut(userId) { mutableSetOf() }.add(notificationId)
            publish(
                userId,
                state,
                state.value.map { item ->
                    if (item.id == notificationId) {
                        item.copy(readAt = item.readAt ?: System.currentTimeMillis())
                    } else {
                        item
                    }
                },
            )
        }
    }

    fun markAllRead(userId: String) {
        synchronized(lock) {
            val now = System.currentTimeMillis()
            val state = stateFor(userId)
            pendingReadIds.getOrPut(userId) { mutableSetOf() }.addAll(state.value.map { it.id })
            publish(userId, state, state.value.map { it.copy(readAt = it.readAt ?: now) })
        }
    }

    fun restoreReadState(userId: String, notificationId: String, readAt: Long?) {
        synchronized(lock) {
            pendingReadIds[userId]?.remove(notificationId)
            val state = stateFor(userId)
            publish(
                userId,
                state,
                state.value.map { item -> if (item.id == notificationId) item.copy(readAt = readAt) else item },
            )
        }
    }

    fun dismiss(userId: String, notificationId: String) {
        synchronized(lock) {
            val state = stateFor(userId)
            val dismissed = dismissedIds(userId) + notificationId
            preferences.edit().putString(dismissedKey(userId), JSONArray(dismissed.toList()).toString()).apply()
            publish(
                userId,
                state,
                state.value.filterNot {
                    it.id == notificationId || it.isDismissedBySourceIds(dismissed)
                },
            )
        }
    }

    fun restore(userId: String, item: PostNotification) {
        synchronized(lock) {
            val dismissed = dismissedIds(userId) - item.id
            preferences.edit().putString(dismissedKey(userId), JSONArray(dismissed.toList()).toString()).apply()
            val state = stateFor(userId)
            publish(
                userId,
                state,
                (listOf(item) + state.value.filterNot { it.cacheKey() == item.cacheKey() })
                    .sortedByDescending(PostNotification::publishedAt),
            )
        }
    }

    fun dismissedIds(userId: String): Set<String> = synchronized(lock) {
        runCatching {
            val array = JSONArray(preferences.getString(dismissedKey(userId), "[]"))
            (0 until array.length()).mapTo(mutableSetOf()) { array.getString(it) }
        }.getOrDefault(emptySet())
    }

    fun isLocallyDismissed(userId: String, item: PostNotification): Boolean = synchronized(lock) {
        val hiddenIds = dismissedIds(userId)
        item.id in hiddenIds || item.isDismissedBySourceIds(hiddenIds)
    }

    fun confirmedReadIds(userId: String): Set<String> = synchronized(lock) {
        runCatching {
            val array = JSONArray(preferences.getString(confirmedReadKey(userId), "[]"))
            (0 until array.length()).mapTo(mutableSetOf()) { array.getString(it) }
        }.getOrDefault(emptySet())
    }

    fun confirmRead(userId: String, notificationIds: Set<String>) {
        if (notificationIds.isEmpty()) return
        synchronized(lock) {
            val visibleIds = stateFor(userId).value.mapTo(mutableSetOf(), PostNotification::id)
            val current = confirmedReadIds(userId)
            val confirmed = (current + notificationIds).intersect(visibleIds)
            pendingReadIds[userId]?.removeAll(notificationIds)
            if (confirmed != current) {
                preferences.edit().putString(confirmedReadKey(userId), JSONArray(confirmed.toList()).toString()).apply()
            }
        }
    }

    private fun retainConfirmedReadIds(userId: String, visibleServerReadIds: Set<String>) {
        val current = confirmedReadIds(userId)
        val retained = current.intersect(visibleServerReadIds)
        if (retained != current) {
            preferences.edit().putString(confirmedReadKey(userId), JSONArray(retained.toList()).toString()).apply()
        }
    }

    private fun stateFor(userId: String): MutableStateFlow<List<PostNotification>> = synchronized(lock) {
        states.getOrPut(userId) { MutableStateFlow(readItems(userId)) }
    }

    private fun publish(
        userId: String,
        state: MutableStateFlow<List<PostNotification>>,
        items: List<PostNotification>,
    ) {
        state.value = items
        preferences.edit().putString(
            cacheKey(userId),
            JSONArray().apply {
                items.forEach { put(it.toJson()) }
            }.toString(),
        ).apply()
    }

    private fun readItems(userId: String): List<PostNotification> = runCatching {
        val array = JSONArray(preferences.getString(cacheKey(userId), "[]"))
        val hiddenIds = dismissedIds(userId)
        (0 until array.length()).mapNotNull { index ->
            runCatching { array.getJSONObject(index).toPostNotification() }.getOrNull()
        }.filterNot { it.id in hiddenIds || it.isDismissedBySourceIds(hiddenIds) }
    }.getOrDefault(emptyList())

    private fun PostNotification.toJson() = JSONObject().apply {
        put("id", id)
        put("title", title)
        put("summary", summary)
        put("content", content)
        put("category", category.name)
        put("author", author)
        put("publishedAt", publishedAt)
        put("isPinned", isPinned)
        put("attachmentUrl", attachmentUrl)
        put("imageUrl", imageUrl)
        put("targetType", targetType)
        put("targetId", targetId)
        put("readAt", readAt)
        put("sourceTable", sourceTable)
        put("recipientId", recipientId)
        put("isCampusWide", isCampusWide)
        put("sourceId", sourceId)
        put("sourceOriginTable", sourceOriginTable)
    }

    private fun JSONObject.toPostNotification() = PostNotification(
        id = getString("id"),
        title = optString("title"),
        summary = optString("summary"),
        content = optString("content"),
        category = NotificationCategory.fromString(optString("category")),
        author = optString("author"),
        publishedAt = optLong("publishedAt"),
        isPinned = optBoolean("isPinned"),
        attachmentUrl = optString("attachmentUrl").takeUnless(String::isBlank),
        imageUrl = optString("imageUrl").takeUnless(String::isBlank),
        targetType = optString("targetType").takeUnless(String::isBlank),
        targetId = optString("targetId").takeUnless(String::isBlank),
        readAt = if (isNull("readAt")) null else optLong("readAt").takeIf { it > 0 },
        sourceTable = optString("sourceTable", INBOX_TABLE),
        recipientId = optString("recipientId").takeUnless(String::isBlank),
        isCampusWide = optBoolean("isCampusWide"),
        sourceId = optString("sourceId").takeUnless(String::isBlank),
        sourceOriginTable = optString("sourceOriginTable").takeUnless(String::isBlank),
    )

    private fun PostNotification.cacheKey(): String = "$sourceTable:$id"

    private fun PostNotification.isDismissedBySource(dismissedKeys: Set<String>): Boolean {
        val isInboxNotification = sourceTable == INBOX_TABLE
        val isAnnouncementSource = sourceOriginTable == "notifications"
        val sourceIsDismissed = sourceId?.let { "notifications:$it" in dismissedKeys } == true
        return isInboxNotification && isAnnouncementSource && sourceIsDismissed
    }

    private fun PostNotification.isDismissedBySourceIds(dismissedIds: Set<String>): Boolean {
        val isInboxNotification = sourceTable == INBOX_TABLE
        val isNotificationSource = sourceOriginTable == "notifications"
        val sourceIdIsDismissed = sourceId?.let { it in dismissedIds } == true
        return isInboxNotification && isNotificationSource && sourceIdIsDismissed
    }

    private fun cacheKey(userId: String) = "items_$userId"

    private fun dismissedKey(userId: String) = "dismissed_$userId"

    private fun confirmedReadKey(userId: String) = "confirmed_read_$userId"

    private companion object {
        const val PREFERENCES_NAME = "uth_notification_cache"
        const val INBOX_TABLE = "notification_inbox"
        const val MAX_CACHED_ITEMS = 1_000
    }
}
