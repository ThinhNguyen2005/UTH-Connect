package com.giathinh.uthconnect.presentation.notification

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.giathinh.uthconnect.domain.analytics.AnalyticsEvent
import com.giathinh.uthconnect.domain.analytics.AnalyticsTracker
import com.giathinh.uthconnect.domain.analytics.NoopAnalyticsTracker
import com.giathinh.uthconnect.domain.model.PostNotification
import com.giathinh.uthconnect.domain.repository.NotificationRepository
import com.giathinh.uthconnect.domain.repository.UserNotificationRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject

sealed interface NotificationNavigationEvent {
    data object Back : NotificationNavigationEvent
    data class OpenDetail(val notificationId: String) : NotificationNavigationEvent
    data class OpenSource(val type: String, val id: String, val fromPush: Boolean = false) : NotificationNavigationEvent
}

internal fun PostNotification.sourceOnTap(): NotificationNavigationEvent.OpenSource? = when (val type = targetType) {
    "EVENT", "HOUSING", "RIDE_SHARE" -> targetId?.takeIf { it.isNotBlank() }?.let {
        NotificationNavigationEvent.OpenSource(type, it)
    }

    "INCIDENT" -> NotificationNavigationEvent.OpenSource(type, targetId.orEmpty())

    else -> null
}

internal fun PostNotification.destinationOnTap(): NotificationNavigationEvent.OpenSource? {
    val source = sourceOnTap()
    if (source != null) return source
    return campusAnnouncementId()?.let { NotificationNavigationEvent.OpenSource("ANNOUNCEMENT", it) }
}

private fun PostNotification.campusAnnouncementId(): String? {
    if (inboxTab() != NotificationTab.GENERAL) return null
    return when {
        sourceTable == "notifications" -> id
        sourceOriginTable == "notifications" -> sourceId?.takeIf { it.isNotBlank() }
        else -> null
    }
}

@HiltViewModel
@Suppress("TooManyFunctions")
class NotificationViewModel @Inject constructor(
    private val notificationRepository: NotificationRepository,
    private val userNotificationRepository: UserNotificationRepository,
    private val analytics: AnalyticsTracker = NoopAnalyticsTracker,
) : ViewModel() {

    private val _uiState = MutableStateFlow(NotificationUiState(isLoading = true))
    val uiState: StateFlow<NotificationUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<NotificationNavigationEvent>(extraBufferCapacity = 64)
    val events: SharedFlow<NotificationNavigationEvent> = _events.asSharedFlow()

    private val readMutationMutex = Mutex()
    private val pendingReadIds = mutableSetOf<String>()
    private val pendingDismissals = mutableSetOf<Pair<String, String>>()
    private val readMutationVersions = mutableMapOf<String, Long>()
    private val serverConfirmedReadIds = mutableSetOf<String>()
    private val readSnapshotsByUser = mutableMapOf<String, Set<String>>()
    private data class CompletedReadMutation(
        val ids: Set<String>,
        val succeeded: Boolean,
    )
    private val completedReadMutations = mutableListOf<CompletedReadMutation>()
    private val failedReadMutations = mutableSetOf<String>()
    private var markAllReadFailed = false
    private val hasReadFailures get() = markAllReadFailed || failedReadMutations.isNotEmpty()
    private var nextReadMutationVersion = 0L
    private var inboxLoadGeneration = 0L
    private var inboxLoadJob: Job? = null
    private var hasResumedInbox = false
    private var detailLoadGeneration = 0L
    private var lastCompletedInboxSyncRequestId = 0L
    private var isInboxSyncing = false
    private var currentAccountId: String? = userNotificationRepository.currentUserId

    init {
        viewModelScope.launch {
            notificationRepository.inboxSyncErrors.collect { message ->
                _uiState.update {
                    if (it.isRefreshing || it.inboxRefreshFailure != null) return@update it
                    it.copy(
                        inboxErrorMessage = message,
                        isLoading = if (message == null) it.isLoading else false,
                    )
                }
            }
        }
        viewModelScope.launch {
            notificationRepository.inboxReadSnapshots.collect { snapshot ->
                readSnapshotsByUser[snapshot.userId] = snapshot.readIds
                if (snapshot.userId != currentAccountId) return@collect
                serverConfirmedReadIds.clear()
                serverConfirmedReadIds += snapshot.readIds
                clearConfirmedReadFailures()
                _uiState.update { state ->
                    state.copy(
                        readNotificationIds = state.readNotificationIds + snapshot.readIds,
                        readMutationFailed = hasReadFailures,
                    )
                }
            }
        }
        viewModelScope.launch {
            notificationRepository.inboxSyncStatus.collect { status ->
                if (status == null || status.userId != currentAccountId) return@collect
                isInboxSyncing = status.isSyncing
                if (status.isSyncing) return@collect
                if (status.requestId <= lastCompletedInboxSyncRequestId) return@collect
                lastCompletedInboxSyncRequestId = status.requestId
                _uiState.update { it.copy(isLoading = false) }
            }
        }
        loadNotifications()
    }

    fun onAction(action: NotificationAction) {
        when (action) {
            is NotificationAction.Back -> {
                viewModelScope.launch { _events.emit(NotificationNavigationEvent.Back) }
            }

            is NotificationAction.SelectCategory -> {
                _uiState.update { it.copy(selectedCategory = action.category) }
            }

            is NotificationAction.SelectTab -> {
                _uiState.update { it.copy(selectedTab = action.tab, selectedCategory = null) }
            }

            is NotificationAction.ClickNotification -> clickNotification(action.notificationId)

            NotificationAction.MarkAllAsRead -> {
                if (_uiState.value.canMarkAllAsRead) markAllAsRead()
            }

            is NotificationAction.Refresh -> {
                loadNotifications(isRefresh = true)
            }

            NotificationAction.RetryInbox -> loadNotifications(isRefresh = true)

            is NotificationAction.LoadDetail -> loadDetail(action)

            NotificationAction.CollapseNotification -> collapseNotification()

            is NotificationAction.RefreshDetail -> refreshDetail(action.notificationId)

            NotificationAction.RetryReadMutations -> retryFailedReadMutations()

            is NotificationAction.DismissNotification -> dismissNotification(action.notificationId)
        }
    }

    fun onInboxResumed() {
        // The initial load is already started in init. Sync again when revisiting this entry.
        if (hasResumedInbox) loadNotifications()
        hasResumedInbox = true
    }

    private fun clickNotification(notificationId: String) {
        val state = _uiState.value
        if (notificationId != state.detailId) {
            analytics.track(AnalyticsEvent.NOTIFICATION_OPENED)
            if (notificationId !in state.readNotificationIds) {
                startReadMutation(notificationId)
            }
        }
        val event = state.notifications.firstOrNull { it.id == notificationId }?.destinationOnTap()
            ?: NotificationNavigationEvent.OpenDetail(notificationId)
        viewModelScope.launch { _events.emit(event) }
    }

    private fun dismissNotification(notificationId: String) {
        val expectedUserId = currentAccountId?.takeIf { it == userNotificationRepository.currentUserId } ?: return
        val request = expectedUserId to notificationId
        if (!pendingDismissals.add(request)) return
        viewModelScope.launch {
            try {
                if (userNotificationRepository.currentUserId != expectedUserId) return@launch
                val result = notificationRepository.dismissNotification(notificationId)
                if (userNotificationRepository.currentUserId != expectedUserId || currentAccountId != expectedUserId) {
                    return@launch
                }
                _uiState.update {
                    val failures = if (result.isFailure) {
                        it.failedDismissIds + notificationId
                    } else {
                        it.failedDismissIds - notificationId
                    }
                    it.copy(failedDismissIds = failures)
                }
                if (result.isSuccess) {
                    refreshUnreadBadge()
                    if (_uiState.value.detailId == notificationId) collapseNotification()
                }
            } finally {
                pendingDismissals.remove(request)
            }
        }
    }

    @Suppress("LongMethod")
    private fun loadNotifications(isRefresh: Boolean = false) {
        val latestAccountId = userNotificationRepository.currentUserId
        if (isRefresh && _uiState.value.isRefreshing && latestAccountId == currentAccountId) return
        if (latestAccountId != currentAccountId) resetInboxAccount(latestAccountId)
        val generation = ++inboxLoadGeneration
        inboxLoadJob?.cancel()
        val requestReadVersion = nextReadMutationVersion
        val completedMutationsAtStart = completedReadMutations.size
        val selectedTab = _uiState.value.selectedTab
        _uiState.update {
            it.copy(
                isLoading = !isRefresh && it.notifications.isEmpty(),
                isRefreshing = isRefresh,
                inboxRefreshFailure = null,
                inboxRefreshSucceeded = false,
                inboxErrorMessage = null,
            )
        }
        inboxLoadJob = viewModelScope.launch {
            notificationRepository.observeInbox { outcome ->
                finishExplicitInboxRefresh(generation, latestAccountId, selectedTab, outcome)
            }.catch { error ->
                if (error is CancellationException) throw error
                finishExplicitInboxRefresh(generation, latestAccountId, selectedTab, Result.failure(error))
                if (isCurrentInboxLoad(generation, latestAccountId) && !isRefresh) {
                    _uiState.update { it.copy(isLoading = false, inboxErrorMessage = error.localizedMessage) }
                }
            }
                .collect { list ->
                    if (!isCurrentInboxLoad(generation, latestAccountId)) return@collect
                    _uiState.update {
                        val readIds = inboxReadIds(
                            it.readNotificationIds,
                            requestReadVersion,
                            completedMutationsAtStart,
                        )
                        it.copy(
                            isLoading = list.isEmpty() && isInboxSyncing && it.inboxErrorMessage == null,
                            notifications = list,
                            readNotificationIds = readIds + pendingReadIds,
                            readMutationFailed = hasReadFailures,
                        )
                    }
                }
        }
    }

    private fun resetInboxAccount(latestAccountId: String?) {
        currentAccountId = latestAccountId
        pendingReadIds.clear()
        readMutationVersions.clear()
        serverConfirmedReadIds.clear()
        serverConfirmedReadIds += readSnapshotsByUser[latestAccountId].orEmpty()
        completedReadMutations.clear()
        failedReadMutations.clear()
        markAllReadFailed = false
        isInboxSyncing = false
        _uiState.value = NotificationUiState(
            isLoading = true,
            readNotificationIds = serverConfirmedReadIds.toSet(),
        )
    }

    private fun inboxReadIds(
        current: Set<String>,
        requestReadVersion: Long,
        completedMutationsAtStart: Int,
    ): Set<String> {
        val completedAfterStart = completedReadMutations.drop(completedMutationsAtStart)
        return if (
            requestReadVersion == nextReadMutationVersion && completedAfterStart.isEmpty()
        ) {
            serverConfirmedReadIds
        } else {
            // Keep optimistic mutations created after this GET started;
            // an older response must not erase a newer read action.
            val latestMutationById = linkedMapOf<String, Boolean>()
            completedAfterStart.forEach { mutation ->
                mutation.ids.forEach { id ->
                    latestMutationById[id] = latestMutationById[id] == true || mutation.succeeded
                }
            }
            latestMutationById.entries.fold(
                current + serverConfirmedReadIds,
            ) { ids, (id, succeeded) ->
                val isConfirmedRead = id in serverConfirmedReadIds
                if (succeeded || isConfirmedRead) ids + id else ids - id
            }
        }
    }

    private fun isCurrentInboxLoad(generation: Long, accountId: String?): Boolean {
        if (generation != inboxLoadGeneration) return false
        return accountId == userNotificationRepository.currentUserId
    }

    private fun finishExplicitInboxRefresh(
        generation: Long,
        accountId: String?,
        selectedTab: NotificationTab,
        outcome: Result<Unit>,
    ) {
        if (generation != inboxLoadGeneration) return
        if (accountId != userNotificationRepository.currentUserId) {
            loadNotifications()
            return
        }
        val failure = outcome.exceptionOrNull()?.inboxRefreshFailure()
        _uiState.update { state ->
            if (!state.isRefreshing) return@update state
            state.copy(
                isLoading = false,
                isRefreshing = false,
                inboxErrorMessage = null,
                inboxRefreshFailure = failure,
                inboxRefreshSucceeded = outcome.isSuccess && selectedTab == state.selectedTab,
            )
        }
    }

    fun consumeInboxRefreshSuccess() {
        _uiState.update { it.copy(inboxRefreshSucceeded = false) }
    }

    private fun clearConfirmedReadFailures() {
        failedReadMutations.removeAll(serverConfirmedReadIds)
    }

    private fun collapseNotification() {
        detailLoadGeneration++
        _uiState.update {
            it.copy(
                detailId = null,
                detail = null,
                isDetailLoading = false,
                isDetailRefreshing = false,
                detailUnavailable = false,
                errorMessage = null,
            )
        }
    }

    private fun loadDetail(action: NotificationAction.LoadDetail) {
        if (userNotificationRepository.currentUserId != currentAccountId) {
            loadNotifications()
            return
        }
        val expectedUserId = userNotificationRepository.currentUserId
        val notificationId = action.notificationId
        val generation = ++detailLoadGeneration
        _uiState.update {
            it.copy(
                detailId = notificationId,
                detail = null,
                isDetailLoading = true,
                isDetailRefreshing = false,
                detailUnavailable = false,
                errorMessage = null,
            )
        }
        viewModelScope.launch {
            notificationRepository.getInboxNotification(notificationId).fold(
                onSuccess = { detail ->
                    if (!isCurrentDetailRequest(notificationId, expectedUserId, generation)) return@fold
                    handleLoadedDetail(action, expectedUserId, detail)
                },
                onFailure = { error ->
                    if (!isCurrentDetailRequest(notificationId, expectedUserId, generation)) return@fold
                    _uiState.update { it.copy(isDetailLoading = false, errorMessage = error.localizedMessage) }
                },
            )
        }
    }

    private suspend fun handleLoadedDetail(
        action: NotificationAction.LoadDetail,
        expectedUserId: String?,
        detail: PostNotification?,
    ) {
        val directPushSource = detail?.sourceOnTap()?.takeIf {
            action.fromPush && (it.type == "INCIDENT" || it.type == "RIDE_SHARE")
        }
        val tab = detail?.inboxTab()?.takeIf { action.fromPush }
        _uiState.update {
            it.copy(
                detailId = it.detailId.takeIf { directPushSource == null },
                detail = detail.takeIf { directPushSource == null },
                isDetailLoading = false,
                selectedTab = tab ?: it.selectedTab,
                selectedCategory = if (tab == null) it.selectedCategory else null,
            )
        }
        if (detail != null && action.markRead) handleDetailReadState(action.notificationId, expectedUserId)
        if (directPushSource != null) _events.emit(directPushSource.copy(fromPush = true))
    }

    private fun handleDetailReadState(notificationId: String, expectedUserId: String?) {
        if (notificationId in serverConfirmedReadIds) {
            _uiState.update {
                it.copy(
                    readNotificationIds = it.readNotificationIds + notificationId,
                    readMutationFailed = hasReadFailures,
                )
            }
        } else if (expectedUserId != null) {
            startReadMutation(notificationId)
        }
    }

    private fun isCurrentDetailRequest(
        notificationId: String,
        userId: String?,
        generation: Long,
    ): Boolean = generation == detailLoadGeneration &&
        _uiState.value.detailId == notificationId &&
        userId == userNotificationRepository.currentUserId

    private fun refreshDetail(notificationId: String) {
        if (_uiState.value.detailId != notificationId) return
        if (userNotificationRepository.currentUserId != currentAccountId) {
            loadNotifications()
            return
        }
        val expectedUserId = userNotificationRepository.currentUserId
        val generation = ++detailLoadGeneration
        _uiState.update { it.copy(isDetailRefreshing = true, detailUnavailable = false, errorMessage = null) }
        viewModelScope.launch {
            notificationRepository.refreshInboxNotification(notificationId).fold(
                onSuccess = { detail ->
                    if (!isCurrentDetailRequest(notificationId, expectedUserId, generation)) return@fold
                    if (detail == null) {
                        _uiState.update {
                            it.copy(
                                detail = null,
                                isDetailRefreshing = false,
                                detailUnavailable = true,
                            )
                        }
                    } else {
                        if (detail.readAt != null) {
                            serverConfirmedReadIds += notificationId
                            clearConfirmedReadFailures()
                        }
                        _uiState.update {
                            it.copy(
                                detail = detail,
                                isDetailRefreshing = false,
                                errorMessage = null,
                                readNotificationIds = if (detail.readAt != null) {
                                    it.readNotificationIds + notificationId
                                } else {
                                    it.readNotificationIds
                                },
                                readMutationFailed = hasReadFailures,
                            )
                        }
                    }
                },
                onFailure = { error ->
                    if (!isCurrentDetailRequest(notificationId, expectedUserId, generation)) return@fold
                    _uiState.update { it.copy(isDetailRefreshing = false, errorMessage = error.localizedMessage) }
                },
            )
        }
    }

    private fun startReadMutation(notificationId: String) {
        val expectedUserId = userNotificationRepository.currentUserId ?: return
        if (expectedUserId != currentAccountId) {
            loadNotifications()
            return
        }

        val version = ++nextReadMutationVersion
        if (pendingReadIds.add(notificationId)) {
            userNotificationRepository.beginBadgeRead(expectedUserId, notificationId)
        }
        readMutationVersions[notificationId] = version
        _uiState.update { it.copy(readNotificationIds = it.readNotificationIds + notificationId) }

        viewModelScope.launch(start = CoroutineStart.UNDISPATCHED) {
            var confirmed = false
            var keepBadgePending = false
            try {
                val result = readMutationMutex.withLock {
                    if (userNotificationRepository.currentUserId != expectedUserId) return@launch
                    notificationRepository.markInboxNotificationRead(notificationId, expectedUserId)
                }
                if (userNotificationRepository.currentUserId != expectedUserId) return@launch
                val ownsRead = readMutationVersions[notificationId] == version
                confirmed = result.isSuccess || notificationId in serverConfirmedReadIds
                keepBadgePending = !confirmed && !ownsRead
                finishReadMutation(notificationId, result.isSuccess, confirmed, ownsRead)
            } finally {
                if (!keepBadgePending) {
                    userNotificationRepository.finishBadgeRead(expectedUserId, notificationId, confirmed)
                }
            }
            refreshUnreadBadge()
        }
    }

    private fun markAllAsRead() {
        val expectedUserId = currentAccountId ?: return
        if (userNotificationRepository.currentUserId != expectedUserId || _uiState.value.isMarkingAllRead) return
        _uiState.update { it.copy(isMarkingAllRead = true) }
        viewModelScope.launch {
            val result = readMutationMutex.withLock {
                if (userNotificationRepository.currentUserId != expectedUserId) return@withLock null
                notificationRepository.markAllInboxNotificationsRead(expectedUserId)
            }
            if (result == null || userNotificationRepository.currentUserId != expectedUserId) {
                loadNotifications()
                return@launch
            }
            markAllReadFailed = result.isFailure
            if (result.isSuccess) failedReadMutations.clear()
            _uiState.update { it.copy(isMarkingAllRead = false, readMutationFailed = hasReadFailures) }
            refreshUnreadBadge()
            loadNotifications()
        }
    }

    private fun retryFailedReadMutations() {
        if (userNotificationRepository.currentUserId != currentAccountId) return
        if (markAllReadFailed) {
            markAllAsRead()
            return
        }
        val failed = failedReadMutations.toList()
        failedReadMutations.clear()
        _uiState.update { it.copy(readMutationFailed = false) }
        failed.forEach(::startReadMutation)
    }

    private fun refreshUnreadBadge() {
        userNotificationRepository.scheduleUnreadCountRefresh()
    }

    private fun finishReadMutation(
        notificationId: String,
        succeeded: Boolean,
        confirmed: Boolean,
        ownsRead: Boolean,
    ) {
        if (succeeded) serverConfirmedReadIds += notificationId
        clearConfirmedReadFailures()
        if (ownsRead) {
            pendingReadIds.remove(notificationId)
            readMutationVersions.remove(notificationId)
            completedReadMutations += CompletedReadMutation(setOf(notificationId), confirmed)
            if (!confirmed) failedReadMutations += notificationId
        }
        _uiState.update { state ->
            val readIds = if (ownsRead && !confirmed) {
                state.readNotificationIds - notificationId
            } else {
                state.readNotificationIds
            }
            state.copy(
                readNotificationIds = readIds,
                readMutationFailed = hasReadFailures,
            )
        }
    }
}
