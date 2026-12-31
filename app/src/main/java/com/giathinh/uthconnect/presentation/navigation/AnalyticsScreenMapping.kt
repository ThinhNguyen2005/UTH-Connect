package com.giathinh.uthconnect.presentation.navigation

import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import com.giathinh.uthconnect.domain.analytics.AnalyticsScreen
import com.giathinh.uthconnect.presentation.announcement.AnnouncementDetailDestination
import com.giathinh.uthconnect.presentation.attendance.AttendanceDestination
import com.giathinh.uthconnect.presentation.books.navigation.BooksDestination
import com.giathinh.uthconnect.presentation.eventdetail.EventDetailDestination
import com.giathinh.uthconnect.presentation.events.EventsDestination
import com.giathinh.uthconnect.presentation.housing.CreateHousingPostDestination
import com.giathinh.uthconnect.presentation.housing.HousingDestination
import com.giathinh.uthconnect.presentation.housing.HousingDetailDestination
import com.giathinh.uthconnect.presentation.housing.HousingLocationPickerDestination
import com.giathinh.uthconnect.presentation.housing.MyListingsDestination
import com.giathinh.uthconnect.presentation.incidents.IncidentsDestination
import com.giathinh.uthconnect.presentation.lostfound.LostFoundDestination
import com.giathinh.uthconnect.presentation.lostfound.LostFoundDetailDestination
import com.giathinh.uthconnect.presentation.notification.NotificationDestination
import com.giathinh.uthconnect.presentation.rideshare.CreateRidePostDestination
import com.giathinh.uthconnect.presentation.rideshare.MyRideActivityDestination
import com.giathinh.uthconnect.presentation.rideshare.RideMatchDestination
import com.giathinh.uthconnect.presentation.rideshare.RideShareDestination
import com.giathinh.uthconnect.presentation.scanner.ScannerDestination
import com.giathinh.uthconnect.presentation.tickets.TicketQrDestination
import com.giathinh.uthconnect.presentation.tickets.TicketsDestination
import com.giathinh.uthconnect.presentation.utilities.UtilitiesDestination
import kotlin.reflect.KClass

internal data class RouteAnalyticsMapping(
    val routeClass: KClass<*>,
    val screen: AnalyticsScreen,
)

internal val registeredAnalyticsRoutes = listOf(
    RouteAnalyticsMapping(HomeDestination::class, AnalyticsScreen.HOME),
    RouteAnalyticsMapping(ReelsDestination::class, AnalyticsScreen.REELS),
    RouteAnalyticsMapping(ScheduleDestination::class, AnalyticsScreen.SCHEDULE),
    RouteAnalyticsMapping(UtilitiesDestination::class, AnalyticsScreen.UTILITIES),
    RouteAnalyticsMapping(UtilitiesDestination.Hub::class, AnalyticsScreen.UTILITIES),
    RouteAnalyticsMapping(UtilitiesDestination.Tuition::class, AnalyticsScreen.UTILITIES_TUITION),
    RouteAnalyticsMapping(UtilitiesDestination.TrainingPoint::class, AnalyticsScreen.UTILITIES_TRAINING_POINT),
    RouteAnalyticsMapping(UtilitiesDestination.Campuses::class, AnalyticsScreen.UTILITIES_CAMPUSES),
    RouteAnalyticsMapping(UtilitiesDestination.Settings::class, AnalyticsScreen.SETTINGS),
    RouteAnalyticsMapping(SettingsDestination::class, AnalyticsScreen.SETTINGS),
    RouteAnalyticsMapping(ProfileDestination::class, AnalyticsScreen.PROFILE),
    RouteAnalyticsMapping(PublishAnnouncementDestination::class, AnalyticsScreen.PUBLISH_ANNOUNCEMENT),
    RouteAnalyticsMapping(CampusAnnouncementsDestination::class, AnalyticsScreen.CAMPUS_ANNOUNCEMENTS),
    RouteAnalyticsMapping(AttendanceDestination::class, AnalyticsScreen.ATTENDANCE),
    RouteAnalyticsMapping(TicketsDestination::class, AnalyticsScreen.TICKETS),
    RouteAnalyticsMapping(TicketQrDestination::class, AnalyticsScreen.TICKET_QR),
    RouteAnalyticsMapping(ScannerDestination::class, AnalyticsScreen.SCANNER),
    RouteAnalyticsMapping(EventsDestination::class, AnalyticsScreen.EVENTS),
    RouteAnalyticsMapping(EventDetailDestination::class, AnalyticsScreen.EVENT_DETAIL),
    RouteAnalyticsMapping(NotificationDestination::class, AnalyticsScreen.NOTIFICATION),
    RouteAnalyticsMapping(AnnouncementDetailDestination::class, AnalyticsScreen.ANNOUNCEMENT_DETAIL),
    RouteAnalyticsMapping(LostFoundDestination::class, AnalyticsScreen.LOST_FOUND),
    RouteAnalyticsMapping(LostFoundDetailDestination::class, AnalyticsScreen.LOST_FOUND_DETAIL),
    RouteAnalyticsMapping(BooksDestination::class, AnalyticsScreen.BOOKS),
    RouteAnalyticsMapping(HousingDestination::class, AnalyticsScreen.HOUSING),
    RouteAnalyticsMapping(HousingDetailDestination::class, AnalyticsScreen.HOUSING_DETAIL),
    RouteAnalyticsMapping(CreateHousingPostDestination::class, AnalyticsScreen.HOUSING_CREATE),
    RouteAnalyticsMapping(HousingLocationPickerDestination::class, AnalyticsScreen.HOUSING_LOCATION_PICKER),
    RouteAnalyticsMapping(MyListingsDestination::class, AnalyticsScreen.HOUSING_MY_LISTINGS),
    RouteAnalyticsMapping(IncidentsDestination::class, AnalyticsScreen.INCIDENTS),
    RouteAnalyticsMapping(RideShareDestination::class, AnalyticsScreen.RIDE_SHARE),
    RouteAnalyticsMapping(CreateRidePostDestination::class, AnalyticsScreen.RIDE_SHARE_CREATE),
    RouteAnalyticsMapping(RideMatchDestination::class, AnalyticsScreen.RIDE_SHARE_MATCH),
    RouteAnalyticsMapping(MyRideActivityDestination::class, AnalyticsScreen.RIDE_SHARE_MY_ACTIVITY),
)

internal fun NavDestination?.analyticsScreen(): AnalyticsScreen? = this?.let { destination ->
    registeredAnalyticsRoutes.firstOrNull { destination.hasRoute(it.routeClass) }?.screen
}

internal fun NavDestination?.rootAnalyticsScreen(): AnalyticsScreen? = this?.let { destination ->
    filterRootAnalyticsScreen(
        screen = destination.analyticsScreen(),
        isUtilitiesRoot = destination.hasRoute<UtilitiesDestination>(),
    )
}

internal fun filterRootAnalyticsScreen(
    screen: AnalyticsScreen?,
    isUtilitiesRoot: Boolean,
): AnalyticsScreen? = screen.takeUnless { isUtilitiesRoot }

/** Remembers the last logical screen across root and nested navigation hosts. */
internal class AnalyticsScreenReporter(
    private val onScreen: (AnalyticsScreen) -> Unit,
) {
    private var isResumed = false
    private var lastReportedScreen: AnalyticsScreen? = null
    private var pendingScreen: AnalyticsScreen? = null

    fun report(screen: AnalyticsScreen) {
        if (!isResumed) {
            pendingScreen = screen
            return
        }
        emitIfChanged(screen)
    }

    fun onPaused() {
        isResumed = false
    }

    fun onResumed() {
        isResumed = true
        pendingScreen?.let(::emitIfChanged)
        pendingScreen = null
    }

    private fun emitIfChanged(screen: AnalyticsScreen) {
        if (screen == lastReportedScreen) return
        lastReportedScreen = screen
        onScreen(screen)
    }
}
