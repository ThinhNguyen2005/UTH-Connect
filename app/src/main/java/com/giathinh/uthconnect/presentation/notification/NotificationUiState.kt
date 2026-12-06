package com.giathinh.uthconnect.presentation.notification

import androidx.compose.runtime.Immutable
import com.giathinh.uthconnect.domain.model.NotificationAudience
import com.giathinh.uthconnect.domain.model.NotificationCategory
import com.giathinh.uthconnect.domain.model.PostNotification
import java.util.Calendar

enum class NotificationTab {
    GENERAL,
    PERSONAL,
}

/**
 * Trạng thái giao diện màn hình Thông Báo (immutable UiState).
 */
@Immutable
data class NotificationUiState(
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val isDetailRefreshing: Boolean = false,
    val selectedTab: NotificationTab = NotificationTab.GENERAL,
    val selectedCategory: NotificationCategory? = null,
    val notifications: List<PostNotification> = emptyList(),
    val readNotificationIds: Set<String> = emptySet(),
    val readMutationFailed: Boolean = false,
    val isMarkingAllRead: Boolean = false,
    val errorMessage: String? = null,
    val inboxErrorMessage: String? = null,
    val detailId: String? = null,
    val detail: PostNotification? = null,
    val isDetailLoading: Boolean = false,
) {
    private val tabNotifications: List<PostNotification>
        get() = notifications.filter { item ->
            // A delivery recipient alone does not make an inbox copy of a broadcast personal.
            item.inboxTab() == selectedTab
        }

    /**
     * Danh sách thông báo sau khi lọc theo danh mục đang chọn.
     * Chip "Học tập & TKB" → ACADEMIC + EXAMINATION
     * Chip "Hệ thống" → GENERAL + TUITION
     */
    val filteredNotifications: List<PostNotification>
        get() = when (selectedCategory) {
            null, NotificationCategory.ALL -> tabNotifications

            NotificationCategory.ACADEMIC ->
                tabNotifications.filter {
                    it.category == NotificationCategory.ACADEMIC ||
                        it.category == NotificationCategory.EXAMINATION
                }

            NotificationCategory.GENERAL ->
                tabNotifications.filter {
                    it.category == NotificationCategory.GENERAL ||
                        it.category == NotificationCategory.TUITION
                }

            else -> tabNotifications.filter { it.category == selectedCategory }
        }

    /**
     * Danh sách thông báo nhóm "Hôm nay" (hoặc mới nhất).
     */
    val todayNotifications: List<PostNotification>
        get() = filteredNotifications.filter { isToday(it.publishedAt) }

    /**
     * Danh sách thông báo nhóm "Hôm qua & Trước đó".
     */
    val previousNotifications: List<PostNotification>
        get() = filteredNotifications.filterNot { isToday(it.publishedAt) }

    /**
     * Số lượng thông báo chưa đọc trong nhóm "Hôm nay".
     */
    val todayNewCount: Int
        get() = todayNotifications.count { it.id !in readNotificationIds }

    /**
     * Tổng số thông báo chưa đọc toàn bộ.
     */
    val totalUnreadCount: Int
        get() = notifications.count { it.id !in readNotificationIds }

    fun countForCategory(category: NotificationCategory?): Int = when (category) {
        null, NotificationCategory.ALL -> tabNotifications.size

        NotificationCategory.ACADEMIC ->
            tabNotifications.count {
                it.category == NotificationCategory.ACADEMIC ||
                    it.category == NotificationCategory.EXAMINATION
            }

        NotificationCategory.GENERAL ->
            tabNotifications.count {
                it.category == NotificationCategory.GENERAL ||
                    it.category == NotificationCategory.TUITION
            }

        else -> tabNotifications.count { it.category == category }
    }

    private fun isToday(timestampMs: Long): Boolean {
        // So sánh ngày lịch trong cùng múi giờ thiết bị để tránh thông báo từ hôm qua
        // vẫn được xếp vào nhóm "Hôm nay" do chưa đủ 24 giờ.
        val nowCal = Calendar.getInstance()
        val tsCal = Calendar.getInstance().apply { timeInMillis = timestampMs }
        return nowCal.get(Calendar.YEAR) == tsCal.get(Calendar.YEAR) &&
            nowCal.get(Calendar.DAY_OF_YEAR) == tsCal.get(Calendar.DAY_OF_YEAR)
    }
}

internal fun PostNotification.inboxTab(): NotificationTab? = when (inboxAudience) {
    NotificationAudience.GENERAL -> NotificationTab.GENERAL
    NotificationAudience.PERSONAL -> NotificationTab.PERSONAL
    null -> null
}
