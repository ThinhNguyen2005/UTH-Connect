package com.giathinh.uthconnect.presentation.lostfound.detail

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.giathinh.uthconnect.domain.model.LostFoundListing
import com.giathinh.uthconnect.domain.usecase.DeleteLostFoundItemUseCase
import com.giathinh.uthconnect.domain.usecase.GetLostFoundListingsUseCase
import com.giathinh.uthconnect.domain.usecase.ToggleResolveListingUseCase
import com.giathinh.uthconnect.domain.usecase.UpdateLostFoundItemUseCase
import com.giathinh.uthconnect.presentation.lostfound.LostFoundAction
import com.giathinh.uthconnect.presentation.lostfound.ReportFormState
import com.giathinh.uthconnect.presentation.lostfound.UserMessage
import com.giathinh.uthconnect.presentation.lostfound.applyFormFieldAction
import com.giathinh.uthconnect.presentation.lostfound.toEditFormState
import com.giathinh.uthconnect.presentation.lostfound.toLostFoundMutationMessage
import com.giathinh.uthconnect.presentation.lostfound.todayFormattedDate
import com.giathinh.uthconnect.presentation.lostfound.validateReportForm
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * ViewModel cho màn hình chi tiết toàn trang Đồ thất lạc ([LostFoundDetailScreen]).
 */
@HiltViewModel
class LostFoundDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val getListingsUseCase: GetLostFoundListingsUseCase,
    private val updateItemUseCase: UpdateLostFoundItemUseCase,
    private val deleteItemUseCase: DeleteLostFoundItemUseCase,
    private val toggleResolveListingUseCase: ToggleResolveListingUseCase,
) : ViewModel() {

    private val listingId: String = checkNotNull(savedStateHandle["listingId"])

    private val _uiState = MutableStateFlow(LostFoundDetailUiState())
    val uiState: StateFlow<LostFoundDetailUiState> = _uiState.asStateFlow()

    private val _events = Channel<LostFoundDetailEvent>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()

    private var loadJob: Job? = null

    init {
        loadDetail()
    }

    @Suppress("CyclomaticComplexMethod")
    fun onAction(action: LostFoundDetailAction) {
        when (action) {
            LostFoundDetailAction.Retry -> loadDetail(showLoading = true)

            LostFoundDetailAction.Refresh -> refreshDetail()

            LostFoundDetailAction.CallContact,
            LostFoundDetailAction.CopyPhone,
            LostFoundDetailAction.CopyLocation,
            LostFoundDetailAction.ShareListing,
            -> handleContactOrShare(action)

            LostFoundDetailAction.ToggleResolve -> toggleResolve()

            LostFoundDetailAction.OpenEditDialog -> {
                val state = _uiState.value
                val listing = state.listing
                if (listing != null && state.isOwner && !state.isActionLoading) {
                    cancelLoadJob()
                    _uiState.update { it.copy(isEditDialogOpen = true, reportForm = listing.toEditFormState()) }
                }
            }

            LostFoundDetailAction.CloseEditDialog -> _uiState.update {
                it.copy(isEditDialogOpen = false, reportForm = ReportFormState())
            }

            LostFoundDetailAction.RequestDelete -> {
                val state = _uiState.value
                if (state.isOwner && !state.isActionLoading) {
                    _uiState.update { it.copy(showDeleteDialog = true) }
                }
            }

            LostFoundDetailAction.CancelDelete -> _uiState.update { it.copy(showDeleteDialog = false) }

            LostFoundDetailAction.ConfirmDelete -> confirmDelete()

            is LostFoundDetailAction.EditFormAction -> handleEditFormAction(action.action)

            LostFoundDetailAction.DismissMessage -> _uiState.update { it.copy(userMessage = null) }

            LostFoundDetailAction.ShowDialerUnavailable -> _uiState.update {
                it.copy(userMessage = UserMessage.DialerUnavailable)
            }
        }
    }

    private fun refreshDetail() {
        val state = _uiState.value
        val canRefresh = !state.isActionLoading && !state.isEditDialogOpen && !state.showDeleteDialog
        if (canRefresh && loadJob?.isActive != true) {
            loadDetail(showLoading = state.listing == null)
        }
    }

    private fun cancelLoadJob() {
        if (loadJob?.isActive == true) {
            loadJob?.cancel()
            _uiState.update { it.copy(isLoading = false) }
        }
    }

    private fun handleContactOrShare(action: LostFoundDetailAction) {
        val state = _uiState.value
        val listing = state.listing ?: return
        val visiblePhone = if (state.isOwner || !listing.isResolved) listing.contactPhone else ""
        val event = when (action) {
            LostFoundDetailAction.CallContact ->
                if (visiblePhone.isNotBlank()) LostFoundDetailEvent.CallPhone(visiblePhone) else null

            LostFoundDetailAction.CopyPhone ->
                if (visiblePhone.isNotBlank()) LostFoundDetailEvent.CopyPhone(visiblePhone) else null

            LostFoundDetailAction.CopyLocation ->
                if (listing.location.isNotBlank()) LostFoundDetailEvent.CopyLocation(listing.location) else null

            LostFoundDetailAction.ShareListing -> LostFoundDetailEvent.ShareListing(
                title = listing.title,
                location = listing.location,
                contactPhone = visiblePhone,
            )

            else -> null
        }
        if (event != null) {
            viewModelScope.launch { _events.send(event) }
        }
    }

    private fun handleEditFormAction(action: LostFoundAction) {
        when (action) {
            LostFoundAction.SubmitReport -> submitEdit()

            LostFoundAction.CloseReportDialog -> _uiState.update {
                it.copy(isEditDialogOpen = false, reportForm = ReportFormState())
            }

            else -> _uiState.update { state ->
                state.copy(reportForm = state.reportForm.applyFormFieldAction(action))
            }
        }
    }

    private fun loadDetail(showLoading: Boolean = true) {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            if (showLoading) {
                _uiState.update { it.copy(isLoading = true, failure = null) }
            }
            getListingsUseCase(id = listingId).fold(
                onSuccess = { items ->
                    if (_uiState.value.isEditDialogOpen) return@fold
                    val found = items.firstOrNull { it.id == listingId }
                    val uid = getListingsUseCase.currentUserId()
                    if (found != null) {
                        _uiState.update { state ->
                            state.copy(
                                isLoading = false,
                                isActionLoading = false,
                                listing = found,
                                isOwner = found.userId != null && found.userId == uid,
                                failure = null,
                            )
                        }
                    } else {
                        _uiState.update { state ->
                            state.copy(
                                isLoading = false,
                                isActionLoading = false,
                                listing = null,
                                isOwner = false,
                                isEditDialogOpen = false,
                                showDeleteDialog = false,
                                failure = LostFoundDetailFailure.NotFound,
                            )
                        }
                    }
                },
                onFailure = {
                    _uiState.update { state ->
                        if (state.listing != null && !showLoading) {
                            state.copy(isLoading = false, isActionLoading = false)
                        } else {
                            state.copy(
                                isLoading = false,
                                isActionLoading = false,
                                listing = null,
                                isOwner = false,
                                isEditDialogOpen = false,
                                showDeleteDialog = false,
                                failure = LostFoundDetailFailure.LoadFailed,
                            )
                        }
                    }
                },
            )
        }
    }

    private fun toggleResolve() {
        val state = _uiState.value
        val current = state.listing ?: return
        if (!state.isOwner || state.isActionLoading) return
        cancelLoadJob()
        val newStatus = !current.isResolved
        _uiState.update { currentState ->
            currentState.copy(
                isActionLoading = true,
                listing = currentState.listing?.copy(isResolved = newStatus),
            )
        }
        viewModelScope.launch {
            try {
                toggleResolveListingUseCase(current.id, newStatus).onFailure { error ->
                    _uiState.update { currentState ->
                        currentState.copy(
                            listing = currentState.listing?.copy(isResolved = !newStatus),
                            userMessage = error.toLostFoundMutationMessage(UserMessage.UpdateStatusFailed),
                        )
                    }
                }
            } finally {
                _uiState.update { it.copy(isActionLoading = false) }
            }
        }
    }

    private fun confirmDelete() {
        val state = _uiState.value
        val target = state.listing ?: return
        if (!state.isOwner || state.isActionLoading) return
        cancelLoadJob()
        _uiState.update { it.copy(showDeleteDialog = false, isActionLoading = true) }
        viewModelScope.launch {
            deleteItemUseCase(target.id, target.imageUrl).fold(
                onSuccess = {
                    // Giữ isActionLoading = true để tránh bấm lại các nút khi màn đang đóng.
                    _events.send(LostFoundDetailEvent.Deleted)
                },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(
                            isActionLoading = false,
                            userMessage = error.toLostFoundMutationMessage(UserMessage.DeleteFailed),
                        )
                    }
                },
            )
        }
    }

    private fun submitEdit() {
        val state = _uiState.value
        val existing = state.listing
        val form = state.reportForm
        val isBusy = state.isActionLoading || form.isSubmitting || form.isProcessingImage
        if (!state.isOwner || existing == null || isBusy) return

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

        performUpdate(existing = existing, form = form, normalizedPhone = validated.normalizedPhone)
    }

    private fun performUpdate(
        existing: LostFoundListing,
        form: ReportFormState,
        normalizedPhone: String,
    ) {
        cancelLoadJob()
        _uiState.update {
            it.copy(
                isActionLoading = true,
                reportForm = it.reportForm.copy(isSubmitting = true, submitError = null),
            )
        }
        viewModelScope.launch {
            val updatedPayload = LostFoundListing(
                id = existing.id,
                title = form.title.trim(),
                description = form.description.trim(),
                kind = form.kind,
                category = form.category,
                location = form.location.trim(),
                date = existing.date.ifBlank { todayFormattedDate() },
                contactName = form.contactName.trim(),
                contactPhone = normalizedPhone,
                // Giữ URL gốc đang hiển thị trên biểu mẫu để xóa đúng tệp Storage đó khi xóa/thay ảnh.
                imageUrl = form.originalImageUrl,
                isResolved = existing.isResolved,
                userId = existing.userId ?: getListingsUseCase.currentUserId(),
            )
            updateItemUseCase(
                item = updatedPayload,
                imageBytes = form.imageBytes,
                imageMimeType = form.imageMimeType,
                removeExistingImage = form.removeExistingImage,
            ).fold(
                onSuccess = { updated ->
                    _uiState.update { state ->
                        state.copy(
                            listing = updated,
                            isActionLoading = false,
                            isEditDialogOpen = false,
                            reportForm = ReportFormState(),
                            userMessage = UserMessage.UpdateSuccess,
                        )
                    }
                },
                onFailure = { error ->
                    val message = error.toLostFoundMutationMessage(UserMessage.UpdateFailed)
                    // Single-channel sheet error: surface inline inside the open edit sheet
                    // rather than showing a snackbar obscured behind the ModalBottomSheet.
                    _uiState.update { state ->
                        state.copy(
                            isActionLoading = false,
                            reportForm = state.reportForm.copy(isSubmitting = false, submitError = message),
                        )
                    }
                },
            )
        }
    }
}
