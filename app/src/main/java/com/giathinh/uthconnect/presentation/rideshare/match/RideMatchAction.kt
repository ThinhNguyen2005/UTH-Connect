package com.giathinh.uthconnect.presentation.rideshare.match

import com.giathinh.uthconnect.domain.model.RideReportReason

sealed interface RideMatchAction {
    data object Retry : RideMatchAction
    data class DraftMessageChanged(val value: String) : RideMatchAction
    data object SendDraftMessage : RideMatchAction
    data class SendQuickReply(val code: String, val content: String) : RideMatchAction
    data object AcceptMatch : RideMatchAction
    data object RejectMatch : RideMatchAction
    data object OpenCancelDialog : RideMatchAction
    data object DismissCancelDialog : RideMatchAction
    data class ConfirmCancelMatch(val reason: String) : RideMatchAction
    data object CancelPendingRequest : RideMatchAction
    data object CompleteMatch : RideMatchAction
    data object OpenDirections : RideMatchAction
    data object CallCounterpart : RideMatchAction
    data object OpenZalo : RideMatchAction
    data object CopyAddress : RideMatchAction
    data object ShareTrip : RideMatchAction
    data object OpenReportDialog : RideMatchAction
    data object DismissReportDialog : RideMatchAction
    data class SubmitReport(val reason: RideReportReason, val details: String) : RideMatchAction
    data object OpenBlockDialog : RideMatchAction
    data object DismissBlockDialog : RideMatchAction
    data object ConfirmBlockUser : RideMatchAction
    data object DismissReconnectedNotice : RideMatchAction
}
