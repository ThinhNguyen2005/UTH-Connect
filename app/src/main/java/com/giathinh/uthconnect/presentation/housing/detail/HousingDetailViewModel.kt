package com.giathinh.uthconnect.presentation.housing.detail

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.giathinh.uthconnect.domain.analytics.AnalyticsEvent
import com.giathinh.uthconnect.domain.analytics.AnalyticsTracker
import com.giathinh.uthconnect.domain.analytics.NoopAnalyticsTracker
import com.giathinh.uthconnect.domain.model.ServerErrorCode
import com.giathinh.uthconnect.domain.model.ZaloLink
import com.giathinh.uthconnect.domain.usecase.AccessStudentSessionUseCase
import com.giathinh.uthconnect.domain.usecase.DeleteHousingListingUseCase
import com.giathinh.uthconnect.domain.usecase.GetHousingListingDetailUseCase
import com.giathinh.uthconnect.domain.usecase.MarkHousingListingFulfilledUseCase
import com.giathinh.uthconnect.domain.usecase.ReportHousingListingUseCase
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

sealed interface HousingDetailEvent {
    data class CallPhone(val phoneNumber: String) : HousingDetailEvent
    data class OpenZalo(val url: String) : HousingDetailEvent
    data object InvalidZaloLink : HousingDetailEvent
    data class OpenMap(val latitude: Double, val longitude: Double, val addressLabel: String) : HousingDetailEvent
    data class ShareListing(val title: String, val monthlyRentVnd: Int, val addressLabel: String) : HousingDetailEvent
    data class CopyAddress(val addressLabel: String) : HousingDetailEvent
    data object MarkFulfilledSuccess : HousingDetailEvent
    data object Deleted : HousingDetailEvent
    data object ActionFailed : HousingDetailEvent
    data object ReportAccepted : HousingDetailEvent
    data class ReportRejected(val errorCode: ServerErrorCode) : HousingDetailEvent
}

@HiltViewModel
class HousingDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val getListingDetail: GetHousingListingDetailUseCase,
    private val markFulfilled: MarkHousingListingFulfilledUseCase,
    private val deleteListing: DeleteHousingListingUseCase,
    private val reportListing: ReportHousingListingUseCase,
    private val sessions: AccessStudentSessionUseCase,
    private val analytics: AnalyticsTracker = NoopAnalyticsTracker,
) : ViewModel() {

    private val listingId: String = checkNotNull(savedStateHandle["listingId"])

    private val _uiState = MutableStateFlow(HousingDetailUiState())
    val uiState: StateFlow<HousingDetailUiState> = _uiState.asStateFlow()

    private val _events = Channel<HousingDetailEvent>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()

    private var reportJob: Job? = null
    private var trackedView = false

    init {
        loadDetail()
    }

    fun onAction(action: HousingDetailAction) {
        when (action) {
            HousingDetailAction.Retry -> loadDetail()

            HousingDetailAction.Refresh -> loadDetail(showLoading = _uiState.value.listing == null)

            HousingDetailAction.CallHost -> {
                val phone = _uiState.value.listing?.contactPhone
                if (!phone.isNullOrBlank()) {
                    viewModelScope.launch { _events.send(HousingDetailEvent.CallPhone(phone)) }
                }
            }

            HousingDetailAction.OpenZalo -> openZalo()

            HousingDetailAction.OpenMap -> openMap()

            HousingDetailAction.ShareListing -> shareListing()

            HousingDetailAction.CopyAddress -> copyAddress()

            HousingDetailAction.MarkFulfilled -> {
                viewModelScope.launch {
                    _uiState.update { it.copy(isActionLoading = true) }
                    val result = markFulfilled(listingId)
                    if (result.isSuccess) {
                        _events.send(HousingDetailEvent.MarkFulfilledSuccess)
                        loadDetail()
                    } else {
                        _events.send(HousingDetailEvent.ActionFailed)
                        _uiState.update { it.copy(isActionLoading = false) }
                    }
                }
            }

            HousingDetailAction.Delete -> {
                viewModelScope.launch {
                    _uiState.update { it.copy(isActionLoading = true) }
                    val result = deleteListing(listingId)
                    if (result.isSuccess) {
                        _events.send(HousingDetailEvent.Deleted)
                    } else {
                        _events.send(HousingDetailEvent.ActionFailed)
                        _uiState.update { it.copy(isActionLoading = false) }
                    }
                }
            }

            HousingDetailAction.OpenReport,
            is HousingDetailAction.SelectReportReason,
            HousingDetailAction.CloseReport,
            HousingDetailAction.ConfirmReport,
            -> handleReportAction(action)
        }
    }

    private fun handleReportAction(action: HousingDetailAction) {
        when (action) {
            HousingDetailAction.OpenReport -> _uiState.update {
                it.copy(isReportDialogOpen = true, reportingReason = null)
            }

            is HousingDetailAction.SelectReportReason -> _uiState.update {
                it.copy(reportingReason = action.reason)
            }

            HousingDetailAction.CloseReport -> _uiState.update {
                it.copy(isReportDialogOpen = false, reportingReason = null)
            }

            HousingDetailAction.ConfirmReport -> reportCurrentListing()

            else -> Unit
        }
    }

    private fun reportCurrentListing() {
        if (reportJob?.isActive == true) return
        val reason = _uiState.value.reportingReason ?: return
        reportJob = viewModelScope.launch {
            reportListing(listingId = listingId, reason = reason.name).fold(
                onSuccess = {
                    _uiState.update { it.copy(isReportDialogOpen = false, reportingReason = null) }
                    _events.send(HousingDetailEvent.ReportAccepted)
                },
                onFailure = { error ->
                    _events.send(HousingDetailEvent.ReportRejected(ServerErrorCode.of(error)))
                },
            )
        }
    }

    /**
     * Chỉ phát link đã kiểm tra theo quy tắc miền Zalo — tin đời cũ có thể lưu
     * URL ngoài zalo.me hoặc http; Route nhận event là mở được ngay, không kiểm tra lại.
     * Chủ tin tắt Zalo thì không mở, kể cả fallback SĐT.
     */
    private fun openZalo() {
        val listing = _uiState.value.listing ?: return
        if (!listing.contactZaloEnabled) return
        val url = when {
            listing.contactZaloUrl.isNotBlank() -> listing.contactZaloUrl
            listing.contactPhone.isNotBlank() -> ZaloLink.forPhone(listing.contactPhone)
            else -> ""
        }
        viewModelScope.launch {
            if (ZaloLink.isValid(url)) {
                _events.send(HousingDetailEvent.OpenZalo(url))
            } else {
                _events.send(HousingDetailEvent.InvalidZaloLink)
            }
        }
    }

    /** Phát tọa độ + địa chỉ để Route dựng deep-link Chỉ đường; Screen không chạm Context. */
    private fun openMap() {
        val listing = _uiState.value.listing ?: return
        viewModelScope.launch {
            _events.send(HousingDetailEvent.OpenMap(listing.latitude, listing.longitude, listing.addressLabel))
        }
    }

    private fun shareListing() {
        val listing = _uiState.value.listing ?: return
        viewModelScope.launch {
            _events.send(
                HousingDetailEvent.ShareListing(
                    title = listing.title,
                    monthlyRentVnd = listing.monthlyRentVnd,
                    addressLabel = listing.addressLabel,
                ),
            )
        }
    }

    private fun copyAddress() {
        val listing = _uiState.value.listing ?: return
        if (listing.addressLabel.isBlank()) return
        viewModelScope.launch {
            _events.send(HousingDetailEvent.CopyAddress(listing.addressLabel))
        }
    }

    private fun loadDetail(showLoading: Boolean = true) {
        viewModelScope.launch {
            if (showLoading) {
                _uiState.update { it.copy(isLoading = true, failure = null) }
            }
            val result = getListingDetail(listingId)
            result.onSuccess { listing ->
                if (!trackedView) {
                    analytics.track(AnalyticsEvent.HOUSING_LISTING_VIEWED)
                    trackedView = true
                }
                val profile = sessions.observe().value.profile
                val isOwner = profile != null && listing.hostStudentId.isNotBlank() &&
                    listing.hostStudentId == profile.studentId
                _uiState.update { state ->
                    state.copy(
                        isLoading = false,
                        isActionLoading = false,
                        listing = listing,
                        isOwner = isOwner,
                        failure = null,
                    )
                }
            }.onFailure { error ->
                // Repository trả NoSuchElementException khi id không tồn tại → trạng thái "không tìm thấy"
                // khác với lỗi mạng để Screen chọn đúng thông điệp + lối thoát (Quay lại vs Thử lại).
                val failure = if (error is NoSuchElementException) {
                    HousingDetailFailure.NotFound
                } else {
                    HousingDetailFailure.LoadFailed
                }
                // Xóa tin cũ để màn lỗi không hở thanh liên hệ của tin có thể đã bị xóa/ẩn.
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        isActionLoading = false,
                        listing = null,
                        isOwner = false,
                        failure = failure,
                    )
                }
            }
        }
    }
}
