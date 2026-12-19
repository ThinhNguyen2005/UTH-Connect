package com.giathinh.uthconnect.presentation.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.giathinh.uthconnect.domain.repository.BookListingRepository
import com.giathinh.uthconnect.domain.repository.EventRepository
import com.giathinh.uthconnect.domain.repository.HousingRepository
import com.giathinh.uthconnect.domain.repository.LostFoundRepository
import com.giathinh.uthconnect.domain.repository.SessionRepository
import com.giathinh.uthconnect.domain.usecase.GetHomeFeedUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Giữ toàn bộ trạng thái của tab Trang chủ theo mô hình UDF:
 *
 * ```
 * UiState ──▶ Screen ──▶ Action ──▶ ViewModel ──▶ UseCase ──▶ Repository
 * ```
 *
 * - Không `Context`/`Modifier`/`@StringRes`; `_uiState` private, chỉ expose `StateFlow`.
 * - Không giữ danh sách gốc ở biến ngoài `UiState`: bộ lọc là `selectedCategory` và `selectedCampus`, danh sách
 *   hiển thị suy ra bằng `visibleAnnouncements` và `visibleEvents` → chỉ một nguồn sự thật.
 */
@HiltViewModel
class HomeViewModel @Inject constructor(
    private val getHomeFeed: GetHomeFeedUseCase,
    private val eventRepository: EventRepository,
    private val housingRepository: HousingRepository? = null,
    private val bookListingRepository: BookListingRepository? = null,
    private val lostFoundRepository: LostFoundRepository? = null,
    private val sessionRepository: SessionRepository? = null,
) : ViewModel() {

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    private val feedRefreshes = Channel<Unit>(Channel.CONFLATED)
    private var showLoadingOnNextRefresh = false
    private var hasResumedHome = false
    private var lostFoundJob: Job? = null
    private var lostFoundRequestId = 0L

    init {
        load()
    }

    /** Điểm vào duy nhất: Screen chỉ phát action, không tự nạp lại. */
    fun onAction(action: HomeAction) {
        when (action) {
            HomeAction.Retry -> {
                refreshFeed()
                refreshLostFound()
            }

            is HomeAction.SelectCategory -> _uiState.update { it.copy(selectedCategory = action.category) }

            is HomeAction.SelectCampus -> _uiState.update { it.copy(selectedCampus = action.campus) }

            // Các action điều hướng dưới đây sẽ do HomeRoute chặn để xử lý điều hướng,
            // ViewModel chỉ giữ nhánh để `when` đầy đủ.
            HomeAction.OpenNotifications,
            HomeAction.OpenArchive,
            HomeAction.OpenAllEvents,
            is HomeAction.OpenAnnouncement,
            is HomeAction.OpenEvent,
            is HomeAction.OpenHousingDetail,
            HomeAction.OpenAllHousing,
            is HomeAction.OpenBookDetail,
            HomeAction.OpenAllBooks,
            is HomeAction.OpenLostFoundDetail,
            HomeAction.OpenAllLostFound,
            HomeAction.OpenAllUtilities,
            HomeAction.OpenTickets,
            HomeAction.OpenScanner,
            HomeAction.OpenPublishAnnouncement,
            -> Unit
        }
    }

    private fun load() {
        observeSession()
        viewModelScope.launch {
            feedRefreshes.receiveAsFlow().collect {
                val showLoading = showLoadingOnNextRefresh
                showLoadingOnNextRefresh = false
                loadFeed(showLoading)
            }
        }
        viewModelScope.launch {
            getHomeFeed.campusAnnouncementChanges.collect { refreshFeed(silent = true) }
        }
        refreshFeed()
        loadEvents()
        loadCommunity()
        eventRepository.refresh()
        bookListingRepository?.refresh()
    }

    private fun observeSession() {
        val repo = sessionRepository ?: return
        viewModelScope.launch {
            repo.session.collect { session ->
                val profile = session.profile
                _uiState.update {
                    it.copy(
                        userDisplayName = profile?.displayName,
                        userRole = profile?.role ?: com.giathinh.uthconnect.domain.model.UserRole.STUDENT,
                        isVerified = profile?.uthVerified ?: false,
                    )
                }
            }
        }
    }

    fun onHomeResumed() {
        if (hasResumedHome) {
            refreshFeed(silent = true)
            refreshLostFound()
        }
        hasResumedHome = true
    }

    fun refreshFeed(silent: Boolean = false) {
        if (!silent) showLoadingOnNextRefresh = true
        feedRefreshes.trySend(Unit)
    }

    private suspend fun loadFeed(showLoading: Boolean) {
        if (showLoading) _uiState.update { it.copy(isLoading = true, failure = null) }
        getHomeFeed().fold(
            onSuccess = { feed ->
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        banners = feed.banners,
                        announcements = feed.latest,
                        failure = null,
                    )
                }
            },
            onFailure = {
                if (showLoading) _uiState.update { it.copy(isLoading = false, failure = HomeFailure.LoadFailed) }
            },
        )
    }

    private fun loadEvents() {
        viewModelScope.launch {
            eventRepository.getEvents()
                .catch { error ->
                    if (error is CancellationException) throw error
                }
                .collect { eventList ->
                    _uiState.update { it.copy(events = eventList) }
                }
        }

        viewModelScope.launch {
            eventRepository.currentUserRegistrations()
                .catch { error ->
                    if (error is CancellationException) throw error
                }
                .collect { ids ->
                    _uiState.update { it.copy(registeredEventIds = ids) }
                }
        }
    }

    private fun loadCommunity() {
        viewModelScope.launch {
            housingRepository?.getListings()?.fold(
                onSuccess = { listings ->
                    _uiState.update { it.copy(housingListings = listings) }
                },
                onFailure = {
                    // Non-fatal: tiện ích bổ trợ không làm hỏng toàn bộ màn hình chính
                },
            )
        }

        viewModelScope.launch {
            bookListingRepository?.observeListings()
                ?.catch { error ->
                    if (error is CancellationException) throw error
                }
                ?.collect { listings ->
                    _uiState.update { it.copy(bookListings = listings) }
                }
        }

        refreshLostFound()
    }

    private fun refreshLostFound() {
        val repo = lostFoundRepository ?: return
        lostFoundJob?.cancel()
        val requestId = ++lostFoundRequestId
        lostFoundJob = viewModelScope.launch {
            repo.getListings(homePreview = true).fold(
                onSuccess = { listings ->
                    if (requestId == lostFoundRequestId) {
                        _uiState.update { it.copy(lostFoundListings = listings) }
                    }
                },
                onFailure = {
                    // Non-fatal
                },
            )
        }
    }
}
