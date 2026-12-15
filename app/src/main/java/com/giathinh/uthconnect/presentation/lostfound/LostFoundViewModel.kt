package com.giathinh.uthconnect.presentation.lostfound

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.giathinh.uthconnect.domain.analytics.AnalyticsEvent
import com.giathinh.uthconnect.domain.analytics.AnalyticsTracker
import com.giathinh.uthconnect.domain.analytics.NoopAnalyticsTracker
import com.giathinh.uthconnect.domain.model.ItemCategory
import com.giathinh.uthconnect.domain.model.LostFoundListing
import com.giathinh.uthconnect.domain.usecase.GetLostFoundListingsUseCase
import com.giathinh.uthconnect.domain.usecase.ReportLostFoundItemUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * ViewModel managing state and user actions for the Lost & Found list feature.
 *
 * Detail-level mutations (edit, delete, resolve) live in `LostFoundDetailViewModel`.
 */
@HiltViewModel
class LostFoundViewModel @Inject constructor(
    private val getListingsUseCase: GetLostFoundListingsUseCase,
    private val reportItemUseCase: ReportLostFoundItemUseCase,
    private val analytics: AnalyticsTracker = NoopAnalyticsTracker,
) : ViewModel() {

    private val _uiState = MutableStateFlow(LostFoundUiState())
    val uiState: StateFlow<LostFoundUiState> = _uiState.asStateFlow()

    private var loadJob: Job? = null
    private var pendingSilentRefresh = false
    private var hasCompletedInitialLoad = false
    private var cancelledInitialLoad = false

    init {
        loadListings()
    }

    /**
     * Dispatches user actions to state reducers and background use cases.
     */
    fun onAction(action: LostFoundAction) {
        when (action) {
            LostFoundAction.Refresh -> {
                if (!_uiState.value.isRefreshing) loadListings(isRefresh = true)
            }

            LostFoundAction.SilentRefresh -> {
                if (isDialogOrMutationActive()) return
                val state = _uiState.value
                when {
                    loadJob?.isActive == true -> pendingSilentRefresh = true

                    !state.isLoading && !state.isRefreshing -> {
                        pendingSilentRefresh = false
                        loadListings(isRefresh = true, showRefreshIndicator = false)
                    }
                }
            }

            LostFoundAction.CloseReportDialog -> {
                _uiState.update { it.copy(isReportDialogOpen = false, reportForm = ReportFormState()) }
                flushPendingSilentRefresh()
            }

            LostFoundAction.SubmitReport -> submitReport()

            LostFoundAction.Retry -> loadListings()

            else -> _uiState.update { it.applySimpleAction(action) }
        }
    }

    private fun flushPendingSilentRefresh() {
        if (pendingSilentRefresh && !isDialogOrMutationActive() && loadJob?.isActive != true) {
            pendingSilentRefresh = false
            loadListings(isRefresh = true, showRefreshIndicator = false)
        }
    }

    private fun isDialogOrMutationActive(): Boolean {
        val state = _uiState.value
        return state.isReportDialogOpen || state.reportForm.isSubmitting
    }

    private fun cancelLoadJob() {
        if (loadJob?.isActive == true) {
            if (!hasCompletedInitialLoad) cancelledInitialLoad = true
            loadJob?.cancel()
            _uiState.update { it.copy(isLoading = false, isRefreshing = false) }
        }
    }

    private fun loadListings(isRefresh: Boolean = false, showRefreshIndicator: Boolean = true) {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            val uid = getListingsUseCase.currentUserId()
            val announce = isRefresh && showRefreshIndicator
            beginFeedLoad(uid, isRefresh, showRefreshIndicator)
            getListingsUseCase().fold(
                onSuccess = { items ->
                    if (getListingsUseCase.currentUserId() != uid) {
                        clearExpiredFeed()
                        return@fold
                    }
                    hasCompletedInitialLoad = true
                    cancelledInitialLoad = false
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isRefreshing = false,
                            isError = false,
                            currentUserId = getListingsUseCase.currentUserId(),
                            listings = items.toImmutableList(),
                            userMessage = if (announce) UserMessage.RefreshSucceeded else it.userMessage,
                        )
                    }
                },
                onFailure = {
                    if (getListingsUseCase.currentUserId() != uid) {
                        clearExpiredFeed()
                        return@fold
                    }
                    _uiState.update {
                        val hasExistingData = hasCompletedInitialLoad || it.listings.isNotEmpty()
                        it.copy(
                            isLoading = false,
                            isRefreshing = false,
                            isError = if (isRefresh && hasExistingData) it.isError else true,
                            userMessage = if (announce && hasExistingData) {
                                UserMessage.RefreshFailed
                            } else {
                                it.userMessage
                            },
                        )
                    }
                },
            )
            if (pendingSilentRefresh && !isDialogOrMutationActive()) {
                pendingSilentRefresh = false
                loadListings(isRefresh = true, showRefreshIndicator = false)
            }
        }
    }

    private fun beginFeedLoad(uid: String?, isRefresh: Boolean, showRefreshIndicator: Boolean) {
        if (_uiState.value.currentUserId != uid) {
            hasCompletedInitialLoad = false
            _uiState.update { it.copy(listings = persistentListOf(), userMessage = null) }
        }
        _uiState.update {
            if (isRefresh) {
                it.copy(isRefreshing = showRefreshIndicator, currentUserId = uid)
            } else {
                it.copy(isLoading = true, isError = false, currentUserId = uid)
            }
        }
    }

    private fun clearExpiredFeed() {
        hasCompletedInitialLoad = false
        _uiState.update {
            it.copy(
                listings = persistentListOf(),
                currentUserId = getListingsUseCase.currentUserId(),
                isLoading = false,
                isRefreshing = false,
                isError = true,
                userMessage = null,
            )
        }
    }

    private fun submitReport() {
        val form = _uiState.value.reportForm
        if (form.isSubmitting || form.isProcessingImage) return

        val validated = validateReportForm(form)
        if (!validated.isValid) {
            _uiState.update {
                it.copy(
                    reportForm = it.reportForm.copy(
                        titleError = validated.titleError,
                        descriptionError = null,
                        locationError = validated.locationError,
                        phoneError = validated.phoneError,
                    ),
                )
            }
            return
        }

        cancelLoadJob()
        // Mark submitting before scheduling the coroutine so repeated taps cannot enqueue two requests.
        _uiState.update { it.copy(reportForm = it.reportForm.copy(isSubmitting = true, submitError = null)) }
        submitCreate(form = form, normalizedPhone = validated.normalizedPhone)
    }

    private fun submitCreate(form: ReportFormState, normalizedPhone: String) {
        viewModelScope.launch {
            val newListing = LostFoundListing(
                title = form.title.trim(),
                description = form.description.trim(),
                kind = form.kind,
                category = form.category,
                location = form.location.trim(),
                date = todayFormattedDate(),
                contactName = form.contactName.trim(),
                contactPhone = normalizedPhone,
            )
            reportItemUseCase(
                item = newListing,
                imageBytes = form.imageBytes,
                imageMimeType = form.imageMimeType,
            ).fold(
                onSuccess = { created ->
                    analytics.track(AnalyticsEvent.LOSTFOUND_POSTED)
                    _uiState.update { state ->
                        state.copy(
                            listings = (listOf(created) + state.listings).toImmutableList(),
                            selectedKind = created.kind,
                            selectedCategory = ItemCategory.ALL,
                            searchQuery = "",
                            isReportDialogOpen = false,
                            reportForm = ReportFormState(),
                            userMessage = UserMessage.PostSuccess,
                        )
                    }
                },
                onFailure = { error ->
                    val message = error.toLostFoundMutationMessage(UserMessage.PostFailed)
                    // Single-channel sheet error: keep sheet open and show error inside the sheet footer,
                    // avoiding a hidden snackbar rendered behind the ModalBottomSheet.
                    _uiState.update {
                        it.copy(
                            reportForm = it.reportForm.copy(isSubmitting = false, submitError = message),
                        )
                    }
                },
            )
            if (cancelledInitialLoad) {
                cancelledInitialLoad = false
                loadListings(isRefresh = true, showRefreshIndicator = false)
            } else {
                flushPendingSilentRefresh()
            }
        }
    }
}
