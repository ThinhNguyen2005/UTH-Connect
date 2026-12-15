package com.giathinh.uthconnect.presentation.scanner

import com.giathinh.uthconnect.domain.model.ServerErrorCode
import com.giathinh.uthconnect.domain.model.UserRole

data class ScannerUiState(
    val role: UserRole = UserRole.STUDENT,
    val checkingIn: Boolean = false,
    val checkedInCount: Int = 0,
    val checkInSucceeded: Boolean = false,
    val successEventTitle: String? = null,
    val successCheckedInAt: String? = null,
    val alreadyCheckedInEventTitle: String? = null,
    val alreadyCheckedInAt: String? = null,
    val errorCode: ServerErrorCode? = null,
    val errorDetail: String? = null,
)
