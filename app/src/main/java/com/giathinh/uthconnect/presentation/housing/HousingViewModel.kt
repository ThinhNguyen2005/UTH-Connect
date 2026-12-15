package com.giathinh.uthconnect.presentation.housing

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.giathinh.uthconnect.domain.model.HousingPriceRange
import com.giathinh.uthconnect.domain.usecase.GetHousingListingsUseCase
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

internal const val HOUSING_PAGE_SIZE = 16

/**
 * Event một lần của module, khai ngay trong file ViewModel theo
 * docs/CODING_STANDARDS.md mục 6 (không thêm file thứ sáu).
 */
sealed interface HousingEvent {
    data object ReportAccepted : HousingEvent
    data object ReportRejected : HousingEvent

    /** Tải lại nền thất bại khi feed đã có dữ liệu — báo riêng, không thay feed bằng màn lỗi. */
    data object RefreshSucceeded : HousingEvent
    data object RefreshFailed : HousingEvent

    /** Gọi nhanh chủ tin từ feed — Route mở trình quay số, Screen không chạm Context. */
    data class CallPhone(val phoneNumber: String) : HousingEvent
}

@HiltViewModel
class HousingViewModel @Inject constructor(
    private val getListings: GetHousingListingsUseCase,
    private val reportListing: ReportHousingListingUseCase,
) : ViewModel() {

    private val _uiState = MutableStateFlow(HousingUiState())

    /** Nguồn sự thật duy nhất của màn hình; feed lọc là thuộc tính dẫn xuất trong [HousingUiState]. */
    val uiState: StateFlow<HousingUiState> = _uiState.asStateFlow()

    private val _events = Channel<HousingEvent>(Channel.BUFFERED)

    /** Event một lần, thu trong `HousingRoute` — docs/CODING_STANDARDS.md mục 6. */
    val events = _events.receiveAsFlow()

    private var loadJob: Job? = null
    private var loadMoreJob: Job? = null
    private var reportJob: Job? = null

    /** Mỗi lần mở dialog là một phiên báo tin mới — kết quả phiên cũ không được đóng dialog phiên mới. */
    private var reportSession = 0

    /** Phiên tải trang đầu — chặn phản hồi [loadNextPage] cũ nối vào danh sách mới. */
    private var feedGeneration = 0

    init {
        loadListings()
    }

    fun onAction(action: HousingAction) {
        when (action) {
            is HousingAction.Search,
            is HousingAction.SearchInputChanged,
            HousingAction.SubmitSearch,
            HousingAction.ClearSearch,
            HousingAction.LoadMore,
            HousingAction.RetryLoadMore,
            is HousingAction.ToggleSaved,
            is HousingAction.CallHost,
            -> handleQuickAction(action)

            is HousingAction.SelectType,
            is HousingAction.SelectCampus,
            is HousingAction.SelectGender,
            is HousingAction.SelectPriceRange,
            is HousingAction.SelectMaxRent,
            is HousingAction.SelectMaxDistance,
            -> {
                _uiState.update { it.withFilterAction(action) }
                if (_uiState.value.shouldPrefetchFilteredPage) loadNextPage()
            }

            is HousingAction.SelectSort -> _uiState.update { it.copy(sort = action.sort) }

            HousingAction.ClearFilters -> clearAllFilters()

            HousingAction.Retry,
            HousingAction.Refresh,
            HousingAction.PullToRefresh,
            -> loadListings(
                showLoading = action == HousingAction.Retry,
                showRefreshing = action == HousingAction.PullToRefresh,
            )

            HousingAction.OpenFilters -> _uiState.update { it.copy(isFilterDialogOpen = true) }

            HousingAction.CloseFilters -> _uiState.update { it.copy(isFilterDialogOpen = false) }

            is HousingAction.OpenReport,
            is HousingAction.SelectReportReason,
            HousingAction.CloseReport,
            HousingAction.ConfirmReport,
            -> handleReportAction(action)
        }
    }

    private fun clearAllFilters() {
        val hadQuery = _uiState.value.searchQuery.isNotBlank()
        _uiState.update {
            it.copy(
                searchInput = "",
                searchQuery = "",
                selectedType = null,
                selectedCampus = null,
                priceRange = HousingPriceRange.ALL,
                maxRentVnd = null,
                maxDistanceM = null,
                genderPreference = null,
                sort = HousingSort.NEWEST,
            )
        }
        if (hadQuery) {
            loadListings(showLoading = false, query = "")
        }
    }

    /** Gom nhóm action nhanh của feed (tìm kiếm, phân trang, lưu tim, gọi) để [onAction] gọn. */
    private fun handleQuickAction(action: HousingAction) {
        when (action) {
            is HousingAction.SearchInputChanged -> _uiState.update { it.copy(searchInput = action.input) }

            HousingAction.SubmitSearch -> {
                val committed = _uiState.value.searchInput.trim()
                _uiState.update { it.copy(searchInput = committed, searchQuery = committed) }
                loadListings(showLoading = true, query = committed)
            }

            HousingAction.ClearSearch -> {
                _uiState.update { it.copy(searchInput = "", searchQuery = "") }
                loadListings(showLoading = true, query = "")
            }

            is HousingAction.Search -> {
                _uiState.update { it.copy(searchInput = action.query, searchQuery = action.query) }
                loadListings(showLoading = false, query = action.query.trim())
            }

            HousingAction.LoadMore -> loadNextPage()

            HousingAction.RetryLoadMore -> loadNextPage(ignoreError = true)

            is HousingAction.ToggleSaved -> _uiState.update { state ->
                val saved = if (state.savedListingIds.contains(action.id)) {
                    state.savedListingIds - action.id
                } else {
                    state.savedListingIds + action.id
                }
                state.copy(savedListingIds = saved)
            }

            is HousingAction.CallHost -> callHost(action.listingId)

            // Các action còn lại đã xử ở onAction, không rơi vào đây.
            else -> Unit
        }
    }

    /** Chỉ phát event khi tin có số điện thoại — Route mở trình quay số, không lộ SĐT trên UI feed. */
    private fun callHost(listingId: String) {
        val phone = _uiState.value.listings.find { it.id == listingId }?.contactPhone
        if (!phone.isNullOrBlank()) {
            viewModelScope.launch { _events.send(HousingEvent.CallPhone(phone)) }
        }
    }

    /** Gom nhóm action của dialog báo tin để [onAction] không vượt ngưỡng phức tạp. */
    private fun handleReportAction(action: HousingAction) {
        when (action) {
            is HousingAction.OpenReport -> {
                reportSession++
                _uiState.update { it.copy(reportingListingId = action.listingId, reportingReason = null) }
            }

            is HousingAction.SelectReportReason -> _uiState.update { state ->
                state.copy(reportingReason = action.reason)
            }

            HousingAction.CloseReport -> clearReportDialog()

            HousingAction.ConfirmReport -> reportSelectedListing()

            // Các action còn lại đã xử ở onAction, không rơi vào đây.
            else -> Unit
        }
    }

    /** `showLoading = false` khi nạp lại sau báo tin — feed không được nháy spinner giữa lúc đọc. */
    private fun loadListings(
        showLoading: Boolean = true,
        showRefreshing: Boolean = false,
        query: String = _uiState.value.searchQuery,
    ) {
        // Hủy yêu cầu cũ để kết quả về chậm không ghi đè feed của lần tải mới hơn.
        loadJob?.cancel()
        loadMoreJob?.cancel()
        val generation = ++feedGeneration
        val normalizedQuery = query.trim()
        loadJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoading = if (showLoading) true else it.isLoading,
                    isRefreshing = showRefreshing,
                    isLoadingMore = false,
                    loadMoreError = false,
                    failure = null,
                )
            }
            getListings.page(
                limit = HOUSING_PAGE_SIZE,
                offset = 0,
                searchQuery = normalizedQuery.takeIf { it.isNotEmpty() },
            ).fold(
                onSuccess = { items ->
                    if (generation != feedGeneration) return@fold
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isRefreshing = false,
                            isLoadingMore = false,
                            loadMoreError = false,
                            loadedQuery = normalizedQuery,
                            listings = items,
                            hasMore = items.size >= HOUSING_PAGE_SIZE,
                            failure = null,
                        )
                    }
                    if (showRefreshing) _events.send(HousingEvent.RefreshSucceeded)
                    if (_uiState.value.shouldPrefetchFilteredPage) loadNextPage()
                },
                onFailure = {
                    if (generation == feedGeneration) onLoadFailed()
                },
            )
        }
    }

    private fun loadNextPage(ignoreError: Boolean = false) {
        val cur = _uiState.value
        if (loadJob?.isActive == true || !cur.canRequestNextPage(ignoreError)) return
        val offset = cur.listings.size
        val query = cur.loadedQuery.takeIf { it.isNotEmpty() }
        val generation = feedGeneration
        loadMoreJob?.cancel()
        loadMoreJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoadingMore = true, loadMoreError = false) }
            getListings.page(
                limit = HOUSING_PAGE_SIZE,
                offset = offset,
                searchQuery = query,
            ).fold(
                onSuccess = { nextItems ->
                    if (generation != feedGeneration) return@fold
                    _uiState.update { state ->
                        val existingIds = state.listings.mapTo(HashSet()) { it.id }
                        val appended = nextItems.filter { it.id !in existingIds }
                        state.copy(
                            listings = state.listings + appended,
                            isLoadingMore = false,
                            loadMoreError = false,
                            hasMore = nextItems.size >= HOUSING_PAGE_SIZE,
                        )
                    }
                    if (showRefreshing) _events.send(HousingEvent.RefreshSucceeded)
                    if (_uiState.value.shouldPrefetchFilteredPage) loadNextPage()
                },
                onFailure = {
                    if (generation != feedGeneration) return@fold
                    _uiState.update { it.copy(isLoadingMore = false, loadMoreError = true) }
                    _events.send(HousingEvent.RefreshFailed)
                },
            )
        }
    }

    /** Chỉ chặn màn hình khi chưa có dữ liệu; đã có feed thì giữ nguyên và báo lỗi tải lại riêng. */
    private suspend fun onLoadFailed() {
        if (_uiState.value.listings.isEmpty()) {
            _uiState.update {
                it.copy(
                    isLoading = false,
                    isRefreshing = false,
                    loadMoreError = false,
                    failure = HousingFailure.LoadFailed,
                )
            }
        } else {
            _uiState.update { it.copy(isLoading = false, isRefreshing = false, loadMoreError = false) }
            _events.send(HousingEvent.RefreshFailed)
        }
    }

    private fun reportSelectedListing() {
        if (reportJob?.isActive == true) return
        val snapshot = _uiState.value
        val listingId = snapshot.reportingListingId
        // Lý do do người dùng chọn trong dialog; gửi bừa một lý do mặc định sẽ khiến
        // backend xử phạt nhầm chủ tin.
        val reason = snapshot.reportingReason
        if (listingId == null || reason == null) return
        val session = reportSession
        reportJob = viewModelScope.launch {
            reportListing(listingId = listingId, reason = reason.name).fold(
                onSuccess = {
                    // Người dùng đã mở dialog báo tin khác trong lúc chờ: chỉ đóng
                    // dialog khi kết quả này còn thuộc phiên hiện tại.
                    if (session == reportSession) clearReportDialog()
                    // Tin có thể bị ẩn ngay vì vượt ngưỡng báo cáo (README 3.2), nên
                    // nạp lại từ nguồn thay vì tự biên tập danh sách đang giữ trong state.
                    loadListings(showLoading = false)
                    _events.send(HousingEvent.ReportAccepted)
                },
                onFailure = {
                    // Dialog giữ nguyên để người dùng bấm gửi lại; lỗi không chặn feed.
                    _events.send(HousingEvent.ReportRejected)
                },
            )
        }
    }

    private fun clearReportDialog() {
        _uiState.update { it.copy(reportingListingId = null, reportingReason = null) }
    }
}

private fun HousingUiState.withFilterAction(action: HousingAction): HousingUiState = when (action) {
    is HousingAction.SelectType -> copy(selectedType = action.type)
    is HousingAction.SelectCampus -> copy(selectedCampus = action.campus)
    is HousingAction.SelectGender -> copy(genderPreference = action.gender)
    is HousingAction.SelectPriceRange -> copy(priceRange = action.range)
    is HousingAction.SelectMaxRent -> copy(maxRentVnd = action.monthlyRentVnd)
    is HousingAction.SelectMaxDistance -> copy(maxDistanceM = action.meters)
    else -> this
}
