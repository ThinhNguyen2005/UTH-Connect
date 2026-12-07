package com.giathinh.uthconnect.presentation.reels

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.giathinh.uthconnect.domain.repository.ReelsRepository
import com.giathinh.uthconnect.domain.repository.SessionRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.toPersistentList
import kotlinx.collections.immutable.toPersistentSet
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ReelsViewModel internal constructor(
    private val repository: ReelsRepository,
    private val savedState: SavedStateHandle,
    private val requestSignIn: suspend () -> Unit = {},
) : ViewModel() {
    @Inject constructor(repository: ReelsRepository, savedState: SavedStateHandle, sessions: SessionRepository) :
        this(repository, savedState, { sessions.signOut() })

    private var needsReconcile = false
    private val mutableState = MutableStateFlow(ReelsUiState(muted = savedState["reels_muted"] ?: true))
    val uiState = mutableState.asStateFlow()
    private var loadJob: Job? = null

    init {
        load()
    }

    fun onAction(action: ReelsAction) {
        when (action) {
            ReelsAction.Retry -> load()

            ReelsAction.SignIn -> viewModelScope.launch { requestSignIn() }

            is ReelsAction.ToggleLike -> toggleLike(action.reelId)

            ReelsAction.ToggleMute -> {
                val muted = !uiState.value.muted
                savedState["reels_muted"] = muted
                mutableState.update { it.copy(muted = muted) }
            }

            ReelsAction.MessageShown -> mutableState.update { it.copy(message = null) }
        }
    }

    private fun load() {
        if (loadJob?.isActive == true || uiState.value.pendingLikes.isNotEmpty()) return
        loadJob = viewModelScope.launch {
            mutableState.update { it.copy(isLoading = true, failed = false) }
            repository.loadPublished().fold(
                onSuccess = { videos ->
                    needsReconcile = false
                    mutableState.update { it.copy(isLoading = false, videos = videos.toPersistentList()) }
                },
                onFailure = { mutableState.update { it.copy(isLoading = false, failed = true) } },
            )
        }
    }

    private fun toggleLike(id: String) {
        if (repository.currentUserId == null) {
            mutableState.update { it.copy(message = ReelsMessage.LOGIN_REQUIRED) }
            return
        }
        val state = uiState.value
        val feedUnavailable = state.isLoading || state.failed || needsReconcile
        if (feedUnavailable || id in state.pendingLikes || state.videos.none { it.id == id }) {
            return
        }
        mutableState.update { it.copy(pendingLikes = it.pendingLikes.toPersistentSet().adding(id)) }
        viewModelScope.launch {
            try {
                repository.toggleLike(id).fold(
                    onSuccess = { result ->
                        mutableState.update { current ->
                            current.copy(
                                videos = current.videos.map { video ->
                                    if (video.id == id) {
                                        video.copy(isLiked = result.isLiked, likeCount = result.likeCount)
                                    } else {
                                        video
                                    }
                                }.toPersistentList(),
                            )
                        }
                    },
                    onFailure = {
                        // A lost response may already have committed. Read state; never replay the toggle.
                        needsReconcile = true
                        mutableState.update { it.copy(message = ReelsMessage.LIKE_FAILED) }
                    },
                )
            } finally {
                mutableState.update { it.copy(pendingLikes = it.pendingLikes.toPersistentSet().removing(id)) }
                if (needsReconcile && uiState.value.pendingLikes.isEmpty()) load()
            }
        }
    }
}
