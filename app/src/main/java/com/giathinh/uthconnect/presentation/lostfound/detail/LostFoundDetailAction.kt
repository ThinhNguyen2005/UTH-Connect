package com.giathinh.uthconnect.presentation.lostfound.detail

import com.giathinh.uthconnect.presentation.lostfound.LostFoundAction

sealed interface LostFoundDetailAction {
    data object Retry : LostFoundDetailAction
    data object Refresh : LostFoundDetailAction
    data object CallContact : LostFoundDetailAction
    data object CopyPhone : LostFoundDetailAction
    data object CopyLocation : LostFoundDetailAction
    data object ShareListing : LostFoundDetailAction
    data object ToggleResolve : LostFoundDetailAction
    data object OpenEditDialog : LostFoundDetailAction
    data object CloseEditDialog : LostFoundDetailAction
    data object RequestDelete : LostFoundDetailAction
    data object CancelDelete : LostFoundDetailAction
    data object ConfirmDelete : LostFoundDetailAction
    data class EditFormAction(val action: LostFoundAction) : LostFoundDetailAction
    data object DismissMessage : LostFoundDetailAction
    data object ShowDialerUnavailable : LostFoundDetailAction
}
