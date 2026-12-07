package com.giathinh.uthconnect.domain.model

/**
 * Data Model Bảng tin & Thông báo Nhà trường.
 * Phục vụ module KAN-28 (Đức Dịch Viết).
 */
data class PostNotification(
    val id: String,
    val title: String,
    val summary: String,
    val content: String,
    val category: NotificationCategory,
    val author: String, // "Phòng Đào tạo", "Đoàn - Hội UTH", "Phòng Công tác SV"...
    val publishedAt: Long, // Epoch timestamp (ms)
    val isPinned: Boolean = false,
    val attachmentUrl: String? = null,
    val imageUrl: String? = null,
    /** Source type used to open the relevant detail when this item came from the push inbox. */
    val targetType: String? = null,
    /** Identifier of the event, housing post, or announcement represented by this item. */
    val targetId: String? = null,
    /** Null means unread; inbox rows persist this value on the server. */
    val readAt: Long? = null,
    /** Backing table used to route read and dismiss mutations safely. */
    val sourceTable: String = "notification_inbox",
    val recipientId: String? = null,
    val isCampusWide: Boolean = false,
    val sourceId: String? = null,
    val sourceOriginTable: String? = null,
    val sourceAudience: NotificationAudience? = null,
) {
    /** Scope of the source notification, independent of the device recipient. */
    val inboxAudience: NotificationAudience?
        get() = when {
            sourceTable == "notifications" -> {
                if (recipientId == null) NotificationAudience.GENERAL else NotificationAudience.PERSONAL
            }

            sourceOriginTable == "events" || sourceOriginTable == "housing_posts" -> NotificationAudience.GENERAL

            else -> sourceAudience
        }
}

enum class NotificationAudience {
    GENERAL,
    PERSONAL,
}

enum class NotificationCategory {
    ALL,
    ACADEMIC, // Học vụ & Đào tạo
    EXAMINATION, // Lịch thi & Khảo thí
    TUITION, // Học phí & Học bổng
    ACTIVITIES, // Hoạt động & Phong trào
    GENERAL, // Thông báo chung
    ;

    companion object {
        fun fromString(value: String?): NotificationCategory = entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: ALL
    }
}
