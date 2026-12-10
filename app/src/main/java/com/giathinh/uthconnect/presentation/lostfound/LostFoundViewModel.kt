package com.giathinh.uthconnect.presentation.lostfound

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.giathinh.uthconnect.domain.model.ItemCategory
import com.giathinh.uthconnect.domain.model.LostFoundListing
import com.giathinh.uthconnect.domain.usecase.DeleteLostFoundItemUseCase
import com.giathinh.uthconnect.domain.usecase.GetLostFoundListingsUseCase
import com.giathinh.uthconnect.domain.usecase.ReportLostFoundItemUseCase
import com.giathinh.uthconnect.domain.usecase.ToggleResolveListingUseCase
import com.giathinh.uthconnect.domain.usecase.UpdateLostFoundItemUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject

/**
 * ViewModel managing state and user interactions for the Lost & Found feature.
 * Coordinates listing loading, filtering, creation, editing, deletion, and status resolution.
 */
@HiltViewModel
class LostFoundViewModel @Inject constructor(
    private val getListingsUseCase: GetLostFoundListingsUseCase,
    private val reportItemUseCase: ReportLostFoundItemUseCase,
    private val updateItemUseCase: UpdateLostFoundItemUseCase,
    private val deleteItemUseCase: DeleteLostFoundItemUseCase,
    private val toggleResolveListingUseCase: ToggleResolveListingUseCase,
) : ViewModel() {

    private val _uiState = MutableStateFlow(LostFoundUiState())
    val uiState: StateFlow<LostFoundUiState> = _uiState.asStateFlow()

    private val inFlightResolvingIds = mutableSetOf<String>()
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
            LostFoundAction.Refresh -> loadListings(isRefresh = true)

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

            is LostFoundAction.ToggleResolveListing -> toggleResolveListing(action.id)

            LostFoundAction.CloseReportDialog -> {
                _uiState.update { it.copy(isReportDialogOpen = false, reportForm = ReportFormState()) }
                flushPendingSilentRefresh()
            }

            LostFoundAction.CancelDeleteListing -> {
                _uiState.update { it.copy(pendingDeleteListing = null) }
                flushPendingSilentRefresh()
            }

            LostFoundAction.ConfirmDeleteListing -> confirmDeleteListing()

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
        val isDialogActive = state.isReportDialogOpen || state.pendingDeleteListing != null
        val hasInFlightMutation = state.reportForm.isSubmitting ||
            state.deletingIds.isNotEmpty() ||
            inFlightResolvingIds.isNotEmpty()
        return isDialogActive || hasInFlightMutation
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
            _uiState.update {
                if (isRefresh) {
                    it.copy(isRefreshing = showRefreshIndicator, currentUserId = uid)
                } else {
                    it.copy(isLoading = true, isError = false, currentUserId = uid)
                }
            }
            getListingsUseCase().fold(
                onSuccess = { items ->
                    hasCompletedInitialLoad = true
                    cancelledInitialLoad = false
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isRefreshing = false,
                            isError = false,
                            currentUserId = getListingsUseCase.currentUserId(),
                            listings = items,
                        )
                    }
                },
                onFailure = {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isRefreshing = false,
                            isError = if (isRefresh && hasCompletedInitialLoad) it.isError else true,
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

    private fun toggleResolveListing(id: String) {
        if (!inFlightResolvingIds.add(id)) return
        val currentItem = _uiState.value.listings.find { it.id == id }
        if (currentItem == null) {
            inFlightResolvingIds.remove(id)
            return
        }
        cancelLoadJob()
        val newStatus = !currentItem.isResolved
        _uiState.update { current ->
            current.copy(
                listings = current.listings.map { item ->
                    if (item.id == id) item.copy(isResolved = newStatus) else item
                },
            )
        }
        viewModelScope.launch {
            try {
                toggleResolveListingUseCase(id, newStatus).onFailure { error ->
                    _uiState.update { current ->
                        current.copy(
                            userMessage = error.toLostFoundMutationMessage(UserMessage.UpdateStatusFailed),
                            listings = current.listings.map { item ->
                                if (item.id == id) item.copy(isResolved = !newStatus) else item
                            },
                        )
                    }
                }
            } finally {
                inFlightResolvingIds.remove(id)
                flushPendingSilentRefresh()
            }
        }
    }

    private fun confirmDeleteListing() {
        val target = _uiState.value.pendingDeleteListing ?: return
        if (target.id in _uiState.value.deletingIds) return
        cancelLoadJob()
        _uiState.update {
            it.copy(
                pendingDeleteListing = null,
                deletingIds = it.deletingIds + target.id,
            )
        }
        viewModelScope.launch {
            deleteItemUseCase(target.id, target.imageUrl).fold(
                onSuccess = {
                    _uiState.update { current ->
                        current.copy(
                            listings = current.listings.filterNot { it.id == target.id },
                            deletingIds = current.deletingIds - target.id,
                            userMessage = UserMessage.DeleteSuccess,
                        )
                    }
                },
                onFailure = { error ->
                    _uiState.update { current ->
                        current.copy(
                            deletingIds = current.deletingIds - target.id,
                            userMessage = error.toLostFoundMutationMessage(UserMessage.DeleteFailed),
                        )
                    }
                },
            )
            flushPendingSilentRefresh()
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
        val editingId = form.editingListingId
        if (editingId == null) {
            submitCreate(form = form, normalizedPhone = validated.normalizedPhone)
        } else {
            submitUpdate(editingId = editingId, form = form, normalizedPhone = validated.normalizedPhone)
        }
    }

    private fun submitCreate(form: ReportFormState, normalizedPhone: String) {
        viewModelScope.launch {
            val today = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(Date())
            val newListing = LostFoundListing(
                title = form.title.trim(),
                description = form.description.trim(),
                kind = form.kind,
                category = form.category,
                location = form.location.trim(),
                date = today,
                contactName = form.contactName.trim(),
                contactPhone = normalizedPhone,
            )
            reportItemUseCase(
                item = newListing,
                imageBytes = form.imageBytes,
                imageMimeType = form.imageMimeType,
            ).fold(
                onSuccess = { created ->
                    _uiState.update { state ->
                        state.copy(
                            listings = listOf(created) + state.listings,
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
                    _uiState.update {
                        it.copy(
                            reportForm = it.reportForm.copy(isSubmitting = false, submitError = message),
                            userMessage = message,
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

    private fun submitUpdate(editingId: String, form: ReportFormState, normalizedPhone: String) {
        viewModelScope.launch {
            val today = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(Date())
            val existing = _uiState.value.listings.find { it.id == editingId }
            val updatedPayload = LostFoundListing(
                id = editingId,
                title = form.title.trim(),
                description = form.description.trim(),
                kind = form.kind,
                category = form.category,
                location = form.location.trim(),
                date = existing?.date ?: today,
                contactName = form.contactName.trim(),
                contactPhone = normalizedPhone,
                imageUrl = form.originalImageUrl ?: existing?.imageUrl,
                isResolved = existing?.isResolved ?: false,
                userId = existing?.userId ?: _uiState.value.currentUserId,
            )
            updateItemUseCase(
                item = updatedPayload,
                imageBytes = form.imageBytes,
                imageMimeType = form.imageMimeType,
                removeExistingImage = form.removeExistingImage,
            ).fold(
                onSuccess = { updated ->
                    _uiState.update { state ->
                        val updatedList = if (state.listings.any { it.id == updated.id }) {
                            state.listings.map { if (it.id == updated.id) updated else it }
                        } else {
                            listOf(updated) + state.listings
                        }
                        state.copy(
                            listings = updatedList,
                            selectedKind = updated.kind,
                            isReportDialogOpen = false,
                            reportForm = ReportFormState(),
                            userMessage = UserMessage.UpdateSuccess,
                        )
                    }
                },
                onFailure = { error ->
                    val message = error.toLostFoundMutationMessage(UserMessage.UpdateFailed)
                    _uiState.update {
                        it.copy(
                            reportForm = it.reportForm.copy(isSubmitting = false, submitError = message),
                            userMessage = message,
                        )
                    }
                },
            )
            flushPendingSilentRefresh()
        }
    }
}
