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

    private val _events = MutableSharedFlow<NotificationNavigationEvent>()
    val events: SharedFlow<NotificationNavigationEvent> = _events.asSharedFlow()

    private val readMutationMutex = Mutex()
    private val pendingReadIds = mutableSetOf<String>()
    private val readMutationVersions = mutableMapOf<String, Long>()
    private val readMutationPreviousStates = mutableMapOf<Long, Set<String>>()
    private val serverConfirmedReadIds = mutableSetOf<String>()
    private val readSnapshotsByUser = mutableMapOf<String, Set<String>>()
    private data class CompletedReadMutation(
        val ids: Set<String>,
        val succeeded: Boolean,
    )
    private val completedReadMutations = mutableListOf<CompletedReadMutation>()
    private data class FailedReadMutation(
        val userId: String,
        val ids: List<String>,
        val markAll: Boolean,
    )
    private val failedReadMutations = linkedMapOf<Long, FailedReadMutation>()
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
                    it.copy(
                        inboxErrorMessage = message,
                        isLoading = if (message == null) it.isLoading else false,
                        isRefreshing = if (message == null) it.isRefreshing else false,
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
                        readMutationFailed = failedReadMutations.isNotEmpty(),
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
                _uiState.update { it.copy(isLoading = false, isRefreshing = false) }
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

            is NotificationAction.MarkAllAsRead -> {
                val currentState = _uiState.value
                val ids = currentState.notifications.map { it.id }
                startReadMutation(ids, markAll = true)
            }

            is NotificationAction.ClickNotification -> clickNotification(action.notificationId)

            is NotificationAction.Refresh -> {
                loadNotifications(isRefresh = true)
            }

            NotificationAction.RetryInbox -> loadNotifications()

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
        if (notificationId != _uiState.value.detailId) {
            analytics.track(AnalyticsEvent.NOTIFICATION_OPENED)
        }
        if (notificationId !in pendingReadIds && notificationId != _uiState.value.detailId) {
            startReadMutation(listOf(notificationId), markAll = false)
        }
        viewModelScope.launch { _events.emit(NotificationNavigationEvent.OpenDetail(notificationId)) }
    }

    private fun dismissNotification(notificationId: String) {
        val expectedUserId = currentAccountId ?: return
        if (userNotificationRepository.currentUserId != expectedUserId) return
        viewModelScope.launch {
            val result = notificationRepository.dismissNotification(notificationId)
            if (userNotificationRepository.currentUserId != expectedUserId) return@launch
            result.onSuccess {
                refreshUnreadBadge()
                if (_uiState.value.detailId == notificationId) collapseNotification()
            }.onFailure { error ->
                val message = error.localizedMessage ?: "Không thể xóa thông báo. Vui lòng thử lại."
                _uiState.update { it.copy(inboxErrorMessage = message) }
            }
        }
    }

    @Suppress("LongMethod")
    private fun loadNotifications(isRefresh: Boolean = false) {
        val latestAccountId = userNotificationRepository.currentUserId
        if (latestAccountId != currentAccountId) {
            currentAccountId = latestAccountId
            pendingReadIds.clear()
            readMutationVersions.clear()
            readMutationPreviousStates.clear()
            serverConfirmedReadIds.clear()
            serverConfirmedReadIds += readSnapshotsByUser[latestAccountId].orEmpty()
            completedReadMutations.clear()
            failedReadMutations.clear()
            isInboxSyncing = false
            _uiState.value = NotificationUiState(
                isLoading = true,
                readNotificationIds = serverConfirmedReadIds.toSet(),
            )
        }
        val generation = ++inboxLoadGeneration
        inboxLoadJob?.cancel()
        val requestReadVersion = nextReadMutationVersion
        val completedMutationsAtStart = completedReadMutations.size
        _uiState.update { it.copy(isLoading = !isRefresh && it.notifications.isEmpty(), isRefreshing = isRefresh) }
        inboxLoadJob = viewModelScope.launch {
            notificationRepository.getInbox()
                .catch { error ->
                    if (generation != inboxLoadGeneration) return@catch
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isRefreshing = false,
                            inboxErrorMessage = error.localizedMessage,
                        )
                    }
                }
                .collect { list ->
                    if (generation != inboxLoadGeneration) return@collect
                    _uiState.update {
                        val completedAfterStart = completedReadMutations.drop(completedMutationsAtStart)
                        val readIds = if (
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
                                it.readNotificationIds + serverConfirmedReadIds,
                            ) { ids, (id, succeeded) ->
                                val isConfirmedRead = id in serverConfirmedReadIds
                                if (succeeded || isConfirmedRead) ids + id else ids - id
                            }
                        }
                        it.copy(
                            isLoading = list.isEmpty() && isInboxSyncing && it.inboxErrorMessage == null,
                            notifications = list,
                            readNotificationIds = readIds + pendingReadIds,
                            readMutationFailed = failedReadMutations.isNotEmpty(),
                        )
                    }
                }
        }
    }

    private fun clearConfirmedReadFailures() {
        failedReadMutations.entries.removeIf { (_, mutation) ->
            !mutation.markAll && mutation.userId == currentAccountId && mutation.ids.isNotEmpty() &&
                mutation.ids.all { it in serverConfirmedReadIds }
        }
    }

    private fun collapseNotification() {
        detailLoadGeneration++
        _uiState.update {
            it.copy(
                detailId = null,
                detail = null,
                isDetailLoading = false,
                isDetailRefreshing = false,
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

    private fun handleLoadedDetail(
        action: NotificationAction.LoadDetail,
        expectedUserId: String?,
        detail: PostNotification?,
    ) {
        val tab = detail?.inboxTab()?.takeIf { action.selectTab }
        _uiState.update {
            it.copy(
                detail = detail,
                isDetailLoading = false,
                selectedTab = tab ?: it.selectedTab,
                selectedCategory = if (tab == null) it.selectedCategory else null,
            )
        }
        if (detail != null && action.markRead) handleDetailReadState(action.notificationId, expectedUserId)
    }

    private fun handleDetailReadState(notificationId: String, expectedUserId: String?) {
        if (notificationId in serverConfirmedReadIds) {
            _uiState.update {
                it.copy(
                    readNotificationIds = it.readNotificationIds + notificationId,
                    readMutationFailed = failedReadMutations.isNotEmpty(),
                )
            }
        } else {
            expectedUserId?.let { userId -> markDetailRead(notificationId, userId) }
        }
    }

    private fun markDetailRead(notificationId: String, userId: String) {
        val version = markReadOptimistically(listOf(notificationId))
        viewModelScope.launch {
            val result = readMutationMutex.withLock {
                if (userNotificationRepository.currentUserId != userId) {
                    Result.failure(IllegalStateException("Supabase session changed"))
                } else {
                    notificationRepository.markInboxNotificationRead(notificationId, userId)
                }
            }
            if (userNotificationRepository.currentUserId != userId) return@launch
            finishReadMutation(listOf(notificationId), version, result, markAll = false, userId = userId)
            refreshUnreadBadge()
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
        _uiState.update { it.copy(isDetailRefreshing = true, errorMessage = null) }
        viewModelScope.launch {
            notificationRepository.refreshInboxNotification(notificationId).fold(
                onSuccess = { detail ->
                    if (!isCurrentDetailRequest(notificationId, expectedUserId, generation)) return@fold
                    if (detail == null) {
                        _uiState.update {
                            it.copy(
                                detail = null,
                                isDetailRefreshing = false,
                                errorMessage = "Thông báo này không còn khả dụng trên máy chủ.",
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
                                readMutationFailed = failedReadMutations.isNotEmpty(),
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

    private fun markReadOptimistically(ids: List<String>): Long {
        val version = ++nextReadMutationVersion
        val previouslyRead = serverConfirmedReadIds.intersect(ids.toSet())
        ids.forEach { id ->
            pendingReadIds += id
            readMutationVersions[id] = version
        }
        readMutationPreviousStates[version] = previouslyRead
        _uiState.update { state ->
            state.copy(readNotificationIds = state.readNotificationIds + ids)
        }
        return version
    }

    private fun startReadMutation(ids: List<String>, markAll: Boolean) {
        val expectedUserId = userNotificationRepository.currentUserId ?: return
        if (expectedUserId != currentAccountId) {
            loadNotifications()
            return
        }
        val version = markReadOptimistically(ids)
        viewModelScope.launch {
            val result = readMutationMutex.withLock {
                if (userNotificationRepository.currentUserId != expectedUserId) {
                    return@withLock Result.failure(IllegalStateException("Supabase session changed"))
                }
                if (markAll) {
                    notificationRepository.markAllInboxNotificationsRead(expectedUserId)
                } else {
                    notificationRepository.markInboxNotificationRead(ids.single(), expectedUserId)
                }
            }
            if (userNotificationRepository.currentUserId != expectedUserId) return@launch
            finishReadMutation(ids, version, result, markAll, expectedUserId)
            refreshUnreadBadge()
            if (markAll && result.isSuccess && !uiState.value.isRefreshing) loadNotifications()
        }
    }

    private fun retryFailedReadMutations() {
        val userId = userNotificationRepository.currentUserId ?: return
        val failed = failedReadMutations.values.toList()
        failedReadMutations.clear()
        _uiState.update { it.copy(readMutationFailed = false) }
        failed.filter { it.userId == userId }
            .forEach { mutation -> startReadMutation(mutation.ids, mutation.markAll) }
    }

    private fun refreshUnreadBadge() {
        userNotificationRepository.scheduleUnreadCountRefresh()
    }

    private fun finishReadMutation(
        ids: List<String>,
        version: Long,
        result: Result<Unit>,
        markAll: Boolean,
        userId: String,
    ) {
        val succeeded = result.isSuccess
        val ownedIds = ids.filter { readMutationVersions[it] == version }
        if (succeeded) serverConfirmedReadIds += ids
        failedReadMutations.entries.removeIf { (_, mutation) ->
            (succeeded && markAll && mutation.markAll && mutation.userId == userId) ||
                (
                    !mutation.markAll && mutation.ids.isNotEmpty() &&
                        mutation.ids.all { it in serverConfirmedReadIds }
                    )
        }
        recordFailedReadMutation(ids, version, markAll, succeeded, ownedIds.isNotEmpty())
        if (ownedIds.isEmpty() && ids.isNotEmpty()) {
            readMutationPreviousStates.remove(version)
            _uiState.update { it.copy(readMutationFailed = failedReadMutations.isNotEmpty()) }
            return
        }
        ownedIds.forEach { id ->
            pendingReadIds.remove(id)
            readMutationVersions.remove(id)
        }
        val previous = readMutationPreviousStates.remove(version).orEmpty().intersect(ownedIds.toSet())
        if (ownedIds.isNotEmpty()) completedReadMutations += CompletedReadMutation(ownedIds.toSet(), succeeded)
        if (!succeeded) {
            _uiState.update { state ->
                val serverConfirmed = serverConfirmedReadIds.intersect(ownedIds.toSet())
                state.copy(
                    readNotificationIds = (state.readNotificationIds - ownedIds.toSet()) + previous + serverConfirmed,
                    readMutationFailed = failedReadMutations.isNotEmpty(),
                )
            }
        } else {
            _uiState.update { it.copy(readMutationFailed = failedReadMutations.isNotEmpty()) }
        }
    }

    private fun recordFailedReadMutation(
        ids: List<String>,
        version: Long,
        markAll: Boolean,
        succeeded: Boolean,
        ownsIds: Boolean,
    ) {
        if (succeeded || (!markAll && !ownsIds)) return
        val userId = currentAccountId ?: return
        val unconfirmedIds = ids.filterNot { it in serverConfirmedReadIds }
        if (markAll || unconfirmedIds.isNotEmpty()) {
            failedReadMutations[version] = FailedReadMutation(userId, unconfirmedIds, markAll)
        } else {
            failedReadMutations.remove(version)
        }
    }
}
