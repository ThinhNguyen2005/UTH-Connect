package com.giathinh.uthconnect.presentation.notification

import com.giathinh.uthconnect.domain.model.NotificationAudience
import com.giathinh.uthconnect.domain.model.NotificationCategory
import com.giathinh.uthconnect.domain.model.PostNotification
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationUiStateTest {
    private val academic = notification("academic", NotificationCategory.ACADEMIC)
    private val exam = notification("exam", NotificationCategory.EXAMINATION)
    private val event = notification("event", NotificationCategory.ACTIVITIES)
    private val system = notification("system", NotificationCategory.GENERAL)

    @Test
    fun `personal tab only includes notifications targeted to an account`() {
        val direct = academic.copy(sourceTable = "notifications", recipientId = "student")
        val targetedInbox = system.copy(
            sourceTable = "notification_inbox",
            sourceOriginTable = "notifications",
            recipientId = "student",
            sourceAudience = NotificationAudience.PERSONAL,
        )
        val campusInbox = exam.copy(
            sourceTable = "notification_inbox",
            sourceOriginTable = "notifications",
            isCampusWide = true,
            recipientId = "student",
            sourceAudience = NotificationAudience.GENERAL,
        )
        val broadcastEvent = event.copy(
            sourceTable = "notification_inbox",
            sourceOriginTable = "events",
            recipientId = "student",
        )
        val state = NotificationUiState(notifications = listOf(direct, targetedInbox, campusInbox, broadcastEvent))

        assertEquals(listOf(campusInbox, broadcastEvent), state.filteredNotifications)
        val personal = state.copy(selectedTab = NotificationTab.PERSONAL)
        assertEquals(listOf(direct, targetedInbox), personal.filteredNotifications)
        assertEquals(2, personal.countForCategory(null))
    }

    @Test
    fun `push waits for its source instead of flashing in the general tab`() {
        val push = system.copy(sourceTable = "notification_inbox", recipientId = "student", targetType = "SYSTEM")
        val unresolvedInbox = push.copy(sourceOriginTable = "notifications", isCampusWide = true)
        val state = NotificationUiState(
            notifications = listOf(
                push,
                unresolvedInbox.copy(id = "legacy"),
                unresolvedInbox.copy(id = "older", isCampusWide = false),
            ),
        )

        assertTrue(state.filteredNotifications.isEmpty())
        assertTrue(state.copy(selectedTab = NotificationTab.PERSONAL).filteredNotifications.isEmpty())

        val resolved = unresolvedInbox.copy(isCampusWide = false, sourceAudience = NotificationAudience.PERSONAL)
        val synced = state.copy(notifications = listOf(resolved))
        assertTrue(synced.filteredNotifications.isEmpty())
        assertEquals(listOf(resolved), synced.copy(selectedTab = NotificationTab.PERSONAL).filteredNotifications)
    }

    @Test
    fun `study filter includes academic and examination notifications`() {
        val state = NotificationUiState(notifications = listOf(academic, exam, event, system))

        val filtered = state.copy(selectedCategory = NotificationCategory.ACADEMIC).filteredNotifications

        assertEquals(listOf(academic, exam), filtered)
    }

    @Test
    fun `system and tuition are separate filters`() {
        val tuition = notification("tuition", NotificationCategory.TUITION)
        val state = NotificationUiState(notifications = listOf(system, tuition, event))

        assertEquals(listOf(system), state.copy(selectedCategory = NotificationCategory.GENERAL).filteredNotifications)
        assertEquals(listOf(tuition), state.copy(selectedCategory = NotificationCategory.TUITION).filteredNotifications)
    }

    @Test
    fun `category counts follow the same grouping as filters`() {
        val tuition = notification("tuition", NotificationCategory.TUITION)
        val state = NotificationUiState(notifications = listOf(academic, exam, event, system, tuition))

        assertEquals(2, state.countForCategory(NotificationCategory.ACADEMIC))
        assertEquals(1, state.countForCategory(NotificationCategory.GENERAL))
        assertEquals(1, state.countForCategory(NotificationCategory.TUITION))
        assertEquals(5, state.countForCategory(null))
    }

    @Test
    fun `empty category differs from an empty tab`() {
        val state = NotificationUiState(
            notifications = listOf(academic.copy(recipientId = "student")),
            selectedTab = NotificationTab.PERSONAL,
            selectedCategory = NotificationCategory.ACTIVITIES,
        )

        assertTrue(state.isCategoryEmpty)
        assertFalse(state.copy(selectedTab = NotificationTab.GENERAL).isCategoryEmpty)
        assertFalse(state.copy(selectedCategory = null).isCategoryEmpty)
    }

    @Test
    fun `unread count excludes persisted read ids`() {
        val state = NotificationUiState(
            notifications = listOf(academic, event),
            readNotificationIds = setOf(academic.id),
        )

        assertEquals(1, state.totalUnreadCount)
        assertTrue(state.previousNotifications.all { it.id in setOf(academic.id, event.id) })
    }

    @Test
    fun `incident notification can open source without target id while event and housing require target id`() {
        assertEquals(
            NotificationNavigationEvent.OpenSource("INCIDENT", ""),
            system.copy(targetType = "INCIDENT", targetId = null).sourceOnTap(),
        )
        assertEquals(
            NotificationNavigationEvent.OpenSource("EVENT", "evt-1"),
            event.copy(targetType = "EVENT", targetId = "evt-1").sourceOnTap(),
        )
        assertEquals(
            NotificationNavigationEvent.OpenSource("HOUSING", "house-1"),
            system.copy(targetType = "HOUSING", targetId = "house-1").sourceOnTap(),
        )
        assertEquals(
            NotificationNavigationEvent.OpenSource("RIDE_SHARE", "match-1"),
            system.copy(targetType = "RIDE_SHARE", targetId = "match-1").sourceOnTap(),
        )
        assertEquals(null, event.copy(targetType = "EVENT", targetId = " ").sourceOnTap())
        assertEquals(null, system.copy(targetType = "HOUSING", targetId = null).sourceOnTap())
        assertEquals(null, system.copy(targetType = "RIDE_SHARE", targetId = " ").sourceOnTap())
        assertEquals(null, system.copy(targetType = "SYSTEM", targetId = "sys-1").sourceOnTap())
        assertEquals(null, system.copy(targetType = null, targetId = "any-1").sourceOnTap())
    }

    private fun notification(id: String, category: NotificationCategory) = PostNotification(
        id = id,
        title = id,
        summary = "summary",
        content = "content",
        category = category,
        author = "UTH Connect",
        publishedAt = 1_577_836_800_000L,
        sourceTable = "notifications",
    )
}
