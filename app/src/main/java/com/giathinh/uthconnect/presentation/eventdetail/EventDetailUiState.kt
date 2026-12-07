package com.giathinh.uthconnect.presentation.eventdetail

import com.giathinh.uthconnect.domain.model.Event
import com.giathinh.uthconnect.domain.model.ServerErrorCode

/**
 * Trạng thái bài viết chi tiết sự kiện. Sinh viên đọc và đăng ký tại đây; phần
 * quản lý (sửa, xuất bản, QR điểm danh) vẫn nằm ở tab Sự kiện dành cho BTC.
 */
data class EventDetailUiState(
    val eventId: String = "",
    val event: Event? = null,
    val registered: Boolean = false,
    val loading: Boolean = true,
    val submitting: Boolean = false,
    val error: String? = null,
    val errorCode: ServerErrorCode? = null,
)
