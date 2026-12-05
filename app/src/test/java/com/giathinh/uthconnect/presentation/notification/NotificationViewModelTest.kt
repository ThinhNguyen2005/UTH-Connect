package com.giathinh.uthconnect.presentation.notification

import com.giathinh.uthconnect.domain.analytics.AnalyticsEvent
import com.giathinh.uthconnect.domain.analytics.AnalyticsTracker
import com.giathinh.uthconnect.domain.model.NotificationCategory
import com.giathinh.uthconnect.domain.model.NotificationItem
import com.giathinh.uthconnect.domain.model.PostNotification
import com.giathinh.uthconnect.domain.model.UserNotificationType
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
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class NotificationViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule(StandardTestDispatcher())

    @Test
    fun `opening notification tracks only a fixed event and collapsing does not`() = runTest {
        val events = mutableListOf<AnalyticsEvent>()
        val analytics = object : AnalyticsTracker {
            override fun track(event: AnalyticsEvent) {
                events += event
            }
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
        assertTrue(viewModel.uiState.value.errorMessage != null)

        viewModel.onAction(NotificationAction.RefreshDetail(notification.id))
        advanceUntilIdle()

        assertEquals("Fetched again", viewModel.uiState.value.detail?.title)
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
    fun `mark all confirms an ID with an individual read mutation pending`() = runTest {
        val notification = notification("notification-mark-all-pending-read")
        val individualReadGate = CompletableDeferred<Unit>()
        val repository = FakeNotificationRepository(
            markResults = ArrayDeque(listOf(Result.failure(IllegalStateException("temporary")))),
            markAllResults = ArrayDeque(listOf(Result.success(Unit))),
            markGates = ArrayDeque(listOf(individualReadGate)),
        )
        val viewModel = createViewModel(repository)
        advanceUntilIdle()
        repository.emit(listOf(notification))
        advanceUntilIdle()

        viewModel.onAction(NotificationAction.ClickNotification(notification.id))
        advanceUntilIdle()
        viewModel.onAction(NotificationAction.MarkAllAsRead)
        advanceUntilIdle()
        individualReadGate.complete(Unit)
        advanceUntilIdle()

        assertTrue(notification.id in viewModel.uiState.value.readNotificationIds)
        assertTrue(!viewModel.uiState.value.readMutationFailed)
        assertTrue(repository.markCallCount == 1)
        assertTrue(repository.markAllCallCount == 1)
    }

    @Test
    fun `failed mark all read shows error and retries the mutation`() = runTest {
        val notification = notification("notification-mark-all")
        val repository = FakeNotificationRepository(
            markResults = ArrayDeque(),
            markAllResults = ArrayDeque(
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

        viewModel.onAction(NotificationAction.MarkAllAsRead)
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.readMutationFailed)
        assertTrue(notification.id !in viewModel.uiState.value.readNotificationIds)
        assertTrue(repository.markAllCallCount == 1)

        viewModel.onAction(NotificationAction.RetryReadMutations)
        advanceUntilIdle()

        assertTrue(!viewModel.uiState.value.readMutationFailed)
        assertTrue(notification.id in viewModel.uiState.value.readNotificationIds)
        assertTrue(repository.markAllCallCount == 2)
    }

    @Test
    fun `failed mark all before inbox loads is retained and retried`() = runTest {
        val repository = FakeNotificationRepository(
            markResults = ArrayDeque(),
            markAllResults = ArrayDeque(
                listOf(
                    Result.failure(IllegalStateException("temporary")),
                    Result.success(Unit),
                ),
            ),
        )
        val viewModel = createViewModel(repository)
        advanceUntilIdle()

        viewModel.onAction(NotificationAction.MarkAllAsRead)
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.notifications.isEmpty())
        assertTrue(viewModel.uiState.value.readMutationFailed)
        assertTrue(repository.markAllCallCount == 1)

        viewModel.onAction(NotificationAction.RetryReadMutations)
        advanceUntilIdle()

        assertTrue(!viewModel.uiState.value.readMutationFailed)
        assertTrue(repository.markAllCallCount == 2)
    }

    @Test
    fun `superseded mark all failure is retained for retry`() = runTest {
        val notification = notification("notification-mark-all-superseded")
        val markAllGate = CompletableDeferred<Unit>()
        val repository = FakeNotificationRepository(
            markResults = ArrayDeque(listOf(Result.success(Unit))),
            markAllResults = ArrayDeque(
                listOf(
                    Result.failure(IllegalStateException("temporary")),
                    Result.success(Unit),
                ),
            ),
            markAllGates = ArrayDeque(listOf(markAllGate)),
            detail = notification,
        )
        val viewModel = createViewModel(repository)
        advanceUntilIdle()
        repository.emit(listOf(notification))
        advanceUntilIdle()

        viewModel.onAction(NotificationAction.MarkAllAsRead)
        advanceUntilIdle()
        viewModel.onAction(NotificationAction.LoadDetail(notification.id))
        advanceUntilIdle()
        markAllGate.complete(Unit)
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.readMutationFailed)
        assertTrue(repository.markAllCallCount == 1)

        viewModel.onAction(NotificationAction.RetryReadMutations)
        advanceUntilIdle()

        assertTrue(!viewModel.uiState.value.readMutationFailed)
        assertTrue(repository.markAllCallCount == 2)
    }

    @Test
    fun `failed mark all stays retryable after individual reads are confirmed`() = runTest {
        val first = notification("notification-a")
        val second = notification("notification-b")
        val repository = FakeNotificationRepository(
            markResults = ArrayDeque(listOf(Result.success(Unit), Result.success(Unit))),
            markAllResults = ArrayDeque(
                listOf(
                    Result.failure(IllegalStateException("temporary")),
                    Result.success(Unit),
                ),
            ),
        )
        val viewModel = createViewModel(repository)
        advanceUntilIdle()
        repository.emit(listOf(first, second))
        advanceUntilIdle()

        viewModel.onAction(NotificationAction.MarkAllAsRead)
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.readMutationFailed)

        viewModel.onAction(NotificationAction.ClickNotification(first.id))
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.readMutationFailed)

        viewModel.onAction(NotificationAction.ClickNotification(second.id))
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.readMutationFailed)
        assertTrue(first.id in viewModel.uiState.value.readNotificationIds)
        assertTrue(second.id in viewModel.uiState.value.readNotificationIds)

        viewModel.onAction(NotificationAction.RetryReadMutations)
        advanceUntilIdle()

        assertTrue(!viewModel.uiState.value.readMutationFailed)
        assertTrue(repository.markAllCallCount == 2)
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
        assertTrue(!viewModel.uiState.value.isRefreshing)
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
        private val markAllResults: ArrayDeque<Result<Unit>> = ArrayDeque(listOf(Result.success(Unit))),
        private val markGates: ArrayDeque<CompletableDeferred<Unit>> = ArrayDeque(),
        private val markAllGates: ArrayDeque<CompletableDeferred<Unit>> = ArrayDeque(),
        private val detail: PostNotification? = null,
        private val detailResults: ArrayDeque<CompletableDeferred<Result<PostNotification?>>> = ArrayDeque(),
        private val refreshDetailResults: ArrayDeque<Result<PostNotification?>> = ArrayDeque(),
        private val refreshDetailGate: CompletableDeferred<Result<PostNotification?>>? = null,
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
        var markAllCallCount = 0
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

        override val inboxReadSnapshots: Flow<InboxReadSnapshot> = readSnapshots

        override val inboxSyncStatus: Flow<InboxSyncStatus?> = syncStatuses

        override suspend fun markInboxNotificationRead(
            notificationId: String,
            expectedUserId: String,
        ): Result<Unit> {
            markCallCount++
            checkedUserIds += expectedUserId
            val result = markResults.removeFirst()
            markGates.removeFirstOrNull()?.await()
            return result
        }

        override suspend fun markAllInboxNotificationsRead(expectedUserId: String): Result<Unit> {
            markAllCallCount++
            checkedUserIds += expectedUserId
            val result = markAllResults.removeFirst()
            markAllGates.removeFirstOrNull()?.await()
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
    }

    private class FakeUserNotificationRepository : UserNotificationRepository {
        override val unreadCount = MutableStateFlow(0)
        override var currentUserId: String? = "user-1"
        var scheduledRefreshCalls = 0
            private set

        override fun getNotifications(): Flow<List<NotificationItem>> = flowOf(emptyList())

        override suspend fun refreshUnreadCount(): Result<Int> = Result.success(0)

        override fun scheduleUnreadCountRefresh() {
            scheduledRefreshCalls++
        }

        override fun clearUnreadCount() = Unit

        override suspend fun markAsRead(notificationId: String): Result<Boolean> = Result.success(false)
    }
}
