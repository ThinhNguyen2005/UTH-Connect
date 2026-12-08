package com.giathinh.uthconnect.presentation.navigation

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.presentation.scanner.ScannerDestination
import kotlinx.serialization.Serializable
import kotlin.reflect.KClass

// Các route cấp 1 — @Serializable object, không có tham số. Navigation dựng
// đường dẫn từ tên class, không còn chuỗi route tự do (docs/Design.md mục 8.1).
@Serializable object HomeDestination

@Serializable object ScheduleDestination

@Serializable object ReelsDestination

@Serializable object UtilitiesDestination

@Serializable object PublishAnnouncementDestination

@Serializable internal object CampusAnnouncementsDestination

@Serializable object SettingsDestination

@Serializable object ProfileDestination

/**
 * 5 tab cấp 1 của app — khung Navigation theo `docs/Design.md` mục 8.
 *
 * Số điểm đến nằm trong giới hạn Google khuyến nghị cho navigation bar là
 * **3–5 điểm đến ngang hàng** (developer.android.com — Navigation bar). Vượt 5 thì
 * thanh đáy vỡ chuẩn khoảng chạm, nên màn ngoài tab phải đi qua các tab này.
 *
 * Mỗi tab ánh xạ một route type-safe ([route]/[routeClass]) với nhãn và cặp icon
 * Outlined / Filled rõ ràng (`SCANNER` dùng nút QR squircle riêng ở giữa thanh đáy).
 * Thêm màn hình chi tiết trong một module thì khai báo ở `navigation/` của
 * feature đó (graph riêng + `<Module>Navigation.kt`), không cộng thêm entry vào enum này.
 */
enum class UthDestination(
    /** Thể hiện route để `navigate(...)`/`popUpTo(...)` — instance của @Serializable object. */
    val route: Any,
    /** Class của route, dùng cho `composable<T>()` gián tiếp và so khớp tab hiện tại. */
    val routeClass: KClass<out Any>,
    @StringRes val labelRes: Int,
    @DrawableRes val outlinedIconRes: Int,
    @DrawableRes val filledIconRes: Int,
) {
    HOME(
        route = HomeDestination,
        routeClass = HomeDestination::class,
        labelRes = R.string.tab_home,
        outlinedIconRes = R.drawable.ic_nav_home_outlined,
        filledIconRes = R.drawable.ic_nav_home_filled,
    ),
    REELS(
        route = ReelsDestination,
        routeClass = ReelsDestination::class,
        labelRes = R.string.tab_reels,
        outlinedIconRes = R.drawable.ic_nav_reels_outlined,
        filledIconRes = R.drawable.ic_nav_reels_filled,
    ),
    SCANNER(
        route = ScannerDestination,
        routeClass = ScannerDestination::class,
        labelRes = R.string.tab_scanner,
        // Tab Quét QR dựng trực tiếp bằng FloatingQrScannerButton / AnimatedQrScannerIcon.
        outlinedIconRes = R.drawable.ic_nav_utilities_outlined,
        filledIconRes = R.drawable.ic_nav_utilities_filled,
    ),
    UTILITIES(
        route = UtilitiesDestination,
        routeClass = UtilitiesDestination::class,
        labelRes = R.string.tab_utilities,
        outlinedIconRes = R.drawable.ic_nav_utilities_outlined,
        filledIconRes = R.drawable.ic_nav_utilities_filled,
    ),
    PROFILE(
        route = ProfileDestination,
        routeClass = ProfileDestination::class,
        labelRes = R.string.tab_profile,
        outlinedIconRes = R.drawable.ic_nav_profile_outlined,
        filledIconRes = R.drawable.ic_nav_profile_filled,
    ),
    ;

    /** Chỉ số ô trên thanh dock kính mờ (0..4); SCANNER dùng nút nổi riêng nên không có viên thuốc tab. */
    val dockSlotIndex: Int?
        get() = ordinal.takeIf { this != SCANNER }

    companion object {
        val start: UthDestination = HOME

        /**
         * Tab chỉ được xác định bằng destination hiện tại của back stack, không bằng
         * biến state riêng. `hasRoute` so theo @Serializable class — không parse chuỗi.
         */
        fun from(destination: NavDestination?): UthDestination? = destination?.let { cur -> entries.firstOrNull { cur.hasRoute(it.routeClass) } }

        fun sideTabFrom(destination: NavDestination?): UthDestination? = from(destination)?.takeIf { it != SCANNER }
    }
}
