package com.giathinh.uthconnect.data.repository

import android.app.Application
import com.giathinh.uthconnect.domain.model.NotificationCategory
import com.giathinh.uthconnect.domain.model.PostNotification
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31], manifest = Config.NONE, application = Application::class)
class LocalNotificationCacheTest {
    @Test
    fun `successful full sync removes stale server rows but keeps unconfirmed push rows`() {
        val cache = LocalNotificationCache(RuntimeEnvironment.getApplication())
        val userId = UUID.randomUUID().toString()
        val serverItem = notification("server-item")
        val pushItem = notification("push-item")

        cache.replaceFromServer(userId, listOf(serverItem))
        cache.upsertFromPush(userId, pushItem)
        cache.replaceFromServer(userId, emptyList())

        assertEquals(listOf(pushItem.id), cache.current(userId).map(PostNotification::id))
    }

    @Test
    fun `older sync does not erase read state confirmed after it started`() {
        val cache = LocalNotificationCache(RuntimeEnvironment.getApplication())
        val userId = UUID.randomUUID().toString()
        val item = notification("newer-read")
        cache.replaceFromServer(userId, listOf(item))
        val readVersionAtSyncStart = cache.currentReadVersion(userId)

        cache.markRead(userId, item.id)
        cache.confirmRead(userId, setOf(item.id))
        cache.replaceFromServer(userId, listOf(item), readVersionAtStart = readVersionAtSyncStart)

        assertTrue(cache.current(userId).single().readAt != null)
        assertTrue(item.id in cache.confirmedReadIds(userId))
    }

    private fun notification(id: String) = PostNotification(
        id = id,
        title = id,
        summary = "",
        content = "",
        category = NotificationCategory.GENERAL,
        author = "UTH",
        publishedAt = 1L,
    )
}
