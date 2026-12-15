package com.giathinh.uthconnect.presentation.notification

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.giathinh.uthconnect.domain.repository.UserNotificationRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class NotificationBadgeViewModel @Inject constructor(
    private val repository: UserNotificationRepository,
) : ViewModel() {
    val unreadCount = repository.unreadCount
    val currentUserId: String? get() = repository.currentUserId
    private var observedUserId = currentUserId

    fun onSignedInUserChanged() {
        val latestUserId = currentUserId
        if (latestUserId != observedUserId) {
            repository.clearUnreadCount()
            observedUserId = latestUserId
        }
        refresh()
    }

    fun refresh() {
        viewModelScope.launch { repository.refreshUnreadCount() }
    }

    suspend fun observeUnreadCount(userId: String) {
        repository.observeUnreadCount(userId)
    }

    fun onSignedInSessionEnded() {
        repository.clearUnreadCount()
    }

    override fun onCleared() {
        repository.clearUnreadCount()
        super.onCleared()
    }
}
