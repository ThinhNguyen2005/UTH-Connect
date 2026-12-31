package com.giathinh.uthconnect.presentation.rideshare.mine

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.giathinh.uthconnect.domain.model.RideShareFailure
import com.giathinh.uthconnect.domain.usecase.rideshare.CancelRidePostUseCase
import com.giathinh.uthconnect.domain.usecase.rideshare.GetMyRideActivityUseCase
import com.giathinh.uthconnect.presentation.rideshare.match.toRideShareFailure
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface MyRideActivityEvent {
    data object TripPublished : MyRideActivityEvent
    data object PostCancelled : MyRideActivityEvent
    data class ShowFailure(val failure: RideShareFailure) : MyRideActivityEvent
}

@HiltViewModel
class MyRideActivityViewModel @Inject constructor(
    private val getMyRideActivity: GetMyRideActivityUseCase,
    private val cancelRidePost: CancelRidePostUseCase,
) : ViewModel() {

    private val _uiState = MutableStateFlow(MyRideActivityUiState())
    val uiState: StateFlow<MyRideActivityUiState> = _uiState.asStateFlow()

    private val _events = Channel<MyRideActivityEvent>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()

    private var loadJob: Job? = null

    fun onAction(action: MyRideActivityAction) {
        when (action) {
            MyRideActivityAction.Refresh -> load(
                showLoading = _uiState.value.posts.isEmpty() && _uiState.value.matches.isEmpty(),
            )

            is MyRideActivityAction.SelectTab -> _uiState.update { it.copy(selectedTab = action.tab) }

            is MyRideActivityAction.RequestCancelPost -> _uiState.update {
                it.copy(pendingCancelPostId = action.postId)
            }

            MyRideActivityAction.DismissCancelPostDialog -> _uiState.update { it.copy(pendingCancelPostId = null) }

            MyRideActivityAction.ConfirmCancelPost -> confirmCancelPost()
        }
    }

    private fun load(showLoading: Boolean) {
        loadJob?.cancel()
        _uiState.update {
            it.copy(
                isLoading = showLoading,
                isRefreshing = !showLoading,
                failure = if (showLoading) null else it.failure,
            )
        }
        loadJob = viewModelScope.launch {
            getMyRideActivity().fold(
                onSuccess = { activity ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isRefreshing = false,
                            failure = null,
                            posts = activity.posts.toImmutableList(),
                            matches = activity.matches.toImmutableList(),
                        )
                    }
                },
                onFailure = { error ->
                    val failure = error.toRideShareFailure()
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isRefreshing = false,
                            failure = failure,
                        )
                    }
                },
            )
        }
    }

    private fun confirmCancelPost() {
        val postId = _uiState.value.pendingCancelPostId ?: return
        if (_uiState.value.isCancellingPost) return
        _uiState.update { it.copy(isCancellingPost = true, pendingCancelPostId = null) }
        viewModelScope.launch {
            cancelRidePost(postId).fold(
                onSuccess = {
                    _uiState.update { it.copy(isCancellingPost = false) }
                    _events.send(MyRideActivityEvent.PostCancelled)
                    load(showLoading = false)
                },
                onFailure = { error ->
                    _uiState.update { it.copy(isCancellingPost = false) }
                    _events.send(MyRideActivityEvent.ShowFailure(error.toRideShareFailure()))
                },
            )
        }
    }
}
