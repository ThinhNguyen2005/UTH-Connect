package com.giathinh.uthconnect.data.repository

import android.content.Context
import android.content.SharedPreferences
import com.giathinh.uthconnect.domain.model.NotificationAudience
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
    private data class ServerMergeContext(
        val userId: String,
        val existing: Map<String, PostNotification>,
        val hiddenIds: Set<String>,
        val serverDismissedKeys: Set<String>,
        val confirmedReads: Set<String>,
        val readVersionAtStart: Long,
    )

    private data class ServerSyncSnapshot(
        val remoteKeys: Set<String>,
        val remote: List<PostNotification>,
        val visibleCacheIds: Set<String>,
        val readVersionAtStart: Long,
    )

    private val preferences: SharedPreferences =
        context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
    private val lock = Any()
    private val states = mutableMapOf<String, MutableStateFlow<List<PostNotification>>>()
    private val pendingReadIds = mutableMapOf<String, MutableSet<String>>()
    private val readVersions = mutableMapOf<String, Long>()
    private val readVersionById = mutableMapOf<String, MutableMap<String, Long>>()

    fun observe(userId: String): Flow<List<PostNotification>> = stateFor(userId).asStateFlow()

    fun current(userId: String): List<PostNotification> = synchronized(lock) {
        stateFor(userId).value
    }

    fun replaceFromServer(
        userId: String,
        remote: List<PostNotification>,
        serverDismissedKeys: Set<String> = emptySet(),
        readVersionAtStart: Long = currentReadVersion(userId),
    ) {
        synchronized(lock) {
            val state = stateFor(userId)
            val existing = state.value.associateBy { it.cacheKey() }
            val remoteKeys = remote.mapTo(mutableSetOf()) { it.cacheKey() }
            val previouslyServerBackedKeys = serverBackedKeys(userId)
            val hiddenIds = dismissedIds(userId)
            val mergeContext = ServerMergeContext(
                userId = userId,
                existing = existing,
                hiddenIds = hiddenIds,
                serverDismissedKeys = serverDismissedKeys,
                confirmedReads = confirmedReadIds(userId),
                readVersionAtStart = readVersionAtStart,
            )
            val serverItems = mergeServerItems(remote, mergeContext)
            val cachedPushItems = retainUnconfirmedInboxItems(
                state.value,
                remoteKeys,
                previouslyServerBackedKeys,
                hiddenIds,
                serverDismissedKeys,
            )
            val merged = (serverItems + cachedPushItems)
                .distinctBy { it.cacheKey() }
                .sortedByDescending(PostNotification::publishedAt)
                .take(MAX_CACHED_ITEMS)
            val visibleCacheIds = merged.mapTo(mutableSetOf()) { it.id }
            persistServerSyncState(
                userId,
                merged,
                ServerSyncSnapshot(remoteKeys, remote, visibleCacheIds, readVersionAtStart),
            )
            publish(userId, state, merged)
        }
    }

    private fun mergeServerItems(
        remote: List<PostNotification>,
        context: ServerMergeContext,
    ): List<PostNotification> = remote.filterNot { item ->
        item.id in context.hiddenIds || item.cacheKey() in context.serverDismissedKeys ||
            item.isDismissedBySourceIds(context.hiddenIds)
    }.map { item -> mergeServerItem(item, context) }

    private fun mergeServerItem(item: PostNotification, context: ServerMergeContext): PostNotification {
        val cached = context.existing[item.cacheKey()]
        val cachedSource = item.sourceId
            ?.takeIf { item.sourceTable == INBOX_TABLE && item.sourceOriginTable == "notifications" }
            ?.let { sourceId -> context.existing["notifications:$sourceId"] }
        val pendingForUser = pendingReadIds[context.userId].orEmpty()
        val readVersion = readVersionById[context.userId]?.get(item.id) ?: 0L
        val newerConfirmedRead = item.id in context.confirmedReads && readVersion > context.readVersionAtStart
        val confirmedReadAt = if (newerConfirmedRead) {
            cached?.readAt ?: cachedSource?.readAt ?: System.currentTimeMillis()
        } else {
            null
        }
        val cachedReadAt = cached?.takeIf { it.id in pendingForUser }?.readAt
            ?: cachedSource?.takeIf { it.id in pendingForUser }?.readAt
        return item.copy(readAt = item.readAt ?: confirmedReadAt ?: cachedReadAt)
    }

    private fun retainUnconfirmedInboxItems(
        cachedItems: List<PostNotification>,
        remoteKeys: Set<String>,
        previouslyServerBackedKeys: Set<String>,
        hiddenIds: Set<String>,
        serverDismissedKeys: Set<String>,
    ): List<PostNotification> = cachedItems.filter { item ->
        item.sourceTable == INBOX_TABLE &&
            item.cacheKey() !in remoteKeys &&
            item.cacheKey() !in previouslyServerBackedKeys &&
            item.cacheKey() !in serverDismissedKeys &&
            item.id !in hiddenIds &&
            !item.isDismissedBySource(serverDismissedKeys) &&
            !item.isDismissedBySourceIds(hiddenIds)
    }

    private fun persistServerSyncState(
        userId: String,
        merged: List<PostNotification>,
        snapshot: ServerSyncSnapshot,
    ) {
        val visibleServerKeys = merged.mapTo(mutableSetOf()) { it.cacheKey() }
            .intersect(snapshot.remoteKeys)
        preferences.edit().putString(serverBackedKey(userId), JSONArray(visibleServerKeys.toList()).toString()).apply()
        val recentlyConfirmed = confirmedReadIds(userId).filterTo(mutableSetOf()) { id ->
            id in snapshot.visibleCacheIds &&
                (readVersionById[userId]?.get(id) ?: 0L) > snapshot.readVersionAtStart
        }
        val visibleServerReads = snapshot.remote.filter { it.readAt != null && it.id in snapshot.visibleCacheIds }
            .mapTo(mutableSetOf()) { it.id }
        retainConfirmedReadIds(userId, visibleServerReads + recentlyConfirmed)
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

    fun replaceFromServerItem(
        userId: String,
        item: PostNotification,
        readVersionAtStart: Long = currentReadVersion(userId),
    ) {
        synchronized(lock) {
            val state = stateFor(userId)
            val hiddenIds = dismissedIds(userId)
            if (item.id in hiddenIds || item.isDismissedBySourceIds(hiddenIds)) return
            val existing = state.value.firstOrNull { it.cacheKey() == item.cacheKey() }
            val pendingRead = item.id in pendingReadIds[userId].orEmpty()
            val confirmedRead = item.id in confirmedReadIds(userId) &&
                (readVersionById[userId]?.get(item.id) ?: 0L) > readVersionAtStart
            val freshItem = item.copy(
                readAt = existing?.readAt?.takeIf { pendingRead || confirmedRead } ?: item.readAt,
            )
            val replacedKeys = setOfNotNull(
                item.cacheKey(),
                item.sourceId?.takeIf { item.sourceOriginTable == "notifications" && item.inboxAudience != null }
                    ?.let { sourceId -> "notifications:$sourceId" },
            )
            val updated = (listOf(freshItem) + state.value.filterNot { it.cacheKey() in replacedKeys })
                .sortedByDescending(PostNotification::publishedAt)
                .take(MAX_CACHED_ITEMS)
            publish(userId, state, updated)
            val serverBacked = serverBackedKeys(userId) + item.cacheKey()
            preferences.edit().putString(serverBackedKey(userId), JSONArray(serverBacked.toList()).toString()).apply()
        }
    }

    fun removeFromCache(userId: String, notificationId: String) {
        synchronized(lock) {
            val state = stateFor(userId)
            publish(userId, state, state.value.filterNot { it.id == notificationId })
        }
    }

    fun currentReadVersion(userId: String): Long = synchronized(lock) { readVersions[userId] ?: 0L }

    fun markRead(userId: String, notificationId: String) {
        synchronized(lock) {
            val state = stateFor(userId)
            val version = (readVersions[userId] ?: 0L) + 1L
            readVersions[userId] = version
            readVersionById.getOrPut(userId) { mutableMapOf() }[notificationId] = version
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
            val version = (readVersions[userId] ?: 0L) + 1L
            readVersions[userId] = version
            val ids = state.value.mapTo(mutableSetOf()) { it.id }
            readVersionById.getOrPut(userId) { mutableMapOf() }.putAll(ids.associateWith { version })
            pendingReadIds.getOrPut(userId) { mutableSetOf() }.addAll(ids)
            publish(userId, state, state.value.map { it.copy(readAt = it.readAt ?: now) })
        }
    }

    fun restoreReadState(userId: String, notificationId: String, readAt: Long?) {
        restoreReadStates(userId, mapOf(notificationId to readAt))
    }

    fun restoreReadStates(userId: String, readAtById: Map<String, Long?>) {
        if (readAtById.isEmpty()) return
        synchronized(lock) {
            pendingReadIds[userId]?.removeAll(readAtById.keys)
            val state = stateFor(userId)
            publish(
                userId,
                state,
                state.value.map { item ->
                    if (item.id in readAtById) item.copy(readAt = readAtById[item.id]) else item
                },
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

    private fun serverBackedKeys(userId: String): Set<String> = runCatching {
        val array = JSONArray(preferences.getString(serverBackedKey(userId), "[]"))
        (0 until array.length()).mapTo(mutableSetOf()) { array.getString(it) }
    }.getOrDefault(emptySet())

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
        put("sourceAudience", sourceAudience?.name)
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
        sourceAudience = NotificationAudience.entries.firstOrNull { it.name == optString("sourceAudience") },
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

    private fun serverBackedKey(userId: String) = "server_backed_$userId"

    private companion object {
        const val PREFERENCES_NAME = "uth_notification_cache"
        const val INBOX_TABLE = "notification_inbox"
        const val MAX_CACHED_ITEMS = 1_000
    }
}
