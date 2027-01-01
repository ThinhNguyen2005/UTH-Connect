package com.giathinh.uthconnect.presentation.notification

import com.giathinh.uthconnect.domain.analytics.AnalyticsEvent
import com.giathinh.uthconnect.domain.analytics.AnalyticsScreen
import com.giathinh.uthconnect.domain.analytics.AnalyticsTracker
import com.giathinh.uthconnect.domain.analytics.CheckInFailureReason
import com.giathinh.uthconnect.domain.model.NotificationAudience
import com.giathinh.uthconnect.domain.model.NotificationCategory
import com.giathinh.uthconnect.domain.model.PostNotification
import com.giathinh.uthconnect.domain.model.UserRole
import com.giathinh.uthconnect.domain.repository.InboxReadSnapshot
import com.giathinh.uthconnect.domain.repository.InboxSyncStatus
import com.giathinh.uthconnect.domain.repository.NotificationRepository
import com.giathinh.uthconnect.domain.repository.UserNotificationRepository
import com.giathinh.uthconnect.testing.MainDispatcherRule
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.net.UnknownHostException

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class NotificationViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule(StandardTestDispatcher())

    @Test
    fun `mark all runs only on explicit action and refreshes the badge`() = runTest {
        val first = notification("campus")
        val second = notification("personal")
        val repository = FakeNotificationRepository()
        val badge = FakeUserNotificationRepository(initialUnreadCount = 2)
        val viewModel = createViewModel(repository, badge)
        advanceUntilIdle()
        repository.emit(listOf(first, second))
        viewModel.onInboxResumed()
        advanceUntilIdle()
        assertTrue(repository.markAllUserIds.isEmpty())

        viewModel.onAction(NotificationAction.MarkAllAsRead)
        advanceUntilIdle()
        repository.emitConfirmedReads(setOf(first.id, second.id))
        advanceUntilIdle()

        assertEquals(listOf("user-1"), repository.markAllUserIds)
        assertEquals(setOf(first.id, second.id), viewModel.uiState.value.readNotificationIds)
        assertEquals(0, repository.markCallCount)
        assertEquals(1, badge.scheduledRefreshCalls)
    }

    @Test
    fun `failed mark all stays retryable with an empty cache`() = runTest {
        val repository = FakeNotificationRepository(
            markAllResults = ArrayDeque(listOf(Result.failure(IllegalStateException("offline")), Result.success(Unit))),
        )
        val badge = FakeUserNotificationRepository()
        val viewModel = createViewModel(repository, badge)
        advanceUntilIdle()
        repository.emit(listOf(notification("unread")))
        advanceUntilIdle()

        viewModel.onAction(NotificationAction.MarkAllAsRead)
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.readMutationFailed)
        repository.emit(emptyList())
        advanceUntilIdle()

        viewModel.onAction(NotificationAction.RetryReadMutations)
        advanceUntilIdle()
        assertEquals(listOf("user-1", "user-1"), repository.markAllUserIds)
        assertEquals(false, viewModel.uiState.value.readMutationFailed)
        assertEquals(2, badge.scheduledRefreshCalls)
    }

    @Test
    fun `mark all does not write when the inbox has no unread notifications`() = runTest {
        val repository = FakeNotificationRepository()
        val viewModel = createViewModel(repository)
        val alreadyRead = notification("already-read")
        advanceUntilIdle()
        repository.emit(listOf(alreadyRead))
        repository.emitConfirmedReads(setOf(alreadyRead.id))
        advanceUntilIdle()

        viewModel.onAction(NotificationAction.MarkAllAsRead)
        advanceUntilIdle()

        assertEquals(false, viewModel.uiState.value.canMarkAllAsRead)
        assertTrue(repository.markAllUserIds.isEmpty())
    }

    @Test
    fun `dismiss failure is retried for the original item without reloading the inbox`() = runTest {
        val repository = FakeNotificationRepository()
        val badge = FakeUserNotificationRepository()
        val viewModel = createViewModel(repository, badge)
        val first = notification("first")
        val second = notification("second")
        val failure = Result.failure<Unit>(IllegalStateException("offline"))
        repository.dismissResults.addAll(listOf(failure, failure, Result.success(Unit)))
        advanceUntilIdle()
        repository.emit(listOf(first, second))
        advanceUntilIdle()

        viewModel.onAction(NotificationAction.DismissNotification(first.id))
        viewModel.onAction(NotificationAction.DismissNotification(first.id))
        viewModel.onAction(NotificationAction.DismissNotification(second.id))
        advanceUntilIdle()

        assertEquals(listOf(first.id, second.id), repository.dismissedIds)
        assertEquals(setOf(first.id, second.id), viewModel.uiState.value.failedDismissIds)
        assertEquals(null, viewModel.uiState.value.inboxErrorMessage)

        viewModel.onAction(NotificationAction.DismissNotification(first.id))
        advanceUntilIdle()

        assertEquals(listOf(first.id, second.id, first.id), repository.dismissedIds)
        assertEquals(setOf(second.id), viewModel.uiState.value.failedDismissIds)
        assertEquals(1, repository.inboxRequestCount)
        assertEquals(1, badge.scheduledRefreshCalls)
    }

    @Test
    fun `only a tap marks the selected notice and decreases the badge immediately`() = runTest {
        val event = notification("event-reminder").copy(targetType = "EVENT", targetId = "event-1")
        val other = notification("unopened")
        val writeGate = CompletableDeferred<Unit>()
        val notificationRepository = FakeNotificationRepository(markGates = ArrayDeque(listOf(writeGate)))
        val badgeRepository = FakeUserNotificationRepository(initialUnreadCount = 2)
        val viewModel = createViewModel(notificationRepository, badgeRepository)
        val events = mutableListOf<NotificationNavigationEvent>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.events.collect { events += it } }
        advanceUntilIdle()
        notificationRepository.emit(listOf(event, other))
        viewModel.onInboxResumed()
        advanceUntilIdle()

        assertEquals(0, notificationRepository.markCallCount)
        assertEquals(2, badgeRepository.unreadCount.value)

        viewModel.onAction(NotificationAction.ClickNotification(event.id))
        advanceUntilIdle()

        assertEquals(setOf(event.id), viewModel.uiState.value.readNotificationIds)
        assertEquals(1, badgeRepository.unreadCount.value)
        assertEquals(listOf(NotificationNavigationEvent.OpenSource("EVENT", "event-1")), events)
        assertEquals(listOf(event.id), notificationRepository.markedIds)

        writeGate.complete(Unit)
        advanceUntilIdle()

        assertEquals(1, badgeRepository.unreadCount.value)
    }

    @Test
    fun `campus taps open the announcement source and mark the inbox item read`() = runTest {
        val source = notification("campus-source").copy(sourceTable = "notifications")
        val copy = notification("inbox-copy").copy(
            sourceOriginTable = "notifications",
            sourceId = "original-announcement",
            sourceAudience = NotificationAudience.GENERAL,
        )
        val personal = copy.copy(id = "personal-copy", sourceAudience = NotificationAudience.PERSONAL)
        val repository = FakeNotificationRepository(markResults = ArrayDeque(List(3) { Result.success(Unit) }))
        val viewModel = createViewModel(repository)
        val events = mutableListOf<NotificationNavigationEvent>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.events.collect { events += it } }
        advanceUntilIdle()
        repository.emit(listOf(source, copy, personal))
        advanceUntilIdle()

        listOf(source, copy, personal).forEach {
            viewModel.onAction(NotificationAction.ClickNotification(it.id))
            advanceUntilIdle()
        }

        assertEquals(
            listOf(
                NotificationNavigationEvent.OpenSource("ANNOUNCEMENT", source.id),
                NotificationNavigationEvent.OpenSource("ANNOUNCEMENT", "original-announcement"),
                NotificationNavigationEvent.OpenDetail(personal.id),
            ),
            events,
        )
        assertEquals(listOf(source.id, copy.id, personal.id), repository.markedIds)
    }

    @Test
    fun `explicit targets win over campus announcement details`() {
        val campus = notification("campus").copy(sourceTable = "notifications")
        val targets = listOf(
            "EVENT" to "event-1",
            "HOUSING" to "housing-1",
            "INCIDENT" to "incident-1",
            "RIDE_SHARE" to "match-1",
        )
        targets.forEach { (type, id) ->
            assertEquals(
                NotificationNavigationEvent.OpenSource(type, id),
                campus.copy(targetType = type, targetId = id).destinationOnTap(),
            )
        }
    }

    @Test
    fun `incident inbox tap opens reports and marks the notification read without a target id`() = runTest {
        val item = notification("incident-inbox").copy(targetType = "INCIDENT")
        val repository = FakeNotificationRepository()
        val viewModel = createViewModel(repository)
        val events = mutableListOf<NotificationNavigationEvent>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.events.collect { events += it } }
        advanceUntilIdle()
        repository.emit(listOf(item))
        advanceUntilIdle()

        viewModel.onAction(NotificationAction.ClickNotification(item.id))
        advanceUntilIdle()

        assertEquals(listOf(NotificationNavigationEvent.OpenSource("INCIDENT", "")), events)
        assertEquals(listOf(item.id), repository.markedIds)
    }

    @Test
    fun `incident push tap opens reports and marks read without opening the inline detail`() = runTest {
        val item = notification("incident-push").copy(targetType = "INCIDENT")
        val repository = FakeNotificationRepository(detail = item)
        val viewModel = createViewModel(repository)
        val events = mutableListOf<NotificationNavigationEvent>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.events.collect { events += it } }
        advanceUntilIdle()

        viewModel.onAction(NotificationAction.LoadDetail(item.id, fromPush = true))
        advanceUntilIdle()

        assertEquals(listOf(NotificationNavigationEvent.OpenSource("INCIDENT", "", fromPush = true)), events)
        assertEquals(listOf(item.id), repository.markedIds)
        assertEquals(null, viewModel.uiState.value.detailId)
    }

    @Test
    fun `ride share inbox tap opens match detail and marks the notification read`() = runTest {
        val item = notification("ride-inbox").copy(targetType = "RIDE_SHARE", targetId = "match-99")
        val repository = FakeNotificationRepository()
        val viewModel = createViewModel(repository)
        val events = mutableListOf<NotificationNavigationEvent>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.events.collect { events += it } }
        advanceUntilIdle()
        repository.emit(listOf(item))
        advanceUntilIdle()

        viewModel.onAction(NotificationAction.ClickNotification(item.id))
        advanceUntilIdle()

        assertEquals(listOf(NotificationNavigationEvent.OpenSource("RIDE_SHARE", "match-99")), events)
        assertEquals(listOf(item.id), repository.markedIds)
    }

    @Test
    fun `ride share push tap opens match detail directly and marks read without inline detail`() = runTest {
        val item = notification("ride-push").copy(targetType = "RIDE_SHARE", targetId = "match-42")
        val repository = FakeNotificationRepository(detail = item)
        val viewModel = createViewModel(repository)
        val events = mutableListOf<NotificationNavigationEvent>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.events.collect { events += it } }
        advanceUntilIdle()

        viewModel.onAction(NotificationAction.LoadDetail(item.id, fromPush = true))
        advanceUntilIdle()

        assertEquals(listOf(NotificationNavigationEvent.OpenSource("RIDE_SHARE", "match-42", fromPush = true)), events)
        assertEquals(listOf(item.id), repository.markedIds)
        assertEquals(null, viewModel.uiState.value.detailId)
    }

    @Test
    fun `failed individual read restores the badge and a missing target still opens the notice`() = runTest {
        val item = notification("housing-notice").copy(targetType = "HOUSING")
        val writeGate = CompletableDeferred<Unit>()
        val notificationRepository = FakeNotificationRepository(
            markResults = ArrayDeque(listOf(Result.failure(IllegalStateException("offline")))),
            markGates = ArrayDeque(listOf(writeGate)),
        )
        val badgeRepository = FakeUserNotificationRepository(initialUnreadCount = 1)
        val viewModel = createViewModel(notificationRepository, badgeRepository)
        val events = mutableListOf<NotificationNavigationEvent>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.events.collect { events += it } }
        advanceUntilIdle()
        notificationRepository.emit(listOf(item))
        advanceUntilIdle()

        viewModel.onAction(NotificationAction.ClickNotification(item.id))
        advanceUntilIdle()
        assertEquals(0, badgeRepository.unreadCount.value)
        assertEquals(listOf(NotificationNavigationEvent.OpenDetail(item.id)), events)

        writeGate.complete(Unit)
        advanceUntilIdle()
        assertEquals(1, badgeRepository.unreadCount.value)
        assertTrue(viewModel.uiState.value.readMutationFailed)
        assertTrue(item.id !in viewModel.uiState.value.readNotificationIds)
    }

    @Test
    fun `opening notification tracks only a fixed event and collapsing does not`() = runTest {
        val events = mutableListOf<AnalyticsEvent>()
        val analytics = object : AnalyticsTracker {
            override fun track(event: AnalyticsEvent) {
                events += event
            }
            override fun trackScreen(screen: AnalyticsScreen) = Unit
            override fun trackCheckInFailure(reason: CheckInFailureReason) = Unit
            override fun setRole(role: UserRole?) = Unit
        }
        val viewModel = NotificationViewModel(FakeNotificationRepository(), FakeUserNotificationRepository(), analytics)
        advanceUntilIdle()

        viewModel.onAction(NotificationAction.ClickNotification("notification-1"))
        viewModel.onAction(NotificationAction.LoadDetail("notification-1", markRead = false))
        advanceUntilIdle()
        viewModel.onAction(NotificationAction.ClickNotification("notification-1"))

        assertEquals(listOf(AnalyticsEvent.NOTIFICATION_OPENED), events)
    }

    @Test
    fun `old inbox response keeps a read mutation that previously succeeded`() = runTest {
        val notification = notification("notification-1")
        val repository = FakeNotificationRepository(
            markResults = ArrayDeque(
                listOf(
                    Result.success(Unit),
                    Result.failure(IllegalStateException("temporary")),
                ),
            ),
        )
        val viewModel = createViewModel(repository)

        advanceUntilIdle()
        repository.emit(listOf(notification))
        advanceUntilIdle()
        viewModel.onAction(NotificationAction.Refresh)
        advanceUntilIdle()

        viewModel.onAction(NotificationAction.ClickNotification(notification.id))
        advanceUntilIdle()
        viewModel.onAction(NotificationAction.ClickNotification(notification.id))
        advanceUntilIdle()

        repository.emit(listOf(notification))
        advanceUntilIdle()

        assertTrue(notification.id in viewModel.uiState.value.readNotificationIds)
    }

    @Test
    fun `cached read timestamp is not treated as server confirmation`() = runTest {
        val item = notification("cached-read").copy(readAt = 1_700_000_000_000L)
        val repository = FakeNotificationRepository()
        val viewModel = createViewModel(repository)

        advanceUntilIdle()
        repository.emit(listOf(item))
        advanceUntilIdle()

        assertTrue(item.id !in viewModel.uiState.value.readNotificationIds)
    }

    @Test
    fun `detail refresh replaces cached item with server result`() = runTest {
        val oldDetail = notification("detail-refresh")
        val refreshed = oldDetail.copy(title = "Updated from server")
        val repository = FakeNotificationRepository(
            detail = oldDetail,
            refreshDetailResults = ArrayDeque(listOf(Result.success(refreshed))),
        )
        val viewModel = createViewModel(repository)

        advanceUntilIdle()
        viewModel.onAction(NotificationAction.LoadDetail(oldDetail.id))
        advanceUntilIdle()
        viewModel.onAction(NotificationAction.RefreshDetail(oldDetail.id))
        advanceUntilIdle()

        assertEquals("Updated from server", viewModel.uiState.value.detail?.title)
    }

    @Test
    fun `inbox sync completion does not stop detail refresh indicator`() = runTest {
        val detail = notification("detail-refresh-independent")
        val refreshGate = CompletableDeferred<Result<PostNotification?>>()
        val repository = FakeNotificationRepository(detail = detail, refreshDetailGate = refreshGate)
        val viewModel = createViewModel(repository)
        advanceUntilIdle()

        repository.completeSync(userId = "user-1", requestId = 1)
        advanceUntilIdle()
        viewModel.onAction(NotificationAction.LoadDetail(detail.id))
        advanceUntilIdle()
        viewModel.onAction(NotificationAction.RefreshDetail(detail.id))
        advanceUntilIdle()

        repository.completeSync(userId = "user-1", requestId = 2)
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.isDetailRefreshing)

        refreshGate.complete(Result.success(detail.copy(title = "Latest detail")))
        advanceUntilIdle()
        assertTrue(!viewModel.uiState.value.isDetailRefreshing)
        assertEquals("Latest detail", viewModel.uiState.value.detail?.title)
    }

    @Test
    fun `missing refreshed detail clears stale content and retries from server`() = runTest {
        val notification = notification("detail-dismissed-remotely")
        val repository = FakeNotificationRepository(
            detail = notification,
            refreshDetailResults = ArrayDeque(
                listOf(
                    Result.success(null),
                    Result.success(notification.copy(title = "Fetched again")),
                ),
            ),
        )
        val viewModel = createViewModel(repository)
        advanceUntilIdle()

        viewModel.onAction(NotificationAction.LoadDetail(notification.id))
        advanceUntilIdle()
        viewModel.onAction(NotificationAction.RefreshDetail(notification.id))
        advanceUntilIdle()

        assertEquals(null, viewModel.uiState.value.detail)
        assertTrue(viewModel.uiState.value.detailUnavailable)

        viewModel.onAction(NotificationAction.RefreshDetail(notification.id))
        advanceUntilIdle()

        assertEquals("Fetched again", viewModel.uiState.value.detail?.title)
        assertEquals(false, viewModel.uiState.value.detailUnavailable)
        assertEquals(2, repository.refreshDetailCallCount)
    }

    @Test
    fun `read request queued for previous account is not sent for next account`() = runTest {
        val gate = CompletableDeferred<Unit>()
        val repository = FakeNotificationRepository(
            markGates = ArrayDeque(listOf(gate)),
        )
        val userRepository = FakeUserNotificationRepository()
        val viewModel = createViewModel(repository, userRepository)

        advanceUntilIdle()
        viewModel.onAction(NotificationAction.ClickNotification("first"))
        advanceUntilIdle()
        viewModel.onAction(NotificationAction.ClickNotification("second"))
        userRepository.currentUserId = "user-2"
        gate.complete(Unit)
        advanceUntilIdle()

        assertEquals(listOf("user-1"), repository.checkedUserIds)
    }

    @Test
    fun `stale unread inbox keeps earlier success when a newer read mutation fails`() = runTest {
        val notification = notification("notification-confirmed-read")
        val firstPatch = CompletableDeferred<Unit>()
        val secondPatch = CompletableDeferred<Unit>()
        val repository = FakeNotificationRepository(
            markResults = ArrayDeque(
                listOf(
                    Result.success(Unit),
                    Result.failure(IllegalStateException("temporary")),
                ),
            ),
            markGates = ArrayDeque(listOf(firstPatch, secondPatch)),
            detail = notification,
        )
        val viewModel = createViewModel(repository)

        advanceUntilIdle()
        viewModel.onAction(NotificationAction.LoadDetail(notification.id))
        advanceUntilIdle()
        viewModel.onAction(NotificationAction.LoadDetail(notification.id))
        advanceUntilIdle()

        firstPatch.complete(Unit)
        advanceUntilIdle()
        secondPatch.complete(Unit)
        advanceUntilIdle()

        assertEquals(2, repository.markCallCount)

        repository.emit(listOf(notification))
        advanceUntilIdle()

        assertTrue(notification.id in viewModel.uiState.value.readNotificationIds)
    }

    @Test
    fun `two failed detail read mutations restore an unread notification`() = runTest {
        val notification = notification("notification-2")
        val firstPatch = CompletableDeferred<Unit>()
        val secondPatch = CompletableDeferred<Unit>()
        val repository = FakeNotificationRepository(
            markResults = ArrayDeque(
                listOf(
                    Result.failure(IllegalStateException("first")),
                    Result.failure(IllegalStateException("second")),
                ),
            ),
            markGates = ArrayDeque(listOf(firstPatch, secondPatch)),
            detail = notification,
        )
        val viewModel = createViewModel(repository)

        viewModel.onAction(NotificationAction.LoadDetail(notification.id))
        advanceUntilIdle()
        viewModel.onAction(NotificationAction.LoadDetail(notification.id))
        advanceUntilIdle()

        firstPatch.complete(Unit)
        advanceUntilIdle()
        secondPatch.complete(Unit)
        advanceUntilIdle()

        assertEquals(2, repository.markCallCount)

        assertTrue(notification.id !in viewModel.uiState.value.readNotificationIds)
    }

    @Test
    fun `server confirmed read clears failed mutation and its error`() = runTest {
        val notification = notification("notification-confirmed-by-refresh")
        val repository = FakeNotificationRepository(
            markResults = ArrayDeque(listOf(Result.failure(IllegalStateException("temporary")))),
        )
        val viewModel = createViewModel(repository)
        advanceUntilIdle()
        repository.emit(listOf(notification))
        advanceUntilIdle()

        viewModel.onAction(NotificationAction.ClickNotification(notification.id))
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.readMutationFailed)

        viewModel.onAction(NotificationAction.Refresh)
        advanceUntilIdle()
        repository.emit(listOf(notification.copy(readAt = 1_700_000_000_000L)))
        repository.emitConfirmedReads(setOf(notification.id))
        advanceUntilIdle()

        assertTrue(!viewModel.uiState.value.readMutationFailed)
        assertTrue(notification.id in viewModel.uiState.value.readNotificationIds)
    }

    @Test
    fun `read detail confirms state and skips a redundant patch`() = runTest {
        val notification = notification("notification-read-detail")
        val repository = FakeNotificationRepository(
            markResults = ArrayDeque(
                listOf(
                    Result.failure(IllegalStateException("temporary")),
                ),
            ),
            detail = notification.copy(readAt = 1_700_000_000_000L),
        )
        val viewModel = createViewModel(repository)
        advanceUntilIdle()

        viewModel.onAction(NotificationAction.ClickNotification(notification.id))
        advanceUntilIdle()
        viewModel.onAction(NotificationAction.LoadDetail(notification.id))
        advanceUntilIdle()

        assertEquals(1, repository.detailCallCount)
        assertTrue(notification.id in viewModel.uiState.value.readNotificationIds)
        assertTrue(!viewModel.uiState.value.readMutationFailed)
        assertTrue(repository.markCallCount == 1)

        assertTrue(notification.id in viewModel.uiState.value.readNotificationIds)
        assertTrue(!viewModel.uiState.value.readMutationFailed)
        assertTrue(repository.markCallCount == 1)
    }

    @Test
    fun `old unread inbox response keeps read state confirmed by detail`() = runTest {
        val notification = notification("notification-detail-read-confirmation")
        val repository = FakeNotificationRepository(
            markResults = ArrayDeque(),
            detail = notification.copy(readAt = 1_700_000_000_000L),
        )
        val viewModel = createViewModel(repository)
        advanceUntilIdle()

        viewModel.onAction(NotificationAction.Refresh)
        advanceUntilIdle()
        viewModel.onAction(NotificationAction.LoadDetail(notification.id))
        advanceUntilIdle()
        assertEquals(1, repository.detailCallCount)
        repository.emit(listOf(notification))
        advanceUntilIdle()

        assertTrue(notification.id in viewModel.uiState.value.readNotificationIds)
    }

    @Test
    fun `snapshot for another account is applied after that account inbox loads`() = runTest {
        val repository = FakeNotificationRepository()
        val userRepository = FakeUserNotificationRepository()
        val viewModel = NotificationViewModel(repository, userRepository)
        advanceUntilIdle()

        repository.emitConfirmedReads(setOf("user-2-read"), userId = "user-2")
        advanceUntilIdle()
        assertTrue("user-2-read" !in viewModel.uiState.value.readNotificationIds)

        userRepository.currentUserId = "user-2"
        viewModel.onAction(NotificationAction.Refresh)
        advanceUntilIdle()
        assertTrue("user-2-read" in viewModel.uiState.value.readNotificationIds)
    }

    @Test
    fun `resuming inbox syncs again without showing pull to refresh`() = runTest {
        val repository = FakeNotificationRepository()
        val viewModel = createViewModel(repository)
        advanceUntilIdle()
        repository.emit(listOf(notification("cached")))
        advanceUntilIdle()

        viewModel.onInboxResumed()
        advanceUntilIdle()
        assertEquals(1, repository.inboxRequestCount)

        viewModel.onInboxResumed()
        advanceUntilIdle()
        assertEquals(2, repository.inboxRequestCount)
        assertTrue(!viewModel.uiState.value.isRefreshing)
        assertTrue(!viewModel.uiState.value.isLoading)
        assertEquals(listOf("cached"), viewModel.uiState.value.notifications.map { it.id })

        repository.emit(listOf(notification("new"), notification("cached")))
        advanceUntilIdle()
        assertEquals(listOf("new", "cached"), viewModel.uiState.value.notifications.map { it.id })
    }

    @Test
    fun `refresh spinner waits for inbox sync after cached emission`() = runTest {
        val repository = FakeNotificationRepository()
        val viewModel = createViewModel(repository)
        advanceUntilIdle()
        repository.emit(listOf(notification("cached-inbox")))
        advanceUntilIdle()

        viewModel.onAction(NotificationAction.Refresh)
        advanceUntilIdle()
        repository.emit(listOf(notification("cached-inbox")))
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.isRefreshing)
        repository.completeSync(userId = "user-1", requestId = 1)
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.isRefreshing)
        assertTrue(!viewModel.uiState.value.inboxRefreshSucceeded)
        repository.remoteSyncCallback(Result.success(Unit))
        advanceUntilIdle()
        assertTrue(!viewModel.uiState.value.isRefreshing)
        assertTrue(viewModel.uiState.value.inboxRefreshSucceeded)
        viewModel.consumeInboxRefreshSuccess()
        repository.remoteSyncCallback(Result.success(Unit))
        assertTrue(!viewModel.uiState.value.inboxRefreshSucceeded)
    }

    @Test
    fun `explicit refresh retries network failure and ignores a superseded callback`() = runTest {
        val repository = FakeNotificationRepository()
        val viewModel = createViewModel(repository)
        advanceUntilIdle()
        repository.emit(listOf(notification("cached")))
        advanceUntilIdle()
        viewModel.onAction(NotificationAction.Refresh)
        advanceUntilIdle()
        val oldCallback = repository.remoteSyncCallback
        oldCallback(Result.failure(UnknownHostException("offline")))
        assertEquals(InboxRefreshFailure.NETWORK, viewModel.uiState.value.inboxRefreshFailure)
        assertEquals(listOf("cached"), viewModel.uiState.value.notifications.map { it.id })
        assertTrue(!viewModel.uiState.value.inboxRefreshSucceeded)

        viewModel.onAction(NotificationAction.RetryInbox)
        advanceUntilIdle()
        oldCallback(Result.success(Unit))
        assertTrue(viewModel.uiState.value.isRefreshing)
        assertTrue(!viewModel.uiState.value.inboxRefreshSucceeded)
        repository.remoteSyncCallback(Result.success(Unit))
        assertTrue(viewModel.uiState.value.inboxRefreshSucceeded)
    }

    @Test
    fun `old account refresh cannot announce success`() = runTest {
        val repository = FakeNotificationRepository()
        val userRepository = FakeUserNotificationRepository()
        val viewModel = createViewModel(repository, userRepository)
        advanceUntilIdle()
        repository.emit(listOf(notification("old-account")))
        advanceUntilIdle()
        viewModel.onAction(NotificationAction.Refresh)
        advanceUntilIdle()
        val oldCallback = repository.remoteSyncCallback
        userRepository.currentUserId = "user-2"
        oldCallback(Result.success(Unit))
        advanceUntilIdle()
        assertTrue(!viewModel.uiState.value.inboxRefreshSucceeded)
        assertTrue(!viewModel.uiState.value.isRefreshing)
        assertTrue(viewModel.uiState.value.notifications.isEmpty())
    }

    @Test
    fun `failed individual read shows error and retries the mutation`() = runTest {
        val notification = notification("notification-mark-one")
        val repository = FakeNotificationRepository(
            markResults = ArrayDeque(
                listOf(
                    Result.failure(IllegalStateException("temporary")),
                    Result.success(Unit),
                ),
            ),
        )
        val viewModel = createViewModel(repository)
        advanceUntilIdle()
        repository.emit(listOf(notification))
        advanceUntilIdle()

        viewModel.onAction(NotificationAction.ClickNotification(notification.id))
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.readMutationFailed)
        assertTrue(notification.id !in viewModel.uiState.value.readNotificationIds)
        assertTrue(repository.markCallCount == 1)

        viewModel.onAction(NotificationAction.RetryReadMutations)
        advanceUntilIdle()

        assertTrue(!viewModel.uiState.value.readMutationFailed)
        assertTrue(notification.id in viewModel.uiState.value.readNotificationIds)
        assertTrue(repository.markCallCount == 2)
    }

    @Test
    fun `stale successful read clears earlier failure before ownership return`() = runTest {
        val notification = notification("notification-stale-read-success")
        val initialFailureGate = CompletableDeferred<Unit>()
        val staleSuccessGate = CompletableDeferred<Unit>()
        val repository = FakeNotificationRepository(
            markResults = ArrayDeque(
                listOf(
                    Result.failure(IllegalStateException("initial failure")),
                    Result.success(Unit),
                    Result.failure(IllegalStateException("newer failure")),
                ),
            ),
            markGates = ArrayDeque(listOf(initialFailureGate, staleSuccessGate)),
            detail = notification,
        )
        val viewModel = createViewModel(repository)
        advanceUntilIdle()

        viewModel.onAction(NotificationAction.ClickNotification(notification.id))
        advanceUntilIdle()
        initialFailureGate.complete(Unit)
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.readMutationFailed)

        viewModel.onAction(NotificationAction.LoadDetail(notification.id))
        advanceUntilIdle()
        viewModel.onAction(NotificationAction.LoadDetail(notification.id))
        advanceUntilIdle()

        staleSuccessGate.complete(Unit)
        advanceUntilIdle()

        assertTrue(notification.id in viewModel.uiState.value.readNotificationIds)
        assertTrue(!viewModel.uiState.value.readMutationFailed)
    }

    @Test
    fun `stale same detail failure does not end the latest loading request`() = runTest {
        val notification = notification("notification-detail-generation")
        val staleResult = CompletableDeferred<Result<PostNotification?>>()
        val latestResult = CompletableDeferred<Result<PostNotification?>>()
        val repository = FakeNotificationRepository(
            markResults = ArrayDeque(listOf(Result.success(Unit))),
            detailResults = ArrayDeque(listOf(staleResult, latestResult)),
        )
        val viewModel = createViewModel(repository)

        viewModel.onAction(NotificationAction.LoadDetail(notification.id))
        viewModel.onAction(NotificationAction.LoadDetail(notification.id))
        advanceUntilIdle()

        staleResult.complete(Result.failure(IllegalStateException("stale failure")))
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.isDetailLoading)
        assertTrue(viewModel.uiState.value.errorMessage == null)

        latestResult.complete(Result.success(notification))
        advanceUntilIdle()

        assertTrue(!viewModel.uiState.value.isDetailLoading)
        assertTrue(viewModel.uiState.value.detail == notification)
    }

    @Test
    fun `successful inbox read refreshes badge without a route collector`() = runTest {
        val repository = FakeNotificationRepository(
            markResults = ArrayDeque(listOf(Result.success(Unit))),
        )
        val badgeRepository = FakeUserNotificationRepository()
        val viewModel = NotificationViewModel(repository, badgeRepository)

        viewModel.onAction(NotificationAction.ClickNotification("notification-1"))
        advanceUntilIdle()

        assertEquals(1, badgeRepository.scheduledRefreshCalls)
    }

    @Test
    fun `empty cache emission keeps loading skeleton while inbox sync is in progress`() = runTest {
        val repository = FakeNotificationRepository()
        val viewModel = createViewModel(repository)

        repository.startSync(userId = "user-1", requestId = 1)
        advanceUntilIdle()
        repository.emit(emptyList())
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.isLoading)

        repository.completeSync(userId = "user-1", requestId = 1)
        advanceUntilIdle()

        assertTrue(!viewModel.uiState.value.isLoading)
    }

    private fun createViewModel(
        repository: NotificationRepository,
        userRepository: FakeUserNotificationRepository = FakeUserNotificationRepository(),
    ): NotificationViewModel = NotificationViewModel(
        notificationRepository = repository,
        userNotificationRepository = userRepository,
    )

    private fun notification(id: String) = PostNotification(
        id = id,
        title = "Thông báo",
        summary = "Tóm tắt",
        content = "Nội dung",
        category = NotificationCategory.GENERAL,
        author = "UTH Connect",
        publishedAt = 1_577_836_800_000L,
    )

    private class FakeNotificationRepository(
        private val markResults: ArrayDeque<Result<Unit>> = ArrayDeque(listOf(Result.success(Unit))),
        private val markGates: ArrayDeque<CompletableDeferred<Unit>> = ArrayDeque(),
        private val detail: PostNotification? = null,
        private val detailResults: ArrayDeque<CompletableDeferred<Result<PostNotification?>>> = ArrayDeque(),
        private val refreshDetailResults: ArrayDeque<Result<PostNotification?>> = ArrayDeque(),
        private val refreshDetailGate: CompletableDeferred<Result<PostNotification?>>? = null,
        private val markAllResults: ArrayDeque<Result<Unit>> = ArrayDeque(),
    ) : NotificationRepository {
        private val inbox = MutableSharedFlow<List<PostNotification>>(extraBufferCapacity = 8)
        private val readSnapshots = MutableSharedFlow<InboxReadSnapshot>(extraBufferCapacity = 8)
        private val syncStatuses = MutableStateFlow<InboxSyncStatus?>(null)
        var detailCallCount = 0
            private set
        var refreshDetailCallCount = 0
            private set
        var inboxRequestCount = 0
            private set
        var markCallCount = 0
            private set

        suspend fun emit(items: List<PostNotification>) {
            inbox.emit(items)
        }

        suspend fun emitConfirmedReads(ids: Set<String>, userId: String = "user-1") {
            readSnapshots.emit(InboxReadSnapshot(userId, ids))
        }

        suspend fun startSync(userId: String, requestId: Long) {
            syncStatuses.emit(InboxSyncStatus(userId, requestId, isSyncing = true))
        }

        suspend fun completeSync(userId: String, requestId: Long) {
            syncStatuses.emit(InboxSyncStatus(userId, requestId, isSyncing = false))
        }

        override fun getNewsfeed(
            category: NotificationCategory,
        ): Flow<List<PostNotification>> = inbox

        override suspend fun getNotificationDetail(
            notificationId: String,
        ): Result<PostNotification?> = Result.success(detail)

        override fun getInbox(): Flow<List<PostNotification>> {
            inboxRequestCount++
            return inbox
        }

        lateinit var remoteSyncCallback: (Result<Unit>) -> Unit

        override fun observeInbox(onRemoteSync: (Result<Unit>) -> Unit): Flow<List<PostNotification>> {
            remoteSyncCallback = onRemoteSync
            return getInbox()
        }

        override val inboxReadSnapshots: Flow<InboxReadSnapshot> = readSnapshots

        override val inboxSyncStatus: Flow<InboxSyncStatus?> = syncStatuses

        override suspend fun markInboxNotificationRead(
            notificationId: String,
            expectedUserId: String,
        ): Result<Unit> {
            markCallCount++
            checkedUserIds += expectedUserId
            markedIds += notificationId
            val result = markResults.removeFirst()
            markGates.removeFirstOrNull()?.await()
            return result
        }

        override suspend fun getInboxNotification(
            notificationId: String,
        ): Result<PostNotification?> {
            detailCallCount++
            val result = detailResults.removeFirstOrNull()?.await() ?: Result.success(detail)
            result.getOrNull()?.takeIf { it.readAt != null }?.let { item ->
                readSnapshots.emit(InboxReadSnapshot("user-1", setOf(item.id)))
                yield()
            }
            return result
        }

        override suspend fun refreshInboxNotification(
            notificationId: String,
        ): Result<PostNotification?> {
            refreshDetailCallCount++
            refreshDetailGate?.let { return it.await() }
            return refreshDetailResults.removeFirstOrNull() ?: Result.success(detail)
        }

        val checkedUserIds = mutableListOf<String>()
        val markedIds = mutableListOf<String>()
        val markAllUserIds = mutableListOf<String>()
        val dismissedIds = mutableListOf<String>()
        val dismissResults = ArrayDeque<Result<Unit>>()

        override suspend fun dismissNotification(notificationId: String): Result<Unit> {
            dismissedIds += notificationId
            return dismissResults.removeFirstOrNull() ?: Result.success(Unit)
        }

        override suspend fun markAllInboxNotificationsRead(expectedUserId: String): Result<Unit> {
            markAllUserIds += expectedUserId
            return markAllResults.removeFirstOrNull() ?: Result.success(Unit)
        }
    }

    private class FakeUserNotificationRepository(initialUnreadCount: Int = 0) : UserNotificationRepository {
        override val unreadCount = MutableStateFlow(initialUnreadCount)
        override var currentUserId: String? = "user-1"
        var scheduledRefreshCalls = 0
            private set
        private val discountedReads = mutableSetOf<String>()

        override suspend fun refreshUnreadCount(): Result<Int> = Result.success(0)

        override fun scheduleUnreadCountRefresh() {
            scheduledRefreshCalls++
        }

        override fun clearUnreadCount() = Unit

        override fun beginBadgeRead(userId: String, notificationId: String) {
            if (currentUserId == userId && unreadCount.value > 0 && discountedReads.add(notificationId)) {
                unreadCount.value--
            }
        }

        override fun finishBadgeRead(userId: String, notificationId: String, confirmed: Boolean) {
            if (discountedReads.remove(notificationId) && !confirmed) unreadCount.value++
        }
    }
}
