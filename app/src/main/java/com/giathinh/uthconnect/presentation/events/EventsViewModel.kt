package com.giathinh.uthconnect.presentation.events

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.giathinh.uthconnect.domain.model.Event
import com.giathinh.uthconnect.domain.model.EventDraft
import com.giathinh.uthconnect.domain.model.EventStatus
import com.giathinh.uthconnect.domain.model.QrTokenClassifier
import com.giathinh.uthconnect.domain.model.ScannedQrKind
import com.giathinh.uthconnect.domain.model.ServerErrorCode
import com.giathinh.uthconnect.domain.model.UserRole
import com.giathinh.uthconnect.domain.model.registrationEndsAt
import com.giathinh.uthconnect.domain.repository.EventCheckInQr
import com.giathinh.uthconnect.domain.repository.EventRepository
import com.giathinh.uthconnect.domain.repository.TicketQrCheckInStatus
import com.giathinh.uthconnect.domain.usecase.CheckInTicketQrUseCase
import com.giathinh.uthconnect.domain.usecase.GetProfileUseCase
import com.giathinh.uthconnect.domain.usecase.IssueEventCheckInQrUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import javax.inject.Inject

data class EventsUiState(
    val events: List<Event> = emptyList(),
    val registeredIds: Set<String> = emptySet(),
    val role: UserRole = UserRole.STUDENT,
    val currentUserId: String? = null,
    val loading: Boolean = true,
    /** Đang kéo xuống để tải lại; giữ nguyên danh sách thay vì hiện skeleton. */
    val refreshing: Boolean = false,
    val refreshSucceeded: Boolean = false,
    val busyEvent: String? = null,
    val checkingIn: Boolean = false,
    val checkedInCount: Int = 0,
    val message: String? = null,
    val checkInSucceeded: Boolean = false,
    val checkInAlreadyAt: String? = null,
    val checkInError: String? = null,
    val checkInErrorCode: ServerErrorCode? = null,
    /**
     * Chuỗi lỗi thô từ tầng data. Để debug và làm fallback khi `errorCode == Unknown`;
     * giao diện luôn ưu tiên `errorCode?.messageText(error)`.
     */
    val error: String? = null,
    /** Mã lỗi server nhận diện được để màn hình dịch ra câu có người đọc được. */
    val errorCode: ServerErrorCode? = null,
    val selectedCampus: String? = null,
    val activeEventQrEvent: Event? = null,
    val eventQr: EventCheckInQr? = null,
    val loadingEventQr: Boolean = false,
    val eventQrErrorCode: ServerErrorCode? = null,
    val eventQrError: String? = null,
)

sealed interface EventQrAction {
    data class Open(val event: Event) : EventQrAction

    data object Refresh : EventQrAction

    data object Close : EventQrAction
}

@HiltViewModel
class EventsViewModel @Inject constructor(
    private val events: EventRepository,
    private val checkInTicketQr: CheckInTicketQrUseCase,
    private val issueEventCheckInQr: IssueEventCheckInQrUseCase,
    getProfile: GetProfileUseCase,
) : ViewModel() {
    private val _state = MutableStateFlow(EventsUiState())
    val state: StateFlow<EventsUiState> = _state.asStateFlow()
    private var eventJob: Job? = null
    private var registrationJob: Job? = null
    private var eventQrJob: Job? = null

    init {
        _state.update { it.copy(currentUserId = events.currentUserId()) }
        viewModelScope.launch {
            getProfile.observe().collect { profile ->
                _state.update { it.copy(role = profile?.role ?: UserRole.STUDENT) }
            }
        }
        reload()
    }

    /** Kéo xuống để tải lại: không nháy skeleton và bỏ qua nếu lượt kéo trước chưa xong. */
    fun pullToRefresh() {
        if (_state.value.refreshing) return
        reload(showRefreshing = true)
    }

    fun reload(showRefreshing: Boolean = false) {
        eventJob?.cancel()
        registrationJob?.cancel()
        _state.update {
            it.copy(
                loading = !showRefreshing && it.events.isEmpty(),
                refreshing = showRefreshing,
                error = null,
                errorCode = null,
            )
        }
        val refreshAccount = runCatching { events.currentUserId() }.getOrNull()
        val refreshCampus = _state.value.selectedCampus
        var eventsLoaded = false
        var registrationsLoaded = false
        fun completeRefresh() {
            if (!showRefreshing || !eventsLoaded || !registrationsLoaded) return
            val sameAccount = runCatching { events.currentUserId() }.getOrNull() == refreshAccount
            _state.update {
                val announce = it.refreshing && sameAccount && it.selectedCampus == refreshCampus
                it.copy(refreshing = false, refreshSucceeded = announce || it.refreshSucceeded)
            }
        }

        eventJob = viewModelScope.launch {
            events.getEvents().catch { error ->
                if (error is CancellationException) throw error
                _state.update {
                    it.copy(
                        loading = false,
                        refreshing = false,
                        error = error.message ?: "Không thể tải sự kiện",
                        errorCode = ServerErrorCode.of(error),
                    )
                }
            }.collect { result ->
                _state.update {
                    it.copy(loading = false, events = result)
                }
                eventsLoaded = true
                completeRefresh()
            }
        }
        registrationJob = viewModelScope.launch {
            events.currentUserRegistrations().catch { error ->
                if (error is CancellationException) throw error
                _state.update {
                    it.copy(
                        refreshing = false,
                        error = error.message ?: "Không thể tải đăng ký",
                        errorCode = ServerErrorCode.of(error),
                    )
                }
            }.collect { ids ->
                _state.update { it.copy(registeredIds = ids) }
                registrationsLoaded = true
                completeRefresh()
            }
        }
        events.refresh()
    }

    fun consumeRefreshSuccess() {
        _state.update { it.copy(refreshSucceeded = false) }
    }

    fun saveEvent(
        eventId: String?,
        draft: EventDraft,
        bannerBytes: ByteArray? = null,
    ) {
        mutate(eventId ?: "new", "Đã lưu sự kiện") {
            val withBanner = if (bannerBytes == null) {
                draft
            } else {
                draft.copy(bannerUrl = events.uploadEventBanner(bannerBytes).getOrThrow())
            }
            events.saveEvent(eventId, withBanner)
        }
    }

    fun setStatus(eventId: String, status: EventStatus) = mutate(eventId, "Đã cập nhật trạng thái sự kiện") { events.setStatus(eventId, status) }

    fun selectCampus(campus: String?) = _state.update { it.copy(selectedCampus = campus) }

    private fun mutate(
        eventId: String,
        successMessage: String = "Đã cập nhật đăng ký",
        operation: suspend () -> Result<Unit>,
    ) {
        if (_state.value.busyEvent != null) return
        _state.update { it.copy(busyEvent = eventId, error = null, errorCode = null, message = null) }
        viewModelScope.launch {
            try {
                operation().getOrThrow()
                _state.update { it.copy(message = successMessage) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                _state.update {
                    it.copy(
                        error = error.message ?: "Thao tác thất bại",
                        errorCode = ServerErrorCode.of(error),
                    )
                }
            } finally {
                _state.update { it.copy(busyEvent = null) }
            }
        }
    }

    fun checkIn(token: String) {
        if (_state.value.checkingIn) return
        val rejectedCode = if (!_state.value.role.canCheckInTickets) {
            ServerErrorCode.Forbidden
        } else {
            when (QrTokenClassifier.classify(token)) {
                is ScannedQrKind.EventCheckInQr -> ServerErrorCode.WrongQrTypeForOrganizer
                ScannedQrKind.Unrecognized -> ServerErrorCode.InvalidQr
                is ScannedQrKind.StudentTicketQr -> null
            }
        }
        _state.update {
            it.copy(
                checkingIn = rejectedCode == null,
                checkInSucceeded = false,
                checkInAlreadyAt = null,
                checkInError = null,
                checkInErrorCode = rejectedCode,
            )
        }
        if (rejectedCode != null) return
        viewModelScope.launch {
            checkInTicketQr(token).fold(
                onSuccess = { outcome ->
                    when (outcome.status) {
                        TicketQrCheckInStatus.CHECKED_IN -> _state.update {
                            it.copy(
                                checkingIn = false,
                                checkInSucceeded = true,
                                checkedInCount = it.checkedInCount + 1,
                            )
                        }

                        TicketQrCheckInStatus.ALREADY_CHECKED_IN -> _state.update {
                            it.copy(
                                checkingIn = false,
                                checkInAlreadyAt = runCatching { formatCheckInTime(outcome.checkedInAt) }
                                    .getOrDefault(outcome.checkedInAt),
                            )
                        }
                    }
                },
                onFailure = { error ->
                    if (error is CancellationException) throw error
                    _state.update {
                        it.copy(
                            checkingIn = false,
                            checkInError = error.message ?: "Không thể điểm danh",
                            checkInErrorCode = ServerErrorCode.of(error),
                        )
                    }
                },
            )
        }
    }

    fun onEventQrAction(action: EventQrAction) {
        if (action is EventQrAction.Close) {
            eventQrJob?.cancel()
            _state.update { it.copy(activeEventQrEvent = null, loadingEventQr = false) }
            return
        }
        val targetEventId = when (action) {
            is EventQrAction.Open -> {
                _state.update {
                    it.copy(
                        activeEventQrEvent = action.event,
                        eventQr = null,
                        loadingEventQr = true,
                        eventQrErrorCode = null,
                        eventQrError = null,
                    )
                }
                action.event.id
            }

            EventQrAction.Refresh -> {
                val active = _state.value.activeEventQrEvent
                if (_state.value.loadingEventQr || active == null) return
                _state.update { it.copy(loadingEventQr = true, eventQrErrorCode = null, eventQrError = null) }
                active.id
            }
        }
        eventQrJob?.cancel()
        eventQrJob = viewModelScope.launch {
            issueEventCheckInQr(targetEventId).fold(
                onSuccess = { issued ->
                    _state.update { it.copy(eventQr = issued, loadingEventQr = false) }
                },
                onFailure = { error ->
                    if (error is CancellationException) throw error
                    _state.update {
                        it.copy(
                            loadingEventQr = false,
                            eventQrError = error.message ?: "Không thể tạo mã QR sự kiện",
                            eventQrErrorCode = ServerErrorCode.of(error),
                        )
                    }
                },
            )
        }
    }

    /**
     * Xoá kết quả một lượt quét để máy quét về trạng thái chờ mã tiếp theo. Màn quét
     * suy ra `QrScannerOutcome` từ `message`/`error` nên bắt buộc phải có lệnh này.
     */
    fun clearCheckInResult() {
        _state.update {
            it.copy(
                checkInSucceeded = false,
                checkInAlreadyAt = null,
                checkInError = null,
                checkInErrorCode = null,
            )
        }
    }
}

/**
 * Sinh viên chỉ thấy sự kiện còn mở đăng ký (PUBLISHED, chưa bắt đầu, còn chỗ).
 * BTC/admin giữ toàn bộ danh sách để chuyển trạng thái và mở QR điểm danh.
 */
internal fun visibleEventsFor(
    events: List<Event>,
    role: UserRole,
    campus: String?,
    nowMillis: Long,
): List<Event> {
    val byCampus = if (campus.isNullOrBlank() || campus == "Tất cả") {
        events
    } else {
        events.filter { it.campus == campus }
    }
    if (role.canManageEvents) return byCampus
    return byCampus.filter { event ->
        event.status == EventStatus.PUBLISHED &&
            event.registrationEndsAt() > nowMillis &&
            (event.capacity == 0 || event.registeredCount < event.capacity)
    }
}

internal fun formatCheckInTime(value: String): String = OffsetDateTime.parse(value)
    .toInstant()
    .atZone(ZoneId.of("Asia/Ho_Chi_Minh"))
    .format(CHECK_IN_TIME_FORMAT)

private val CHECK_IN_TIME_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm dd/MM")
