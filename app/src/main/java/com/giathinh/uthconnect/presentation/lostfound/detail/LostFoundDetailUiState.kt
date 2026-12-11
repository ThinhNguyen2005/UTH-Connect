package com.giathinh.uthconnect.presentation.lostfound.detail

import androidx.compose.runtime.Immutable
import com.giathinh.uthconnect.domain.model.LostFoundListing
import com.giathinh.uthconnect.presentation.lostfound.ReportFormState
import com.giathinh.uthconnect.presentation.lostfound.UserMessage

enum class LostFoundDetailFailure {
    NotFound,
    LoadFailed,
}

sealed interface LostFoundDetailEvent {
    data class CallPhone(val phoneNumber: String) : LostFoundDetailEvent
    data class CopyPhone(val phoneNumber: String) : LostFoundDetailEvent
    data class CopyLocation(val location: String) : LostFoundDetailEvent
    data class ShareListing(
        val title: String,
        val location: String,
        val contactPhone: String,
    ) : LostFoundDetailEvent
    data object Deleted : LostFoundDetailEvent
}

@Immutable
data class LostFoundDetailUiState(
    val isLoading: Boolean = true,
    val listing: LostFoundListing? = null,
    val isOwner: Boolean = false,
    val isActionLoading: Boolean = false,
    val failure: LostFoundDetailFailure? = null,
    val isEditDialogOpen: Boolean = false,
    val reportForm: ReportFormState = ReportFormState(),
    val showDeleteDialog: Boolean = false,
    val userMessage: UserMessage? = null,
) {
    val isEmpty: Boolean get() = !isLoading && failure == null && listing == null
}
