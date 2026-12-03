package com.giathinh.uthconnect.presentation.housing.detail

import com.giathinh.uthconnect.presentation.housing.HousingReportReason

sealed interface HousingDetailAction {
    data object Retry : HousingDetailAction
    data object Refresh : HousingDetailAction
    data object CallHost : HousingDetailAction
    data object OpenZalo : HousingDetailAction
    data object OpenMap : HousingDetailAction
    data object ShareListing : HousingDetailAction
    data object CopyAddress : HousingDetailAction
    data object MarkFulfilled : HousingDetailAction
    data object Delete : HousingDetailAction
    data object OpenReport : HousingDetailAction
    data class SelectReportReason(val reason: HousingReportReason) : HousingDetailAction
    data object CloseReport : HousingDetailAction
    data object ConfirmReport : HousingDetailAction
}
