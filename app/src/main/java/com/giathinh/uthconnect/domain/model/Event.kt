package com.giathinh.uthconnect.domain.model

/**
 * Mô hình dữ liệu Sự kiện / Hoạt động CLB dành cho sinh viên UTH.
 */
data class Event(
    val id: String,
    val title: String,
    val description: String,
    val orgId: String,
    val orgName: String = "",
    val location: String,
    val campus: String,
    val startAt: Long,
    val endAt: Long,
    val capacity: Int,
    val registeredCount: Int = 0,
    val status: EventStatus = EventStatus.PUBLISHED,
    val coverUrl: String? = null,
    val points: Int = 0,
    /** Hạn đăng ký riêng; null = đăng ký đóng khi sự kiện bắt đầu. */
    val registrationDeadline: Long? = null,
    val category: EventCategory = EventCategory.OTHER,
)

/** Mốc đóng đăng ký thực tế: hạn riêng nếu có, ngược lại là giờ bắt đầu. */
fun Event.registrationEndsAt(): Long = registrationDeadline ?: startAt

private const val CHECKIN_GRACE_MS = 30L * 60L * 1000L

/**
 * Khung điểm danh mở trước giờ bắt đầu 30 phút và đóng sau giờ bắt đầu 30 phút,
 * không phụ thuộc giờ kết thúc (nhiều sự kiện không có giờ kết thúc đáng tin cậy).
 */
fun Event.checkInOpensAt(): Long = startAt - CHECKIN_GRACE_MS

fun Event.checkInClosesAt(): Long = startAt + CHECKIN_GRACE_MS

/**
 * Trạng thái hiển thị theo giờ thực tế, không phụ thuộc cron tự chuyển trạng thái:
 * PUBLISHED quá giờ bắt đầu → HAPPENING, quá giờ kết thúc → COMPLETED.
 * DRAFT/CANCELLED và COMPLETED (kết thúc thủ công) luôn giữ nguyên.
 */
fun Event.effectiveStatus(now: Long = System.currentTimeMillis()): EventStatus {
    if (status != EventStatus.PUBLISHED && status != EventStatus.HAPPENING) return status
    return when {
        now >= endAt -> EventStatus.COMPLETED
        now >= startAt -> EventStatus.HAPPENING
        else -> status
    }
}

/** Data an organizer can edit. Ownership and status are decided by the server. */
data class EventDraft(
    val title: String,
    val description: String,
    val location: String,
    val campus: String,
    val startAt: Long,
    val endAt: Long,
    val capacity: Int,
    /** URL ảnh bìa công khai; null/blank giữ nguyên ảnh cũ khi sửa, bỏ trống khi tạo mới. */
    val bannerUrl: String? = null,
    /** Hạn đăng ký riêng; null = đăng ký đến khi sự kiện bắt đầu. */
    val registrationDeadline: Long? = null,
    /** Null preserves the stored category, or keeps the default when creating an event. */
    val category: EventCategory? = null,
)

enum class EventCategory {
    WORKSHOP,
    CULTURE_SPORTS,
    CAREER,
    OTHER,
    ;

    companion object {
        fun fromString(value: String?): EventCategory = entries.firstOrNull { it.name == value } ?: OTHER
    }
}

enum class EventStatus {
    DRAFT,
    PUBLISHED,
    HAPPENING,
    COMPLETED,
    CANCELLED,
    ;

    companion object {
        fun fromString(value: String?): EventStatus = entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: PUBLISHED
    }
}
