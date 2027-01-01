package com.giathinh.uthconnect.presentation.home

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.giathinh.uthconnect.domain.model.UserRole
import com.giathinh.uthconnect.presentation.rideshare.tracking.CurrentRidesRoute

/**
 * Tầng nối của tab Trang chủ: chỗ **duy nhất** trong module lấy ViewModel ra khỏi Hilt.
 *
 * Tách khỏi [HomeScreen] để Screen stateless (preview được 4 trạng thái mà không cần
 * repository thật) và để ViewModel không bị truyền xuống composable con.
 *
 * Mở chi tiết thông báo đi qua [onOpenAnnouncement] thay vì `navigate` tại đây: màn hình Chi
 * tiết thuộc module `announcement`, nên tab Trang chủ không import module đó — chỉ chuyển id ra
 * ngoài cho graph tổng (`UthApp.kt`) nối route.
 *
 * `hiltViewModel()` scope theo `NavBackStackEntry` của `HomeDestination`, nên quay lại tab là
 * gặp lại đúng trạng thái và bộ lọc đang chọn.
 */
@Composable
fun HomeRoute(
    onTrack: (String) -> Unit = {},
    onOpenAnnouncement: (String) -> Unit,
    onOpenNotifications: () -> Unit = {},
    onOpenArchive: () -> Unit = {},
    onOpenEvent: (String) -> Unit = {},
    onOpenAllEvents: () -> Unit = {},
    onOpenHousingDetail: (String) -> Unit = {},
    onOpenAllHousing: () -> Unit = {},
    onOpenBookDetail: (String) -> Unit = {},
    onOpenAllBooks: () -> Unit = {},
    onOpenLostFoundDetail: (String) -> Unit = {},
    onOpenAllLostFound: () -> Unit = {},
    onOpenAllUtilities: () -> Unit = {},
    onOpenTickets: () -> Unit = {},
    onOpenScanner: () -> Unit = {},
    onOpenPublishAnnouncement: () -> Unit = {},
    modifier: Modifier = Modifier,
    unreadNotificationCount: Int = 0,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.onHomeResumed() }

    HomeScreen(
        currentTrips = {
            if (uiState.userRole == UserRole.STUDENT && uiState.isVerified) CurrentRidesRoute(onTrack)
        },
        uiState = uiState,
        unreadNotificationCount = unreadNotificationCount,
        onAction = { action ->
            when (action) {
                is HomeAction.OpenAnnouncement -> onOpenAnnouncement(action.announcementId)
                HomeAction.OpenNotifications -> onOpenNotifications()
                HomeAction.OpenArchive -> onOpenArchive()
                is HomeAction.OpenEvent -> onOpenEvent(action.eventId)
                HomeAction.OpenAllEvents -> onOpenAllEvents()
                is HomeAction.OpenHousingDetail -> onOpenHousingDetail(action.listingId)
                HomeAction.OpenAllHousing -> onOpenAllHousing()
                is HomeAction.OpenBookDetail -> onOpenBookDetail(action.bookId)
                HomeAction.OpenAllBooks -> onOpenAllBooks()
                is HomeAction.OpenLostFoundDetail -> onOpenLostFoundDetail(action.itemId)
                HomeAction.OpenAllLostFound -> onOpenAllLostFound()
                HomeAction.OpenAllUtilities -> onOpenAllUtilities()
                HomeAction.OpenTickets -> onOpenTickets()
                HomeAction.OpenScanner -> onOpenScanner()
                HomeAction.OpenPublishAnnouncement -> onOpenPublishAnnouncement()
                else -> viewModel.onAction(action)
            }
        },
        modifier = modifier,
    )
}
