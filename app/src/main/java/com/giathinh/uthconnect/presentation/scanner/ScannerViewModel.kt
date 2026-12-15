package com.giathinh.uthconnect.presentation.scanner

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.giathinh.uthconnect.domain.model.QrTokenClassifier
import com.giathinh.uthconnect.domain.model.ScannedQrKind
import com.giathinh.uthconnect.domain.model.ServerErrorCode
import com.giathinh.uthconnect.domain.model.UserRole
import com.giathinh.uthconnect.domain.repository.TicketQrCheckIn
import com.giathinh.uthconnect.domain.repository.TicketQrCheckInStatus
import com.giathinh.uthconnect.domain.usecase.CheckInTicketQrUseCase
import com.giathinh.uthconnect.domain.usecase.GetProfileUseCase
import com.giathinh.uthconnect.domain.usecase.SelfCheckInEventQrUseCase
import com.giathinh.uthconnect.presentation.events.formatCheckInTime
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ScannerViewModel @Inject constructor(
    private val checkInTicketQr: CheckInTicketQrUseCase,
    private val selfCheckInEventQr: SelfCheckInEventQrUseCase,
    getProfile: GetProfileUseCase,
) : ViewModel() {
    private val state = MutableStateFlow(ScannerUiState())
    val uiState = state.asStateFlow()

    init {
        viewModelScope.launch {
            getProfile.observe().collect { profile ->
                state.update { it.copy(role = profile?.role ?: UserRole.STUDENT) }
            }
        }
    }

    fun onToken(rawToken: String) {
        if (state.value.checkingIn) return
        when (val kind = QrTokenClassifier.classify(rawToken)) {
            ScannedQrKind.Unrecognized -> {
                emitFailure(ServerErrorCode.InvalidQr, detail = null)
            }

            is ScannedQrKind.StudentTicketQr -> {
                val canScanTickets = state.value.role.canCheckInTickets
                if (!canScanTickets) {
                    emitFailure(ServerErrorCode.WrongQrTypeForStudent, detail = null)
                } else {
                    submitCheckIn { checkInTicketQr(kind.token) }
                }
            }

            is ScannedQrKind.EventCheckInQr -> {
                submitCheckIn { selfCheckInEventQr(kind.token) }
            }
        }
    }

    fun clearResult() {
        state.update {
            it.copy(
                checkInSucceeded = false,
                successEventTitle = null,
                successCheckedInAt = null,
                alreadyCheckedInEventTitle = null,
                alreadyCheckedInAt = null,
                errorCode = null,
                errorDetail = null,
            )
        }
    }

    private fun submitCheckIn(call: suspend () -> Result<TicketQrCheckIn>) {
        state.update {
            it.copy(
                checkingIn = true,
                checkInSucceeded = false,
                successEventTitle = null,
                successCheckedInAt = null,
                alreadyCheckedInEventTitle = null,
                alreadyCheckedInAt = null,
                errorCode = null,
                errorDetail = null,
            )
        }
        viewModelScope.launch {
            call().fold(
                onSuccess = { outcome ->
                    val formattedTime = runCatching { formatCheckInTime(outcome.checkedInAt) }
                        .getOrDefault(outcome.checkedInAt)
                    when (outcome.status) {
                        TicketQrCheckInStatus.CHECKED_IN -> state.update {
                            it.copy(
                                checkingIn = false,
                                checkInSucceeded = true,
                                successEventTitle = outcome.eventTitle,
                                successCheckedInAt = formattedTime,
                                checkedInCount = it.checkedInCount + 1,
                            )
                        }

                        TicketQrCheckInStatus.ALREADY_CHECKED_IN -> state.update {
                            it.copy(
                                checkingIn = false,
                                alreadyCheckedInEventTitle = outcome.eventTitle,
                                alreadyCheckedInAt = formattedTime,
                            )
                        }
                    }
                },
                onFailure = { error ->
                    if (error is CancellationException) throw error
                    emitFailure(ServerErrorCode.of(error), detail = error.message ?: "Không thể điểm danh")
                },
            )
        }
    }

    private fun emitFailure(code: ServerErrorCode, detail: String?) {
        state.update {
            it.copy(
                checkingIn = false,
                checkInSucceeded = false,
                successEventTitle = null,
                successCheckedInAt = null,
                alreadyCheckedInEventTitle = null,
                alreadyCheckedInAt = null,
                errorCode = code,
                errorDetail = detail,
            )
        }
    }
}
